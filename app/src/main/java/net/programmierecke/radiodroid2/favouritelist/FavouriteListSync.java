package net.programmierecke.radiodroid2.favouritelist;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.programmierecke.radiodroid2.favouritelist.FavouriteList.Content;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListException.Reason;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListFormat.Envelope;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListFormat.UnreadableException;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The calls that bring a {@link FavouriteList} in step with the Radio Browser servers.
 * <p>
 * Everything a server answers is checked here: a server can not give a list that no device
 * with the secret has written, and an older version than the known one is not taken. Two
 * versions are never merged.
 * <p>
 * The calls block. Do not use them on the main thread.
 */
public final class FavouriteListSync {
    private static final int ROUNDS = 3;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** One HTTP request to a server. Redirects are not followed. */
    public interface Transport {
        /**
         * @param server the url of a server without a path, for example "https://server.example"
         * @param path   the path, starting with "/"
         * @param body   null for a GET, otherwise a POST of these bytes as application/octet-stream
         */
        Answer request(String server, String path, byte[] body) throws IOException;
    }

    public static final class Answer {
        public final int status;
        public final byte[] body;
        /** The header X-List-Renew-From as a number, or null */
        public final Long renewFrom;

        public Answer(int status, byte[] body, Long renewFrom) {
            this.status = status;
            this.body = body;
            this.renewFrom = renewFrom;
        }
    }

    public enum Outcome {
        /** Nothing to do: this device and the servers have the same list. */
        UNCHANGED,
        /** The changes of this device are on the server now. */
        UPLOADED,
        /** Another device has changed the list: the stations of the list are now the ones of the server. */
        DOWNLOADED,
        /**
         * This device and another one have both changed the list. Nothing was changed and
         * nothing was sent: the user chooses with {@link Conflict#keepServer} or
         * {@link Conflict#keepMine}.
         */
        CONFLICT,
        /** The list was ended on another device. The stations stay, nothing is sent for it any more. */
        ENDED
    }

    public static final class Result {
        public final Outcome outcome;
        /** The version of the server, for {@link Outcome#CONFLICT} only */
        public final Conflict conflict;

        private Result(Outcome outcome, Conflict conflict) {
            this.outcome = outcome;
            this.conflict = conflict;
        }
    }

    /** The version of the server, when this device and another one have both changed a list. */
    public static final class Conflict {
        private final List<FavouriteStation> stations;
        private final long counter;
        private final JsonObject other;

        private Conflict(Content content, long counter) {
            this.stations = content.stations;
            this.counter = counter;
            this.other = content.other;
        }

        /** The stations of the version of the server, to show them next to the own ones. */
        public List<FavouriteStation> getStations() {
            return Collections.unmodifiableList(stations);
        }

        /** The version of the server wins: the changes of this device are dropped. Nothing is sent. */
        public void keepServer(FavouriteList list) {
            list.stations = new ArrayList<>(stations);
            settle(list);
        }

        /** The version of this device wins: the next sync writes it over the version of the server, for all devices. */
        public void keepMine(FavouriteList list) {
            settle(list);
        }

        /** From now on the version of the server is the one that the list is compared to */
        private void settle(FavouriteList list) {
            list.counter = counter;
            list.synced = new ArrayList<>(stations);
            list.other = other;
            list.fromLink = false;
        }
    }

    private final Transport transport;
    private final List<String> servers;

    /**
     * @param servers the urls of the servers that may be asked, without a path, the preferred
     *                one first. A server that a link names is only used when it is one of them.
     */
    public FavouriteListSync(Transport transport, List<String> servers) {
        this.transport = transport;
        this.servers = new ArrayList<>(servers);
    }

