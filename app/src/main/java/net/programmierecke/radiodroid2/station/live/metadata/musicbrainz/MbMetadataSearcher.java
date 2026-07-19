package net.programmierecke.radiodroid2.station.live.metadata.musicbrainz;

import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataCallback;
import net.programmierecke.radiodroid2.utils.RateLimiter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class MbMetadataSearcher {
    private static final String TAG = "MbMetadataSearcher";
    private static final String MB_API_RECORDING = "https://musicbrainz.org/ws/2/recording/";
    private static final String CAA_API_RELEASE = "https://coverartarchive.org/release/";

    private final OkHttpClient httpClient;
    private final Gson gson = new Gson();
    private final RateLimiter rateLimiter = new RateLimiter(1, 1000); // MusicBrainz allows 1 req/sec

    public MbMetadataSearcher(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    public void fetchTrackMetadata(String artist, @NonNull final String track, @NonNull final TrackMetadataCallback trackMetadataCallback) {
        if (TextUtils.isEmpty(track)) {
            trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
            return;
        }

        if (!rateLimiter.allowed()) {
            trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE);
            return;
        }

        String cleanArtist = artist.trim().replace("\"", "").replace("'", "\\'");
        String cleanTrack = track.trim().replace("\"", "").replace("'", "\\'");
        
        // Remove common suffixes that might prevent matching
        cleanTrack = cleanTrack.replaceAll("(?i)\\s*(radio edit|original mix|feat\\..*|ft\\..*)", "")
                .replaceAll("\\(.*\\)", "")
                .replaceAll("\\[.*\\]", "")
                .replaceAll("\\*.*\\*", "")
                .trim();

        String query = "artist:\"" + cleanArtist + "\" AND recording:\"" + cleanTrack + "\"";
        HttpUrl url = HttpUrl.parse(MB_API_RECORDING).newBuilder()
                .addQueryParameter("query", query)
                .addQueryParameter("fmt", "json")
                .build();

        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "RadioDroid/2.0 ( https://github.com/segler-alex/RadioDroid )")
                .build();

        httpClient.newCall(request).enqueue(new RecordingCallback(trackMetadataCallback, artist, track));
    }

    private class RecordingCallback implements Callback {
        private final TrackMetadataCallback callback;
        private final String artist;
        private final String track;

        RecordingCallback(TrackMetadataCallback callback, String artist, String track) {
            this.callback = callback;
            this.artist = artist;
            this.track = track;
        }

        @Override
        public void onFailure(@NonNull Call call, @NonNull IOException e) {
            callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE);
        }

        @Override
        public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
            if (!response.isSuccessful()) {
                callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE);
                return;
            }

            try {
                MbRecordingResponse mbResponse = gson.fromJson(response.body().charStream(), MbRecordingResponse.class);
                if (mbResponse == null || mbResponse.recordings == null || mbResponse.recordings.isEmpty()) {
                    // Try one more time with a more lenient query if this was the first try
                    String currentQuery = call.request().url().queryParameter("query");
                    if (currentQuery != null && currentQuery.contains("artist:\"")) {
                        String broadQuery = artist.trim() + " " + track.trim();
                        HttpUrl url = HttpUrl.parse(MB_API_RECORDING).newBuilder()
                                .addQueryParameter("query", broadQuery)
                                .addQueryParameter("fmt", "json")
                                .build();
                        Request request = new Request.Builder()
                                .url(url)
                                .header("User-Agent", "RadioDroid/2.0 ( https://github.com/segler-alex/RadioDroid )")
                                .build();
                        httpClient.newCall(request).enqueue(new RecordingCallback(callback, artist, track));
                        return;
                    }
                    callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
                    return;
                }

                // Try to find a recording with releases
                String releaseMbid = null;
                MbRecording bestRecording = null;
                for (MbRecording recording : mbResponse.recordings) {
                    if (recording.releases != null && !recording.releases.isEmpty()) {
                        releaseMbid = recording.releases.get(0).id;
                        bestRecording = recording;
                        break;
                    }
                }

                if (releaseMbid == null) {
                    callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
                    return;
                }

                fetchCoverArt(releaseMbid, bestRecording, callback);
            } catch (Exception e) {
                Log.e(TAG, "Error parsing MusicBrainz response", e);
                callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
            }
        }
    }

    private void fetchCoverArt(String releaseMbid, MbRecording recording, TrackMetadataCallback callback) {
        HttpUrl url = HttpUrl.parse(CAA_API_RELEASE + releaseMbid);
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "RadioDroid/2.0 ( https://github.com/segler-alex/RadioDroid )")
                .build();

        httpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (!response.isSuccessful()) {
                    callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
                    return;
                }

                try {
                    CaaResponse caaResponse = gson.fromJson(response.body().charStream(), CaaResponse.class);
                    if (caaResponse == null || caaResponse.images == null || caaResponse.images.isEmpty()) {
                        callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
                        return;
                    }

                    TrackMetadata metadata = new TrackMetadata();
                    metadata.setSource("MusicBrainz + CAA");
                    metadata.setTrack(recording.title);
                    if (recording.artistCredit != null && !recording.artistCredit.isEmpty()) {
                        metadata.setArtist(recording.artistCredit.get(0).name);
                    }

                    List<TrackMetadata.AlbumArt> albumArts = new ArrayList<>();
                    for (CaaImage image : caaResponse.images) {
                        if (image.front) {
                            if (image.thumbnails != null) {
                                if (image.thumbnails.small != null)
                                    albumArts.add(new TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.SMALL, image.thumbnails.small));
                                if (image.thumbnails.large != null)
                                    albumArts.add(new TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.LARGE, image.thumbnails.large));
                            }
                            if (image.image != null)
                                albumArts.add(new TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.EXTRA_LARGE, image.image));
                            break;
                        }
                    }

                    if (albumArts.isEmpty()) {
                        callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
                    } else {
                        metadata.setAlbumArts(albumArts);
                        callback.onSuccess(metadata);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing Cover Art Archive response", e);
                    callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
                }
            }
        });
    }

    // Data classes
    private static class MbRecordingResponse {
        List<MbRecording> recordings;
    }

    private static class MbRecording {
        String id;
        String title;
        @SerializedName("artist-credit")
        List<MbArtistCredit> artistCredit;
        List<MbRelease> releases;
    }

    private static class MbArtistCredit {
        String name;
    }

    private static class MbRelease {
        String id;
        String title;
    }

    private static class CaaResponse {
        List<CaaImage> images;
    }

    private static class CaaImage {
        String image;
        boolean front;
        CaaThumbnails thumbnails;
    }

    private static class CaaThumbnails {
        String small;
        String large;
    }
}
