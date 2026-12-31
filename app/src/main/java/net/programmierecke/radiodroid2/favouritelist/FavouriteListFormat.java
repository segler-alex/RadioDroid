package net.programmierecke.radiodroid2.favouritelist;

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.engines.AESEngine;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.modes.GCMBlockCipher;
import org.bouncycastle.crypto.modes.GCMModeCipher;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.params.HKDFParameters;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.crypto.signers.Ed25519Signer;

import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * The bytes of a private favourite list of the Radio Browser servers, version 1.
 * <p>
 * A list belongs to a seed of 32 random bytes, which is the only secret. The stations are
 * encrypted with a key made from the seed, and everything that is sent to a server is an
 * envelope signed with another key made from it. A server stores bytes it can not read.
 * The format is described in docs/favourite-lists.md of radiobrowser-api-rust.
 * <p>
 * Nothing in this class talks to a server, and it uses nothing of Android.
 */
public final class FavouriteListFormat {
    public static final int SEED_LENGTH = 32;

    public static final int TYPE_LIST = 1;
    public static final int TYPE_KEEP_ALIVE = 3;
    public static final int TYPE_DELETE = 4;

    private static final int VERSION = 1;
    private static final int HEAD = 46;
    private static final int SIGNATURE = 64;
    private static final int NONCE = 12;
    private static final int TAG = 16;
    /** The plain text of a list is filled up with spaces to a multiple of this. */
    private static final int PADDING = 4096;

    private static final Charset ASCII = Charset.forName("US-ASCII");
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private FavouriteListFormat() {
    }

    /** An envelope that is damaged, forged, of another list or of a version this code does not know. */
    public static final class UnreadableException extends Exception {
        UnreadableException(String message) {
            super(message);
        }
    }

    /** What an envelope says about itself. All of it is covered by the signature. */
    public static final class Envelope {
        /** {@link #TYPE_LIST}, {@link #TYPE_KEEP_ALIVE} or {@link #TYPE_DELETE} */
        public final int type;
        /** The address of the list, 32 bytes */
        public final byte[] publicKey;
        /** The version of the list. Unsigned: compare with {@link #compareCounters}. */
        public final long counter;
        /** Days since 1970-01-01 UTC at the time of signing */
        public final long day;
        /**
         * The JSON of a list with the spaces at its end. Null when the envelope was read
         * without the seed, and for a keep-alive and a delete.
         */
        public final byte[] plainText;

        Envelope(int type, byte[] publicKey, long counter, long day, byte[] plainText) {
            this.type = type;
            this.publicKey = publicKey;
            this.counter = counter;
            this.day = day;
            this.plainText = plainText;
        }
    }

    /** A seed for a new list. */
    public static byte[] randomSeed() {
        return random(SEED_LENGTH);
    }

    /** The address of the list of a seed: its public key, 32 bytes. */
    public static byte[] publicKey(byte[] seed) {
        return signatureKey(seed).generatePublicKey().getEncoded();
    }

    /** The address of the list of a seed as a server wants it in a url: hex, 64 characters. */
    public static String address(byte[] seed) {
        return hex(publicKey(seed));
    }

    /** Days since 1970-01-01 UTC, the day an envelope that is signed now has to carry. */
    public static long today() {
        return System.currentTimeMillis() / 86400000L;
    }

    /**
     * The envelope that writes a list.
     *
     * @param json    the stations as JSON in UTF-8
     * @param counter the counter of the list as the client knows it, plus 1
     */
    public static byte[] listEnvelope(byte[] seed, byte[] json, long counter, long day) {
        return listEnvelope(seed, json, counter, day, random(NONCE));
    }