    /**
     * Sends what this device has changed, or takes what another device has changed. Store the
     * list ({@link FavouriteList#save}) after it.
     * <ul>
     * <li>A new list is written to a server that offers favourite lists. The other servers
     * get it from there within some minutes.</li>
     * <li>A list of a link is read. It is an error (NOT_FOUND) if no server has it.</li>
     * <li>Later the list is read from the server it was written to last, then from the others.</li>
     * <li>When both sides were changed, nothing happens and the outcome is CONFLICT.</li>
     * <li>A list that nobody changes would be removed by the servers after some months. This
     * call tells them in time that it is still used.</li>
     * </ul>
     * If a server does not answer, nothing is written (UNREACHABLE): the list may be on that
     * server in a newer version.
     */
    public Result sync(FavouriteList list) throws FavouriteListException {
        if (list.ended) {
            return new Result(Outcome.ENDED, null);
        }
        if (list.counter == 0 && !list.fromLink) {
            // a new list: no server can have it, so none is asked for it
            if (writeList(list, serverWithFavouriteLists(), 1)) {
                return new Result(Outcome.UPLOADED, null);
            }
        }
        for (int round = 0; round < ROUNDS; round++) {
            Found found = findList(list);
            if (found == null) {
                if (list.counter == 0) {
                    throw new FavouriteListException(Reason.NOT_FOUND);
                }
                // no server knows the list any more: it gets the copy of this device again
                String server = knownServer(list.server);
                if (server == null) {
                    server = serverWithFavouriteLists();
                }
                if (writeList(list, server, next(list.counter))) {
                    return new Result(Outcome.UPLOADED, null);
                }
                continue;
            }

            Envelope envelope;
            try {
                envelope = FavouriteListFormat.openEnvelope(list.seed, found.bytes);
            } catch (UnreadableException e) {
                throw new FavouriteListException(Reason.UNREADABLE, e.getMessage());
            }
            if (envelope.type == FavouriteListFormat.TYPE_DELETE) {
                list.ended = true;
                return new Result(Outcome.ENDED, null);
            }
            Content remote = envelope.type == FavouriteListFormat.TYPE_LIST ? Content.parse(envelope.plainText) : null;
            if (remote == null) {
                throw new FavouriteListException(Reason.UNREADABLE, "not the content of a list");
            }

            list.server = hostOf(found.server);
            if (found.renewFrom != null) {
                list.renewFrom = found.renewFrom;
            }
            boolean localChanged = !list.stations.equals(list.synced);
            int newer = FavouriteListFormat.compareCounters(envelope.counter, list.counter);
            // The same counter with other stations: two devices used it and the other one won.
            // A lower counter: this server has not got the newest envelope yet, it is not taken.
            boolean remoteChanged = newer > 0 || (newer == 0 && !remote.stations.equals(list.synced));
            Conflict conflict = new Conflict(remote, envelope.counter);
            if (remoteChanged && remote.stations.equals(list.stations)) {
                conflict.settle(list);
                return new Result(Outcome.UNCHANGED, null);
            } else if (remoteChanged && localChanged) {
                return new Result(Outcome.CONFLICT, conflict);
            } else if (remoteChanged) {
                conflict.keepServer(list);
                return new Result(Outcome.DOWNLOADED, null);
            } else if (localChanged) {
                if (writeList(list, found.server, next(list.counter))) {
                    return new Result(Outcome.UPLOADED, null);
                }
                // another device was faster: look at what it wrote
            } else {
                renewList(list, found.server);
                return new Result(Outcome.UNCHANGED, null);
            }
        }
        throw new FavouriteListException(Reason.BUSY);
    }

    /**
     * Ends the list <b>for all devices</b>: the servers replace it by a signed note that it
     * was ended, and every other device stops using it at its next sync. This can not be
     * taken back. Every device keeps the stations it has. Ask the user before.
     * <p>
     * A program that only wants to stop using the list itself does not call this: it
     * forgets its stored text.
     */
    public void end(FavouriteList list) throws FavouriteListException {
        if (list.ended) {
            return;
        }
        if (list.counter == 0) {
            if (list.fromLink) {
                // never read: it is not known whether there is such a list
                throw new FavouriteListException(Reason.NOT_FOUND);
            }
            // never written: there is nothing to end on a server
            list.ended = true;
            return;
        }
        String server = knownServer(list.server);
        if (server == null) {
            server = serverWithFavouriteLists();
        }
        long counter = next(list.counter);
        for (int round = 0; round < ROUNDS; round++) {
            byte[] envelope = FavouriteListFormat.deleteEnvelope(list.seed, counter, FavouriteListFormat.today());
            Answer answer;
            try {
                answer = transport.request(server, "/favourites/" + list.address(), envelope);
            } catch (IOException e) {
                throw new FavouriteListException(Reason.UNREACHABLE, e.getMessage());
            }
            Long known = numberOf(answer, "counter");
            if (answer.status == 200 || answer.status == 201) {
                list.ended = true;
                return;
            } else if (answer.status == 409 && known != null) {
                // another device has written since: the end needs a higher counter
                counter = next(FavouriteListFormat.compareCounters(known, counter) > 0 ? known : counter);
            } else {
                throw refusal(answer);
            }
        }
        throw new FavouriteListException(Reason.BUSY);
    }

    /** The counter after this one. The highest one there is stays: a counter is unsigned and must not start again. */
    private static long next(long counter) {
        return counter == -1 ? counter : counter + 1;
    }

    /** What a server has for a list */
    private static final class Found {
        final String server;
        final byte[] bytes;
        final Long renewFrom;

        Found(String server, Answer answer) {
            this.server = server;
            this.bytes = answer.body;
            this.renewFrom = answer.renewFrom;
        }
    }

