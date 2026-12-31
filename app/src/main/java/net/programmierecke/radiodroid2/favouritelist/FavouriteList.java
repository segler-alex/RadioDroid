package net.programmierecke.radiodroid2.favouritelist;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.programmierecke.radiodroid2.favouritelist.FavouriteListException.Reason;

import java.math.BigInteger;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A favourite list that is kept on the Radio Browser servers: its secret, the stations of this
 * device and what is known about the copy of the servers. {@link FavouriteListSync} brings the
 * two in step.
 * <p>
 * This device always keeps its own copy. A server is a place to exchange a list, not the place
 * where it is kept safe.
 */
public final class FavouriteList {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String LINK = "https://www.radio-browser.info/favourites#";

    final byte[] seed;
    /** host of the server the list was read from or written to last, or the one a link named */
    String server;
    /** counter of the last envelope that was read or written, 0: none yet */
    long counter;
    /** the first day on which the server takes a keep-alive, when known */
    Long renewFrom;
    /** made from a link and not read yet: a server has to have it */
    boolean fromLink;
    boolean ended;
    List<FavouriteStation> stations = new ArrayList<>();
    /** the stations as they were at the last read or write: a difference to them is a change of this device */
    List<FavouriteStation> synced = new ArrayList<>();
    /** what another program has written next to the stations: kept as it is */
    JsonObject other = new JsonObject();

    private FavouriteList(byte[] seed) {
        this.seed = seed;
    }

    /** A new list with a new secret. No server knows it until the first sync. */
    public static FavouriteList create() {
        return new FavouriteList(FavouriteListFormat.randomSeed());
    }

    /**
     * The list of another device, from the link it shows. Only the part after the "#" is read,
     * and the text after the "#" alone is taken too. The list is empty until the first sync.
     */
    public static FavouriteList fromLink(String link) throws FavouriteListException {
        if (link == null) {
            throw new FavouriteListException(Reason.INVALID_LINK);
        }
        String fragment = link.trim();
        int hash = fragment.indexOf('#');
        if (hash >= 0) {
            fragment = fragment.substring(hash + 1);
        }
        byte[] seed = null;
        String server = null;
        for (String part : fragment.split("&")) {
            int equals = part.indexOf('=');
            if (equals < 0) {
                continue;
            }
            String name = part.substring(0, equals);
            String value = part.substring(equals + 1);
            if (name.equals("list") && seed == null) {
                seed = FavouriteListFormat.fromHex(value, FavouriteListFormat.SEED_LENGTH);
            } else if (name.equals("server") && server == null) {
                server = hostName(value);
            }
        }
        if (seed == null) {
            throw new FavouriteListException(Reason.INVALID_LINK);
        }
        FavouriteList list = new FavouriteList(seed);
        list.server = server;
        list.fromLink = true;
        return list;
    }

    /**
     * The link that brings this list to another device or to the website.
     * <b>The link is the secret:</b> who has it can read, change and end the list, and it can
     * not be taken back.
     */
    public String link() {
        String link = LINK + "list=" + FavouriteListFormat.hex(seed);
        return server == null ? link : link + "&server=" + server;
    }

    /**
     * The whole list as one text (JSON), to store it: the secret, the stations and what is
     * known about the copy of the servers. <b>The text holds the secret.</b>
     */
    public String save() {
        JsonObject saved = new JsonObject();
        saved.addProperty("favourite_list", 1);
        saved.addProperty("seed", FavouriteListFormat.hex(seed));
        if (server != null) {
            saved.addProperty("server", server);
        }
        saved.add("counter", new JsonPrimitive(unsigned(counter)));
        if (renewFrom != null) {
            saved.addProperty("renew_from", renewFrom);
        }
        saved.addProperty("from_link", fromLink);
        saved.addProperty("ended", ended);
        saved.add("stations", toJson(stations));
        saved.add("synced", toJson(synced));
        saved.add("other", other.deepCopy());
        return saved.toString();
    }

    /** The list out of a text that {@link #save} made. */
    public static FavouriteList load(String text) throws FavouriteListException {
        try {
            JsonObject saved = JsonParser.parseString(text).getAsJsonObject();
            if (saved.get("favourite_list").getAsInt() != 1) {
                throw new FavouriteListException(Reason.INVALID_SAVED);
            }
            byte[] seed = FavouriteListFormat.fromHex(saved.get("seed").getAsString(), FavouriteListFormat.SEED_LENGTH);
            if (seed == null) {
                throw new FavouriteListException(Reason.INVALID_SAVED);
            }
            FavouriteList list = new FavouriteList(seed);
            if (saved.has("server") && !saved.get("server").isJsonNull()) {
                list.server = hostName(saved.get("server").getAsString());
            }
            list.counter = saved.get("counter").getAsBigInteger().longValue();
            if (saved.has("renew_from") && !saved.get("renew_from").isJsonNull()) {
                list.renewFrom = saved.get("renew_from").getAsLong();
            }
            list.fromLink = isTrue(saved.get("from_link"));
            list.ended = isTrue(saved.get("ended"));
            list.stations = stationsOf(saved.get("stations"));
            list.synced = stationsOf(saved.get("synced"));
            list.other = saved.get("other").getAsJsonObject().deepCopy();
            if (list.stations == null || list.synced == null) {
                throw new FavouriteListException(Reason.INVALID_SAVED);
            }
            return list;
        } catch (RuntimeException e) {
            // not JSON, a member is missing or of another kind
            throw new FavouriteListException(Reason.INVALID_SAVED);
        }
    }