    /** With a given nonce, for the tests only: a nonce must never be used twice. */
    static byte[] listEnvelope(byte[] seed, byte[] json, long counter, long day, byte[] nonce) {
        byte[] plain = new byte[Math.max(1, (json.length + PADDING - 1) / PADDING) * PADDING];
        System.arraycopy(json, 0, plain, 0, json.length);
        Arrays.fill(plain, json.length, plain.length, (byte) ' ');

        GCMModeCipher cipher = cipher(true, seed, nonce);
        byte[] content = new byte[NONCE + cipher.getOutputSize(plain.length)];
        System.arraycopy(nonce, 0, content, 0, NONCE);
        int written = cipher.processBytes(plain, 0, plain.length, content, NONCE);
        try {
            cipher.doFinal(content, NONCE + written);
        } catch (InvalidCipherTextException e) {
            // only thrown when decrypting
            throw new IllegalStateException(e);
        }
        return envelope(seed, TYPE_LIST, counter, day, content);
    }

    /** How long the envelope of a list with this much JSON is. A server has a limit for it. */
    public static int listEnvelopeSize(int jsonLength) {
        return HEAD + NONCE + Math.max(1, (jsonLength + PADDING - 1) / PADDING) * PADDING + TAG + SIGNATURE;
    }

    /** The envelope that says "this list is still in use" without sending the list again. */
    public static byte[] keepAliveEnvelope(byte[] seed, long day) {
        return envelope(seed, TYPE_KEEP_ALIVE, 0, day, new byte[0]);
    }

    /** The envelope that ends a list on all devices. It can not be taken back. */
    public static byte[] deleteEnvelope(byte[] seed, long counter, long day) {
        return envelope(seed, TYPE_DELETE, counter, day, new byte[0]);
    }

    /**
     * Reads an envelope and checks what can be checked without the seed: version, type, the
     * length that fits the type and the signature.
     */
    public static Envelope readEnvelope(byte[] bytes) throws UnreadableException {
        if (bytes == null || bytes.length < HEAD + SIGNATURE || bytes[0] != VERSION) {
            throw new UnreadableException("not an envelope of version 1");
        }
        final int type = bytes[1];
        final int content = bytes.length - HEAD - SIGNATURE;
        final boolean lengthFits;
        switch (type) {
            case TYPE_LIST:
                lengthFits = content >= NONCE + PADDING + TAG && (content - NONCE - TAG) % PADDING == 0;
                break;
            case TYPE_KEEP_ALIVE:
            case TYPE_DELETE:
                lengthFits = content == 0;
                break;
            default:
                throw new UnreadableException("unknown type of envelope");
        }
        if (!lengthFits) {
            throw new UnreadableException("the length does not fit the type");
        }

        byte[] publicKey = Arrays.copyOfRange(bytes, 2, 34);
        byte[] signature = Arrays.copyOfRange(bytes, bytes.length - SIGNATURE, bytes.length);
        boolean verified;
        try {
            Ed25519Signer verifier = new Ed25519Signer();
            verifier.init(false, new Ed25519PublicKeyParameters(publicKey, 0));
            verifier.update(bytes, 0, bytes.length - SIGNATURE);
            verified = verifier.verifySignature(signature);
        } catch (RuntimeException e) {
            // bytes that are no public key
            verified = false;
        }
        if (!verified) {
            throw new UnreadableException("the signature does not verify");
        }

        ByteBuffer head = ByteBuffer.wrap(bytes, 34, 12);
        long counter = head.getLong();
        long day = head.getInt() & 0xffffffffL;
        return new Envelope(type, publicKey, counter, day, null);
    }

    /**
     * Reads an envelope that a server gave for the list of this seed: {@link #readEnvelope},
     * the envelope has to be of this list, and a list is decrypted.
     */
    public static Envelope openEnvelope(byte[] seed, byte[] bytes) throws UnreadableException {
        Envelope head = readEnvelope(bytes);
        if (!Arrays.equals(head.publicKey, publicKey(seed))) {
            throw new UnreadableException("the envelope is of another list");
        }
        if (head.type != TYPE_LIST) {
            return head;
        }

        GCMModeCipher cipher = cipher(false, seed, Arrays.copyOfRange(bytes, HEAD, HEAD + NONCE));
        final int from = HEAD + NONCE;
        final int length = bytes.length - SIGNATURE - from;
        byte[] plain = new byte[cipher.getOutputSize(length)];
        try {
            int written = cipher.processBytes(bytes, from, length, plain, 0);
            cipher.doFinal(plain, written);
        } catch (InvalidCipherTextException e) {
            throw new UnreadableException("the list can not be decrypted");
        }
        return new Envelope(head.type, head.publicKey, head.counter, head.day, plain);
    }

