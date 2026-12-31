package net.programmierecke.radiodroid2.favouritelist;

import java.io.IOException;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;

/** The requests of {@link FavouriteListSync} with OkHttp. */
public final class OkHttpTransport implements FavouriteListSync.Transport {
    /** More than this is not read of an answer. The largest envelope a server takes is far smaller. */
    private static final long ANSWER_MAX = 1024 * 1024;
    private static final MediaType BYTES = MediaType.parse("application/octet-stream");

    private final OkHttpClient client;

    /** @param client its settings are used (user agent, proxy, timeouts), but redirects are not followed */
    public OkHttpTransport(OkHttpClient client) {
        this.client = client.newBuilder().followRedirects(false).followSslRedirects(false).build();
    }

    @Override
    public FavouriteListSync.Answer request(String server, String path, byte[] body) throws IOException {
        Request.Builder request = new Request.Builder();
        try {
            request.url(server + path);
        } catch (IllegalArgumentException e) {
            throw new IOException("not the url of a server: " + server);
        }
        if (body != null) {
            request.post(RequestBody.create(BYTES, body));
        }
        try (Response response = client.newCall(request.build()).execute()) {
            Long renewFrom = null;
            try {
                String header = response.header("X-List-Renew-From");
                renewFrom = header == null ? null : (Long) Long.parseLong(header.trim());
            } catch (NumberFormatException e) {
                // not a number: as if the header was not there
            }
            Buffer read = new Buffer();
            ResponseBody responseBody = response.body();
            if (responseBody != null) {
                BufferedSource source = responseBody.source();
                // an answer that is cut off is not an envelope any more: its signature does not fit
                while (read.size() < ANSWER_MAX && source.read(read, ANSWER_MAX - read.size()) != -1) {
                    // read on
                }
            }
            return new FavouriteListSync.Answer(response.code(), read.readByteArray(), renewFrom);
        }
    }
}
