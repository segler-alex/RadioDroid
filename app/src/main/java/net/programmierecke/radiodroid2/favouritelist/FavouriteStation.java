package net.programmierecke.radiodroid2.favouritelist;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A station of a favourite list of the servers. Name and url are in the list so that a
 * favourite still says what it was when the station is gone from the database.
 * <p>
 * What another program has written into the station is kept as it is.
 */
public final class FavouriteStation {
    private final JsonObject json;

    public FavouriteStation(String uuid, String name, String url) {
        json = new JsonObject();
        json.addProperty("uuid", uuid);
        json.addProperty("name", name == null ? "" : name);
        json.addProperty("url", url == null ? "" : url);
    }

    private FavouriteStation(JsonObject json) {
        this.json = json;
    }

    /** The station of this JSON, or null when it is not a station: no object, no uuid, or a name or url that is no text. */
    static FavouriteStation fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject json = element.getAsJsonObject().deepCopy();
        if (!isText(json.get("uuid"))) {
            return null;
        }
        for (String member : new String[]{"name", "url"}) {
            if (!json.has(member)) {
                json.addProperty(member, "");
            } else if (!isText(json.get(member))) {
                return null;
            }
        }
        return new FavouriteStation(json);
    }

    private static boolean isText(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    /** "stationuuid" of the station */
    public String getUuid() {
        return json.get("uuid").getAsString();
    }

    /** Name of the station when it was added */
    public String getName() {
        return json.get("name").getAsString();
    }

    /** Stream url of the station when it was added, empty if the program that added it did not know it */
    public String getUrl() {
        return json.get("url").getAsString();
    }

    /**
     * Whether the uuid has the form of a "stationuuid". A program takes only such a station
     * into its favourites: the uuid becomes a part of requests to the servers, and what is in
     * a list was written by whoever has its link.
     */
    public boolean hasStationUuid() {
        return getUuid().matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    }

    /**
     * The stream url if it is one of the web (http or https), otherwise empty. For a station
     * that the servers do not know any more this is the only url there is, and it was written
     * by whoever has the link of the list: nothing else than the web may be opened because of it.
     */
    public String getWebUrl() {
        String url = getUrl();
        String start = url.length() < 8 ? url : url.substring(0, 8);
        start = start.toLowerCase(java.util.Locale.ROOT);
        return start.startsWith("http://") || start.startsWith("https://") ? url : "";
    }

    JsonObject toJson() {
        return json.deepCopy();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FavouriteStation && json.equals(((FavouriteStation) other).json);
    }

    @Override
    public int hashCode() {
        return json.hashCode();
    }
}
