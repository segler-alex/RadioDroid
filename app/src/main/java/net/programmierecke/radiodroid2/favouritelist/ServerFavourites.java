package net.programmierecke.radiodroid2.favouritelist;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.preference.PreferenceManager;

import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.RadioBrowserServerManager;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.station.DataRadioStation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The favourites of the app and their list on the Radio Browser servers: where the list is
 * stored on the phone, and the exchange in the background.
 * <p>
 * The stored list holds the secret of the list. It is never written into a log.
 */
public final class ServerFavourites {
    /** the list, as {@link FavouriteList#save} gives it */
    private static final String KEY_LIST = "favourite_list";
    /** the favourites of the phone as they were before a version of the servers replaced them */
    private static final String KEY_BEFORE = "favourites_before_server_version";
    /** where {@link FavouriteManager} stores the favourites */
    private static final String KEY_FAVOURITES = "favourites";

    public enum State {
        /** the favourites are only on the phone */
        OFF,
        ON,
        /** the list was ended on another device */
        ENDED
    }

    /** What an exchange did */
    public static final class Report {
        /** null when it did not work, then {@link #error} says why */
        public final FavouriteListSync.Outcome outcome;
        public final FavouriteListException error;
        /**
         * The favourites were changed on the phone while the servers were asked, and the
         * servers have another version: nothing was taken. The next exchange asks which one
         * shall stay.
         */
        public final boolean changedMeanwhile;
        /** for a conflict: how many favourites the version of the servers has */
        public final int serverCount;

        private final FavouriteList list;
        private final FavouriteListSync.Conflict conflict;
        private final Map<String, DataRadioStation> details;

        private Report(FavouriteListSync.Outcome outcome, FavouriteListException error, boolean changedMeanwhile, FavouriteList list,
                       FavouriteListSync.Conflict conflict, Map<String, DataRadioStation> details) {
            this.outcome = outcome;
            this.error = error;
            this.changedMeanwhile = changedMeanwhile;
            this.list = list;
            this.conflict = conflict;
            this.details = details;
            this.serverCount = conflict == null ? 0 : conflict.getStations().size();
        }
    }

    public interface Callback {
        /** On the main thread, when the exchange is over */
        void onReport(Report report);
    }

    /** The main screen of the app, while it is in front */
    public interface Foreground {
        /** An exchange that nobody asked for found a conflict: the user has to decide it. */
        void onConflict(Report report);

        /** An exchange that nobody asked for has changed the favourites, or found the list ended. */
        void onTaken(Report report);
    }

    /** an exchange on its own, when the app comes to the front: not more often than this */
    private static final long FOREGROUND_INTERVAL_MS = 15 * 60 * 1000;
    /**
     * an exchange on its own, this long after the last change of the favourites: the servers
     * take a limited number of writes of a list per day, and one change seldom comes alone
     */
    private static final long CHANGE_DELAY_MS = 60 * 1000;

    // all of these are used on the main thread only
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static Runnable afterChange;
    private static boolean running;
    private static final List<Callback> waiting = new ArrayList<>();
    private static boolean taking;
    private static boolean observing;
    private static long lastOnItsOwn;
    private static Foreground foreground;
    private static Report openConflict;

    private ServerFavourites() {
    }

    /**
     * The main screen came to the front. From now on the favourites are exchanged on their
     * own, if a list is switched on: now, when the last time is a while ago, and some time
     * after every change of the favourites.
     */
    public static void onForeground(final RadioDroidApp app, Foreground screen) {
        foreground = screen;
        if (!observing) {
            observing = true;
            app.getFavouriteManager().addObserver((observable, arg) -> {
                if (!taking) {
                    if (afterChange != null) {
                        handler.removeCallbacks(afterChange);
                    }
                    afterChange = () -> syncOnItsOwn(app);
                    handler.postDelayed(afterChange, CHANGE_DELAY_MS);
                }
            });
        }
        if (openConflict != null) {
            Report report = openConflict;
            openConflict = null;
            screen.onConflict(report);
        } else if (lastOnItsOwn == 0 || SystemClock.elapsedRealtime() - lastOnItsOwn >= FOREGROUND_INTERVAL_MS) {
            syncOnItsOwn(app);
        }
    }

    /** The main screen is not in front any more. */
    public static void onBackground() {
        foreground = null;
    }

    /** A conflict that was not decided: the main screen asks again when it is in front the next time. */
    public static void askAgain(Report report) {
        openConflict = report;
    }

