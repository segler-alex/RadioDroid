package net.programmierecke.radiodroid2.service;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcelable;
import android.os.PowerManager;
import android.os.RemoteException;
import android.support.v4.media.MediaMetadataCompat;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.IntentCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.RoundedBitmapDrawable;
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.media.app.NotificationCompat.MediaStyle;
import androidx.media.session.MediaButtonReceiver;

import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.widget.Toast;

import com.squareup.picasso.NetworkPolicy;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.Target;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.FavouriteManager;
import net.programmierecke.radiodroid2.HistoryManager;
import net.programmierecke.radiodroid2.IPlayerService;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.history.TrackHistoryRepository;
import net.programmierecke.radiodroid2.players.PlayState;
import net.programmierecke.radiodroid2.playlist.PlaylistParser;
import net.programmierecke.radiodroid2.players.selector.PlayerType;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.players.RadioPlayer;
import net.programmierecke.radiodroid2.recording.RecordingsManager;
import net.programmierecke.radiodroid2.recording.RunningRecordingInfo;
import net.programmierecke.radiodroid2.ui.EqualizerActivity;

import androidx.preference.PreferenceManager;

public class PlayerService extends Service implements RadioPlayer.PlayerListener {

    protected static final int NOTIFY_ID = 1;
    private static final String NOTIFICATION_CHANNEL_ID = "default";

    public static final String METERED_CONNECTION_WARNING_KEY = "warn_no_wifi";
    public static final String PLAYER_SERVICE_NO_NOTIFICATION_EXTRA = "no_notification";
    public static final String PLAYER_SERVICE_TIMER_UPDATE = "net.programmierecke.radiodroid2.timerupdate";
    public static final String PLAYER_SERVICE_TIMER_FINISHED = "net.programmierecke.radiodroid2.timerfinished";
    public static final String PLAYER_SERVICE_META_UPDATE = "net.programmierecke.radiodroid2.metaupdate";
    public static final String PLAYER_SERVICE_STATE_CHANGE = "net.programmierecke.radiodroid2.statechange";
    public static final String PLAYER_SERVICE_STATE_EXTRA_KEY = "state";
    public static final String PLAYER_SERVICE_METERED_CONNECTION = "net.programmierecke.radiodroid2.metered_connection";
    public static final String PLAYER_SERVICE_METERED_CONNECTION_PLAYER_TYPE = "PLAYER_TYPE";
    public static final String PLAYER_SERVICE_BOUND = "net.programmierecke.radiodroid2.playerservicebound";

    private static final String TAG = "PLAY";
    private static final String ACTION_PAUSE = "pause";
    private static final String ACTION_RESUME = "resume";
    private static final String ACTION_SKIP_TO_NEXT = "next";
    private static final String ACTION_SKIP_TO_PREVIOUS = "previous";
    private static final String ACTION_STOP = "stop";

    private static final float FULL_VOLUME = 100f;
    private static final float DUCK_VOLUME = 40f;

    private BroadcastReceiver volumeChangeReceiver;
    private static final int METERED_CONNECTION_WARNING_COOLDOWN = 20 * 1000;
    private static final int AUDIO_WARNING_DURATION = 2000;

    private SharedPreferences sharedPref;
    private SharedPreferences.OnSharedPreferenceChangeListener preferenceChangeListener;
    private TrackHistoryRepository trackHistoryRepository;
    private Context itsContext;
    private Handler handler;
    private DataRadioStation currentStation;
    private BitmapDrawable radioIcon;
    private Target radioIconTarget;
    private RadioPlayer radioPlayer;
    private AudioManager audioManager;
    private AudioFocusRequest audioFocusRequest;
    private MediaSessionCompat mediaSession;
    private PowerManager powerManager;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;

    private final BecomingNoisyReceiver becomingNoisyReceiver = new BecomingNoisyReceiver();
    private AudioDeviceMonitor audioDeviceMonitor;
    private final ConnectivityChecker connectivityChecker = new ConnectivityChecker();

    private android.media.audiofx.Equalizer serviceEqualizer;
    private android.media.audiofx.BassBoost serviceBassBoost;
    private boolean eqActivityOpen = false;

    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final List<Runnable> pendingFadeInTasks = new ArrayList<>();

