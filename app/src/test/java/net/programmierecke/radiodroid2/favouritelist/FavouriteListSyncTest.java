package net.programmierecke.radiodroid2.favouritelist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import net.programmierecke.radiodroid2.favouritelist.FavouriteListException.Reason;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListFormat.Envelope;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync.Answer;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync.Outcome;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync.Result;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The list and the calls, against servers that live in the memory of the test. */
public class FavouriteListSyncTest {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String A = "https://a.example";
    private static final String B = "https://b.example";

    /** Servers that answer like the real ones, as far as a client can tell */
    private static final class Servers implements FavouriteListSync.Transport {
        final Map<String, Map<String, byte[]>> lists = new HashMap<>();
        final Map<String, Boolean> offers = new HashMap<>();
        final List<String> down = new ArrayList<>();
        final List<String> requests = new ArrayList<>();
        /** when set, every write is answered with this status and body */
        int writeStatus = 0;
        String writeBody = "";
        /** when set, every read is answered with these bytes */
        byte[] readBytes = null;
        /** the first day on which the servers take a keep-alive */
        long renewFrom = FavouriteListFormat.today() + 30;
        int keepAlives = 0;

        Servers(String... urls) {
            for (String url : urls) {
                lists.put(url, new HashMap<String, byte[]>());
                offers.put(url, true);
            }
        }

        private static Answer json(int status, String text) {
            return new Answer(status, text.getBytes(UTF8), null);
        }

        @Override
        public Answer request(String server, String path, byte[] body) throws IOException {
            requests.add((body == null ? "GET " : "POST ") + server + path);
            if (!lists.containsKey(server) || down.contains(server)) {
                throw new IOException("no answer from " + server);
            }
            if (path.equals("/json/config")) {
                return json(200, "{\"favourite_lists\":" + offers.get(server) + "}");
            }
            assertTrue(path, path.startsWith("/favourites/"));
            String address = path.substring("/favourites/".length());
            Map<String, byte[]> stored = lists.get(server);
            if (body == null) {
                byte[] bytes = readBytes != null ? readBytes : stored.get(address);
                return bytes == null ? json(404, "{}") : new Answer(200, bytes, renewFrom);
            }
            if (writeStatus != 0) {
                return json(writeStatus, writeBody);
            }
            Envelope envelope;
            try {
                envelope = FavouriteListFormat.readEnvelope(body);
            } catch (FavouriteListFormat.UnreadableException e) {
                return json(400, "{\"ok\":false,\"message\":\"not an envelope\"}");
            }
            if (!FavouriteListFormat.hex(envelope.publicKey).equals(address)) {
                return json(400, "{\"ok\":false,\"message\":\"not the address\"}");
            }
            byte[] has = stored.get(address);
            if (envelope.type == FavouriteListFormat.TYPE_KEEP_ALIVE) {
                keepAlives++;
                return has == null ? json(404, "{}")
                        : json(200, "{\"ok\":true,\"message\":\"renewed\",\"renew_from\":" + (FavouriteListFormat.today() + 45) + "}");
            }
            if (has != null && !Arrays.equals(has, body)) {
                long counter = unreadable(has).counter;
                if (FavouriteListFormat.compareCounters(envelope.counter, counter) <= 0) {
                    return json(409, "{\"ok\":false,\"message\":\"counter\",\"counter\":" + FavouriteList.unsigned(counter) + "}");
                }
            }
            stored.put(address, body);
            return json(has == null ? 201 : 200, "{\"ok\":true,\"message\":\"stored\",\"renew_from\":" + renewFrom + "}");
        }

        private static Envelope unreadable(byte[] bytes) {
            try {
                return FavouriteListFormat.readEnvelope(bytes);
            } catch (FavouriteListFormat.UnreadableException e) {
                throw new IllegalStateException(e);
            }
        }

        /** What the first device does on its own after a while: the envelope reaches the other server */
        void exchange(String from, String to) {
            lists.get(to).putAll(lists.get(from));
        }

        FavouriteListSync client(String... urls) {
            return new FavouriteListSync(this, Arrays.asList(urls));
        }

