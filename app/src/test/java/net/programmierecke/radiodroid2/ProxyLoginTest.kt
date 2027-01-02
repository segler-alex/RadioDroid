package net.programmierecke.radiodroid2

import net.programmierecke.radiodroid2.proxy.ProxySettings
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.Proxy

/**
 * The login of the proxy settings is for the proxy only.
 *
 * The test server stands for an HTTP proxy that passes every request on as it is: the
 * client sends all requests to it, and what it sees is what a website would get.
 */
internal class ProxyLoginTest {
    private lateinit var server: MockWebServer

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    private fun clientWithProxyLogin(): OkHttpClient {
        val settings = ProxySettings()
        settings.type = Proxy.Type.HTTP
        settings.host = server.hostName
        settings.port = server.port
        settings.login = "user"
        settings.password = "secret"

        val builder = OkHttpClient.Builder()
        assertTrue(Utils.setOkHttpProxy(builder, settings))
        return builder.build()
    }

    private fun request(): Request {
        return Request.Builder().url("http://station.invalid/stream").build()
    }

    @Test
    fun aProxyThatAsksForTheLoginGetsIt() {
        server.enqueue(MockResponse().setResponseCode(407).addHeader("Proxy-Authenticate", "Basic realm=\"proxy\""))
        server.enqueue(MockResponse().setBody("ok"))

        val response = clientWithProxyLogin().newCall(request()).execute()
        assertEquals(200, response.code())
        response.close()

        assertEquals(2, server.requestCount)
        assertNull(server.takeRequest().getHeader("Proxy-Authorization"))
        assertEquals(Credentials.basic("user", "secret"), server.takeRequest().getHeader("Proxy-Authorization"))
    }

    @Test
    fun aWebsiteThatAnswers401DoesNotGetTheLogin() {
        server.enqueue(MockResponse().setResponseCode(401).addHeader("WWW-Authenticate", "Basic realm=\"site\""))
        // the answer to a second request, which must not come
        server.enqueue(MockResponse().setBody("ok"))

        val response = clientWithProxyLogin().newCall(request()).execute()
        assertEquals(401, response.code())
        response.close()

        assertEquals(1, server.requestCount)
        assertNull(server.takeRequest().getHeader("Proxy-Authorization"))
    }
}
