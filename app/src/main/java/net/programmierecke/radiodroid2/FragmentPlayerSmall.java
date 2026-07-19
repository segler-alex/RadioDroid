package net.programmierecke.radiodroid2;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.preference.PreferenceManager;

import net.programmierecke.radiodroid2.history.TrackHistoryRepository;
import net.programmierecke.radiodroid2.service.PauseReason;
import net.programmierecke.radiodroid2.service.PlayerService;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.StationActions;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;

public class FragmentPlayerSmall extends Fragment {
    private TrackHistoryRepository trackHistoryRepository;

    public enum Role {
        HEADER,
        PLAYER
    }

    public interface Callback {
        void onToggle();
    }

    private BroadcastReceiver updateUIReceiver;

    private Callback callback;

    private Role role = Role.PLAYER;

    private TextView textViewStationName;
    private TextView textViewLiveInfo;
    private ImageView imageViewIcon;
    private com.google.android.material.button.MaterialButton buttonPlay;
    private com.google.android.material.button.MaterialButton buttonMore;

    private boolean firstPlayAttempted = false;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.layout_player_small, container, false);

        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        trackHistoryRepository = radioDroidApp.getTrackHistoryRepository();

        updateUIReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (action == null) return;
                switch (action) {
                    case PlayerService.PLAYER_SERVICE_STATE_CHANGE:
                    case PlayerService.PLAYER_SERVICE_META_UPDATE:
                        fullUpdate();
                        break;
                    case PlayerService.PLAYER_SERVICE_BOUND:
                        tryPlayAtStart();
                        break;
                }
            }
        };

        textViewStationName = view.findViewById(R.id.textViewStationName);
        textViewLiveInfo = view.findViewById(R.id.textViewLiveInfo);
        imageViewIcon = view.findViewById(R.id.playerRadioImage);
        buttonPlay = view.findViewById(R.id.buttonPlay);
        buttonMore = view.findViewById(R.id.buttonMore);

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        requireActivity().getApplication().registerActivityLifecycleCallbacks(new LifecycleCallbacks());

        buttonPlay.setOnClickListener(v -> {
            if (PlayerServiceUtil.isPlaying()) {
                if (PlayerServiceUtil.isRecording()) PlayerServiceUtil.stopRecording();
                PlayerServiceUtil.pause(PauseReason.USER);
            } else {
                playLastFromHistory();
            }
        });

        buttonMore.setOnClickListener(v -> {
            DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
            if (station != null) showPlayerMenu(station);
        });

        requireView().setOnClickListener(v -> {
            if (callback != null) callback.onToggle();
        });

        tryPlayAtStart();
        fullUpdate();
        setupStationIcon();
    }

    @Override
    public void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE);
        filter.addAction(PlayerService.PLAYER_SERVICE_META_UPDATE);
        filter.addAction(PlayerService.PLAYER_SERVICE_BOUND);
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(updateUIReceiver, filter);
        fullUpdate();
    }

    @Override
    public void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver);
    }

    public void setCallback(Callback callback) { this.callback = callback; }

    public void setRole(Role role) {
        this.role = role;
        fullUpdate();
    }

    private void playLastFromHistory() {
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        DataRadioStation current = PlayerServiceUtil.getCurrentStation();
        if (current == null) current = app.getHistoryManager().getFirst();
        if (current != null && !PlayerServiceUtil.isPlaying()) {
            Utils.showPlaySelection(app, current, getParentFragmentManager());
        }
    }

    private void tryPlayAtStart() {
        if (firstPlayAttempted || !PlayerServiceUtil.isServiceBound() || PlayerServiceUtil.isPlaying()) return;
        firstPlayAttempted = true;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext().getApplicationContext());
        if (prefs.getBoolean("auto_play_on_startup", false)) {
            if (prefs.getBoolean("auto_off_on_startup", false)) {
                int timeout;
                try { timeout = Integer.parseInt(prefs.getString("auto_off_timeout", "10")); }
                catch (Exception e) { timeout = 10; }
                PlayerServiceUtil.addTimer(timeout * 60);
            }
            playLastFromHistory();
        }
    }

    private void setupStationIcon() {
        boolean useCircular = PreferenceManager.getDefaultSharedPreferences(requireContext().getApplicationContext()).getBoolean("circular_icons", false);
        if (useCircular) {
            int color = ContextCompat.getColor(requireContext(), Utils.isDarkTheme(requireContext()) ? R.color.windowBackgroundDark : android.R.color.white);
            imageViewIcon.setBackgroundColor(color);
        }
        View transparentCircle = requireView().findViewById(R.id.transparentCircle);
        if (transparentCircle != null) transparentCircle.setVisibility(useCircular ? View.VISIBLE : View.GONE);
    }

    private void fullUpdate() {
        boolean playing = PlayerServiceUtil.isPlaying();
        buttonPlay.setIconResource(playing ? R.drawable.ic_pause_m3 : R.drawable.ic_play_m3);
        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
        if (station != null) {
            buttonPlay.setContentDescription(getString(playing ? R.string.content_desc_pause_station : R.string.content_desc_play_station, station.Name));
            textViewStationName.setText(station.Name);
            String desc = getString(R.string.content_desc_station_format, station.Name);
            if (!TextUtils.isEmpty(station.Country)) desc += ", " + station.Country;
            textViewStationName.setContentDescription(desc);
        } else {
            buttonPlay.setContentDescription(getString(playing ? R.string.content_desc_pause : R.string.content_desc_play));
            textViewStationName.setText("");
            textViewStationName.setContentDescription(getString(R.string.content_desc_no_station_selected));
        }

        StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();
        String displayText = "";
        String accessibilityText = "";
        String artist = liveInfo.getArtist();
        String track = liveInfo.getTrack();
        if ("Unknown Artist".equals(artist) || "未知".equals(artist)) artist = getString(R.string.unknown_artist);
        if ("Unknown Track".equals(track) || "未知".equals(track)) track = getString(R.string.unknown_track);
        if (liveInfo.hasArtistAndTrack()) {
            displayText = artist + " - " + track;
            accessibilityText = getString(R.string.now_playing_accessibility, track, artist);
        } else if (!TextUtils.isEmpty(liveInfo.getTitle())) {
            displayText = liveInfo.getTitle();
            accessibilityText = getString(R.string.now_playing_stream, displayText);
        }

        if (!TextUtils.isEmpty(displayText)) {
            textViewLiveInfo.setVisibility(View.VISIBLE);
            textViewLiveInfo.setText(displayText);
            textViewLiveInfo.setContentDescription(accessibilityText);
            textViewStationName.setGravity(Gravity.BOTTOM);
        } else {
            textViewLiveInfo.setVisibility(View.GONE);
            textViewStationName.setGravity(Gravity.CENTER_VERTICAL);
        }

        if (!Utils.shouldLoadIcons(getContext())) {
            imageViewIcon.setVisibility(View.GONE);
        } else if (station != null) {
            imageViewIcon.setVisibility(View.VISIBLE);
            if (station.hasIcon() || !TextUtils.isEmpty(station.HomePageUrl)) {
                PlayerServiceUtil.getStationIcon(imageViewIcon, station.IconUrl, station.HomePageUrl, station.StationUuid);
            } else {
                imageViewIcon.setImageResource(R.drawable.ic_launcher);
            }
        }

        boolean isPlayer = role == Role.PLAYER;
        buttonPlay.setVisibility(isPlayer ? View.VISIBLE : View.GONE);
        buttonMore.setVisibility(isPlayer ? View.GONE : View.VISIBLE);
        textViewStationName.setVisibility(View.VISIBLE);
        textViewLiveInfo.setVisibility(!TextUtils.isEmpty(displayText) ? View.VISIBLE : View.GONE);
    }

    private void showPlayerMenu(@NonNull final DataRadioStation station) {
        PopupMenu menu = new PopupMenu(getContext(), buttonMore);
        menu.getMenuInflater().inflate(R.menu.menu_player, menu.getMenu());
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_homepage) StationActions.showWebLinks(requireActivity(), station);
            else if (id == R.id.action_share) StationActions.share(requireContext(), station);
            else if (id == R.id.action_set_alarm) StationActions.setAsAlarm(requireActivity(), station);
            else if (id == R.id.action_delete_stream_history) trackHistoryRepository.deleteHistory();
            return true;
        });
        menu.show();
    }

    class LifecycleCallbacks implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityCreated(@NonNull Activity a, @Nullable Bundle s) {}
        @Override public void onActivityStarted(@NonNull Activity a) { if (getContext() != null) tryPlayAtStart(); }
        @Override public void onActivityResumed(@NonNull Activity a) {}
        @Override public void onActivityPaused(@NonNull Activity a) {}
        @Override public void onActivityStopped(@NonNull Activity a) {}
        @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle o) {}
        @Override public void onActivityDestroyed(@NonNull Activity a) {}
    }
}
