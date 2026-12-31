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