    /** Compares two counters, which are unsigned: negative, zero or positive as a is lower, equal or higher. */
    public static int compareCounters(long a, long b) {
        long x = a ^ Long.MIN_VALUE;
        long y = b ^ Long.MIN_VALUE;
        return x < y ? -1 : (x == y ? 0 : 1);
    }

    public static String hex(byte[] bytes) {
        char[] text = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            text[2 * i] = HEX[(bytes[i] >> 4) & 15];
            text[2 * i + 1] = HEX[bytes[i] & 15];
        }
        return new String(text);
    }

    /** The bytes of a hex text of exactly this many bytes, or null. Upper case is taken too. */
    public static byte[] fromHex(String text, int length) {
        if (text == null || text.length() != 2 * length) {
            return null;
        }
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            int high = hexDigit(text.charAt(2 * i));
            int low = hexDigit(text.charAt(2 * i + 1));
            if (high < 0 || low < 0) {
                return null;
            }
            bytes[i] = (byte) (high * 16 + low);
        }
        return bytes;
    }

    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return -1;
    }

    /**
     * Random bytes from SecureRandom, mixed with bytes of the operating system. On Android 4.3
     * and older SecureRandom alone can repeat its values (it was not seeded properly there),
     * and the seed of a list is its only secret.
     */
    static byte[] random(int length) {
        byte[] bytes = new byte[length];
        new SecureRandom().nextBytes(bytes);
        try (DataInputStream system = new DataInputStream(new FileInputStream("/dev/urandom"))) {
            byte[] more = new byte[length];
            system.readFully(more);
            for (int i = 0; i < length; i++) {
                bytes[i] ^= more[i];
            }
        } catch (IOException | RuntimeException e) {
            // no such file on this system: SecureRandom alone
        }
        return bytes;
    }

    /** HKDF-SHA256 of the seed with an empty salt, 32 bytes. */
    static byte[] derive(byte[] seed, String purpose) {
        if (seed == null || seed.length != SEED_LENGTH) {
            throw new IllegalArgumentException("a seed has 32 bytes");
        }
        HKDFBytesGenerator hkdf = new HKDFBytesGenerator(new SHA256Digest());
        hkdf.init(new HKDFParameters(seed, null, ("radio-browser list v1 " + purpose).getBytes(ASCII)));
        byte[] key = new byte[32];
        hkdf.generateBytes(key, 0, key.length);
        return key;
    }

    private static Ed25519PrivateKeyParameters signatureKey(byte[] seed) {
        return new Ed25519PrivateKeyParameters(derive(seed, "signature"), 0);
    }

    private static GCMModeCipher cipher(boolean encrypt, byte[] seed, byte[] nonce) {
        GCMModeCipher cipher = GCMBlockCipher.newInstance(AESEngine.newInstance());
        cipher.init(encrypt, new AEADParameters(new KeyParameter(derive(seed, "encryption")), TAG * 8, nonce));
        return cipher;
    }

    /** Signs any content with any type. Not private for the tests only. */
    static byte[] envelope(byte[] seed, int type, long counter, long day, byte[] content) {
        ByteBuffer envelope = ByteBuffer.allocate(HEAD + content.length + SIGNATURE);
        envelope.put((byte) VERSION).put((byte) type).put(publicKey(seed));
        envelope.putLong(counter).putInt((int) day).put(content);

        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, signatureKey(seed));
        signer.update(envelope.array(), 0, HEAD + content.length);
        envelope.put(signer.generateSignature());
        return envelope.array();
    }
}