    /**
     * Asks the servers for the list, the one it was read from or written to last first.
     * Null: every server answered and none knows the list.
     */
    private Found findList(FavouriteList list) throws FavouriteListException {
        List<String> order = new ArrayList<>(servers);
        String preferred = knownServer(list.server);
        if (preferred != null) {
            order.remove(preferred);
            order.add(0, preferred);
        }
        boolean unreachable = false;
        for (String server : order) {
            try {
                Answer answer = transport.request(server, "/favourites/" + list.address(), null);
                if (answer.status == 200) {
                    return new Found(server, answer);
                } else if (answer.status != 404) {
                    unreachable = true;
                }
            } catch (IOException e) {
                unreachable = true;
            }
        }
        if (unreachable) {
            // a server did not answer: the list may still be there
            throw new FavouriteListException(Reason.UNREACHABLE);
        }
        return null;
    }

    /**
     * Writes the stations of the list as its version "counter".
     * False: the server has this counter or a higher one already.
     */
    private boolean writeList(FavouriteList list, String server, long counter) throws FavouriteListException {
        byte[] envelope = FavouriteListFormat.listEnvelope(list.seed, list.json(), counter, FavouriteListFormat.today());
        Answer answer;
        try {
            answer = transport.request(server, "/favourites/" + list.address(), envelope);
        } catch (IOException e) {
            throw new FavouriteListException(Reason.UNREACHABLE, e.getMessage());
        }
        if (answer.status == 200 || answer.status == 201) {
            list.counter = counter;
            list.synced = new ArrayList<>(list.stations);
            list.server = hostOf(server);
            Long renewFrom = numberOf(answer, "renew_from");
            if (renewFrom != null) {
                list.renewFrom = renewFrom;
            }
            list.fromLink = false;
            return true;
        } else if (answer.status == 409) {
            return false;
        }
        throw refusal(answer);
    }

    /**
     * Tells the server that the list is still used, when the day has come from which it
     * takes that. If it does not work now, the next sync tries again.
     */
    private void renewList(FavouriteList list, String server) {
        if (list.renewFrom == null || FavouriteListFormat.today() < list.renewFrom) {
            return;
        }
        byte[] envelope = FavouriteListFormat.keepAliveEnvelope(list.seed, FavouriteListFormat.today());
        try {
            Answer answer = transport.request(server, "/favourites/" + list.address(), envelope);
            Long renewFrom = answer.status == 200 ? numberOf(answer, "renew_from") : null;
            if (renewFrom != null) {
                list.renewFrom = renewFrom;
            }
        } catch (IOException e) {
            // the next sync tries again
        }
    }

    /** The first server whose config says that it offers favourite lists */
    private String serverWithFavouriteLists() throws FavouriteListException {
        boolean unreachable = false;
        for (String server : servers) {
            try {
                Answer answer = transport.request(server, "/json/config", null);
                JsonObject config = answer.status == 200 ? jsonOf(answer) : null;
                if (config == null) {
                    unreachable = true;
                } else if (isTrue(config.get("favourite_lists"))) {
                    return server;
                }
            } catch (IOException e) {
                unreachable = true;
            }
        }
        throw new FavouriteListException(unreachable ? Reason.UNREACHABLE : Reason.NOT_AVAILABLE);
    }

    /** The url of the server of this client that has this name. A name that this client was not given leads to no request. */
    private String knownServer(String host) {
        if (host == null) {
            return null;
        }
        for (String server : servers) {
            if (hostOf(server).equals(host)) {
                return server;
            }
        }
        return null;
    }

    /** The name of a server as a link gives it: its url without the scheme */
    static String hostOf(String serverUrl) {
        int scheme = serverUrl.indexOf("://");
        String host = scheme < 0 ? serverUrl : serverUrl.substring(scheme + 3);
        while (host.endsWith("/")) {
            host = host.substring(0, host.length() - 1);
        }
        return host.toLowerCase(Locale.ROOT);
    }

    /** The error for a status that says that the server did not do it */
    private static FavouriteListException refusal(Answer answer) {
        JsonObject json = jsonOf(answer);
        String message = "";
        if (json != null && json.has("message") && json.get("message").isJsonPrimitive()) {
            message = json.get("message").getAsString();
        }
        switch (answer.status) {
            case 404:
                return new FavouriteListException(Reason.NOT_AVAILABLE);
            case 413:
                return new FavouriteListException(Reason.TOO_LARGE);
            case 429:
                return new FavouriteListException(Reason.LIMIT, message);
            default:
                // a 503 without the JSON of the API is a proxy in front of a server that is down
                if (answer.status == 503 && json != null) {
                    return new FavouriteListException(Reason.FULL, message);
                } else if (answer.status >= 500 && answer.status <= 599) {
                    return new FavouriteListException(Reason.UNREACHABLE);
                }
                return new FavouriteListException(Reason.REFUSED, ("HTTP " + answer.status + " " + message).trim());
        }
    }

    private static JsonObject jsonOf(Answer answer) {
        try {
            return JsonParser.parseString(new String(answer.body, UTF8)).getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Long numberOf(Answer answer, String member) {
        JsonObject json = jsonOf(answer);
        try {
            return json == null || !json.has(member) ? null : (Long) json.get(member).getAsLong();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean isTrue(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean() && element.getAsBoolean();
    }
}