    /** An exchange that nobody asked for. It never makes a list, and what does not work is not told. */
    private static void syncOnItsOwn(RadioDroidApp app) {
        if (state(app) != State.ON || !Utils.hasAnyConnection(app)) {
            return;
        }
        lastOnItsOwn = SystemClock.elapsedRealtime();
        sync(app, report -> {
            if (report.outcome == FavouriteListSync.Outcome.CONFLICT) {
                if (foreground != null) {
                    foreground.onConflict(report);
                } else {
                    openConflict = report;
                }
            } else if (report.outcome == FavouriteListSync.Outcome.DOWNLOADED || report.outcome == FavouriteListSync.Outcome.ENDED) {
                if (foreground != null) {
                    foreground.onTaken(report);
                }
            }
        });
    }

    public static State state(Context context) {
        FavouriteList list = load(context);
        return list == null ? State.OFF : list.isEnded() ? State.ENDED : State.ON;
    }

    /**
     * The link of the list, or null as long as no server has it. <b>The link is the secret of
     * the list.</b>
     */
    public static String link(Context context) {
        FavouriteList list = load(context);
        return list == null || list.isEnded() || list.counter == 0 ? null : list.link();
    }

    /**
     * Brings the favourites of the phone and the list on the servers in step, in the
     * background. Without a list, or with one that was ended, a new list is made. Call it on
     * the main thread.
     */
    public static void sync(final RadioDroidApp app, final Callback callback) {
        if (running) {
            // one at a time: who asks meanwhile gets what the running one finds
            waiting.add(callback);
            return;
        }
        if (afterChange != null) {
            handler.removeCallbacks(afterChange);
            afterChange = null;
        }
        final FavouriteManager favourites = app.getFavouriteManager();
        FavouriteList stored = load(app);
        if (stored == null || stored.isEnded()) {
            stored = FavouriteList.create();
            // stored before anything is sent: if the answer to the first write gets lost,
            // the next try is for the same list and not for one more
            save(app, stored);
        }
        final FavouriteList list = stored;
        final List<String> before = uuids(favourites.getList());
        list.setStationsByUuid(fromFavourites(favourites.getList()));

        running = true;
        new AsyncTask<Void, Void, Report>() {
            @Override
            protected Report doInBackground(Void... params) {
                try {
                    FavouriteListSync sync = new FavouriteListSync(new OkHttpTransport(app.getHttpClient()), servers());
                    FavouriteListSync.Result result = sync.sync(list);
                    Map<String, DataRadioStation> details = new HashMap<>();
                    if (result.outcome == FavouriteListSync.Outcome.DOWNLOADED) {
                        details = details(app, favourites, list.getStations());
                    } else if (result.outcome == FavouriteListSync.Outcome.CONFLICT) {
                        details = details(app, favourites, result.conflict.getStations());
                    }
                    return new Report(result.outcome, null, false, list, result.conflict, details);
                } catch (FavouriteListException e) {
                    return new Report(null, e, false, list, null, null);
                } catch (RuntimeException e) {
                    return new Report(null, new FavouriteListException(FavouriteListException.Reason.UNREACHABLE, e.toString()), false, list, null, null);
                }
            }

            @Override
            protected void onPostExecute(Report report) {
                if (report.outcome == FavouriteListSync.Outcome.CONFLICT
                        && listUuids(report.conflict.getStations()).equals(listUuids(list.getStations()))) {
                    // The same stations in the same order, only written in another way (a
                    // name that was changed in the database): for the app that is no
                    // conflict. The entries of the servers stay.
                    report.conflict.keepServer(list);
                    save(app, list);
                    report = new Report(FavouriteListSync.Outcome.UNCHANGED, null, false, list, null, null);
                }
                if (report.outcome == FavouriteListSync.Outcome.DOWNLOADED) {
                    if (!before.equals(uuids(favourites.getList()))) {
                        // Not stored: for the next exchange the servers still have a version
                        // that this phone does not know, and with the change here it is a
                        // conflict that the user decides.
                        report = new Report(null, null, true, list, null, null);
                    } else {
                        // first the favourites, then the list: if the app ends in between, the
                        // next exchange asks instead of writing the old favourites to the servers
                        take(app, list, report.details);
                        save(app, list);
                    }
                } else if (report.outcome != null && report.outcome != FavouriteListSync.Outcome.CONFLICT) {
                    save(app, list);
                }
                running = false;
                List<Callback> callbacks = new ArrayList<>(waiting);
                waiting.clear();
                callbacks.add(0, callback);
                for (Callback one : callbacks) {
                    one.onReport(report);
                }
            }
        }.execute();
    }

