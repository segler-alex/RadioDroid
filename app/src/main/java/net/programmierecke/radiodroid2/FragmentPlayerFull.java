package net.programmierecke.radiodroid2;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AnimationUtils;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.Group;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.paging.PagedList;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;

import com.squareup.picasso.Picasso;
import com.squareup.picasso.Target;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.graphics.Bitmap;

import net.programmierecke.radiodroid2.history.TrackHistoryAdapter;
import net.programmierecke.radiodroid2.history.TrackHistoryEntry;
import net.programmierecke.radiodroid2.history.TrackHistoryRepository;
import net.programmierecke.radiodroid2.history.TrackHistoryViewModel;
import net.programmierecke.radiodroid2.recording.Recordable;
import net.programmierecke.radiodroid2.recording.RecordingsAdapter;
import net.programmierecke.radiodroid2.recording.RecordingsManager;
import net.programmierecke.radiodroid2.recording.RunningRecordingInfo;
import net.programmierecke.radiodroid2.service.PauseReason;
import net.programmierecke.radiodroid2.service.PlayerService;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.StationActions;
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataPreviewManager;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadata;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataCallback;
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataSearcher;
import net.programmierecke.radiodroid2.utils.DynamicBackgroundUtils;
import net.programmierecke.radiodroid2.utils.RefreshHandler;
import net.programmierecke.radiodroid2.views.RecyclerAwareNestedScrollView;
import net.programmierecke.radiodroid2.views.TagsView;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Observable;
import java.util.Objects;

public class FragmentPlayerFull extends Fragment {
    private final String TAG = "FragmentPlayerFull";
    private static final String DEFAULT_LAST_FM_API_KEY = "04f327f750002c41b17b1e16595bd999";

    private final static int PERM_REQ_STORAGE_RECORD = 1001;

    /**
     * Fragment may be a part of another view which could be dragged/scrolled
     * and certain hacks may require the fragment to request them to stop
     * intercepting touch events to not end up confused.
     */
    public interface TouchInterceptListener {
        void requestDisallowInterceptTouchEvent(boolean disallow);
    }

    private TouchInterceptListener touchInterceptListener;

    private BroadcastReceiver updateUIReceiver;

    private boolean initialized = false;

    private RefreshHandler refreshHandler = new RefreshHandler();
    private TimedUpdateTask timedUpdateTask = new TimedUpdateTask(this);
    private static final int TIMED_UPDATE_INTERVAL = 1000; // 1 second

    private TrackMetadata lastTrackMetadata;

    private PlayerTrackMetadataCallback trackMetadataCallback;
    private TrackMetadataCallback.FailureType trackMetadataLastFailureType = null;
    private StreamLiveInfo lastLiveInfoForTrackMetadata = null;

    private RecordingsManager recordingsManager;
    private java.util.Observer recordingsObserver;

    private FavouriteManager favouriteManager;
    private FavouritesObserver favouritesObserver = new FavouritesObserver();

    private TrackHistoryRepository trackHistoryRepository;
    private TrackHistoryAdapter trackHistoryAdapter;

    private RecordingsAdapter recordingsAdapter;

    private boolean storagePermissionsDenied = false;

    private RecyclerAwareNestedScrollView scrollViewContent;

    private ViewPager pagerArtAndInfo;
    private ArtAndInfoPagerAdapter artAndInfoPagerAdapter;

    private TextView textViewGeneralInfo;
    private TextView textViewTotalPlayTime;
    private TextView textViewPlayStatusLabel;
    private TextView textViewCurrentPlayTime;
    private TextView textViewNetworkUsageInfo;
    private TextView textViewTimeCached;
    private TextView textViewHeaderStationName;
    private TextView textViewTrackTitle;
    private TextView textViewStationSubName;

    private View layoutHistoryOverlay;
    private com.google.android.material.tabs.TabLayout tabLayoutHistory;

    private TextView textViewDashboardStationName;
    private ImageView imageViewDashboardLogo;
    private TextView textViewDashboardTags;
    private ImageView imageViewDashboardFlag;
    private TextView textViewDashboardQuality;

    private ImageButton btnDashboardStop;
    private ImageButton btnDashboardVisitWebsite;
    private ImageButton btnDashboardCopyUrl;
    private ImageButton btnCloseDashboard;

    private TagsView viewDashboardTags;
    private TextView textViewDashboardCoverSource;

    private com.google.android.material.chip.Chip chipShowAll;
    private com.google.android.material.chip.Chip chipOnlyRecordings;

    private ImageButton btnCollapse;
    private ImageButton btnSearchTrack;
    private ImageButton btnVolume;
    private ImageButton btnShare;
    private ImageButton btnShowHistory;

    private ImageView playerBackgroundBlur;

    private Group groupRecordings;
    private ImageView imgRecordingIcon;
    private TextView textViewRecordingSize;
    private TextView textViewRecordingName;

    private ViewPager pagerHistoryAndRecordings;
    private HistoryAndRecordsPagerAdapter historyAndRecordsPagerAdapter;

    private TrackHistoryViewModel trackHistoryViewModel;

    private ImageButton btnPlay;
    private ImageButton btnPrev;
    private ImageButton btnNext;
    private ImageButton btnRecord;
    private ImageButton btnFavourite;

    private Target albumArtTarget;
    private Target stationIconTarget;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();

        recordingsManager = radioDroidApp.getRecordingsManager();
        recordingsObserver = (observable, o) -> updateRecordings();

        favouriteManager = radioDroidApp.getFavouriteManager();

