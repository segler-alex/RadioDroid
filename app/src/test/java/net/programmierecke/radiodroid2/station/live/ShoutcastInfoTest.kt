package net.programmierecke.radiodroid2.station.live

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

/**
 * The header `ice-audio-info` is set by the station. A part of it without "=" is skipped.
 */
internal class ShoutcastInfoTest {
    private fun decode(audioInfo: String): ShoutcastInfo? {
        val response = Response.Builder()
                .request(Request.Builder().url("http://station.invalid/stream").build())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .header("icy-metaint", "16000")
                .header("ice-audio-info", audioInfo)
                .build()
        return ShoutcastInfo.Decode(response)
    }

    @Test
    fun aUsualHeaderIsRead() {
        val info = decode("ice-samplerate=44100;ice-bitrate=128;ice-channels=2")
        assertNotNull(info)
        assertEquals(44100, info!!.sampleRate)
        assertEquals(128, info.bitrate)
        assertEquals(2, info.channels)
    }

    @Test
    fun aHeaderWithoutAnyPairIsIgnored() {
        val info = decode("foo")
        assertNotNull(info)
        assertEquals(0, info!!.sampleRate)
        assertEquals(0, info.channels)
    }

    @Test
    fun aLeadingSemicolonIsIgnored() {
        val info = decode(";ice-samplerate=48000;ice-channels=1")
        assertNotNull(info)
        assertEquals(48000, info!!.sampleRate)
        assertEquals(1, info.channels)
    }

    @Test
    fun aPartWithoutEqualsSignIsSkippedAndTheOthersAreRead() {
        val info = decode("bogus;ice-samplerate=44100;ice-channels=2")
        assertNotNull(info)
        assertEquals(44100, info!!.sampleRate)
        assertEquals(2, info.channels)
    }
}