    /**
     * Takes the list of another device, from the link it shows, and exchanges at once. If
     * the phone has no favourites, the ones of the list become its favourites. If it has
     * some, the report is a conflict that the user decides: nothing is mixed. When the list
     * can not be read from a server, the phone forgets it again. Call it on the main thread,
     * and only when no list is switched on.
     */
    public static void adopt(final RadioDroidApp app, final String link, final Callback callback) {
        if (running) {
            waiting.add(report -> adopt(app, link, callback));
            return;
        }
        FavouriteList list;
        try {
            if (state(app) == State.ON) {
                throw new FavouriteListException(FavouriteListException.Reason.REFUSED, "a list is switched on already");
            }
            list = FavouriteList.fromLink(link);
        } catch (FavouriteListException e) {
            callback.onReport(new Report(null, e, false, null, null, null));
            return;
        }
        save(app, list);
        sync(app, report -> {
            if (report.error != null) {
                forget(app, () -> callback.onReport(report));
            } else {
                callback.onReport(report);
            }
        });
    }

    public interface EndCallback {
        /** On the main thread. @param error null when the list is ended */
        void onEnded(FavouriteListException error);
    }

    /**
     * This phone forgets the list and exchanges nothing any more. The favourites stay, and
     * the list stays on the servers for the other devices. Without the link nobody reaches
     * it any more. Call it on the main thread.
     */
    public static void forget(final RadioDroidApp app, final Runnable done) {
        if (running) {
            waiting.add(report -> forget(app, done));
            return;
        }
        if (afterChange != null) {
            handler.removeCallbacks(afterChange);
            afterChange = null;
        }
        openConflict = null;
        PreferenceManager.getDefaultSharedPreferences(app).edit().remove(KEY_LIST).commit();
        done.run();
    }

    /**
     * Ends the list for all devices, in the background, and forgets it on this phone when
     * that worked. The favourites stay on every device. It can not be taken back. Call it
     * on the main thread.
     */
    public static void end(final RadioDroidApp app, final EndCallback callback) {
        if (running) {
            waiting.add(report -> end(app, callback));
            return;
        }
        final FavouriteList list = load(app);
        if (list == null) {
            callback.onEnded(null);
            return;
        }
        running = true;
        new AsyncTask<Void, Void, FavouriteListException>() {
            @Override
            protected FavouriteListException doInBackground(Void... params) {
                try {
                    new FavouriteListSync(new OkHttpTransport(app.getHttpClient()), servers()).end(list);
                    return null;
                } catch (FavouriteListException e) {
                    return e;
                } catch (RuntimeException e) {
                    return new FavouriteListException(FavouriteListException.Reason.UNREACHABLE, e.toString());
                }
            }

            @Override
            protected void onPostExecute(final FavouriteListException error) {
                running = false;
                List<Callback> callbacks = new ArrayList<>(waiting);
                waiting.clear();
                if (error == null) {
                    forget(app, () -> callback.onEnded(null));
                } else {
                    callback.onEnded(error);
                }
                for (Callback one : callbacks) {
                    // who asked for an exchange meanwhile: there was none
                    one.onReport(new Report(null, error != null ? error : new FavouriteListException(FavouriteListException.Reason.NOT_FOUND),
                            false, list, null, null));
                }
            }
        }.execute();
    }

    /**
     * Decides a conflict. The version of the servers: the favourites of the phone are
     * replaced by it. The version of the phone: it is written to the servers, for all devices.
     */
    public static void resolve(RadioDroidApp app, Report report, boolean keepServer, Callback callback) {
        if (keepServer) {
            report.conflict.keepServer(report.list);
            take(app, report.list, report.details);
            save(app, report.list);
            callback.onReport(new Report(FavouriteListSync.Outcome.DOWNLOADED, null, false, report.list, null, null));
        } else {
            report.conflict.keepMine(report.list);
            save(app, report.list);
            sync(app, callback);
        }
    }

    private static FavouriteList load(Context context) {
        String text = PreferenceManager.getDefaultSharedPreferences(context).getString(KEY_LIST, null);
        if (text == null) {
            return null;
        }
        try {
            return FavouriteList.load(text);
        } catch (FavouriteListException e) {
            return null;
        }
    }

