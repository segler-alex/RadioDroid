package net.programmierecke.radiodroid2.station.live.metadata;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.playlist.PlaylistParser;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class MetadataPreviewManager {
    private static final String TAG = "MetadataPreview";
    private static final int CACHE_SIZE = 50;
    private static final int FETCH_TIMEOUT_MS = 10000;

    public interface PreviewCallback {
        void onMetadataReceived(@NonNull StreamLiveInfo info);
        void onFailure();
    }

    private final OkHttpClient httpClient;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, StreamLiveInfo> cache = new LruCache<>(CACHE_SIZE);
    private final Map<String, PreviewCallback> pendingRequests = new HashMap<>();

    public MetadataPreviewManager(OkHttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Nullable
    public StreamLiveInfo getCachedMetadata(String stationUuid) {
        return cache.get(stationUuid);
    }

    public void fetchMetadata(@NonNull final DataRadioStation station, @NonNull final PreviewCallback callback) {
        final String uuid = station.StationUuid;
        if (uuid == null || uuid.isEmpty()) {
            callback.onFailure();
            return;
        }

        StreamLiveInfo cached = cache.get(uuid);
        if (cached != null) {
            callback.onMetadataReceived(cached);
            return;
        }

        synchronized (pendingRequests) {
            if (pendingRequests.containsKey(uuid)) {
                return;
            }
            pendingRequests.put(uuid, callback);
        }

        executor.execute(() -> {
            StreamLiveInfo info = performFetch(station);
            synchronized (pendingRequests) {
                pendingRequests.remove(uuid);
            }

            mainHandler.post(() -> {
                if (info != null) {
                    cache.put(uuid, info);
                    callback.onMetadataReceived(info);
                } else {
                    callback.onFailure();
                }
            });
        });
    }

    private StreamLiveInfo performFetch(DataRadioStation station) {
        String streamUrl = station.StreamUrl;
        if (PlaylistParser.isPlaylistUrl(streamUrl)) {
            Log.d(TAG, "Resolving playlist for RDS preview: " + streamUrl);
            streamUrl = PlaylistParser.resolvePlaylistUrl(httpClient, streamUrl);
        }

        Log.d(TAG, "Starting RDS preview fetch for: " + station.Name + " (" + streamUrl + ")");
        Request request = new Request.Builder()
                .url(streamUrl)
                .addHeader("Icy-MetaData", "1")
                .header("User-Agent", "RadioDroid2/" + net.programmierecke.radiodroid2.BuildConfig.VERSION_NAME)
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                Log.w(TAG, "HTTP error " + response.code() + " for " + station.Name);
                return null;
            }

            String icyMetaInt = response.header("icy-metaint");
            if (icyMetaInt == null) {
                Log.w(TAG, "No icy-metaint header for " + station.Name + ". Response headers: " + response.headers());
                return null;
            }

            int metaInt = Integer.parseInt(icyMetaInt);
            Log.d(TAG, "metaInt=" + metaInt + " for " + station.Name);
            if (metaInt <= 0) return null;

            InputStream is = response.body().byteStream();
            
            // Skip music data to reach metadata block
            byte[] skipBuffer = new byte[Math.min(metaInt, 8192)];
            int skipped = 0;
            while (skipped < metaInt) {
                int toRead = Math.min(metaInt - skipped, skipBuffer.length);
                int r = is.read(skipBuffer, 0, toRead);
                if (r == -1) break;
                skipped += r;
            }

            // Read metadata length byte
            int lengthByte = is.read();
            if (lengthByte == -1) {
                Log.w(TAG, "EOF before metadata length byte for " + station.Name);
                return null;
            }
            if (lengthByte == 0) {
                Log.d(TAG, "Empty metadata block for " + station.Name);
                return null;
            }

            int metaLength = lengthByte * 16;
            byte[] metaBuffer = new byte[metaLength];
            int read = 0;
            while (read < metaLength) {
                int r = is.read(metaBuffer, read, metaLength - read);
                if (r == -1) break;
                read += r;
            }

            String metadataString = new String(metaBuffer, 0, read, "UTF-8");
            Log.d(TAG, "Raw metadata string for " + station.Name + ": " + metadataString);
            Map<String, String> metadataMap = parseMetadataString(metadataString);

            if (metadataMap.containsKey("StreamTitle")) {
                StreamLiveInfo info = new StreamLiveInfo(metadataMap);
                Log.i(TAG, "Successfully received RDS preview for " + station.Name + ": " + info.getTitle());
                return info;
            } else {
                Log.w(TAG, "No StreamTitle in metadata string for " + station.Name);
            }

        } catch (Exception e) {
            Log.e(TAG, "Error fetching preview RDS for " + station.Name, e);
        }
        return null;
    }

    private void skipFully(InputStream is, long bytes) throws IOException {
        while (bytes > 0) {
            long skipped = is.skip(bytes);
            if (skipped <= 0) {
                if (is.read() == -1) {
                    throw new IOException("EOF reached while skipping music data");
                }
                bytes--;
            } else {
                bytes -= skipped;
            }
        }
    }

    private Map<String, String> parseMetadataString(String metadataString) {
        Map<String, String> metadataMap = new HashMap<>();
        String[] pairs = metadataString.split(";");
        for (String pair : pairs) {
            int equalsIndex = pair.indexOf('=');
            if (equalsIndex != -1) {
                String key = pair.substring(0, equalsIndex).trim();
                String value = pair.substring(equalsIndex + 1).trim();
                if (value.length() >= 2 && ((value.startsWith("'") && value.endsWith("'")) || (value.startsWith("\"") && value.endsWith("\"")))) {
                    value = value.substring(1, value.length() - 1);
                }
                metadataMap.put(key, value);
            }
        }
        return metadataMap;
    }
}