        trackHistoryAdapter = new TrackHistoryAdapter(requireActivity());
        trackHistoryAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            public void onItemRangeInserted(int positionStart, int itemCount) {
                if (historyAndRecordsPagerAdapter == null || historyAndRecordsPagerAdapter.recyclerViewSongHistory == null) return;
                final LinearLayoutManager lm = (LinearLayoutManager) historyAndRecordsPagerAdapter.recyclerViewSongHistory.getLayoutManager();
                if (lm != null && lm.findFirstVisibleItemPosition() < 2) {
                    historyAndRecordsPagerAdapter.recyclerViewSongHistory.scrollToPosition(0);
                }
            }
        });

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
                }
            }
        };

        View view = inflater.inflate(R.layout.layout_player_full, container, false);

        scrollViewContent = view.findViewById(R.id.scrollViewContent);

        pagerArtAndInfo = view.findViewById(R.id.pagerArtAndInfo);
        artAndInfoPagerAdapter = new ArtAndInfoPagerAdapter(requireContext(), pagerArtAndInfo);
        pagerArtAndInfo.setAdapter(artAndInfoPagerAdapter);

        /* A hack to make horizontal ViewPager play nice with vertical ScrollView
         * Credits to https://stackoverflow.com/a/16224484/1741638
         */
        pagerArtAndInfo.setOnTouchListener(new View.OnTouchListener() {
            private static final int DRAG_THRESHOLD = 30;
            private int downX;
            private int downY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = (int) event.getRawX();
                        downY = (int) event.getRawY();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        int distanceX = Math.abs((int) event.getRawX() - downX);
                        int distanceY = Math.abs((int) event.getRawY() - downY);

                        if (distanceX > distanceY && distanceX > DRAG_THRESHOLD) {
                            pagerArtAndInfo.getParent().requestDisallowInterceptTouchEvent(true);
                            scrollViewContent.getParent().requestDisallowInterceptTouchEvent(false);
                            if (touchInterceptListener != null) {
                                touchInterceptListener.requestDisallowInterceptTouchEvent(true);
                            }
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        scrollViewContent.getParent().requestDisallowInterceptTouchEvent(false);
                        pagerArtAndInfo.getParent().requestDisallowInterceptTouchEvent(false);
                        if (touchInterceptListener != null) {
                            touchInterceptListener.requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                }
                return false;
            }
        });

        // textViewGeneralInfo = view.findViewById(R.id.textViewGeneralInfo);
        textViewTotalPlayTime = view.findViewById(R.id.textViewTotalPlayTime);
        textViewPlayStatusLabel = view.findViewById(R.id.textViewPlayStatusLabel);
        textViewCurrentPlayTime = view.findViewById(R.id.textViewCurrentPlayTime);
        textViewNetworkUsageInfo = view.findViewById(R.id.textViewNetworkUsageInfo);
        textViewTimeCached = view.findViewById(R.id.textViewTimeCached);

        textViewHeaderStationName = view.findViewById(R.id.textViewHeaderStationName);
        textViewTrackTitle = view.findViewById(R.id.textViewTrackTitle);
        textViewStationSubName = view.findViewById(R.id.textViewStationSubName);

        layoutHistoryOverlay = view.findViewById(R.id.layoutHistoryOverlay);
        tabLayoutHistory = view.findViewById(R.id.tabLayoutHistory);
        
        textViewDashboardStationName = view.findViewById(R.id.textViewDashboardStationName);
        imageViewDashboardLogo = view.findViewById(R.id.imageViewDashboardLogo);
        textViewDashboardTags = view.findViewById(R.id.textViewDashboardTags);
        imageViewDashboardFlag = view.findViewById(R.id.imageViewDashboardFlag);
        textViewDashboardQuality = view.findViewById(R.id.textViewDashboardQuality);
        
        btnDashboardStop = view.findViewById(R.id.buttonDashboardStop);
        btnDashboardVisitWebsite = view.findViewById(R.id.buttonDashboardVisitWebsite);
        btnDashboardCopyUrl = view.findViewById(R.id.buttonDashboardCopyUrl);
        btnCloseDashboard = view.findViewById(R.id.buttonCloseDashboard);

        viewDashboardTags = view.findViewById(R.id.viewDashboardTags);
        textViewDashboardCoverSource = view.findViewById(R.id.textViewDashboardCoverSource);

        chipShowAll = view.findViewById(R.id.chipShowAll);
        chipOnlyRecordings = view.findViewById(R.id.chipOnlyRecordings);
        
        if (chipShowAll == null) Log.e(TAG, "chipShowAll is NULL");
        if (chipOnlyRecordings == null) Log.e(TAG, "chipOnlyRecordings is NULL");

        playerBackgroundBlur = view.findViewById(R.id.player_background_blur);

        groupRecordings = view.findViewById(R.id.group_recording_info);
        imgRecordingIcon = view.findViewById(R.id.imgRecordingIcon);
        textViewRecordingSize = view.findViewById(R.id.textViewRecordingSize);
        textViewRecordingName = view.findViewById(R.id.textViewRecordingName);

        pagerHistoryAndRecordings = view.findViewById(R.id.pagerHistoryAndRecordings);
        historyAndRecordsPagerAdapter = new HistoryAndRecordsPagerAdapter(requireContext(), pagerHistoryAndRecordings);
        pagerHistoryAndRecordings.setAdapter(historyAndRecordsPagerAdapter);
        tabLayoutHistory.setupWithViewPager(pagerHistoryAndRecordings);

        pagerHistoryAndRecordings.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                if (chipShowAll != null && chipOnlyRecordings != null) {
                    if (position == 0) chipShowAll.setChecked(true);
                    else chipOnlyRecordings.setChecked(true);
                }
            }
        });

        btnPlay = view.findViewById(R.id.buttonPlay);
        btnPrev = view.findViewById(R.id.buttonPrev);
        btnNext = view.findViewById(R.id.buttonNext);
        btnRecord = view.findViewById(R.id.buttonRecord);
        btnFavourite = view.findViewById(R.id.buttonFavorite);

        btnCollapse = view.findViewById(R.id.buttonCollapse);
        btnSearchTrack = view.findViewById(R.id.buttonSearchTrack);
        btnVolume = view.findViewById(R.id.buttonVolume);
        btnShare = view.findViewById(R.id.buttonShare);
        btnShowHistory = view.findViewById(R.id.buttonShowHistory);

        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top;
            int bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;

            view.setPadding(0, top, 0, 0);
            view.findViewById(R.id.bottom_actions).setPadding(0, 0, 0, bottom);
            
            if (layoutHistoryOverlay != null) {
                layoutHistoryOverlay.setPadding(0, top, 0, 0);
            }

            return insets;
        });

        if (historyAndRecordsPagerAdapter != null && historyAndRecordsPagerAdapter.recyclerViewSongHistory != null) {
            historyAndRecordsPagerAdapter.recyclerViewSongHistory.setAdapter(trackHistoryAdapter);

            LinearLayoutManager llmHistory = new LinearLayoutManager(getContext());
            llmHistory.setOrientation(RecyclerView.VERTICAL);
            historyAndRecordsPagerAdapter.recyclerViewSongHistory.setLayoutManager(llmHistory);

            DividerItemDecoration dividerItemDecoration = new DividerItemDecoration(historyAndRecordsPagerAdapter.recyclerViewSongHistory.getContext(), llmHistory.getOrientation());
            historyAndRecordsPagerAdapter.recyclerViewSongHistory.addItemDecoration(dividerItemDecoration);
        }

        trackHistoryViewModel = new ViewModelProvider(this).get(TrackHistoryViewModel.class);
        trackHistoryViewModel.getAllHistoryPaged().observe(getViewLifecycleOwner(), songHistoryEntries -> trackHistoryAdapter.submitList(songHistoryEntries));

        recordingsAdapter = new RecordingsAdapter(requireContext(), recordingsManager);
        recordingsAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            public void onItemRangeInserted(int positionStart, int itemCount) {
                if (historyAndRecordsPagerAdapter == null || historyAndRecordsPagerAdapter.recyclerViewRecordings == null) return;
                final LinearLayoutManager lm = (LinearLayoutManager) historyAndRecordsPagerAdapter.recyclerViewRecordings.getLayoutManager();
                if (lm != null && lm.findFirstVisibleItemPosition() < 2) {
                    historyAndRecordsPagerAdapter.recyclerViewRecordings.scrollToPosition(0);
                }
            }
        });

        if (historyAndRecordsPagerAdapter != null && historyAndRecordsPagerAdapter.recyclerViewRecordings != null) {
            historyAndRecordsPagerAdapter.recyclerViewRecordings.setAdapter(recordingsAdapter);

            LinearLayoutManager llmRecordings = new LinearLayoutManager(getContext());
            llmRecordings.setOrientation(RecyclerView.VERTICAL);
            historyAndRecordsPagerAdapter.recyclerViewRecordings.setLayoutManager(llmRecordings);

            DividerItemDecoration dividerItemDecoration = new DividerItemDecoration(historyAndRecordsPagerAdapter.recyclerViewRecordings.getContext(), RecyclerView.VERTICAL);
            historyAndRecordsPagerAdapter.recyclerViewRecordings.addItemDecoration(dividerItemDecoration);
        }

        // The scrollable part of the player should have the height of its parent but
        // we only can do this at the runtime.
        ViewTreeObserver viewTreeObserver = pagerHistoryAndRecordings.getViewTreeObserver();
        if (viewTreeObserver.isAlive()) {
            viewTreeObserver.addOnGlobalLayoutListener(() -> {
                ViewGroup.LayoutParams layoutParams = pagerHistoryAndRecordings.getLayoutParams();
                final int newHeight = scrollViewContent.getHeight();
                if (newHeight != layoutParams.height) {
                    layoutParams.height = newHeight;
                    pagerHistoryAndRecordings.setLayoutParams(layoutParams);
                }
            });
        }

        return view;
    }

    public void init() {
        if (!initialized) {
            fullUpdate();
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (btnPlay != null) {
            btnPlay.setOnClickListener(v -> {
                if (PlayerServiceUtil.isPlaying()) {
                    if (PlayerServiceUtil.isRecording()) {
                        PlayerServiceUtil.stopRecording();
                        updateRunningRecording();
                    }
                    PlayerServiceUtil.pause(PauseReason.USER);
                } else {
                    playLastFromHistory();
                }
            });
        }

        if (btnPrev != null) btnPrev.setOnClickListener(v -> PlayerServiceUtil.skipToPrevious());
        if (btnNext != null) btnNext.setOnClickListener(v -> PlayerServiceUtil.skipToNext());

        if (btnCollapse != null) {
            btnCollapse.setOnClickListener(v -> {
                if (getActivity() instanceof ActivityMain) {
                    ((ActivityMain) getActivity()).toggleBottomSheetState();
                }
            });
        }

        if (btnShare != null) {
            btnShare.setOnClickListener(v -> {
                DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
                if (station != null) {
                    StationActions.share(requireContext(), station);
                }
            });
        }

        if (btnVolume != null) {
            btnVolume.setOnClickListener(v -> {
                // Open system volume settings or show a slider
                android.media.AudioManager audioManager = (android.media.AudioManager) requireContext().getSystemService(Context.AUDIO_SERVICE);
                audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_SAME, android.media.AudioManager.FLAG_SHOW_UI);
            });
        }

        if (btnSearchTrack != null) {
            btnSearchTrack.setOnClickListener(v -> {
                final StreamLiveInfo liveInfo = PlayerServiceUtil.getMetadataLive();
                if (!liveInfo.hasArtistAndTrack()) {
                    Toast.makeText(requireContext(), R.string.now_playing_all_unknown, Toast.LENGTH_SHORT).show();
                    return;
                }

                final String query = liveInfo.getArtist() + " - " + liveInfo.getTrack();
                
                net.programmierecke.radiodroid2.views.ItemListDialog.create(requireActivity(), new int[]{
                        R.string.action_search_spotify, R.string.action_search_youtube
                }, resourceId -> {
                    String url = null;
                    if (resourceId == R.string.action_search_spotify) {
                        url = "https://open.spotify.com/search/" + Uri.encode(query);
                    } else if (resourceId == R.string.action_search_youtube) {
                        url = "https://www.youtube.com/results?search_query=" + Uri.encode(query);
                    }

                    if (url != null) {
                        try {
                            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                            startActivity(intent);
                        } catch (Exception e) {
                            Toast.makeText(requireContext(), R.string.notify_open_link_failure, Toast.LENGTH_SHORT).show();
                        }
                    }
                }).show();
            });
        }

        if (btnShowHistory != null) {
            btnShowHistory.setOnClickListener(v -> {
                if (layoutHistoryOverlay != null) {
                    if (layoutHistoryOverlay.getVisibility() == View.VISIBLE) {
                        layoutHistoryOverlay.setVisibility(View.GONE);
                    } else {
                        layoutHistoryOverlay.setVisibility(View.VISIBLE);
                        updateStationDashboard();
                    }
                }
            });
        }

        if (btnCloseDashboard != null) {
            btnCloseDashboard.setOnClickListener(v -> closeHistory());
            btnCloseDashboard.setContentDescription(getString(R.string.label_button_cancel)); // Using existing "Cancel" string as fallback for "Back"
        }

        if (btnDashboardStop != null) {
            btnDashboardStop.setOnClickListener(v -> {
                if (PlayerServiceUtil.isPlaying()) {
                    PlayerServiceUtil.stop();
                }
            });
        }

        if (btnDashboardVisitWebsite != null) {
            btnDashboardVisitWebsite.setOnClickListener(v -> {
                DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
                if (station != null) StationActions.openStationHomeUrl(requireActivity(), station);
            });
        }

        if (btnDashboardCopyUrl != null) {
            btnDashboardCopyUrl.setOnClickListener(v -> {
                DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
                if (station != null) StationActions.retrieveAndCopyStreamUrlToClipboard(requireContext(), station);
            });
        }

        View chipAll = view.findViewById(R.id.chipShowAll);
        if (chipAll != null) {
            chipAll.setOnClickListener(v -> {
                if (pagerHistoryAndRecordings != null) pagerHistoryAndRecordings.setCurrentItem(0, true);
            });
        }

        View chipRec = view.findViewById(R.id.chipOnlyRecordings);
        if (chipRec != null) {
            chipRec.setOnClickListener(v -> {
                if (pagerHistoryAndRecordings != null) pagerHistoryAndRecordings.setCurrentItem(1, true);
            });
        }

        if (btnRecord != null) {
            btnRecord.setOnClickListener(v -> {
                if (PlayerServiceUtil.isPlaying()) {
                    if (PlayerServiceUtil.isRecording()) {
                        PlayerServiceUtil.stopRecording();
                    } else {
                        if (Utils.verifyStoragePermissions(FragmentPlayerFull.this, PERM_REQ_STORAGE_RECORD)) {
                            PlayerServiceUtil.startRecording();
                        }
                    }

                    updateRunningRecording();

                    if (pagerHistoryAndRecordings != null) pagerHistoryAndRecordings.setCurrentItem(1, true);
                }
            });
        }

        if (btnFavourite != null) {
            btnFavourite.setOnClickListener(v -> {
                DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());

                if (station == null) {
                    return;
                }

                if (favouriteManager.has(station.StationUuid)) {
                    StationActions.removeFromFavourites(requireContext(), null, null, station);
                } else {
                    StationActions.markAsFavourite(requireContext(), station);
                }
            });
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);

        if (hidden) {
            stopUpdating();
        } else {
            startUpdating();
        }

        if (touchInterceptListener != null) {
            touchInterceptListener.requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        startUpdating();
    }

    @Override
    public void onPause() {
        super.onPause();
        stopUpdating();
    }

    public void setTouchInterceptListener(TouchInterceptListener touchInterceptListener) {
        this.touchInterceptListener = touchInterceptListener;
    }

    private void startUpdating() {
        
        // Temporarily remove visibility check to ensure broadcast receiver is registered
        // if (!isVisible()) {
        //     Log.d("FragmentPlayerFull", "Fragment not visible, returning early");
        //     return;
        // }

        fullUpdate();

        refreshHandler.executePeriodically(timedUpdateTask, TIMED_UPDATE_INTERVAL);

        IntentFilter filter = new IntentFilter();

        filter.addAction(PlayerService.PLAYER_SERVICE_TIMER_UPDATE);
        filter.addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE);
        filter.addAction(PlayerService.PLAYER_SERVICE_META_UPDATE);

        
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(updateUIReceiver, filter);
        

        recordingsManager.getSavedRecordingsObservable().addObserver(recordingsObserver);

        favouriteManager.addObserver(favouritesObserver);
    }

    private void stopUpdating() {
        if (getView() == null) {
            return;
        }

        refreshHandler.cancel();

        if (trackMetadataCallback != null) {
            trackMetadataCallback.cancel();
        }

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver);

        recordingsManager.getSavedRecordingsObservable().deleteObserver(recordingsObserver);

        favouriteManager.deleteObserver(favouritesObserver);
    }

    public boolean isHistoryVisible() {
        return layoutHistoryOverlay != null && layoutHistoryOverlay.getVisibility() == View.VISIBLE;
    }

    public void closeHistory() {
        if (layoutHistoryOverlay != null) {
            layoutHistoryOverlay.setVisibility(View.GONE);
        }
    }

    public void resetScroll() {
        if (scrollViewContent != null) {
            scrollViewContent.scrollTo(0, 0);
        }
        if (historyAndRecordsPagerAdapter != null) {
            if (historyAndRecordsPagerAdapter.recyclerViewSongHistory != null) {
                historyAndRecordsPagerAdapter.recyclerViewSongHistory.scrollToPosition(0);
            }
            if (historyAndRecordsPagerAdapter.recyclerViewRecordings != null) {
                historyAndRecordsPagerAdapter.recyclerViewRecordings.scrollToPosition(0);
            }
        }
    }

    public boolean isScrolled() {
        return scrollViewContent.getScrollY() > 0;
    }

    private void playLastFromHistory() {
        RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        DataRadioStation station = PlayerServiceUtil.getCurrentStation();

        if (station == null) {
            HistoryManager historyManager = radioDroidApp.getHistoryManager();
            station = historyManager.getFirst();
        }

        if (station != null) {
            Utils.showPlaySelection(radioDroidApp, station, getActivity().getSupportFragmentManager());
        }
    }

    private void fullUpdate() {
        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());

        if (station != null) {
            final StreamLiveInfo liveInfoFromService = PlayerServiceUtil.getMetadataLive();
            StreamLiveInfo liveInfo = liveInfoFromService;
            
            boolean isPlaying = PlayerServiceUtil.isPlaying();
            
            if (!isPlaying || !liveInfo.hasArtistAndTrack()) {
                MetadataPreviewManager previewManager = ((RadioDroidApp) requireActivity().getApplication()).getMetadataPreviewManager();
                StreamLiveInfo previewInfo = previewManager.getCachedMetadata(station.StationUuid);
                if (previewInfo != null) {
                    liveInfo = previewInfo;
                } else if (!isPlaying) {
                    previewManager.fetchMetadata(station, new MetadataPreviewManager.PreviewCallback() {
                        @Override
                        public void onMetadataReceived(@NonNull StreamLiveInfo info) {
                            if (isAdded() && !PlayerServiceUtil.isPlaying()) {
                                fullUpdate();
                            }
                        }

                        @Override
                        public void onFailure() {}
                    });
                }
            }

            String streamTitle = liveInfo.getTitle();
            
            // 使用解析后的艺术家和歌曲信息，而不是原始标题
            String displayText = "";
            String displayTextForAccessibility = "";
            
            // 获取本地化的艺术家和歌曲名
            String artistDisplay = liveInfo.getArtist();
            String trackDisplay = liveInfo.getTrack();
            
            // 如果是英文的Unknown值或中文的"未知"，替换为本地化的Unknown
            if ("Unknown Artist".equals(artistDisplay) || "未知".equals(artistDisplay)) {
                artistDisplay = getString(R.string.unknown_artist);
            }
            if ("Unknown Track".equals(trackDisplay) || "未知".equals(trackDisplay)) {
                trackDisplay = getString(R.string.unknown_track);
            }
            
            if (liveInfo.hasArtistAndTrack()) {
                displayText = artistDisplay + " - " + trackDisplay;
                textViewTrackTitle.setText(trackDisplay);
                textViewStationSubName.setText(artistDisplay);
                // 为无障碍服务提供更详细的信息
                displayTextForAccessibility = getString(R.string.now_playing_accessibility, trackDisplay, artistDisplay);
                
                // 如果艺术家或歌曲名包含"未知"信息，提供更友好的提示
                if (("Unknown Artist".equals(liveInfo.getArtist()) || "未知".equals(liveInfo.getArtist())) && 
                    !("Unknown Track".equals(liveInfo.getTrack()) || "未知".equals(liveInfo.getTrack()))) {
                    displayTextForAccessibility = getString(R.string.now_playing_artist_unknown, trackDisplay);
                } else if (!("Unknown Artist".equals(liveInfo.getArtist()) || "未知".equals(liveInfo.getArtist())) && 
                           ("Unknown Track".equals(liveInfo.getTrack()) || "未知".equals(liveInfo.getTrack()))) {
                    displayTextForAccessibility = getString(R.string.now_playing_track_unknown, artistDisplay);
                } else if (("Unknown Artist".equals(liveInfo.getArtist()) || "未知".equals(liveInfo.getArtist())) && 
                           ("Unknown Track".equals(liveInfo.getTrack()) || "未知".equals(liveInfo.getTrack()))) {
                    displayTextForAccessibility = getString(R.string.now_playing_all_unknown);
                }
            } else if (!TextUtils.isEmpty(streamTitle)) {
                displayText = streamTitle;
                textViewTrackTitle.setText(streamTitle);
                textViewStationSubName.setText("");
                displayTextForAccessibility = getString(R.string.now_playing_stream, streamTitle);
            }

            if (!TextUtils.isEmpty(displayText)) {
                // textViewGeneralInfo.setText(displayText);
                // 设置无障碍内容描述
                // textViewGeneralInfo.setContentDescription(displayTextForAccessibility);
            } else {
                textViewTrackTitle.setText(station.Name);
                textViewStationSubName.setText("");
                // textViewGeneralInfo.setText(station.Name);
                // 设置无障碍内容描述
                // textViewGeneralInfo.setContentDescription(getString(R.string.content_desc_listening_station, station.Name));
            }

            textViewHeaderStationName.setText(station.Name);

            Drawable flag = CountryFlagsLoader.getInstance().getFlag(requireContext(), station.CountryCode);
            if (flag != null) {
                float k = flag.getMinimumWidth() / (float) flag.getMinimumHeight();
                float viewHeight = artAndInfoPagerAdapter.textViewStationDescription.getTextSize();
                flag.setBounds(0, 0, (int) (k * viewHeight), (int) viewHeight);
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            artAndInfoPagerAdapter.textViewStationDescription.setCompoundDrawablesRelative(flag, null, null, null);
        } else {
            artAndInfoPagerAdapter.textViewStationDescription.setCompoundDrawables(flag, null, null, null);
        }

            // TODO: add votes/clicks/trend

            artAndInfoPagerAdapter.textViewStationDescription.setText(station.getLongDetails(requireContext()));

            String[] tags = station.TagsAll.split(",");
            artAndInfoPagerAdapter.viewTags.setTags(Arrays.asList(tags));
            //artAndInfoPagerAdapter.viewTags.setTagSelectionCallback(tagSelectionCallback);

            if (artAndInfoPagerAdapter.imageViewStationLogoSmall != null) {
                if (station.hasIcon()) {
                    PlayerServiceUtil.getStationIcon(artAndInfoPagerAdapter.imageViewStationLogoSmall, station.IconUrl, station.HomePageUrl, station.StationUuid);
                } else if (!TextUtils.isEmpty(station.HomePageUrl)) {
                    PlayerServiceUtil.getStationIcon(artAndInfoPagerAdapter.imageViewStationLogoSmall, null, station.HomePageUrl, station.StationUuid);
                } else {
                    artAndInfoPagerAdapter.imageViewStationLogoSmall.setImageResource(R.drawable.ic_launcher);
                }
            }
        }

        updateAlbumArt();
        updateRecordings();
        
        if (isHistoryVisible()) {
            updateStationDashboard();
        }
        
        // Directly update play buttons
        
        if (PlayerServiceUtil.isPlaying()) {
            btnPlay.setImageResource(R.drawable.ic_stop_circle);
            btnPlay.setContentDescription(getResources().getString(R.string.detail_stop));
        } else {
            btnPlay.setImageResource(R.drawable.ic_play_circle);
            btnPlay.setContentDescription(getResources().getString(R.string.detail_play));
        }
        
        updateRecordButton(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
        updateFavouriteButton();

        timedUpdateTask.run();

        initialized = true;
    }

    private void updateStationDashboard() {
        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
        if (station == null) return;

        if (textViewDashboardStationName != null) textViewDashboardStationName.setText(station.Name);
        if (textViewDashboardTags != null) textViewDashboardTags.setText(station.TagsAll != null ? station.TagsAll.replace(",", ", ") : "");
        
        if (imageViewDashboardLogo != null) {
            loadStationIconWithFallback(imageViewDashboardLogo, station.IconUrl, station.HomePageUrl, station.StationUuid);
        }

        if (imageViewDashboardFlag != null) {
            Drawable flag = net.programmierecke.radiodroid2.CountryFlagsLoader.getInstance().getFlag(requireActivity(), station.CountryCode);
            imageViewDashboardFlag.setImageDrawable(flag);
        }

        if (textViewDashboardQuality != null) {
            String quality = "";
            if (station.Bitrate > 0) quality += station.Bitrate + " kbps ";
            if (station.Codec != null) quality += station.Codec;
            textViewDashboardQuality.setText(quality.trim());
            textViewDashboardQuality.setVisibility(quality.trim().isEmpty() ? View.GONE : View.VISIBLE);
        }

        if (viewDashboardTags != null && station.TagsAll != null) {
            String[] tags = station.TagsAll.split(",");
            viewDashboardTags.setTags(Arrays.asList(tags));
        }

        if (textViewDashboardCoverSource != null) {
            if (lastTrackMetadata != null && !TextUtils.isEmpty(lastTrackMetadata.getSource())) {
                textViewDashboardCoverSource.setText(getString(R.string.label_cover_source, lastTrackMetadata.getSource()));
                textViewDashboardCoverSource.setVisibility(View.VISIBLE);
            } else {
                textViewDashboardCoverSource.setVisibility(View.GONE);
            }
        }
        
        updateFavouriteButton();
    }

    private void updatePlaybackButtons(boolean playing, boolean recording) {
        updatePlayButton(playing);
        updateRecordButton(playing, recording);
    }

    private void updatePlayButton(boolean playing) {
        if (playing) {
            btnPlay.setImageResource(R.drawable.ic_stop_circle);
            btnPlay.setContentDescription(getResources().getString(R.string.detail_stop));
        } else {
            btnPlay.setImageResource(R.drawable.ic_play_circle);
            btnPlay.setContentDescription(getResources().getString(R.string.detail_play));
        }
    }

    private void updateRecordButton(boolean playing, boolean recording) {
        btnRecord.setEnabled(playing);

        if (recording) {
            btnRecord.setImageResource(R.drawable.ic_start_recording_custom);
            btnRecord.setContentDescription(getResources().getString(R.string.detail_stop));
            btnRecord.setColorFilter(Color.RED);
        } else {
            btnRecord.setImageResource(R.drawable.ic_start_recording_custom);
            btnRecord.clearColorFilter();

            if (!storagePermissionsDenied) {
                btnRecord.setContentDescription(getResources().getString(R.string.image_button_record));
            } else {
                btnRecord.setContentDescription(getResources().getString(R.string.image_button_record_request_permission));
            }
        }
    }

    private void updateRecordings() {
        recordingsAdapter.setRecordings(recordingsManager.getSavedRecordings());
        updateRunningRecording();
    }

    private void updateRunningRecording() {
        if (PlayerServiceUtil.isRecording()) {
            final Map<Recordable, RunningRecordingInfo> runningRecordings = recordingsManager.getRunningRecordings();
            final RunningRecordingInfo recordingInfo = runningRecordings.entrySet().iterator().next().getValue();

            groupRecordings.setVisibility(View.VISIBLE);
            imgRecordingIcon.startAnimation(AnimationUtils.loadAnimation(getContext(), R.anim.blink_recording));
            textViewRecordingSize.setText(Utils.getReadableBytes(recordingInfo.getBytesWritten()));
            textViewRecordingName.setText(recordingInfo.getFileName());
        } else {
            groupRecordings.setVisibility(View.GONE);
            imgRecordingIcon.clearAnimation();
        }
    }

    private void updateAlbumArt() {
        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());
        if (station == null) {
            return;
        }

        final StreamLiveInfo liveInfoFromService = PlayerServiceUtil.getMetadataLive();
        StreamLiveInfo liveInfoTemp = liveInfoFromService;
        
        if (!PlayerServiceUtil.isPlaying() || !liveInfoTemp.hasArtistAndTrack()) {
            MetadataPreviewManager previewManager = ((RadioDroidApp) requireActivity().getApplication()).getMetadataPreviewManager();
            StreamLiveInfo previewInfo = previewManager.getCachedMetadata(station.StationUuid);
            if (previewInfo != null) {
                liveInfoTemp = previewInfo;
            }
        }
        final StreamLiveInfo liveInfo = liveInfoTemp;

        if (lastLiveInfoForTrackMetadata != null &&
                TextUtils.equals(lastLiveInfoForTrackMetadata.getArtist(), liveInfo.getArtist()) &&
                TextUtils.equals(lastLiveInfoForTrackMetadata.getTrack(), liveInfo.getTrack()) &&
                !TrackMetadataCallback.FailureType.RECOVERABLE.equals(trackMetadataLastFailureType)) {
            return;
        }

        final RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
        SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp);
        final String lastFmApiKeyRaw = sharedPref.getString("last_fm_api_key", "");
        final String LastFMApiKey = TextUtils.isEmpty(lastFmApiKeyRaw) ? DEFAULT_LAST_FM_API_KEY : lastFmApiKeyRaw;
        final String albumArtSource = sharedPref.getString("settings_album_art_source", "both");

        if (TextUtils.isEmpty(liveInfo.getArtist()) || TextUtils.isEmpty(liveInfo.getTrack())) {
            if (station.hasIcon()) {
                loadStationIconWithFallback(artAndInfoPagerAdapter.imageViewArt, station.IconUrl, station.HomePageUrl, station.StationUuid);
            } else if (!TextUtils.isEmpty(station.HomePageUrl)) {
                loadStationIconWithFallback(artAndInfoPagerAdapter.imageViewArt, null, station.HomePageUrl, station.StationUuid);
            } else {
                artAndInfoPagerAdapter.imageViewArt.setImageResource(R.drawable.ic_launcher);
            }
            return;
        }

        trackMetadataLastFailureType = null;
        lastLiveInfoForTrackMetadata = liveInfo;

        if (artAndInfoPagerAdapter != null && artAndInfoPagerAdapter.textViewCoverSource != null) {
            String searchSourceMsg = "Searching for album art...";
            if ("lastfm".equals(albumArtSource)) {
                searchSourceMsg = "Searching for album art (Last.fm)...";
            } else if ("musicbrainz".equals(albumArtSource)) {
                searchSourceMsg = "Searching for album art (MusicBrainz)...";
            } else {
                searchSourceMsg = "Searching for album art (Last.fm & MusicBrainz)...";
            }
            artAndInfoPagerAdapter.textViewCoverSource.setText(searchSourceMsg);
            artAndInfoPagerAdapter.textViewCoverSource.setVisibility(View.VISIBLE);
        }

        if (trackMetadataCallback != null) {
            trackMetadataCallback.cancel();
        }

        TrackMetadataSearcher trackMetadataSearcher = radioDroidApp.getTrackMetadataSearcher();

        final WeakReference<FragmentPlayerFull> fragmentWeakReference = new WeakReference<>(this);
        trackHistoryRepository.getLastInsertedHistoryItem((trackHistoryEntry, dao) -> {
            if (trackHistoryEntry == null) {
                Log.e(TAG, "trackHistoryEntry is null in updateAlbumArt which should not happen.");
                return;
            }

            if (!TextUtils.isEmpty(trackHistoryEntry.artUrl) && TextUtils.equals(trackHistoryEntry.title, liveInfo.getTitle())) {
                return;
            }

            FragmentPlayerFull fragment = fragmentWeakReference.get();
            if (fragment != null) {
                fragment.requireActivity().runOnUiThread(() -> {
                    if (fragment.isResumed()) {
                        if (!TextUtils.equals(trackHistoryEntry.title, liveInfo.getTitle())) {
                            // Race condition: DB not updated yet. Retry in 500ms.
                            fragment.getView().postDelayed(fragment::updateAlbumArt, 500);
                            return;
                        }
                        fragment.trackMetadataCallback = new PlayerTrackMetadataCallback(fragmentWeakReference, trackHistoryEntry);
                        trackMetadataSearcher.fetchTrackMetadata(albumArtSource, LastFMApiKey, liveInfo.getArtist(), liveInfo.getTrack(), fragment.trackMetadataCallback);
                    }
                });
            }
        });
    }

    private void updateFavouriteButton() {
        DataRadioStation station = Utils.getCurrentOrLastStation(requireContext());

        if (station != null && favouriteManager.has(station.StationUuid)) {
            btnFavourite.setImageResource(R.drawable.ic_star_filled_m3);
            btnFavourite.setContentDescription(getString(R.string.detail_unstar));
        } else {
            btnFavourite.setImageResource(R.drawable.ic_star_outline_m3);
            btnFavourite.setContentDescription(getString(R.string.detail_star));
        }
    }

    private class FavouritesObserver implements java.util.Observer {
        @Override
        @SuppressWarnings("deprecation")
        public void update(java.util.Observable o, Object arg) {
            updateFavouriteButton();
        }
    }

    private static class PlayerTrackMetadataCallback implements TrackMetadataCallback {
        private boolean canceled = false;
        private WeakReference<FragmentPlayerFull> fragmentWeakReference;
        private TrackHistoryEntry trackHistoryEntry;

        private PlayerTrackMetadataCallback(@NonNull WeakReference<FragmentPlayerFull> fragmentWeakReference, TrackHistoryEntry trackHistoryEntry) {
            this.fragmentWeakReference = fragmentWeakReference;
            this.trackHistoryEntry = trackHistoryEntry;
        }

        public void cancel() {
            canceled = true;
        }

        @Override
        public void onFailure(@NonNull FailureType failureType) {
            FragmentPlayerFull fragment = fragmentWeakReference.get();
            if (fragment != null) {
                fragment.requireActivity().runOnUiThread(() -> {
                    if (canceled) {
                        return;
                    }

                    fragment.trackMetadataLastFailureType = failureType;
                    fragment.lastTrackMetadata = null;

                    if (fragment.artAndInfoPagerAdapter != null && fragment.artAndInfoPagerAdapter.textViewCoverSource != null) {
                        fragment.artAndInfoPagerAdapter.textViewCoverSource.setText("Album art not found. Reason: " + failureType.name());
                        fragment.artAndInfoPagerAdapter.textViewCoverSource.setVisibility(View.VISIBLE);
                    }

                    DataRadioStation station = Utils.getCurrentOrLastStation(fragment.requireContext());

                    if (station != null && station.hasIcon()) {
                        fragment.loadStationIconWithFallback(fragment.artAndInfoPagerAdapter.imageViewArt, station.IconUrl, station.HomePageUrl, station.StationUuid);
                    } else if (station != null && !TextUtils.isEmpty(station.HomePageUrl)) {
                        fragment.loadStationIconWithFallback(fragment.artAndInfoPagerAdapter.imageViewArt, null, station.HomePageUrl, station.StationUuid);
                    } else {
                        fragment.artAndInfoPagerAdapter.imageViewArt.setImageResource(R.drawable.ic_launcher);
                    }

                    fragment.trackMetadataCallback = null;
                });
            }
        }

        @Override
        public void onSuccess(@NonNull final TrackMetadata trackMetadata) {
            FragmentPlayerFull fragment = fragmentWeakReference.get();
            if (fragment != null) {
                fragment.requireActivity().runOnUiThread(() -> {
                    if (canceled) {
                        return;
                    }

                    fragment.lastTrackMetadata = trackMetadata;

                    final List<TrackMetadata.AlbumArt> albumArts = trackMetadata.getAlbumArts();
                    if (fragment.artAndInfoPagerAdapter != null && fragment.artAndInfoPagerAdapter.textViewCoverSource != null) {
                        String source = !TextUtils.isEmpty(trackMetadata.getSource()) ? trackMetadata.getSource() : "Unknown";
                        String msg = fragment.getString(R.string.label_cover_source, source);
                        if (albumArts.isEmpty()) {
                            msg += " (but no image URL returned)";
                        }
                        fragment.artAndInfoPagerAdapter.textViewCoverSource.setText(msg);
                        fragment.artAndInfoPagerAdapter.textViewCoverSource.setVisibility(View.VISIBLE);
                    }
                    if (!albumArts.isEmpty()) {
                        final String albumArtUrl = albumArts.get(0).url;

                        if (!TextUtils.isEmpty(albumArtUrl)) {
                            fragment.albumArtTarget = new Target() {
                                @Override
                                public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                                    if (fragment.artAndInfoPagerAdapter != null) {
                                        if (fragment.artAndInfoPagerAdapter.imageViewArt != null) {
                                            fragment.artAndInfoPagerAdapter.imageViewArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
                                            fragment.artAndInfoPagerAdapter.imageViewArt.setImageBitmap(bitmap);
                                            fragment.updateDynamicBackground(bitmap);
                                        }
                                        if (fragment.artAndInfoPagerAdapter.textViewCoverSource != null) {
                                            String source = !TextUtils.isEmpty(trackMetadata.getSource()) ? trackMetadata.getSource() : "Unknown";
                                            fragment.artAndInfoPagerAdapter.textViewCoverSource.setText("Cover source: " + source + " (Loaded successfully)");
                                        }
                                    }
                                }

                                @Override
                                public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                                    if (fragment.artAndInfoPagerAdapter != null) {
                                        if (fragment.artAndInfoPagerAdapter.imageViewArt != null) {
                                            fragment.artAndInfoPagerAdapter.imageViewArt.setImageDrawable(errorDrawable);
                                        }
                                        if (fragment.artAndInfoPagerAdapter.textViewCoverSource != null) {
                                            String source = !TextUtils.isEmpty(trackMetadata.getSource()) ? trackMetadata.getSource() : "Unknown";
                                            fragment.artAndInfoPagerAdapter.textViewCoverSource.setText("Cover source: " + source + " (Bitmap load failed: " + (e != null ? e.getMessage() : "unknown") + ")");
                                        }
                                    }
                                }

                                @Override
                                public void onPrepareLoad(Drawable placeHolderDrawable) {
                                    if (fragment.artAndInfoPagerAdapter != null) {
                                        if (fragment.artAndInfoPagerAdapter.imageViewArt != null) {
                                            fragment.artAndInfoPagerAdapter.imageViewArt.setImageDrawable(placeHolderDrawable);
                                        }
                                        if (fragment.artAndInfoPagerAdapter.textViewCoverSource != null) {
                                            String source = !TextUtils.isEmpty(trackMetadata.getSource()) ? trackMetadata.getSource() : "Unknown";
                                            fragment.artAndInfoPagerAdapter.textViewCoverSource.setText("Cover source: " + source + " (Downloading bitmap...)");
                                        }
                                    }
                                }
                            };
                            if (!TextUtils.isEmpty(albumArtUrl) && !albumArtUrl.trim().isEmpty()) {
                                try {
                                    Picasso.get()
                                            .load(albumArtUrl)
                                            .into(fragment.albumArtTarget);
                                } catch (Exception e) {
                                    Log.e("FragmentPlayerFull", "Picasso failed to load album art: " + albumArtUrl, e);
                                }
                            }

                            if (!java.util.Objects.equals(albumArtUrl, trackHistoryEntry.stationIconUrl)) {
                                fragment.trackHistoryRepository.setTrackArtUrl(trackHistoryEntry.uid, albumArtUrl);
                            }

                            fragment.trackMetadataCallback = null;

                            return;
                        }
                    }

                    onFailure(FailureType.UNRECOVERABLE);
                });
            }
        }
    }

    private class ArtAndInfoPagerAdapter extends PagerAdapter {
        private ViewGroup layoutAlbumArt;
        private ViewGroup layoutStationInfo;

        private String[] titles;

        ImageView imageViewArt;
        ImageView imageViewStationLogoSmall;
        TextView textViewStationDescription;
        TextView textViewCoverSource;
        TagsView viewTags;

        ArtAndInfoPagerAdapter(@NonNull Context context, @NonNull ViewGroup parent) {
            LayoutInflater inflater = LayoutInflater.from(context);

            layoutAlbumArt = (ViewGroup) inflater.inflate(R.layout.page_player_album_art, parent, false);
            layoutStationInfo = (ViewGroup) inflater.inflate(R.layout.page_player_station_info, parent, false);

            titles = new String[]{getResources().getString(R.string.tab_player_art), getResources().getString(R.string.tab_player_info)};

            imageViewArt = layoutAlbumArt.findViewById(R.id.imageViewArt);
            imageViewStationLogoSmall = layoutAlbumArt.findViewById(R.id.imageViewStationLogoSmall);

            textViewStationDescription = layoutStationInfo.findViewById(R.id.textViewStationDescription);
            textViewCoverSource = layoutStationInfo.findViewById(R.id.textViewCoverSource);
            viewTags = layoutStationInfo.findViewById(R.id.viewTags);
        }

        @NonNull
        @Override
        public Object instantiateItem(@NonNull ViewGroup collection, int position) {
            if (position == 0) {
                collection.addView(layoutAlbumArt);
                return layoutAlbumArt;
            } else {
                collection.addView(layoutStationInfo);
                return layoutStationInfo;
            }
        }

        @Override
        public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object view) {
            container.removeView((View) view);
        }

        @Override
        public int getCount() {
            return 2;
        }

        @Override
        public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
            return view == object;
        }

        @Nullable
        @Override
        public CharSequence getPageTitle(int position) {
            return titles[position];
        }
    }

    private class HistoryAndRecordsPagerAdapter extends PagerAdapter {
        private ViewGroup layoutSongHistory;
        private ViewGroup layoutRecordings;

        private String[] titles;

        RecyclerView recyclerViewSongHistory;
        RecyclerView recyclerViewRecordings;

        HistoryAndRecordsPagerAdapter(@NonNull Context context, @NonNull ViewGroup parent) {
            LayoutInflater inflater = LayoutInflater.from(context);

            layoutSongHistory = (ViewGroup) inflater.inflate(R.layout.page_player_history, parent, false);
            layoutRecordings = (ViewGroup) inflater.inflate(R.layout.page_player_recordings, parent, false);

            titles = new String[]{getResources().getString(R.string.tab_player_history), getResources().getString(R.string.tab_player_recordings)};

            recyclerViewSongHistory = layoutSongHistory.findViewById(R.id.recyclerViewSongHistory);
            recyclerViewRecordings = layoutRecordings.findViewById(R.id.recyclerViewRecordings);
        }

        @NonNull
        @Override
        public Object instantiateItem(@NonNull ViewGroup collection, int position) {
            View view = (position == 0) ? layoutSongHistory : layoutRecordings;
            if (view.getParent() != null) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            collection.addView(view);
            return view;
        }

        @Override
        public void destroyItem(@NonNull ViewGroup container, int position, @NonNull Object view) {
            container.removeView((View) view);
        }

        @Override
        public int getCount() {
            return 2;
        }

        @Override
        public boolean isViewFromObject(@NonNull View view, @NonNull Object object) {
            return view == object;
        }

        @Nullable
        @Override
        public CharSequence getPageTitle(int position) {
            return titles[position];
        }
    }

    private static class TimedUpdateTask extends RefreshHandler.ObjectBoundRunnable<FragmentPlayerFull> {
        TimedUpdateTask(FragmentPlayerFull obj) {
            super(obj);
        }

        @Override
        protected void run(FragmentPlayerFull fragmentPlayerFull) {
            final ShoutcastInfo shoutcastInfo = PlayerServiceUtil.getShoutcastInfo();

            if (PlayerServiceUtil.isPlaying()) {
                final boolean recording = PlayerServiceUtil.isRecording();
                final int redColor = Color.RED;
                final int defaultStatusColor = Color.parseColor("#B0FFFFFF");
                final int defaultTimeColor = Color.parseColor("#80FFFFFF");

                if (fragmentPlayerFull.textViewPlayStatusLabel != null) {
                    fragmentPlayerFull.textViewPlayStatusLabel.setText(recording ? R.string.player_status_recording : R.string.player_status_playing);
                    fragmentPlayerFull.textViewPlayStatusLabel.setTextColor(recording ? redColor : defaultStatusColor);
                }
                fragmentPlayerFull.textViewCurrentPlayTime.setTextColor(recording ? redColor : defaultTimeColor);

                String networkUsageInfo = Utils.getReadableBytes(PlayerServiceUtil.getTransferredBytes());
                if (shoutcastInfo != null && shoutcastInfo.bitrate > 0) {
                    networkUsageInfo += " (" + shoutcastInfo.bitrate + " kbps)";
                }

                fragmentPlayerFull.textViewNetworkUsageInfo.setText(
                        fragmentPlayerFull.getString(R.string.player_network_usage, networkUsageInfo));

                final long now = System.currentTimeMillis();
                
                SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(fragmentPlayerFull.requireContext());
                String timeMode = sharedPref.getString("pref_display_time_mode", "station");
                
                long startTime;
                if (recording) {
                    startTime = PlayerServiceUtil.getRecordingStartTimeMillis();
                    Log.d("FragmentPlayerFull", "Recording active, startTime: " + startTime);
                } else if ("track".equals(timeMode)) {
                    startTime = PlayerServiceUtil.getLastTrackStartTime();
                } else {
                    startTime = PlayerServiceUtil.getLastPlayStartTime();
                }

                long deltaSeconds = startTime > 0 ? ((now - startTime) / 1000) : 0;
                deltaSeconds = Math.max(deltaSeconds, 0);
                fragmentPlayerFull.textViewCurrentPlayTime.setText(DateUtils.formatElapsedTime(deltaSeconds));

                long totalPlayTime = PlayerServiceUtil.getTotalPlayTime();
                fragmentPlayerFull.textViewTotalPlayTime.setText(
                        fragmentPlayerFull.getString(R.string.player_total_play_time, DateUtils.formatElapsedTime(totalPlayTime)));

                fragmentPlayerFull.textViewTimeCached.setText(
                        fragmentPlayerFull.getString(R.string.player_buffer_time, DateUtils.formatElapsedTime(PlayerServiceUtil.getBufferedSeconds())));

                fragmentPlayerFull.updateRecordButton(PlayerServiceUtil.isPlaying(), recording);
                if (fragmentPlayerFull.isHistoryVisible()) {
                    fragmentPlayerFull.updateStationDashboard();
                }
                fragmentPlayerFull.updateRunningRecording();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions, @NonNull int[] grantResults) {
        // If request is cancelled, the result arrays are empty.
        if (requestCode == PERM_REQ_STORAGE_RECORD) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                storagePermissionsDenied = false;
                PlayerServiceUtil.startRecording();
            } else {
                storagePermissionsDenied = true;
                Toast toast = Toast.makeText(getActivity(), getResources().getString(R.string.error_record_needs_write), Toast.LENGTH_SHORT);
                toast.show();
            }

            updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording());
            updateRecordings();
        }
    }

    private void loadStationIconWithFallback(final ImageView target, final String iconUrl, final String homePageUrl, final String stationUuid) {
        String urlToLoad = !TextUtils.isEmpty(iconUrl) ? iconUrl : homePageUrl;
        if (!TextUtils.isEmpty(urlToLoad) && !TextUtils.isEmpty(urlToLoad.trim())) {
            stationIconTarget = new Target() {
                @Override
                public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
                    target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    target.setImageBitmap(bitmap);
                    updateDynamicBackground(bitmap);
                }

                @Override
                public void onBitmapFailed(Exception e, Drawable errorDrawable) {
                    target.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    target.setImageDrawable(errorDrawable);
                }

                @Override
                public void onPrepareLoad(Drawable placeHolderDrawable) {
                    target.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    target.setImageDrawable(placeHolderDrawable);
                }
            };
            try {
                Picasso.get()
                        .load(urlToLoad)
                        .placeholder(R.drawable.ic_launcher)
                        .error(R.drawable.ic_launcher)
                        .into(stationIconTarget);
            } catch (Exception e) {
                Log.e(TAG, "Picasso failed to load station icon: " + urlToLoad, e);
                target.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                target.setImageResource(R.drawable.ic_launcher);
            }
        } else {
            target.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            target.setImageResource(R.drawable.ic_launcher);
        }
    }

    private void updateDynamicBackground(Bitmap bitmap) {
        if (getView() != null) {
            View root = getView().findViewById(R.id.player_full_root);
            if (root != null) {
                DynamicBackgroundUtils.updateBackgroundFromBitmap(root, playerBackgroundBlur, bitmap);
            }
        }
    }
}