    private static void save(Context context, FavouriteList list) {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(KEY_LIST, list.save()).commit();
    }

    /** The urls of the servers, the one the app uses at the moment first. Blocking. */
    private static List<String> servers() {
        List<String> servers = new ArrayList<>();
        String current = RadioBrowserServerManager.getCurrentServer();
        if (current != null) {
            servers.add(url(current));
        }
        for (String server : RadioBrowserServerManager.getServerList(false)) {
            if (!servers.contains(url(server))) {
                servers.add(url(server));
            }
        }
        return servers;
    }

    private static String url(String server) {
        String url = RadioBrowserServerManager.constructEndpoint(server, "");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static List<String> uuids(List<DataRadioStation> stations) {
        List<String> uuids = new ArrayList<>();
        for (DataRadioStation station : stations) {
            uuids.add(station.StationUuid);
        }
        return uuids;
    }

    private static List<String> listUuids(List<FavouriteStation> stations) {
        List<String> uuids = new ArrayList<>();
        for (FavouriteStation station : stations) {
            uuids.add(station.getUuid());
        }
        return uuids;
    }

    /** The favourites of the phone as stations of a list. A favourite without a uuid can not be in a list. */
    private static List<FavouriteStation> fromFavourites(List<DataRadioStation> stations) {
        List<FavouriteStation> list = new ArrayList<>();
        for (DataRadioStation station : stations) {
            if (station.hasValidUuid()) {
                list.add(new FavouriteStation(station.StationUuid, station.Name, station.StreamUrl));
            }
        }
        return list;
    }

    /**
     * Asks a server for the stations of a list that are not among the favourites of the phone.
     * Blocking. A station the servers do not know is not in the answer.
     */
    private static Map<String, DataRadioStation> details(RadioDroidApp app, FavouriteManager favourites, List<FavouriteStation> stations) {
        // by the uuid in lower case: a list may spell it in another way than the servers
        Map<String, String> wanted = new HashMap<>();
        for (FavouriteStation station : stations) {
            if (station.hasStationUuid() && !favourites.has(station.getUuid())) {
                wanted.put(station.getUuid().toLowerCase(Locale.ROOT), station.getUuid());
            }
        }
        Map<String, DataRadioStation> details = new HashMap<>();
        if (wanted.isEmpty()) {
            return details;
        }
        List<DataRadioStation> found = Utils.getStationsByUuid(app.getHttpClient(), app, wanted.keySet());
        if (found != null) {
            for (DataRadioStation station : found) {
                String asked = station.StationUuid == null ? null : wanted.get(station.StationUuid.toLowerCase(Locale.ROOT));
                if (asked != null) {
                    details.put(asked, station);
                }
            }
        }
        return details;
    }

    /**
     * The stations of the list become the favourites of the phone. What the phone had is kept
     * under its own key before.
     * <p>
     * Everything about a station comes from the phone or from the database of the servers.
     * Only for a station that the servers do not know any more the name and the url of the
     * list are used, the url only if it is one of the web.
     */
    private static void take(RadioDroidApp app, FavouriteList list, Map<String, DataRadioStation> details) {
        FavouriteManager favourites = app.getFavouriteManager();
        List<DataRadioStation> next = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (FavouriteStation favourite : list.getStations()) {
            String uuid = favourite.getUuid();
            if (!favourite.hasStationUuid() || !seen.add(uuid)) {
                continue;
            }
            DataRadioStation station = favourites.getById(uuid);
            if (station == null && details != null) {
                station = details.get(uuid);
            }
            if (station == null) {
                station = new DataRadioStation();
                station.StationUuid = uuid;
                station.Name = favourite.getName();
                station.StreamUrl = favourite.getWebUrl();
                station.HomePageUrl = "";
                station.IconUrl = "";
                station.Country = "";
                station.CountryCode = "";
                station.State = "";
                station.TagsAll = "";
                station.Language = "";
                station.Codec = "";
                station.DeletedOnServer = true;
            }
            next.add(station);
        }
        for (DataRadioStation station : favourites.getList()) {
            if (!station.hasValidUuid()) {
                next.add(station);
            }
        }

        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(app);
        String old = preferences.getString(KEY_FAVOURITES, null);
        if (old != null) {
            preferences.edit().putString(KEY_BEFORE, old).commit();
        }
        taking = true;
        try {
            favourites.replaceAll(next);
        } finally {
            taking = false;
        }
    }
}
