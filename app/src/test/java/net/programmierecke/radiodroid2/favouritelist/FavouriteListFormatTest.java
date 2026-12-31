package net.programmierecke.radiodroid2.favouritelist;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.programmierecke.radiodroid2.favouritelist.FavouriteListFormat.Envelope;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListFormat.UnreadableException;

import org.junit.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Checks the format against the test vectors of the server: favourite-lists-vectors.json is a
 * copy of the file in docs/ of radiobrowser-api-rust.
 */
public class FavouriteListFormatTest {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final JsonObject VECTORS = vectors();

    private static JsonObject vectors() {
        try (Reader reader = new InputStreamReader(
                FavouriteListFormatTest.class.getResourceAsStream("/favourite-lists-vectors.json"), UTF8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String text(String group, String name) {
        return VECTORS.getAsJsonObject(group).get(name).getAsString();
    }

    private static byte[] bytes(String group, String name) {
        String hex = text(group, name);
        return FavouriteListFormat.fromHex(hex, hex.length() / 2);
    }

    private static byte[] seed() {
        return bytes("keys", "seed");
    }

    private static String sha256(byte[] bytes) throws Exception {
        return FavouriteListFormat.hex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static void assertUnreadable(byte[] seed, byte[] envelope) {
        try {
            FavouriteListFormat.openEnvelope(seed, envelope);
            fail("the envelope was read");
        } catch (UnreadableException expected) {
        }
    }

    @Test
    public void theKeysOfTheVectors() {
        assertEquals(text("keys", "signature_seed"), FavouriteListFormat.hex(FavouriteListFormat.derive(seed(), "signature")));
        assertEquals(text("keys", "encryption_key"), FavouriteListFormat.hex(FavouriteListFormat.derive(seed(), "encryption")));
        assertEquals(text("keys", "public_key"), FavouriteListFormat.address(seed()));
    }

    @Test
    public void theListOfTheVectorsIsMadeByteForByte() throws Exception {
        byte[] made = FavouriteListFormat.listEnvelope(seed(), text("private_list", "json").getBytes(UTF8), 1, 20809,
                bytes("private_list", "nonce"));
        assertEquals(4234, made.length);
        assertEquals(text("private_list", "envelope_sha256"), sha256(made));
        assertArrayEquals(bytes("private_list", "envelope"), made);
        assertEquals(4234, FavouriteListFormat.listEnvelopeSize(text("private_list", "json").length()));
    }

    @Test
    public void theListOfTheVectorsIsRead() throws Exception {
        Envelope envelope = FavouriteListFormat.openEnvelope(seed(), bytes("private_list", "envelope"));
        assertEquals(FavouriteListFormat.TYPE_LIST, envelope.type);
        assertEquals(1, envelope.counter);
        assertEquals(20809, envelope.day);
        assertArrayEquals(FavouriteListFormat.publicKey(seed()), envelope.publicKey);
        assertEquals(4096, envelope.plainText.length);
        assertEquals(text("private_list", "plaintext_sha256"), sha256(envelope.plainText));
        assertEquals(text("private_list", "json"), new String(envelope.plainText, UTF8).trim());
    }

    @Test
    public void keepAliveAndDeleteOfTheVectors() throws Exception {
        // Ed25519 signatures are deterministic, so the envelopes must come out the same
        assertArrayEquals(bytes("keep_alive", "envelope"), FavouriteListFormat.keepAliveEnvelope(seed(), 20859));
        assertArrayEquals(bytes("delete", "envelope"), FavouriteListFormat.deleteEnvelope(seed(), 2, 20869));

        Envelope keepAlive = FavouriteListFormat.openEnvelope(seed(), bytes("keep_alive", "envelope"));
        assertEquals(FavouriteListFormat.TYPE_KEEP_ALIVE, keepAlive.type);
        assertEquals(0, keepAlive.counter);
        assertEquals(20859, keepAlive.day);
        assertNull(keepAlive.plainText);

        Envelope delete = FavouriteListFormat.readEnvelope(bytes("delete", "envelope"));
        assertEquals(FavouriteListFormat.TYPE_DELETE, delete.type);
        assertEquals(2, delete.counter);
        assertEquals(20869, delete.day);
    }

    @Test
    public void aChangedEnvelopeIsRefused() throws Exception {
        assertUnreadable(seed(), bytes("invalid", "envelope"));

        byte[] good = bytes("private_list", "envelope");
        // every part of it is covered: type, key, counter, day, content, signature
        for (int position : new int[]{1, 2, 33, 41, 45, 46, 58, 2000, good.length - 65, good.length - 64, good.length - 1}) {
            byte[] changed = good.clone();
            changed[position] ^= 1;
            assertUnreadable(seed(), changed);
        }
        assertUnreadable(seed(), Arrays.copyOf(good, good.length - 1));
        assertUnreadable(seed(), Arrays.copyOf(good, good.length + 1));
        assertUnreadable(seed(), Arrays.copyOf(good, 109));
        assertUnreadable(seed(), new byte[0]);
        assertUnreadable(seed(), null);
    }

    @Test
    public void anEnvelopeOfAnotherListIsRefused() throws Exception {
        byte[] other = new byte[32];
        Arrays.fill(other, (byte) 7);
        byte[] envelope = FavouriteListFormat.listEnvelope(other, "{\"stations\":[]}".getBytes(UTF8), 1, 20809);
        // correct in itself
        assertEquals(1, FavouriteListFormat.readEnvelope(envelope).counter);
        assertEquals(4096, FavouriteListFormat.openEnvelope(other, envelope).plainText.length);
        // but not of this list
        assertUnreadable(seed(), envelope);

        // A delete of another list is signed correctly too. A server could answer with it to
        // make this client believe that its own list was ended.
        byte[] delete = FavouriteListFormat.deleteEnvelope(other, 99, 20809);
        assertEquals(99, FavouriteListFormat.readEnvelope(delete).counter);
        assertUnreadable(seed(), delete);
        assertUnreadable(seed(), FavouriteListFormat.keepAliveEnvelope(other, 20809));
    }

    @Test
    public void theLengthHasToFitTheType() throws Exception {
        // all of these are signed correctly
        assertEquals(20900, FavouriteListFormat.readEnvelope(
                FavouriteListFormat.envelope(seed(), FavouriteListFormat.TYPE_DELETE, 9, 20900, new byte[0])).day);
        // a list needs 28 + k * 4096 bytes of content, the others none
        for (int length : new int[]{0, 27, 28, 4095, 4096, 4123, 4125, 28 + 4096 + 1}) {
            assertUnreadable(seed(), FavouriteListFormat.envelope(seed(), FavouriteListFormat.TYPE_LIST, 9, 20900, new byte[length]));
        }
        assertUnreadable(seed(), FavouriteListFormat.envelope(seed(), FavouriteListFormat.TYPE_KEEP_ALIVE, 0, 20900, new byte[1]));
        assertUnreadable(seed(), FavouriteListFormat.envelope(seed(), FavouriteListFormat.TYPE_DELETE, 9, 20900, new byte[4124]));
        // types this code does not know
        for (int type : new int[]{0, 2, 5, 255}) {
            assertUnreadable(seed(), FavouriteListFormat.envelope(seed(), type, 9, 20900, new byte[0]));
            assertUnreadable(seed(), FavouriteListFormat.envelope(seed(), type, 9, 20900, new byte[4124]));
        }
        // a list of the right length whose content was not made with the key of the list
        assertUnreadable(seed(), FavouriteListFormat.envelope(seed(), FavouriteListFormat.TYPE_LIST, 9, 20900, new byte[4124]));
        // another version
        byte[] version = bytes("keep_alive", "envelope");
        version[0] = 2;
        assertUnreadable(seed(), version);
    }

    @Test
    public void thePlainTextIsFilledUpToBlocks() throws Exception {
        assertEquals(4234, FavouriteListFormat.listEnvelope(seed(), new byte[0], 1, 1).length);
        byte[] block = new byte[4096];
        Arrays.fill(block, (byte) ' ');
        assertEquals(4234, FavouriteListFormat.listEnvelope(seed(), block, 1, 1).length);
        assertEquals(4234 + 4096, FavouriteListFormat.listEnvelope(seed(), new byte[4097], 1, 1).length);
        assertEquals(4234 + 4096, FavouriteListFormat.listEnvelopeSize(4097));
        assertEquals(4234, FavouriteListFormat.listEnvelopeSize(0));

        byte[] json = "{\"stations\":[]}".getBytes(UTF8);
        byte[] plain = FavouriteListFormat.openEnvelope(seed(), FavouriteListFormat.listEnvelope(seed(), json, 1, 1)).plainText;
        assertArrayEquals(json, Arrays.copyOf(plain, json.length));
        for (int i = json.length; i < plain.length; i++) {
            assertEquals(' ', plain[i]);
        }
    }

    @Test
    public void everyEnvelopeOfAListHasItsOwnNonce() throws Exception {
        byte[] json = "{\"stations\":[]}".getBytes(UTF8);
        byte[] first = FavouriteListFormat.listEnvelope(seed(), json, 5, 20900);
        byte[] second = FavouriteListFormat.listEnvelope(seed(), json, 5, 20900);
        assertFalse(Arrays.equals(first, second));
        assertFalse(Arrays.equals(Arrays.copyOfRange(first, 46, 58), Arrays.copyOfRange(second, 46, 58)));
        assertEquals(5, FavouriteListFormat.openEnvelope(seed(), first).counter);
        assertEquals(20900, FavouriteListFormat.openEnvelope(seed(), second).day);
    }

    @Test
    public void countersAndDaysAreUnsigned() throws Exception {
        assertTrue(FavouriteListFormat.compareCounters(1, 2) < 0);
        assertTrue(FavouriteListFormat.compareCounters(2, 1) > 0);
        assertEquals(0, FavouriteListFormat.compareCounters(7, 7));
        // 2^63 is higher than everything below it, not negative
        assertTrue(FavouriteListFormat.compareCounters(Long.MIN_VALUE, Long.MAX_VALUE) > 0);
        assertTrue(FavouriteListFormat.compareCounters(-1, 0) > 0);

        Envelope late = FavouriteListFormat.readEnvelope(FavouriteListFormat.deleteEnvelope(seed(), -1, 0xfffffffeL));
        assertEquals(-1, late.counter);
        assertEquals(0xfffffffeL, late.day);
    }

    @Test
    public void hex() {
        assertEquals("00ff10ab", FavouriteListFormat.hex(new byte[]{0, (byte) 255, 16, (byte) 171}));
        assertArrayEquals(new byte[]{0, (byte) 255, 16, (byte) 171}, FavouriteListFormat.fromHex("00FF10ab", 4));
        assertNull(FavouriteListFormat.fromHex("00ff10", 4));
        assertNull(FavouriteListFormat.fromHex("00ff10abcd", 4));
        assertNull(FavouriteListFormat.fromHex("00ff10ag", 4));
        assertNull(FavouriteListFormat.fromHex("+a-f", 2));
        assertNull(FavouriteListFormat.fromHex("0a\u00e4", 2));
        assertNull(FavouriteListFormat.fromHex(null, 2));
    }

    @Test
    public void random() {
        assertEquals(32, FavouriteListFormat.randomSeed().length);
        assertEquals(12, FavouriteListFormat.random(12).length);
        assertEquals(0, FavouriteListFormat.random(0).length);
        assertFalse(Arrays.equals(FavouriteListFormat.randomSeed(), FavouriteListFormat.randomSeed()));
        // not all bytes the same, as after a mix that cancels itself out
        byte[] many = FavouriteListFormat.random(4096);
        int[] seen = new int[256];
        for (byte b : many) {
            seen[b & 255]++;
        }
        for (int count : seen) {
            assertTrue(count < 64);
        }
    }
}