    /** The stations, in the order of the list. */
    public List<FavouriteStation> getStations() {
        return Collections.unmodifiableList(stations);
    }

    /** Replaces the stations of this device. The servers get them with the next sync. */
    public void setStations(List<FavouriteStation> stations) {
        this.stations = new ArrayList<>(stations);
    }

    /**
     * Sets the stations of this device from the favourites of a program that keeps its own
     * data of a station. Only the uuids and their order count: a station that the list has
     * already stays as it is in the list, with its name, its url and what another program
     * wrote into it. So a station that was only renamed in the database is no change.
     */
    public void setStationsByUuid(List<FavouriteStation> favourites) {
        Map<String, FavouriteStation> known = new HashMap<>();
        for (FavouriteStation station : stations) {
            if (!known.containsKey(station.getUuid())) {
                known.put(station.getUuid(), station);
            }
        }
        List<FavouriteStation> next = new ArrayList<>();
        for (FavouriteStation favourite : favourites) {
            FavouriteStation station = known.get(favourite.getUuid());
            next.add(station != null ? station : favourite);
        }
        stations = next;
    }

    /** Whether this device has changed the stations since the last sync. */
    public boolean hasChanges() {
        return !stations.equals(synced);
    }

    /**
     * Whether the list was ended, on this device or another one. The stations stay, but
     * nothing is sent for the list any more.
     */
    public boolean isEnded() {
        return ended;
    }

    /** The address of the list on a server: its public key in hex. It is not a secret. */
    public String address() {
        return FavouriteListFormat.address(seed);
    }

    /** The plain text of the list as it is encrypted and sent */
    byte[] json() {
        JsonObject content = new JsonObject();
        content.add("stations", toJson(stations));
        for (Map.Entry<String, JsonElement> member : other.entrySet()) {
            if (!member.getKey().equals("stations")) {
                content.add(member.getKey(), member.getValue());
            }
        }
        return content.toString().getBytes(UTF8);
    }

    /** What a server has for this list, decrypted */
    static final class Content {
        final List<FavouriteStation> stations;
        final JsonObject other;

        private Content(List<FavouriteStation> stations, JsonObject other) {
            this.stations = stations;
            this.other = other;
        }

        /** The content of a plain text, or null when it is not the JSON of a list. */
        static Content parse(byte[] plainText) {
            try {
                JsonObject other = JsonParser.parseString(new String(plainText, UTF8)).getAsJsonObject();
                List<FavouriteStation> stations = stationsOf(other.remove("stations"));
                return stations == null ? null : new Content(stations, other);
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    /** True or false, and nothing that only reads like one of them. */
    private static boolean isTrue(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalStateException("not true or false");
        }
        return element.getAsBoolean();
    }

    private static JsonArray toJson(List<FavouriteStation> stations) {
        JsonArray array = new JsonArray();
        for (FavouriteStation station : stations) {
            array.add(station.toJson());
        }
        return array;
    }

    /** The stations of a JSON array, or null when it is none or one entry is no station. */
    private static List<FavouriteStation> stationsOf(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return null;
        }
        List<FavouriteStation> stations = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            FavouriteStation station = FavouriteStation.fromJson(entry);
            if (station == null) {
                return null;
            }
            stations.add(station);
        }
        return stations;
    }

    /**
     * The name of a server as a link may give it: a host, with a port or without, in lower
     * case. Null for anything else, so that no path, no user name and no other scheme gets
     * into an address.
     */
    static String hostName(String text) {
        if (text == null) {
            return null;
        }
        String host = text.toLowerCase(Locale.ROOT);
        int colon = host.indexOf(':');
        String name = colon < 0 ? host : host.substring(0, colon);
        String port = colon < 0 ? "0" : host.substring(colon + 1);
        boolean nameFits = !name.isEmpty() && name.length() <= 253 && name.matches("[a-z0-9.-]+");
        boolean portFits = !port.isEmpty() && port.length() <= 5 && port.matches("[0-9]+");
        return nameFits && portFits ? host : null;
    }

    /** A counter as a number in text: it is unsigned, a long is not. */
    static BigInteger unsigned(long counter) {
        BigInteger value = BigInteger.valueOf(counter);
        return counter >= 0 ? value : value.add(BigInteger.ONE.shiftLeft(64));
    }
}
