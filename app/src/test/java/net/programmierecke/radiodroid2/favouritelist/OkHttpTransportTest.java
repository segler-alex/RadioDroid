package net.programmierecke.radiodroid2.favouritelist;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync.Answer;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;

/** The requests with OkHttp, against a server that is a socket of the test. */
public class OkHttpTransportTest {
    private static final Charset LATIN1 = Charset.forName("ISO-8859-1");

    /** Answers every connection with the same bytes and keeps what was asked last. */
    private static final class Server implements AutoCloseable {
        final ServerSocket socket;
        final AtomicInteger connections = new AtomicInteger();
        volatile String request = "";

        Server(final byte[] head, final byte[] body) throws IOException {
            socket = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
            Thread thread = new Thread(() -> {
                while (!socket.isClosed()) {
                    try (Socket connection = socket.accept()) {
                        connections.incrementAndGet();
                        request = read(connection.getInputStream());
                        OutputStream out = connection.getOutputStream();
                        out.write(head);
                        out.write(body);
                        out.flush();
                    } catch (IOException e) {
                        // closed, or the client hung up after it had enough
                    }
                }
            });
            thread.setDaemon(true);
            thread.start();
        }

        /** The request with its body, as far as Content-Length says */
        private static String read(InputStream in) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            int length = -1;
            int headEnd = -1;
            while (headEnd < 0 || bytes.size() < headEnd + length) {
                int b = in.read();
                if (b < 0) {
                    break;
                }
                bytes.write(b);
                String text = new String(bytes.toByteArray(), LATIN1);
                if (headEnd < 0 && text.endsWith("\r\n\r\n")) {
                    headEnd = text.length();
                    int at = text.toLowerCase().indexOf("content-length:");
                    length = at < 0 ? 0 : Integer.parseInt(text.substring(at + 15, text.indexOf("\r\n", at)).trim());
                }
            }
            return new String(bytes.toByteArray(), LATIN1);
        }

        String url() {
            return "http://127.0.0.1:" + socket.getLocalPort();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    private static byte[] head(String status, int length, String... headers) {
        StringBuilder head = new StringBuilder("HTTP/1.1 " + status + "\r\nContent-Length: " + length + "\r\nConnection: close\r\n");
        for (String header : headers) {
            head.append(header).append("\r\n");
        }
        return head.append("\r\n").toString().getBytes(LATIN1);
    }

    private final OkHttpTransport transport = new OkHttpTransport(new OkHttpClient());

    @Test
    public void anAnswerIsTakenAsItIs() throws Exception {
        byte[] body = {1, 0, (byte) 255, 10, 13, 0};
        try (Server server = new Server(head("200 OK", body.length, "X-List-Renew-From:  20900 ", "X-List-Expires: 20950"), body)) {
            Answer answer = transport.request(server.url(), "/favourites/abc", null);
            assertEquals(200, answer.status);
            assertArrayEquals(body, answer.body);
            assertEquals(Long.valueOf(20900), answer.renewFrom);
            assertTrue(server.request, server.request.startsWith("GET /favourites/abc HTTP/1.1\r\n"));
        }
        for (String header : new String[]{"X-Other: 1", "X-List-Renew-From: soon", "X-List-Renew-From: ", "X-List-Renew-From: 1e3"}) {
            try (Server server = new Server(head("404 Not Found", 2, header), "{}".getBytes(LATIN1))) {
                Answer answer = transport.request(server.url(), "/favourites/abc", null);
                assertEquals(404, answer.status);
                assertNull(header, answer.renewFrom);
                assertEquals("{}", new String(answer.body, LATIN1));
            }
        }
    }

    @Test
    public void anEnvelopeIsSentAsBytes() throws Exception {
        byte[] envelope = {1, 1, 0, (byte) 200, 13, 10, 13, 10, 7};
        byte[] body = "{\"ok\":true}".getBytes(LATIN1);
        try (Server server = new Server(head("201 Created", body.length), body)) {
            Answer answer = transport.request(server.url(), "/favourites/abc", envelope);
            assertEquals(201, answer.status);
            String request = server.request;
            assertTrue(request, request.startsWith("POST /favourites/abc HTTP/1.1\r\n"));
            assertTrue(request, request.toLowerCase().contains("content-type: application/octet-stream\r\n"));
            assertTrue(request, request.endsWith("\r\n\r\n" + new String(envelope, LATIN1)));
        }
    }

    @Test
    public void aRedirectIsNotFollowed() throws Exception {
        try (Server target = new Server(head("200 OK", 2), "no".getBytes(LATIN1));
             Server server = new Server(head("302 Found", 0, "Location: " + target.url() + "/favourites/abc"), new byte[0])) {
            assertEquals(302, transport.request(server.url(), "/favourites/abc", null).status);
            assertEquals(302, transport.request(server.url(), "/favourites/abc", new byte[]{1}).status);
            assertEquals(2, server.connections.get());
            assertEquals(0, target.connections.get());
        }
    }

    @Test
    public void anAnswerThatIsTooLongIsCutOff() throws Exception {
        byte[] body = new byte[1024 * 1024 + 5000];
        Arrays.fill(body, (byte) 'x');
        try (Server server = new Server(head("200 OK", body.length), body)) {
            Answer answer = transport.request(server.url(), "/favourites/abc", null);
            assertEquals(200, answer.status);
            assertEquals(1024 * 1024, answer.body.length);
        }
    }

    @Test
    public void noAnswerIsAnError() throws Exception {
        String url;
        try (Server server = new Server(head("200 OK", 0), new byte[0])) {
            url = server.url();
        }
        for (String server : new String[]{url, "not a url", "ftp://127.0.0.1"}) {
            try {
                transport.request(server, "/favourites/abc", null);
                fail(server);
            } catch (IOException expected) {
            }
        }
    }
}
