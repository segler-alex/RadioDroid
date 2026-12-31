package net.programmierecke.radiodroid2.favouritelist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import net.programmierecke.radiodroid2.favouritelist.FavouriteListException.Reason;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListFormat.Envelope;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync.Answer;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync.Outcome;
import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync.Result;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.OkHttpClient;

/**
 * The calls against a real server, with the requests of OkHttp. It writes lists, so it runs
 * only against a server of your own with a database that can be thrown away, and only when
 * its address is given:
 * <pre>
 * RADIODROID_FAVOURITES_TEST_SERVER=http://127.0.0.1:8080 ./gradlew testFreeDebugUnitTest
 * </pre>
 * The server needs favourite lists switched on (favourite-lists = true).
 * <b>Never give it one of the public servers.</b>
 */
public class FavouriteListLiveTest {
    private String server;
    private OkHttpTransport transport;
    private FavouriteListSync sync;

    @Before
    public void aServerIsGiven() {
        server = System.getenv("RADIODROID_FAVOURITES_TEST_SERVER");
        Assume.assumeTrue("no test server given", server != null && !server.isEmpty());
        assertFalse("not against a public server", server.contains("radio-browser.info"));
        transport = new OkHttpTransport(new OkHttpClient());
        sync = new FavouriteListSync(transport, Collections.singletonList(server));
    }

    private static List<FavouriteStation> stations(int count, String prefix) {
        List<FavouriteStation> stations = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            stations.add(new FavouriteStation("960c7c81-0601-11e8-ae97-" + String.format("%012d", i), prefix + " R\u00e4dio \u2603 " + i,
                    "https://stream.example.org/" + prefix + "/" + i + ".mp3"));
        }
        return stations;
    }

    @Test
    public void twoDevicesShareAListOnARealServer() throws Exception {
        FavouriteList phone = FavouriteList.create();
        phone.setStations(stations(2, "first"));
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);
        assertEquals(1, phone.counter);
        assertNotNull(phone.renewFrom);
        assertTrue(phone.renewFrom > FavouriteListFormat.today());

        // what the server has is an envelope of this list, and the server tells the day for a keep-alive
        Answer raw = transport.request(server, "/favourites/" + phone.address(), null);
        assertEquals(200, raw.status);
        assertEquals(phone.renewFrom, raw.renewFrom);
        Envelope envelope = FavouriteListFormat.openEnvelope(phone.seed, raw.body);
        assertEquals(FavouriteListFormat.TYPE_LIST, envelope.type);
        assertEquals(1, envelope.counter);

        assertEquals(Outcome.UNCHANGED, sync.sync(phone).outcome);

        // a second device with the link
        FavouriteList tablet = FavouriteList.fromLink(phone.link());
        assertEquals(Outcome.DOWNLOADED, sync.sync(tablet).outcome);
        assertEquals(phone.getStations(), tablet.getStations());

        // more than one block of 4096 bytes
        tablet.setStations(stations(80, "second"));
        assertTrue(tablet.json().length > 8192);
        assertEquals(Outcome.UPLOADED, sync.sync(tablet).outcome);
        assertEquals(2, tablet.counter);
        assertEquals(Outcome.DOWNLOADED, sync.sync(phone).outcome);
        assertEquals(tablet.getStations(), phone.getStations());
        assertEquals(80, phone.getStations().size());
        assertEquals("second R\u00e4dio \u2603 79", phone.getStations().get(79).getName());

        // both change: nothing is written until it is decided
        tablet.setStations(stations(3, "tablet"));
        assertEquals(Outcome.UPLOADED, sync.sync(tablet).outcome);
        phone.setStations(stations(4, "phone"));
        Result result = sync.sync(phone);
        assertEquals(Outcome.CONFLICT, result.outcome);
        assertEquals(stations(3, "tablet"), result.conflict.getStations());
        result.conflict.keepMine(phone);
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);
        assertEquals(4, phone.counter);
        assertEquals(Outcome.DOWNLOADED, sync.sync(tablet).outcome);
        assertEquals(stations(4, "phone"), tablet.getStations());

        // the server refuses a counter it has already: the client sees it as "another device was faster"
        Answer again = transport.request(server, "/favourites/" + phone.address(),
                FavouriteListFormat.listEnvelope(phone.seed, phone.json(), 4, FavouriteListFormat.today()));
        assertEquals(409, again.status);

        // a list that is larger than the server takes
        FavouriteList large = FavouriteList.load(phone.save());
        large.setStations(stations(800, "large"));
        try {
            sync.sync(large);
            fail("the server took a list that is too large");
        } catch (FavouriteListException e) {
            assertEquals(Reason.TOO_LARGE, e.reason);
        }
        assertEquals(4, large.counter);

        // the tablet writes once more and then ends the list, with a counter that is too old for the server
        phone.setStations(stations(5, "phone"));
        assertEquals(Outcome.UPLOADED, sync.sync(phone).outcome);
        assertEquals(5, phone.counter);
        assertEquals(4, tablet.counter);
        sync.end(tablet);
        assertTrue(tablet.isEnded());
        Answer ended = transport.request(server, "/favourites/" + phone.address(), null);
        assertEquals(200, ended.status);
        Envelope delete = FavouriteListFormat.openEnvelope(phone.seed, ended.body);
        assertEquals(FavouriteListFormat.TYPE_DELETE, delete.type);
        assertEquals(6, delete.counter);
        phone.setStations(stations(4, "phone"));
        assertEquals(Outcome.ENDED, sync.sync(phone).outcome);
        assertTrue(phone.isEnded());
        assertEquals(4, phone.getStations().size());
    }

    @Test
    public void aListThatNoServerHasIsNotFound() throws Exception {
        try {
            sync.sync(FavouriteList.fromLink(FavouriteList.create().link()));
            fail("found a list that nobody wrote");
        } catch (FavouriteListException e) {
            assertEquals(Reason.NOT_FOUND, e.reason);
        }
        // and what is not an envelope is refused by the server
        FavouriteList list = FavouriteList.create();
        Answer answer = transport.request(server, "/favourites/" + list.address(), new byte[]{1, 2, 3});
        assertEquals(400, answer.status);
        // the address has to be the one of the envelope
        Answer other = transport.request(server, "/favourites/" + FavouriteList.create().address(),
                FavouriteListFormat.listEnvelope(list.seed, list.json(), 1, FavouriteListFormat.today()));
        assertEquals(400, other.status);
    }
}