    private final BroadcastReceiver eqActivityReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action == null) return;
            switch (action) {
                case EqualizerActivity.ACTION_EQ_ACTIVITY_OPENED:
                    eqActivityOpen = true;
                    releaseServiceEqualizer();
                    break;
                case EqualizerActivity.ACTION_EQ_ACTIVITY_CLOSED:
                    eqActivityOpen = false;
                    if (radioPlayer != null && radioPlayer.getAudioSessionId() != 0) {
                        applyEqualizerSettings(radioPlayer.getAudioSessionId());
                    }
                    break;
            }
        }
    };

    private PauseReason pauseReason = PauseReason.NONE;
    private int lastErrorFromPlayer = -1;
    private long lastMeteredConnectionWarningTime;
    private ToneGenerator toneGenerator;
    private Runnable toneGeneratorStopRunnable;
    private CountDownTimer timer;
    private long seconds = 0;
    private StreamLiveInfo liveInfo = new StreamLiveInfo(null);
    private ShoutcastInfo streamInfo;
    private boolean isHls = false;
    private long totalPlayTimeAccumulatedMillis = 0;
    private long currentPlayingSessionStart = 0;
    private long lastTrackStartTime = 0;
    private boolean playStateIsPlaying = false;
    private boolean notificationIsActive = false;

    private List<DataRadioStation> currentQueue = new ArrayList<>();

    final int pendingIntentFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0;

    private final IPlayerService.Stub itsBinder = new IPlayerService.Stub() {
        public void SetStation(DataRadioStation s) { PlayerService.this.setStation(s); }
        public void SetQueue(List<DataRadioStation> stations) {
            PlayerService.this.currentQueue = (stations != null) ? new ArrayList<>(stations) : new ArrayList<>();
            Log.d(TAG, "Queue set, size: " + PlayerService.this.currentQueue.size());
        }
        public void SkipToNext() { PlayerService.this.next(); }
        public void SkipToPrevious() { PlayerService.this.previous(); }
        public void Play(boolean isAlarm) { PlayerService.this.playCurrentStation(isAlarm); }
        public void Pause(PauseReason r) { PlayerService.this.pause(r); }
        public void Resume() { PlayerService.this.resume(); }
        public void Stop() { PlayerService.this.stop(); }
        public void addTimer(int s) { PlayerService.this.addTimer(s); }
        public void clearTimer() { PlayerService.this.clearTimer(); }
        public long getTimerSeconds() { return PlayerService.this.getTimerSeconds(); }
        public String getCurrentStationID() { return currentStation != null ? currentStation.StationUuid : null; }
        public DataRadioStation getCurrentStation() { return currentStation; }
        public StreamLiveInfo getMetadataLive() { return liveInfo; }
        public ShoutcastInfo getShoutcastInfo() { return streamInfo; }
        public MediaSessionCompat.Token getMediaSessionToken() { return mediaSession.getSessionToken(); }
        public boolean getIsHls() { return isHls; }
        public boolean isPlaying() { return radioPlayer != null && radioPlayer.isPlaying(); }
        public PlayState getPlayerState() { return radioPlayer != null ? radioPlayer.getPlayState() : PlayState.Idle; }
        public void startRecording() {
            if (radioPlayer != null) {
                ((RadioDroidApp)getApplication()).getRecordingsManager().record(PlayerService.this, radioPlayer);
                sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            }
        }
        public void stopRecording() {
            if (radioPlayer != null) {
                ((RadioDroidApp)getApplication()).getRecordingsManager().stopRecording(radioPlayer);
                sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            }
        }
        public boolean isRecording() {
            boolean r = radioPlayer != null && radioPlayer.isRecording();
            Log.d(TAG, "isRecording requested by UI, result: " + r);
            return r;
        }
        public long getRecordingStartTimeMillis() {
            if (radioPlayer != null) {
                return ((RadioDroidApp)getApplication()).getRecordingsManager().getRecordingStartTimeMillis(radioPlayer);
            }
            return 0;
        }
        public String getCurrentRecordFileName() {
            if (radioPlayer != null) {
                RunningRecordingInfo info = ((RadioDroidApp)getApplication()).getRecordingsManager().getRecordingInfo(radioPlayer);
                if (info != null) return info.getFileName();
            }
            return null;
        }
        public long getTransferredBytes() { return radioPlayer != null ? radioPlayer.getCurrentPlaybackTransferredBytes() : 0; }
        public long getBufferedSeconds() { return radioPlayer != null ? radioPlayer.getBufferedSeconds() : 0; }
        public long getLastPlayStartTime() { return currentPlayingSessionStart; }
        public long getLastTrackStartTime() { return lastTrackStartTime; }
        public PauseReason getPauseReason() { return pauseReason; }
        public void enableMPD(String h, int p) {}
        public void disableMPD() {}
        public void warnAboutMeteredConnection(PlayerType t) { PlayerService.this.warnAboutMeteredConnection(t); }
        public boolean isNotificationActive() { return notificationIsActive; }
        public int getAudioSessionId() { return radioPlayer != null ? radioPlayer.getAudioSessionId() : 0; }
        public long getTotalPlayTime() {
            long total = totalPlayTimeAccumulatedMillis;
            if (playStateIsPlaying && currentPlayingSessionStart > 0) total += System.currentTimeMillis() - currentPlayingSessionStart;
            return total / 1000;
        }
    };

    private final AudioManager.OnAudioFocusChangeListener afChangeListener = focusChange -> {
        if (radioPlayer == null || !radioPlayer.isLocal()) return;
        switch (focusChange) {
            case AudioManager.AUDIOFOCUS_GAIN:
                if (pauseReason == PauseReason.FOCUS_LOSS_TRANSIENT) { enableMediaSession(); resume(); }
                fadeInVolume(radioPlayer, DUCK_VOLUME, FULL_VOLUME, 200);
                break;
            case AudioManager.AUDIOFOCUS_LOSS:
                if (radioPlayer.isPlaying()) pause(PauseReason.FOCUS_LOSS);
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                if (radioPlayer.isPlaying()) pause(PauseReason.FOCUS_LOSS_TRANSIENT);
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                fadeInVolume(radioPlayer, FULL_VOLUME, DUCK_VOLUME, 100);
                break;
        }
    };

    private final ConnectivityChecker.ConnectivityCallback connectivityCallback = (connected, type) -> {
        if (type == ConnectivityChecker.ConnectionType.METERED && sharedPref.getBoolean(METERED_CONNECTION_WARNING_KEY, false)) {
            warnAboutMeteredConnection(PlayerType.RADIODROID);
        }
    };

    @Override
    public IBinder onBind(Intent intent) { return itsBinder; }

    @Override
    public void onCreate() {
        super.onCreate();
        sharedPref = PreferenceManager.getDefaultSharedPreferences(this);
        handler = new Handler(getMainLooper());
        itsContext = this;
        powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        radioIcon = (BitmapDrawable) ResourcesCompat.getDrawable(getResources(), R.drawable.ic_launcher, null);
        radioPlayer = new RadioPlayer(this);
        radioPlayer.setPlayerListener(this);
        radioPlayer.setVolumeMappingEnabled(sharedPref.getBoolean("enable_volume_mapping", true));
        preferenceChangeListener = (p, k) -> {
            if ("enable_volume_mapping".equals(k)) {
                boolean e = p.getBoolean(k, true);
                if (radioPlayer != null) { radioPlayer.setVolumeMappingEnabled(e); updateVolumeGain(); radioPlayer.refreshVolume(); }
            }
        };
        sharedPref.registerOnSharedPreferenceChangeListener(preferenceChangeListener);
        mediaSession = new MediaSessionCompat(this, getPackageName());
        mediaSession.setCallback(new MediaSessionCallback(this, itsBinder));
        Intent si = new Intent(this, ActivityMain.class);
        mediaSession.setSessionActivity(PendingIntent.getActivity(this, 0, si, PendingIntent.FLAG_UPDATE_CURRENT | pendingIntentFlag));
        setMediaPlaybackState(PlaybackStateCompat.STATE_NONE);
        trackHistoryRepository = ((RadioDroidApp)getApplication()).getTrackHistoryRepository();
        IntentFilter eqFilter = new IntentFilter();
        eqFilter.addAction(EqualizerActivity.ACTION_EQ_ACTIVITY_OPENED);
        eqFilter.addAction(EqualizerActivity.ACTION_EQ_ACTIVITY_CLOSED);
        ContextCompat.registerReceiver(this, eqActivityReceiver, eqFilter, ContextCompat.RECEIVER_NOT_EXPORTED);
        audioDeviceMonitor = new AudioDeviceMonitor(this);
        audioDeviceMonitor.register();
        registerVolumeChangeReceiver();
        updateVolumeGain();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel c = new NotificationChannel(NOTIFICATION_CHANNEL_ID, "RadioDroid2 Player", NotificationManager.IMPORTANCE_LOW);
            c.enableLights(false); c.enableVibration(false);
            nm.createNotificationChannel(c);
        }
    }

    @Override
    public void onDestroy() {
        stop();
        mediaSession.release();
        radioPlayer.destroy();
        try { unregisterReceiver(eqActivityReceiver); } catch (Exception ignored) {}
        unregisterVolumeChangeReceiver();
        if (audioDeviceMonitor != null) { audioDeviceMonitor.unregister(); audioDeviceMonitor = null; }
        if (sharedPref != null && preferenceChangeListener != null) sharedPref.unregisterOnSharedPreferenceChangeListener(preferenceChangeListener);
        releaseServiceEqualizer();
        handler.removeCallbacksAndMessages(null);
        executorService.shutdown();
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        PlayerServiceUtil.bindService(getApplicationContext());
        if (currentStation == null) currentStation = ((RadioDroidApp)getApplication()).getHistoryManager().getFirst();
        if (currentStation == null) currentStation = ((RadioDroidApp)getApplication()).getFavouriteManager().getFirst();
        boolean showNotification = true;
        if (intent != null) {
            String action = intent.getAction();
            if (action != null) {
                switch (action) {
                    case ACTION_SKIP_TO_PREVIOUS: previous(); break;
                    case ACTION_SKIP_TO_NEXT: next(); break;
                    case ACTION_STOP: stop(); return START_NOT_STICKY;
                    case ACTION_PAUSE: pause(PauseReason.USER); break;
                    case ACTION_RESUME: resume(); break;
                    case Intent.ACTION_MEDIA_BUTTON:
                        KeyEvent k = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent.class);
                        if (k != null && k.getAction() == KeyEvent.ACTION_UP) {
                            switch (k.getKeyCode()) {
                                case KeyEvent.KEYCODE_MEDIA_PLAY: resume(); break;
                                case KeyEvent.KEYCODE_MEDIA_NEXT: next(); break;
                                case KeyEvent.KEYCODE_MEDIA_PREVIOUS: previous(); break;
                            }
                        }
                        break;
                }
            }
            MediaButtonReceiver.handleIntent(mediaSession, intent);
            showNotification = !intent.getBooleanExtra(PLAYER_SERVICE_NO_NOTIFICATION_EXTRA, false);
        }
        if (showNotification && !notificationIsActive) {
            if (currentStation == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Notification n = new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID).setContentTitle("").setContentText("").build();
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIFY_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                        else startForeground(NOTIFY_ID, n);
                        stopForeground(Service.STOP_FOREGROUND_DETACH);
                    } catch (Exception e) { Log.e(TAG, "Failed startForeground", e); }
                } else { stopSelf(); return START_NOT_STICKY; }
            } else updateNotification(PlayState.Paused);
        }
        return START_STICKY;
    }

    public void setStation(DataRadioStation s) { this.currentStation = s; }

    public void playCurrentStation(boolean isAlarm) {
        if (currentStation == null) return;
        if (Utils.shouldLoadIcons(this)) downloadRadioIcon();
        if (acquireAudioFocus() == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            enableMediaSession();
            liveInfo = new StreamLiveInfo(null); streamInfo = null;
            lastTrackStartTime = System.currentTimeMillis();
            currentPlayingSessionStart = lastTrackStartTime;
            acquireWakeLockAndWifiLock();
            if (PlaylistParser.isPlaylistUrl(currentStation.StreamUrl)) {
                executorService.execute(() -> {
                    String url = PlaylistParser.resolvePlaylistUrl(((RadioDroidApp)getApplication()).getHttpClient(), currentStation.StreamUrl);
                    handler.post(() -> { if (url != null) { currentStation.playableUrl = url; radioPlayer.play(currentStation, isAlarm); }
                    else Toast.makeText(itsContext, R.string.error_station_load, Toast.LENGTH_SHORT).show(); });
                });
            } else radioPlayer.play(currentStation, isAlarm);
        }
    }

    public void pause(PauseReason r) {
        this.pauseReason = r;
        forceStopAudioWarning();
        if (r == PauseReason.METERED_CONNECTION) lastMeteredConnectionWarningTime = System.currentTimeMillis();
        releaseWakeLockAndWifiLock();
        if (r != PauseReason.FOCUS_LOSS_TRANSIENT) releaseAudioFocus();
        if (radioPlayer != null) radioPlayer.pause();
    }

    public void next() {
        if (currentStation == null) return;
        setMediaPlaybackState(PlaybackStateCompat.STATE_SKIPPING_TO_NEXT);
        
        DataRadioStation s = null;
        // Prioritize currentQueue (contextual list) over the station's own queue (often history)
        if (!currentQueue.isEmpty()) {
            s = getNextFromLocalQueue(currentStation.StationUuid);
        } else if (currentStation.queue != null) {
            s = currentStation.queue.getNextById(currentStation.StationUuid);
        } else {
            // Ultimate fallback to history
            RadioDroidApp app = (RadioDroidApp) getApplication();
            s = app.getHistoryManager().getNextById(currentStation.StationUuid);
        }

        if (s != null) { if (radioPlayer != null && radioPlayer.isPlaying()) playWithoutWarnings(s); else playAndWarnIfMetered(s); }
    }

    public void previous() {
        if (currentStation == null) return;
        setMediaPlaybackState(PlaybackStateCompat.STATE_SKIPPING_TO_PREVIOUS);
        
        DataRadioStation s = null;
        if (!currentQueue.isEmpty()) {
            s = getPreviousFromLocalQueue(currentStation.StationUuid);
        } else if (currentStation.queue != null) {
            s = currentStation.queue.getPreviousById(currentStation.StationUuid);
        } else {
            RadioDroidApp app = (RadioDroidApp) getApplication();
            s = app.getHistoryManager().getPreviousById(currentStation.StationUuid);
        }

        if (s != null) { if (radioPlayer != null && radioPlayer.isPlaying()) playWithoutWarnings(s); else playAndWarnIfMetered(s); }
    }

    private DataRadioStation getNextFromLocalQueue(String id) {
        if (currentQueue.isEmpty()) return null;
        int currentIndex = -1;
        for (int i = 0; i < currentQueue.size(); i++) {
            if (Objects.equals(currentQueue.get(i).StationUuid, id)) {
                currentIndex = i;
                break;
            }
        }
        
        if (currentIndex != -1 && currentIndex < currentQueue.size() - 1) {
            return currentQueue.get(currentIndex + 1);
        }
        return currentQueue.get(0);
    }

    private DataRadioStation getPreviousFromLocalQueue(String id) {
        if (currentQueue.isEmpty()) return null;
        int currentIndex = -1;
        for (int i = 0; i < currentQueue.size(); i++) {
            if (Objects.equals(currentQueue.get(i).StationUuid, id)) {
                currentIndex = i;
                break;
            }
        }
        
        if (currentIndex > 0) {
            return currentQueue.get(currentIndex - 1);
        }
        return currentQueue.get(currentQueue.size() - 1);
    }

    public void resume() {
        forceStopAudioWarning();
        boolean bypass = false;
        if (pauseReason == PauseReason.METERED_CONNECTION) {
            long d = System.currentTimeMillis() - lastMeteredConnectionWarningTime;
            bypass = d < METERED_CONNECTION_WARNING_COOLDOWN && d > 0;
        }
        this.pauseReason = PauseReason.NONE;
        this.lastMeteredConnectionWarningTime = 0;
        if (radioPlayer != null && !radioPlayer.isPlaying()) {
            DataRadioStation s = currentStation;
            if (s == null) s = ((RadioDroidApp)getApplication()).getHistoryManager().getFirst();
            if (s != null) {
                if (bypass) { startMeteredConnectionListener(); acquireAudioFocus(); playWithoutWarnings(s); }
                else playAndWarnIfMetered(s);
            }
        }
    }

    public void stop() {
        this.pauseReason = PauseReason.NONE; lastMeteredConnectionWarningTime = 0; notificationIsActive = false;
        liveInfo = new StreamLiveInfo(null); streamInfo = null;
        forceStopAudioWarning(); releaseAudioFocus(); disableMediaSession();
        if (radioPlayer != null) radioPlayer.stop();
        releaseWakeLockAndWifiLock(); clearTimer();
        totalPlayTimeAccumulatedMillis = 0; currentPlayingSessionStart = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(Service.STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        stopMeteredConnectionListener();
    }

    private void playWithoutWarnings(DataRadioStation s) { setStation(s); playCurrentStation(false); }
    private void playAndWarnIfMetered(DataRadioStation s) {
        Utils.playAndWarnIfMetered((RadioDroidApp)getApplication(), s, PlayerType.RADIODROID,
                () -> playWithoutWarnings(s), (s1, t) -> { setStation(s1); warnAboutMeteredConnection(t); });
    }

    private void setMediaPlaybackState(int state) {
        if (mediaSession == null) return;
        long actions = PlaybackStateCompat.ACTION_SKIP_TO_NEXT | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS |
                       PlaybackStateCompat.ACTION_STOP | PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID |
                       PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH | PlaybackStateCompat.ACTION_PLAY_PAUSE;
        if (state == PlaybackStateCompat.STATE_PLAYING || state == PlaybackStateCompat.STATE_BUFFERING) {
            actions |= PlaybackStateCompat.ACTION_PAUSE;
        } else {
            actions |= PlaybackStateCompat.ACTION_PLAY;
        }
        PlaybackStateCompat.Builder b = new PlaybackStateCompat.Builder().setActions(actions);
        if (state == PlaybackStateCompat.STATE_ERROR) b.setErrorMessage(PlaybackStateCompat.ERROR_CODE_ACTION_ABORTED, lastErrorFromPlayer != -1 ? getString(lastErrorFromPlayer) : "");
        b.setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f);
        mediaSession.setPlaybackState(b.build());
    }

    private void updateMediaSessionMetadata() {
        if (mediaSession == null || currentStation == null) return;
        MediaMetadataCompat.Builder b = new MediaMetadataCompat.Builder();
        String title = (liveInfo != null && !TextUtils.isEmpty(liveInfo.getTitle())) ? liveInfo.getTitle() : currentStation.Name;
        String artist = (liveInfo != null && !TextUtils.isEmpty(liveInfo.getArtist())) ? liveInfo.getArtist() : getString(R.string.app_name);
        b.putString(MediaMetadataCompat.METADATA_KEY_TITLE, title);
        b.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist);
        b.putString(MediaMetadataCompat.METADATA_KEY_ALBUM, currentStation.Name);
        if (radioIcon != null) b.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, radioIcon.getBitmap());
        mediaSession.setMetadata(b.build());
    }

    private void enableMediaSession() {
        if (!mediaSession.isActive()) {
            ContextCompat.registerReceiver(this, becomingNoisyReceiver, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED);
            mediaSession.setActive(true); setMediaPlaybackState(PlaybackStateCompat.STATE_NONE);
        }
    }

    private void disableMediaSession() { if (mediaSession.isActive()) { mediaSession.setActive(false); try { unregisterReceiver(becomingNoisyReceiver); } catch (Exception ignored) {} } }

    private int acquireAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            audioFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(a).setOnAudioFocusChangeListener(afChangeListener).build();
            return audioManager.requestAudioFocus(audioFocusRequest);
        }
        return audioManager.requestAudioFocus(afChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
    }

    private void releaseAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) { audioManager.abandonAudioFocusRequest(audioFocusRequest); audioFocusRequest = null; }
        else audioManager.abandonAudioFocus(afChangeListener);
    }

    void acquireWakeLockAndWifiLock() {
        if (wakeLock == null) wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PlayerService:");
        if (!wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            if (wifiLock == null) wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "PlayerService");
            if (!wifiLock.isHeld()) wifiLock.acquire();
        }
    }

    private void releaseWakeLockAndWifiLock() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
    }

    private void sendMessage(String title, String msg) {
        String message = msg;
        Intent i = new Intent(this, ActivityMain.class); i.putExtra("stationid", currentStation.StationUuid); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent stopPI = PendingIntent.getService(this, 0, new Intent(this, PlayerService.class).setAction(ACTION_STOP), pendingIntentFlag);
        PendingIntent nextPI = PendingIntent.getService(this, 0, new Intent(this, PlayerService.class).setAction(ACTION_SKIP_TO_NEXT), pendingIntentFlag);
        PendingIntent prevPI = PendingIntent.getService(this, 0, new Intent(this, PlayerService.class).setAction(ACTION_SKIP_TO_PREVIOUS), pendingIntentFlag);
        PlayState s = radioPlayer.getPlayState();
        if ((s == PlayState.Paused || s == PlayState.Idle) && pauseReason == PauseReason.METERED_CONNECTION) message = getString(R.string.notify_metered_connection);
        else if (lastErrorFromPlayer != -1) message = getString(lastErrorFromPlayer);
        NotificationCompat.Builder nb = new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setContentIntent(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | pendingIntentFlag))
                .setContentTitle(title).setContentText(message).setSmallIcon(R.drawable.ic_play_arrow_white_24dp)
                .setLargeIcon(radioIcon.getBitmap()).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(R.drawable.ic_stop_white_24dp, getString(R.string.action_stop), stopPI)
                .addAction(R.drawable.ic_skip_previous_24dp, getString(R.string.action_skip_to_previous), prevPI);
        if (s == PlayState.Playing || s == PlayState.PrePlaying) nb.addAction(R.drawable.ic_pause_white_24dp, getString(R.string.action_pause), PendingIntent.getService(this, 0, new Intent(this, PlayerService.class).setAction(ACTION_PAUSE), pendingIntentFlag)).setUsesChronometer(true).setOngoing(true);
        else nb.addAction(R.drawable.ic_play_arrow_white_24dp, getString(R.string.action_resume), PendingIntent.getService(this, 0, new Intent(this, PlayerService.class).setAction(ACTION_RESUME), pendingIntentFlag)).setOngoing(false);
        nb.addAction(R.drawable.ic_skip_next_24dp, getString(R.string.action_skip_to_next), nextPI).setStyle(new MediaStyle().setMediaSession(mediaSession.getSessionToken()).setShowActionsInCompactView(1, 2, 3));
        Notification n = nb.build();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(NOTIFY_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(NOTIFY_ID, n);
            notificationIsActive = true;
        } catch (Exception e) { NotificationManagerCompat.from(this).notify(NOTIFY_ID, n); }
        if (s == PlayState.Paused || s == PlayState.Idle) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(Service.STOP_FOREGROUND_DETACH);
            } else {
                stopForeground(false);
            }
        }
    }

    private void applyEqualizerAndFadeIn(int sid) { if (radioPlayer != null) radioPlayer.setVolume(0f); applyEqualizerSettings(sid); fadeInVolume(radioPlayer, 0f, FULL_VOLUME, 300); }
    private void applyEqualizerSettings(int sid) {
        releaseServiceEqualizer(); if (eqActivityOpen || sid == 0) return;
        String uuid = currentStation != null ? currentStation.StationUuid : null;
        String pE = (EqualizerActivity.hasStationEqualizer(this, uuid)) ? EqualizerActivity.getStationEqEnabledKey(uuid) : "equalizer_enabled";
        if (sharedPref.getBoolean(pE, false)) try { serviceEqualizer = new android.media.audiofx.Equalizer(0, sid); serviceEqualizer.setEnabled(true); } catch (Exception ignored) {}
    }
    private void fadeInVolume(RadioPlayer p, float f, float t, int d) {
        cancelPendingFadeIn(); int steps = 10; float step = (t - f) / steps;
        for (int i = 0; i <= steps; i++) { float v = f + step * i; Runnable r = () -> p.setVolume(v); pendingFadeInTasks.add(r); handler.postDelayed(r, (long) d * i / steps); }
    }
    private void cancelPendingFadeIn() { for (Runnable r : pendingFadeInTasks) handler.removeCallbacks(r); pendingFadeInTasks.clear(); }
    private void releaseServiceEqualizer() { if (serviceEqualizer != null) serviceEqualizer.release(); if (serviceBassBoost != null) serviceBassBoost.release(); serviceEqualizer = null; serviceBassBoost = null; }
    private void updateNotification() { if (radioPlayer != null) updateNotification(radioPlayer.getPlayState()); }
    private void updateNotification(PlayState s) {
        if (s == PlayState.Idle) { NotificationManagerCompat.from(this).cancel(NOTIFY_ID); setMediaPlaybackState(PlaybackStateCompat.STATE_STOPPED); return; }
        sendMessage(currentStation.Name, getString(s == PlayState.PrePlaying ? R.string.notify_pre_play : R.string.notify_play));
    }
    private void downloadRadioIcon() {
        if (currentStation == null || TextUtils.isEmpty(currentStation.IconUrl)) return;
        radioIconTarget = new Target() {
            @Override public void onBitmapLoaded(Bitmap b, Picasso.LoadedFrom f) { radioIcon = new BitmapDrawable(getResources(), b); updateNotification(); updateMediaSessionMetadata(); }
            @Override public void onBitmapFailed(Exception e, Drawable d) { updateNotification(); }
            @Override public void onPrepareLoad(Drawable d) {}
        };
        Picasso.get().load(currentStation.IconUrl).into(radioIconTarget);
    }

    @Override public void onStateChanged(PlayState s, int sid) {
        handler.post(() -> {
            int state = PlaybackStateCompat.STATE_NONE;
            switch (s) {
                case Playing: state = PlaybackStateCompat.STATE_PLAYING; break;
                case Paused: state = PlaybackStateCompat.STATE_PAUSED; break;
                case PrePlaying: state = PlaybackStateCompat.STATE_BUFFERING; break;
                case Idle: state = PlaybackStateCompat.STATE_STOPPED; break;
            }
            setMediaPlaybackState(state);
            if (s == PlayState.Playing) { playStateIsPlaying = true; applyEqualizerAndFadeIn(sid); updateMediaSessionMetadata(); }
            else if (s == PlayState.Idle) stop();
            if (s != PlayState.Paused && s != PlayState.Idle) startMeteredConnectionListener(); else stopMeteredConnectionListener();
            updateNotification(s);
            Intent i = new Intent(PLAYER_SERVICE_STATE_CHANGE); i.putExtra(PLAYER_SERVICE_STATE_EXTRA_KEY, (Parcelable) s);
            LocalBroadcastManager.getInstance(this).sendBroadcast(i);
        });
    }
    @Override public void onPlayerError(int id) { handler.post(() -> { lastErrorFromPlayer = id; updateNotification(); }); }
    @Override public void onPlayerWarning(int id) { onPlayerError(id); }
    @Override public void onBufferedTimeUpdate(long b) {}
    @Override public void foundShoutcastStream(ShoutcastInfo i, boolean h) { this.streamInfo = i; this.isHls = h; sendBroadCast(PLAYER_SERVICE_META_UPDATE); }
    @Override public void foundLiveStreamInfo(StreamLiveInfo l) {
        if (l != null && !Objects.equals(liveInfo.getTitle(), l.getTitle())) {
            this.liveInfo = l; updateNotification(); updateMediaSessionMetadata();
            sendBroadCast(PLAYER_SERVICE_META_UPDATE);
            lastTrackStartTime = System.currentTimeMillis();
            
            if (radioPlayer != null && radioPlayer.isRecording() && sharedPref.getBoolean("recording_split_by_track", false)) {
                Log.d(TAG, "Metadata changed, splitting recording...");
                ((RadioDroidApp)getApplication()).getRecordingsManager().stopRecording(radioPlayer);
                ((RadioDroidApp)getApplication()).getRecordingsManager().record(this, radioPlayer);
            }

            Calendar cal = Calendar.getInstance(); Date now = cal.getTime();
            trackHistoryRepository.getLastInsertedHistoryItem((e, dao) -> {
                if (e != null && Objects.equals(e.title, l.getTitle())) { e.endTime = new Date(0); dao.update(e); }
                else {
                    dao.setCurrentPlayingTrackEndTime(now);
                    TrackHistoryEntry ne = new TrackHistoryEntry(); ne.stationUuid = currentStation.StationUuid; ne.artist = l.getArtist(); ne.title = l.getTitle();
                    ne.track = l.getTrack(); ne.stationIconUrl = currentStation.IconUrl; ne.startTime = now; ne.endTime = new Date(0);
                    trackHistoryRepository.insert(ne);
                }
            });
        }
    }

    private void warnAboutMeteredConnection(PlayerType t) {
        stopMeteredConnectionListener(); pause(PauseReason.METERED_CONNECTION);
        handler.post(() -> { setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING); toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 100); toneGenerator.startTone(ToneGenerator.TONE_SUP_RADIO_NOTAVAIL, AUDIO_WARNING_DURATION); });
        toneGeneratorStopRunnable = () -> { if (toneGenerator != null) { toneGenerator.stopTone(); toneGenerator.release(); toneGenerator = null; } toneGeneratorStopRunnable = null; setMediaPlaybackState(PlaybackStateCompat.STATE_ERROR); };
        handler.postDelayed(toneGeneratorStopRunnable, AUDIO_WARNING_DURATION);
        Intent i = new Intent(PLAYER_SERVICE_METERED_CONNECTION); i.putExtra(PLAYER_SERVICE_METERED_CONNECTION_PLAYER_TYPE, (Parcelable) t);
        LocalBroadcastManager.getInstance(this).sendBroadcast(i); updateNotification(PlayState.Paused);
    }
    private void forceStopAudioWarning() { if (toneGenerator != null) { handler.removeCallbacks(toneGeneratorStopRunnable); toneGeneratorStopRunnable = null; handler.post(() -> { if (toneGenerator != null) { toneGenerator.stopTone(); toneGenerator.release(); toneGenerator = null; } }); } }
    private void startMeteredConnectionListener() { if (sharedPref.getBoolean(METERED_CONNECTION_WARNING_KEY, false)) connectivityChecker.startListening(this, connectivityCallback); }
    private void stopMeteredConnectionListener() { connectivityChecker.stopListening(this); }
    private void updateVolumeGain() { int m = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC); int c = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC); if (m > 0 && radioPlayer != null) radioPlayer.setMaxGain(c > m * 0.65f ? 2.0f : 1.0f); }
    private void registerVolumeChangeReceiver() { volumeChangeReceiver = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { updateVolumeGain(); } }; ContextCompat.registerReceiver(this, volumeChangeReceiver, new IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_NOT_EXPORTED); }
    private void unregisterVolumeChangeReceiver() { if (volumeChangeReceiver != null) try { unregisterReceiver(volumeChangeReceiver); } catch (Exception ignored) {} volumeChangeReceiver = null; }
    private long getTimerSeconds() { return seconds; }
    private void clearTimer() { if (timer != null) { timer.cancel(); timer = null; seconds = 0; sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE); } }
    private void addTimer(int s) { if (timer != null) timer.cancel(); seconds += s; timer = new CountDownTimer(seconds * 1000, 1000) { public void onTick(long m) { seconds = m / 1000; sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE); } public void onFinish() { stop(); timer = null; sendBroadCast(PLAYER_SERVICE_TIMER_FINISHED); } }.start(); }
    private void sendBroadCast(String a) { Intent l = new Intent(a); LocalBroadcastManager.getInstance(this).sendBroadcast(l); }
}
