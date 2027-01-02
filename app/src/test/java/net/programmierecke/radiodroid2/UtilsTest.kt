package net.programmierecke.radiodroid2

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

internal class UtilsTest {
    @Test
    fun testUrlIndicatesHlsStream() {
        assert(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8"))
        assert(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8 # cool"))
        assert(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8\n"))
        assert(Utils.urlIndicatesHlsStream("https://stream.revma.ihrhls.com/zc5260/hls.m3u8?streamid=5260"))
        assert(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8?bitrate=256&z=43"))
        assert(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8#0100"))
        assert(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u8#START"))
        assert(Utils.urlIndicatesHlsStream("http://www.example.org/m3u8playlist.m3u8"))

        assertFalse(Utils.urlIndicatesHlsStream("http://www.example.org/no.m3u8.m3u"))
        assertFalse(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3u85"))
        assertFalse(Utils.urlIndicatesHlsStream("http://www.example.org/playlist.m3united"))
    }

    @Test
    fun testThemeFromStoredValue() {
        // the fixed words stay
        assertEquals("system", Utils.themeFromStoredValue("system", "Dunkel"))
        assertEquals("dark", Utils.themeFromStoredValue("dark", "Dunkel"))
        assertEquals("light", Utils.themeFromStoredValue("light", "Dunkel"))

        // a translated text of 0.88 and older, in the language of the phone
        assertEquals("dark", Utils.themeFromStoredValue("Dunkel", "Dunkel"))
        assertEquals("light", Utils.themeFromStoredValue("Hell", "Dunkel"))
        assertEquals("dark", Utils.themeFromStoredValue("Dark", "Dark"))
        assertEquals("light", Utils.themeFromStoredValue("Light", "Dark"))

        // the language changed since the choice: the app was light already
        assertEquals("light", Utils.themeFromStoredValue("Dunkel", "Dark"))

        // the fixed words are case sensitive, "Dark" is the English text
        assertEquals("light", Utils.themeFromStoredValue("Dark", "Dunkel"))
    }

    @Test
    fun testStartupActionFromStoredValue() {
        val h = "Verlauf anzeigen"
        val f = "Favoriten anzeigen"
        val a = "Alle Sender anzeigen"

        // the fixed words stay
        for (word in listOf("history", "favorites", "all_stations", "last_view")) {
            assertEquals(word, Utils.startupActionFromStoredValue(word, h, f, a))
        }

        // a translated text of 0.88 and older, in the language of the phone
        assertEquals("history", Utils.startupActionFromStoredValue(h, h, f, a))
        assertEquals("favorites", Utils.startupActionFromStoredValue(f, h, f, a))
        assertEquals("all_stations", Utils.startupActionFromStoredValue(a, h, f, a))
        assertEquals("last_view", Utils.startupActionFromStoredValue("Letzte Ansicht", h, f, a))

        // the language changed since the choice: the app started the last view already
        assertEquals("last_view", Utils.startupActionFromStoredValue("Show favorites", h, f, a))
    }
}
