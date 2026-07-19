package net.programmierecke.radiodroid2.station.live.metadata;

import android.util.Log;
import androidx.annotation.NonNull;

import net.programmierecke.radiodroid2.station.live.metadata.lastfm.LfmMetadataSearcher;
import net.programmierecke.radiodroid2.station.live.metadata.musicbrainz.MbMetadataSearcher;

import okhttp3.OkHttpClient;

public class TrackMetadataSearcher {
    private static final String TAG = "TrackMetadataSearcher";
    private LfmMetadataSearcher lfmMetadataSearcher;
    private MbMetadataSearcher mbMetadataSearcher;

    public TrackMetadataSearcher(OkHttpClient httpClient) {
        lfmMetadataSearcher = new LfmMetadataSearcher(httpClient);
        mbMetadataSearcher = new MbMetadataSearcher(httpClient);
    }


    public void fetchTrackMetadata(String albumArtSource, String LastFMApiKey, String artist, @NonNull String track, @NonNull TrackMetadataCallback trackMetadataCallback) {
        Log.d(TAG, "fetchTrackMetadata() called with: albumArtSource = [" + albumArtSource + "], artist = [" + artist + "], track = [" + track + "]");
        
        boolean useLastFm = "both".equals(albumArtSource) || "lastfm".equals(albumArtSource);
        boolean useMusicBrainz = "both".equals(albumArtSource) || "musicbrainz".equals(albumArtSource);

        final int expectedResponses = (useLastFm ? 1 : 0) + (useMusicBrainz ? 1 : 0);
        Log.d(TAG, "expectedResponses: " + expectedResponses + " (useLastFm: " + useLastFm + ", useMusicBrainz: " + useMusicBrainz + ")");
        
        if (expectedResponses == 0) {
            Log.d(TAG, "expectedResponses is 0, failing early");
            trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
            return;
        }

        final ParallelSearchCoordinator coordinator = new ParallelSearchCoordinator(expectedResponses, trackMetadataCallback);

        if (useLastFm) {
            Log.d(TAG, "Launching Last.fm query");
            lfmMetadataSearcher.fetchTrackMetadata(LastFMApiKey, artist, track, new TrackMetadataCallback() {
                @Override
                public void onFailure(@NonNull FailureType failureType) {
                    Log.d(TAG, "Last.fm query failed: " + failureType);
                    coordinator.onResult(null, false);
                }

                @Override
                public void onSuccess(@NonNull TrackMetadata trackMetadata) {
                    boolean hasArt = trackMetadata.getAlbumArts() != null && !trackMetadata.getAlbumArts().isEmpty();
                    Log.d(TAG, "Last.fm query succeeded: hasArt = " + hasArt + ", source = " + trackMetadata.getSource());
                    coordinator.onResult(trackMetadata, hasArt);
                }
            });
        }

        if (useMusicBrainz) {
            Log.d(TAG, "Launching MusicBrainz query");
            mbMetadataSearcher.fetchTrackMetadata(artist, track, new TrackMetadataCallback() {
                @Override
                public void onFailure(@NonNull FailureType failureType) {
                    Log.d(TAG, "MusicBrainz query failed: " + failureType);
                    coordinator.onResult(null, false);
                }

                @Override
                public void onSuccess(@NonNull TrackMetadata trackMetadata) {
                    boolean hasArt = trackMetadata.getAlbumArts() != null && !trackMetadata.getAlbumArts().isEmpty();
                    Log.d(TAG, "MusicBrainz query succeeded: hasArt = " + hasArt + ", source = " + trackMetadata.getSource());
                    coordinator.onResult(trackMetadata, hasArt);
                }
            });
        }
    }

    private static class ParallelSearchCoordinator {
        private final int expectedResponses;
        private final TrackMetadataCallback originalCallback;
        private TrackMetadata firstSuccessWithArt = null;
        private TrackMetadata fallbackResult = null;
        private int responsesCount = 0;
        private boolean finished = false;

        ParallelSearchCoordinator(int expectedResponses, TrackMetadataCallback callback) {
            this.expectedResponses = expectedResponses;
            this.originalCallback = callback;
        }

        synchronized void onResult(TrackMetadata result, boolean hasArt) {
            Log.d(TAG, "Coordinator onResult: finished = " + finished + ", responsesCount = " + responsesCount + ", hasArt = " + hasArt + ", expected = " + expectedResponses);
            if (finished) return;
            responsesCount++;

            if (result != null && fallbackResult == null) {
                Log.d(TAG, "Coordinator saving fallbackResult from: " + result.getSource());
                fallbackResult = result;
            }

            if (hasArt && firstSuccessWithArt == null) {
                Log.d(TAG, "Coordinator found firstSuccessWithArt: " + result.getSource() + ", calling originalCallback.onSuccess()");
                firstSuccessWithArt = result;
                finished = true;
                originalCallback.onSuccess(result);
                return;
            }

            if (responsesCount >= expectedResponses) {
                Log.d(TAG, "Coordinator reached expectedResponses limit of " + expectedResponses);
                finished = true;
                if (firstSuccessWithArt != null) {
                    Log.d(TAG, "Calling originalCallback.onSuccess(firstSuccessWithArt)");
                    originalCallback.onSuccess(firstSuccessWithArt);
                } else if (fallbackResult != null) {
                    Log.d(TAG, "Calling originalCallback.onSuccess(fallbackResult)");
                    originalCallback.onSuccess(fallbackResult);
                } else {
                    Log.d(TAG, "Calling originalCallback.onFailure(UNRECOVERABLE)");
                    originalCallback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE);
                }
            }
        }
    }
}