        int writes() {
            int count = 0;
            for (String request : requests) {
                if (request.startsWith("POST ")) {
                    count++;
                }
            }
            return count;
        }
    }

    private static FavouriteStation station(String name) {
        return new FavouriteStation("uuid-" + name, name, "https://stream.example/" + name);
    }

    private static List<String> names(List<FavouriteStation> stations) {
        List<String> names = new ArrayList<>();
        for (FavouriteStation station : stations) {
            names.add(station.getName());
        }
        return names;
    }

    private static void assertFails(Reason reason, FavouriteListSync sync, FavouriteList list) {
        try {
            sync.sync(list);
            fail("the sync worked");
        } catch (FavouriteListException e) {
            assertEquals(reason, e.reason);
        }
    }

    @Test
    public void twoDevicesShareAList() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);

        FavouriteList phone = FavouriteList.create();
        phone.setStations(Arrays.asList(station("one"), station("two")));
        assertTrue(phone.hasChanges());
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);
        assertFalse(phone.hasChanges());
        assertEquals(1, phone.counter);
        assertEquals("a.example", phone.server);
        assertTrue(phone.link().endsWith("&server=a.example"));

        // the second device gets the link, and after a restart the list comes out of its stored text
        FavouriteList tablet = FavouriteList.fromLink(phone.link());
        assertTrue(tablet.getStations().isEmpty());
        assertEquals(Outcome.DOWNLOADED, sync.sync(tablet).outcome);
        assertEquals(Arrays.asList("one", "two"), names(tablet.getStations()));
        tablet = FavouriteList.load(tablet.save());

        tablet.setStations(Arrays.asList(station("two"), station("three"), station("one")));
        assertEquals(Outcome.UPLOADED, sync.sync(tablet).outcome);
        assertEquals(2, tablet.counter);

        assertEquals(Outcome.DOWNLOADED, sync.sync(phone).outcome);
        assertEquals(Arrays.asList("two", "three", "one"), names(phone.getStations()));
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(Outcome.UNCHANGED, sync.sync(tablet).outcome);
        assertEquals(2, servers.writes());

        // the server never saw the stations
        for (byte[] stored : servers.lists.get(A).values()) {
            assertFalse(new String(stored, Charset.forName("ISO-8859-1")).contains("stream.example"));
        }
    }

    @Test
    public void bothChangedIsAConflictThatTheUserDecides() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        phone.setStations(Collections.singletonList(station("one")));
        sync.sync(phone);
        FavouriteList tablet = FavouriteList.fromLink(phone.link());
        sync.sync(tablet);

        tablet.setStations(Arrays.asList(station("one"), station("tablet")));
        assertEquals(Outcome.UPLOADED, sync.sync(tablet).outcome);
        phone.setStations(Arrays.asList(station("one"), station("phone")));
        int writes = servers.writes();

        // nothing is changed and nothing is sent, as often as it is asked
        Result result = sync.sync(phone);
        assertEquals(Outcome.CONFLICT, result.outcome);
        assertEquals(Arrays.asList("one", "tablet"), names(result.conflict.getStations()));
        assertEquals(Arrays.asList("one", "phone"), names(phone.getStations()));
        assertEquals(Outcome.CONFLICT, sync.sync(phone).outcome);
        assertEquals(writes, servers.writes());

        // the version of the server wins
        FavouriteList loser = FavouriteList.load(phone.save());
        sync.sync(loser).conflict.keepServer(loser);
        assertEquals(Arrays.asList("one", "tablet"), names(loser.getStations()));
        assertEquals(Outcome.UNCHANGED, sync.sync(loser).outcome);
        assertEquals(writes, servers.writes());

        // or the own version wins: it is written over the one of the server
        result.conflict.keepMine(phone);
        assertEquals(Arrays.asList("one", "phone"), names(phone.getStations()));
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);
        assertEquals(3, phone.counter);
        assertEquals(Outcome.DOWNLOADED, sync.sync(tablet).outcome);
        assertEquals(Arrays.asList("one", "phone"), names(tablet.getStations()));
    }

    @Test
    public void bothMadeTheSameChangeIsNoConflict() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        sync.sync(phone);
        FavouriteList tablet = FavouriteList.fromLink(phone.link());
        sync.sync(tablet);

        tablet.setStations(Collections.singletonList(station("same")));
        sync.sync(tablet);
        phone.setStations(Collections.singletonList(station("same")));
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(2, phone.counter);
        assertFalse(phone.hasChanges());
    }

    @Test
    public void theSameCounterFromTwoDevices() throws Exception {
        // two devices write the counter 2 to two servers, and the envelope of the other one wins
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        sync.sync(phone);
        FavouriteList tablet = FavouriteList.fromLink(phone.link());
        sync.sync(tablet);

        phone.setStations(Collections.singletonList(station("phone")));
        sync.sync(phone);
        assertEquals(2, phone.counter);
        // the server ends with another envelope of the same counter
        tablet.setStations(Collections.singletonList(station("tablet")));
        servers.lists.get(A).put(phone.address(),
                FavouriteListFormat.listEnvelope(tablet.seed, tablet.json(), 2, FavouriteListFormat.today()));

        assertEquals(Outcome.DOWNLOADED, sync.sync(phone).outcome);
        assertEquals(Collections.singletonList("tablet"), names(phone.getStations()));
    }

    @Test
    public void aServerCanNotBringBackAnOlderVersion() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        phone.setStations(Collections.singletonList(station("old")));
        sync.sync(phone);
        byte[] old = servers.lists.get(A).get(phone.address());
        phone.setStations(Collections.singletonList(station("new")));
        sync.sync(phone);
        assertEquals(2, phone.counter);

        // the server answers with the first envelope again: correctly signed, but older
        servers.readBytes = old;
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(Collections.singletonList("new"), names(phone.getStations()));
        assertEquals(2, phone.counter);
    }

    @Test
    public void whatIsNotTheListIsNotTaken() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        phone.setStations(Collections.singletonList(station("mine")));
        sync.sync(phone);
        byte[] good = servers.lists.get(A).get(phone.address());
        String before = phone.save();

        FavouriteList stranger = FavouriteList.create();
        stranger.setStations(Collections.singletonList(station("stranger")));
        List<byte[]> wrong = new ArrayList<>();
        // the list of somebody else with a higher counter, and the end of the list of somebody else
        wrong.add(FavouriteListFormat.listEnvelope(stranger.seed, stranger.json(), 9, FavouriteListFormat.today()));
        wrong.add(FavouriteListFormat.deleteEnvelope(stranger.seed, 9, FavouriteListFormat.today()));
        // a keep-alive is no list
        wrong.add(FavouriteListFormat.keepAliveEnvelope(phone.seed, FavouriteListFormat.today()));
        // one bit changed, cut off, an error page, nothing
        byte[] changed = good.clone();
        changed[100] ^= 1;
        wrong.add(changed);
        wrong.add(Arrays.copyOf(good, good.length - 1));
        wrong.add("<html>Bad Gateway</html>".getBytes(UTF8));
        wrong.add(new byte[0]);
        // signed with the secret, but not the JSON of a list
        for (String json : new String[]{"[]", "{}", "{\"stations\":{}}", "{\"stations\":[{\"name\":\"no uuid\"}]}",
                "{\"stations\":[{\"uuid\":1}]}", "{\"stations\":[{\"uuid\":\"a\",\"url\":[]}]}", "not json"}) {
            wrong.add(FavouriteListFormat.listEnvelope(phone.seed, json.getBytes(UTF8), 9, FavouriteListFormat.today()));
        }

        for (byte[] bytes : wrong) {
            servers.readBytes = bytes;
            assertFails(Reason.UNREADABLE, sync, phone);
            assertEquals(before, phone.save());
        }
        assertEquals(1, servers.writes());
    }

    @Test
    public void nothingIsWrittenWhileAServerDoesNotAnswer() throws Exception {
        Servers servers = new Servers(A, B);
        FavouriteListSync sync = servers.client(A, B);
        FavouriteList phone = FavouriteList.create();
        sync.sync(phone);
        servers.lists.get(A).clear();

        // the server that had the list is down: the other one does not know it, but that is no reason to write it there
        servers.down.add(A);
        phone.setStations(Collections.singletonList(station("change")));
        assertFails(Reason.UNREACHABLE, sync, phone);
        assertEquals(1, servers.writes());
        assertTrue(phone.hasChanges());

        // a new list is not made while the config of no server can be read
        servers.down.add(B);
        assertFails(Reason.UNREACHABLE, sync, FavouriteList.create());
        assertEquals(1, servers.writes());

        // every server answers and none knows the list any more: it gets the copy of this device again
        servers.down.clear();
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);
        assertEquals(2, phone.counter);
        assertTrue(servers.lists.get(A).containsKey(phone.address()));
    }

    @Test
    public void theListIsFoundOnAnotherServer() throws Exception {
        Servers servers = new Servers(A, B);
        FavouriteList phone = FavouriteList.create();
        phone.setStations(Collections.singletonList(station("one")));
        servers.client(A, B).sync(phone);
        assertEquals("a.example", phone.server);
        servers.exchange(A, B);

        // a device that prefers the other server and has a link without a server
        FavouriteList tablet = FavouriteList.fromLink("list=" + FavouriteListFormat.hex(phone.seed));
        assertEquals(Outcome.DOWNLOADED, servers.client(B, A).sync(tablet).outcome);
        assertEquals("b.example", tablet.server);

        // a list of a link that no server has is an error, and nothing is written for it
        int writes = servers.writes();
        assertFails(Reason.NOT_FOUND, servers.client(A, B), FavouriteList.fromLink(FavouriteList.create().link()));
        assertEquals(writes, servers.writes());
    }

    @Test
    public void aListOfALinkMeetsFavouritesOfTheDevice() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        phone.setStations(Arrays.asList(station("one"), station("two")));
        sync.sync(phone);

        // a device without favourites takes the ones of the list
        FavouriteList empty = FavouriteList.fromLink(phone.link());
        empty.setStationsByUuid(Collections.<FavouriteStation>emptyList());
        assertEquals(Outcome.DOWNLOADED, sync.sync(empty).outcome);
        assertEquals(Arrays.asList("one", "two"), names(empty.getStations()));

        // a device with other favourites: nothing is mixed and nothing is written, the user decides
        FavouriteList other = FavouriteList.fromLink(phone.link());
        other.setStationsByUuid(Collections.singletonList(station("three")));
        int writes = servers.writes();
        Result result = sync.sync(other);
        assertEquals(Outcome.CONFLICT, result.outcome);
        assertEquals(Arrays.asList("one", "two"), names(result.conflict.getStations()));
        assertEquals(Collections.singletonList("three"), names(other.getStations()));
        assertEquals(writes, servers.writes());
        // also after it was stored and loaded, as long as it is not decided
        other = FavouriteList.load(other.save());
        assertEquals(Outcome.CONFLICT, sync.sync(other).outcome);
        assertEquals(writes, servers.writes());

        // a device that has the same favourites already has nothing to decide
        FavouriteList same = FavouriteList.fromLink(phone.link());
        same.setStationsByUuid(Arrays.asList(station("one"), station("two")));
        assertEquals(Outcome.UNCHANGED, sync.sync(same).outcome);
        assertEquals(writes, servers.writes());
    }

    @Test
    public void nothingGoesToAServerThatOnlyALinkNames() throws Exception {
        Servers servers = new Servers(A, "https://evil.example");
        FavouriteList phone = FavouriteList.create();
        servers.client(A).sync(phone);

        FavouriteList tablet = FavouriteList.fromLink("list=" + FavouriteListFormat.hex(phone.seed) + "&server=evil.example");
        assertEquals("evil.example", tablet.server);
        servers.requests.clear();
        assertEquals(Outcome.UNCHANGED, servers.client(A).sync(tablet).outcome);
        for (String request : servers.requests) {
            assertFalse(request, request.contains("evil"));
        }
        assertEquals("a.example", tablet.server);
    }

    @Test
    public void anEndedListEndsOnEveryDevice() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        phone.setStations(Collections.singletonList(station("one")));
        sync.sync(phone);

        // another device ends the list
        servers.lists.get(A).put(phone.address(), FavouriteListFormat.deleteEnvelope(phone.seed, 2, FavouriteListFormat.today()));
        phone.setStations(Arrays.asList(station("one"), station("two")));
        assertEquals(Outcome.ENDED, sync.sync(phone).outcome);
        assertTrue(phone.isEnded());
        // the stations stay on the device
        assertEquals(Arrays.asList("one", "two"), names(phone.getStations()));

        // and nothing is asked or sent for it any more, also after a restart
        servers.requests.clear();
        FavouriteList again = FavouriteList.load(phone.save());
        assertEquals(Outcome.ENDED, sync.sync(again).outcome);
        assertTrue(servers.requests.isEmpty());
    }

    @Test
    public void aListIsEndedForAllDevices() throws Exception {
        Servers servers = new Servers(A, B);
        FavouriteListSync sync = servers.client(A, B);
        FavouriteList phone = FavouriteList.create();
        phone.setStations(Collections.singletonList(station("one")));
        sync.sync(phone);
        FavouriteList tablet = FavouriteList.fromLink(phone.link());
        sync.sync(tablet);
        // the tablet has written twice since the phone looked the last time
        tablet.setStations(Arrays.asList(station("one"), station("two")));
        sync.sync(tablet);
        tablet.setStations(Collections.singletonList(station("two")));
        sync.sync(tablet);
        assertEquals(3, tablet.counter);
        assertEquals(1, phone.counter);

        // while the server does not answer the list is not ended
        servers.down.add(A);
        try {
            sync.end(phone);
            fail("ended without a server");
        } catch (FavouriteListException e) {
            assertEquals(Reason.UNREACHABLE, e.reason);
        }
        assertFalse(phone.isEnded());
        servers.down.clear();

        // the end gets a counter above the one of the server, and it goes to the server that has the list
        sync.end(phone);
        assertTrue(phone.isEnded());
        Envelope envelope = FavouriteListFormat.readEnvelope(servers.lists.get(A).get(phone.address()));
        assertEquals(FavouriteListFormat.TYPE_DELETE, envelope.type);
        assertEquals(4, envelope.counter);
        assertTrue(servers.lists.get(B).isEmpty());

        // the other device learns it and keeps its stations
        assertEquals(Outcome.ENDED, sync.sync(tablet).outcome);
        assertEquals(Collections.singletonList("two"), names(tablet.getStations()));

        // nothing is sent for a list that is ended, that was never written, or that is only a link
        servers.requests.clear();
        sync.end(phone);
        FavouriteList fresh = FavouriteList.create();
        sync.end(fresh);
        assertTrue(fresh.isEnded());
        try {
            sync.end(FavouriteList.fromLink(FavouriteList.create().link()));
            fail("ended a list that was never read");
        } catch (FavouriteListException e) {
            assertEquals(Reason.NOT_FOUND, e.reason);
        }
        assertTrue(servers.requests.toString(), servers.requests.isEmpty());

        // what a server refuses is told, and the list is not ended
        FavouriteList other = FavouriteList.create();
        sync.sync(other);
        servers.writeStatus = 429;
        servers.writeBody = "{\"ok\":false,\"message\":\"too many writes today\"}";
        try {
            sync.end(other);
            fail("ended although the server refused");
        } catch (FavouriteListException e) {
            assertEquals(Reason.LIMIT, e.reason);
        }
        assertFalse(other.isEnded());
    }

    @Test
    public void aListInUseIsKeptAlive() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        sync.sync(phone);
        final long today = FavouriteListFormat.today();
        assertEquals(Long.valueOf(today + 30), phone.renewFrom);

        // the day has not come
        servers.renewFrom = FavouriteListFormat.today() + 1;
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(0, servers.keepAlives);
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(0, servers.keepAlives);

        // the day has come
        servers.renewFrom = FavouriteListFormat.today();
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(1, servers.keepAlives);
        assertEquals(Long.valueOf(today + 45), phone.renewFrom);
        // and not again at the next sync
        servers.renewFrom = today + 45;
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(1, servers.keepAlives);
    }

    @Test
    public void whatAServerRefusesIsTold() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        Object[][] cases = {
                {404, "{}", Reason.NOT_AVAILABLE},
                {413, "{\"ok\":false,\"message\":\"too large\"}", Reason.TOO_LARGE},
                {429, "{\"ok\":false,\"message\":\"too many writes today\"}", Reason.LIMIT},
                {503, "{\"ok\":false,\"message\":\"no new lists\"}", Reason.FULL},
                {503, "<html>Service Unavailable</html>", Reason.UNREACHABLE},
                {502, "", Reason.UNREACHABLE},
                {400, "{\"ok\":false,\"message\":\"day\"}", Reason.REFUSED},
                {302, "", Reason.REFUSED},
        };
        for (Object[] one : cases) {
            servers.writeStatus = (Integer) one[0];
            servers.writeBody = (String) one[1];
            FavouriteList list = FavouriteList.create();
            try {
                sync.sync(list);
                fail("status " + one[0]);
            } catch (FavouriteListException e) {
                assertEquals(one[2], e.reason);
            }
            assertEquals(0, list.counter);
            assertNull(list.server);
        }
        try {
            servers.writeStatus = 429;
            servers.writeBody = "{\"ok\":false,\"message\":\"too many writes today\"}";
            sync.sync(FavouriteList.create());
            fail();
        } catch (FavouriteListException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("too many writes today"));
        }
    }

    @Test
    public void theServerThatOffersItIsUsed() throws Exception {
        Servers servers = new Servers(A, B);
        servers.offers.put(A, false);
        FavouriteList list = FavouriteList.create();
        assertEquals(Outcome.UPLOADED, servers.client(A, B).sync(list).outcome);
        assertEquals("b.example", list.server);
        assertTrue(servers.lists.get(A).isEmpty());

        servers.offers.put(B, false);
        assertFails(Reason.NOT_AVAILABLE, servers.client(A, B), FavouriteList.create());
    }

    @Test
    public void theHighestCounterThereIsDoesNotBreakTheProgram() throws Exception {
        // somebody with the link writes the highest counter: the list can not be written any more
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        sync.sync(phone);
        FavouriteList other = FavouriteList.fromLink(phone.link());
        other.setStations(Collections.singletonList(station("last")));
        servers.lists.get(A).put(phone.address(), FavouriteListFormat.listEnvelope(other.seed, other.json(), -1, FavouriteListFormat.today()));

        assertEquals(Outcome.DOWNLOADED, sync.sync(phone).outcome);
        assertEquals(-1, phone.counter);
        FavouriteList loaded = FavouriteList.load(phone.save());
        assertEquals(-1, loaded.counter);
        assertTrue(phone.save().contains("\"counter\":18446744073709551615"));

        loaded.setStations(Collections.singletonList(station("more")));
        assertFails(Reason.BUSY, sync, loaded);
        assertEquals(Collections.singletonList("more"), names(loaded.getStations()));
    }

    @Test
    public void aLinkIsReadInItsForms() throws Exception {
        String seed = "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f";
        String address = "7853170c230443612ad4530d102c6d708f1231198f1c1d4e605118c0d21ace46";
        for (String link : new String[]{
                "https://www.radio-browser.info/favourites#list=" + seed,
                "  https://www.radio-browser.info/favourites#list=" + seed + "&server=de1.api.radio-browser.info \n",
                "https://www.radio-browser.info/favourites#server=fi1.api.radio-browser.info&unknown=1&list=" + seed.toUpperCase(),
                "list=" + seed,
                "#list=" + seed + "&server=not a host"}) {
            FavouriteList list = FavouriteList.fromLink(link);
            assertEquals(address, list.address());
            assertTrue(list.fromLink);
            assertEquals(0, list.counter);
        }
        assertEquals("de1.api.radio-browser.info",
                FavouriteList.fromLink("x#list=" + seed + "&server=DE1.api.radio-browser.info").server);
        assertNull(FavouriteList.fromLink("x#list=" + seed + "&server=evil.example/path").server);
        assertEquals("https://www.radio-browser.info/favourites#list=" + seed, FavouriteList.fromLink("list=" + seed).link());

        for (String link : new String[]{null, "", "https://www.radio-browser.info/favourites", "#list=", "#list=" + seed.substring(2),
                "#list=" + seed + "00", "#list=" + seed.replace('0', 'g'), "#pair=" + seed,
                // before the "#" it is sent to a server: not read
                "https://www.radio-browser.info/favourites?list=" + seed + "#x=1"}) {
            try {
                FavouriteList.fromLink(link);
                fail(link);
            } catch (FavouriteListException e) {
                assertEquals(Reason.INVALID_LINK, e.reason);
            }
        }
    }

    @Test
    public void aServerNameIsAHostAndNothingElse() {
        assertEquals("de1.api.radio-browser.info", FavouriteList.hostName("de1.api.radio-browser.info"));
        assertEquals("127.0.0.1:8080", FavouriteList.hostName("127.0.0.1:8080"));
        for (String text : new String[]{null, "", "a/b", "a.example/", "user@a.example", "https://a.example", "a.example:", "a.example:80:80",
                "a.example:123456", "a.example:8o", "a b", "a.example?x", "a.example#x", "[::1]", "\u00e4.example"}) {
            assertNull(text, FavouriteList.hostName(text));
        }
        assertEquals("a.example:8080", FavouriteListSync.hostOf("HTTPS://A.example:8080/"));
    }

    @Test
    public void aSavedListComesBackTheSame() throws Exception {
        Servers servers = new Servers(A);
        FavouriteList list = FavouriteList.create();
        list.setStations(Arrays.asList(station("one"), station("two")));
        servers.client(A).sync(list);
        list.setStations(Arrays.asList(station("two"), station("one"), station("three")));

        FavouriteList loaded = FavouriteList.load(list.save());
        assertEquals(list.save(), loaded.save());
        assertEquals(list.address(), loaded.address());
        assertEquals(list.getStations(), loaded.getStations());
        assertTrue(loaded.hasChanges());
        assertEquals(1, loaded.counter);
        assertNotEquals(FavouriteList.create().address(), FavouriteList.create().address());

        String saved = list.save();
        for (String text : new String[]{"", "{}", "[]", "not json", saved.replace("\"favourite_list\":1", "\"favourite_list\":2"),
                saved.replace("\"seed\":\"", "\"seed\":\"zz"), saved.replace("\"stations\":[", "\"stations\":[7,"),
                saved.replace("\"counter\":1", "\"counter\":\"x\""), saved.replace("\"ended\":false", "\"ended\":3.5e")}) {
            try {
                FavouriteList.load(text);
                fail(text);
            } catch (FavouriteListException e) {
                assertEquals(Reason.INVALID_SAVED, e.reason);
            }
        }
    }

    @Test
    public void onlyUuidsAndTheirOrderAreAChangeOfAProgramWithItsOwnData() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        sync.sync(phone);
        // another device wrote the list, with a member this program does not know
        String json = "{\"stations\":[{\"uuid\":\"u1\",\"name\":\"One\",\"url\":\"https://one.example\",\"note\":\"mine\"},"
                + "{\"uuid\":\"u2\",\"name\":\"Two\",\"url\":\"https://two.example\"}]}";
        servers.lists.get(A).put(phone.address(), FavouriteListFormat.listEnvelope(phone.seed, json.getBytes(UTF8), 2, FavouriteListFormat.today()));
        assertEquals(Outcome.DOWNLOADED, sync.sync(phone).outcome);

        // the program knows the stations under other names and urls: that is no change
        phone.setStationsByUuid(Arrays.asList(new FavouriteStation("u1", "One FM (renamed)", "https://other.example/1"),
                new FavouriteStation("u2", "Two", "")));
        assertFalse(phone.hasChanges());
        assertEquals("One", phone.getStations().get(0).getName());
        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);
        assertEquals(1, servers.writes());

        // another order, a station more, a station less: each is a change
        phone.setStationsByUuid(Arrays.asList(new FavouriteStation("u2", "x", ""), new FavouriteStation("u1", "x", "")));
        assertTrue(phone.hasChanges());
        phone.setStationsByUuid(Arrays.asList(new FavouriteStation("u1", "x", ""), new FavouriteStation("u2", "x", ""),
                new FavouriteStation("u3", "Three", "https://three.example")));
        assertTrue(phone.hasChanges());
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);
        String written = new String(FavouriteListFormat.openEnvelope(phone.seed, servers.lists.get(A).get(phone.address())).plainText, UTF8);
        assertTrue(written, written.contains("\"note\":\"mine\""));
        assertTrue(written, written.contains("\"name\":\"One\""));
        assertTrue(written, written.contains("\"name\":\"Three\""));
        phone.setStationsByUuid(Collections.singletonList(new FavouriteStation("u2", "x", "")));
        assertTrue(phone.hasChanges());
        assertEquals(Collections.singletonList("Two"), names(phone.getStations()));
    }

    @Test
    public void whatAListSaysAboutAStationIsNotTrusted() {
        assertTrue(new FavouriteStation("960c7c81-0601-11e8-ae97-52543be04c81", "", "").hasStationUuid());
        assertTrue(new FavouriteStation("960C7C81-0601-11E8-AE97-52543BE04C81", "", "").hasStationUuid());
        for (String uuid : new String[]{"", "u1", "960c7c81-0601-11e8-ae97-52543be04c8", "960c7c81-0601-11e8-ae97-52543be04c811",
                "../../json/vote/960c7c81-0601-11e8-ae97-52543be04c81", "960c7c81-0601-11e8-ae97-52543be04c81?x=1",
                "960c7c81-0601-11e8-ae97-52543be04c81\n", "960c7c81/0601-11e8-ae97-52543be04c81", "960c7c81-0601-11e8-ae97-52543be04c8g"}) {
            assertFalse(uuid, new FavouriteStation(uuid, "", "").hasStationUuid());
        }
        for (String url : new String[]{"http://a.example/s.mp3", "https://a.example/s", "HTTPS://a.example", "http://"}) {
            assertEquals(url, new FavouriteStation("u", "", url).getWebUrl());
        }
        for (String url : new String[]{"", "file:///sdcard/x.mp3", "content://media/1", "rtsp://a.example", "javascript:alert(1)",
                " http://a.example", "httpx://a.example", "http:/a.example", "https", null}) {
            assertEquals("", new FavouriteStation("u", "", url).getWebUrl());
        }
    }

    @Test
    public void whatAnotherProgramWroteIsKept() throws Exception {
        Servers servers = new Servers(A);
        FavouriteListSync sync = servers.client(A);
        FavouriteList phone = FavouriteList.create();
        sync.sync(phone);

        // another program writes members that this one does not know, and spaces at the end as the format wants them
        String json = "{\"stations\":[{\"uuid\":\"u1\",\"name\":\"One\",\"url\":\"https://one.example\",\"note\":\"mine\",\"tags\":[\"a\"]},"
                + "{\"uuid\":\"u2\"}],\"title\":\"My list\",\"more\":{\"x\":1}}";
        servers.lists.get(A).put(phone.address(), FavouriteListFormat.listEnvelope(phone.seed, json.getBytes(UTF8), 2, FavouriteListFormat.today()));
        assertEquals(Outcome.DOWNLOADED, sync.sync(phone).outcome);
        assertEquals(Arrays.asList("One", ""), names(phone.getStations()));
        assertEquals("", phone.getStations().get(1).getUrl());

        // the list is changed here, stored, loaded and written again
        List<FavouriteStation> stations = new ArrayList<>(phone.getStations());
        stations.add(station("three"));
        phone.setStations(stations);
        phone = FavouriteList.load(phone.save());
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);

        Envelope envelope = FavouriteListFormat.openEnvelope(phone.seed, servers.lists.get(A).get(phone.address()));
        String written = new String(envelope.plainText, UTF8).trim();
        assertEquals(3, envelope.counter);
        assertTrue(written, written.contains("\"note\":\"mine\""));
        assertTrue(written, written.contains("\"tags\":[\"a\"]"));
        assertTrue(written, written.contains("\"title\":\"My list\""));
        assertTrue(written, written.contains("\"more\":{\"x\":1}"));
        assertTrue(written, written.contains("uuid-three"));
        assertTrue(written, written.startsWith("{\"stations\":["));
    }
}
