package net.programmierecke.radiodroid2.station;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.fragment.app.FragmentActivity;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.ItemTouchHelper;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewStub;
import android.widget.*;

import com.mikepenz.iconics.IconicsDrawable;
import com.mikepenz.iconics.IconicsSize;
import com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial;
import com.mikepenz.iconics.typeface.library.googlematerial.GoogleMaterial;
import com.mikepenz.iconics.view.IconicsImageButton;

import net.programmierecke.radiodroid2.*;
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable;
import net.programmierecke.radiodroid2.players.PlayStationTask;
import net.programmierecke.radiodroid2.players.selector.PlayerType;
import net.programmierecke.radiodroid2.utils.RecyclerItemMoveAndSwipeHelper;
import net.programmierecke.radiodroid2.service.PlayerService;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo;
import net.programmierecke.radiodroid2.station.live.metadata.MetadataPreviewManager;
import net.programmierecke.radiodroid2.ui.EqualizerActivity;
import net.programmierecke.radiodroid2.utils.RecyclerItemSwipeHelper;
import net.programmierecke.radiodroid2.utils.SwipeableViewHolder;
import net.programmierecke.radiodroid2.views.TagsView;

public class ItemAdapterStation
        extends RecyclerView.Adapter<ItemAdapterStation.StationViewHolder>
        implements RecyclerItemMoveAndSwipeHelper.MoveAndSwipeCallback<ItemAdapterStation.StationViewHolder> {

    public interface StationActionsListener {
        void onStationClick(DataRadioStation station, int pos);

        void onStationMoved(int from, int to);

        void onStationSwiped(DataRadioStation station);

        void onStationMoveFinished();
    }

    public interface FilterListener {
        void onSearchCompleted(StationsFilter.SearchStatus searchStatus);
    }

    private final String TAG = "AdapterStations";

    List<DataRadioStation> stationsList;
    List<DataRadioStation> filteredStationsList = new ArrayList<>();

    int resourceId;

    StationActionsListener stationActionsListener;
    private FilterListener filterListener;
    private boolean supportsStationRemoval = false;

    private boolean shouldLoadIcons;

    private IAdapterRefreshable refreshable;
    FragmentActivity activity;

    private BroadcastReceiver updateUIReceiver;

    private int expandedPosition = -1;
    public int playingStationPosition = -1;

    Drawable stationImagePlaceholder;

    private FavouriteManager favouriteManager;

    private RecyclerView snackbarRecyclerView;

    private StationsFilter filter;

    private TagsView.TagSelectionCallback tagSelectionCallback = new TagsView.TagSelectionCallback() {
        @Override
        public void onTagSelected(String tag) {
            Intent i = new Intent(getContext(), ActivityMain.class);
            i.putExtra(ActivityMain.EXTRA_SEARCH_TAG, tag);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        }
    };

    class StationViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener, SwipeableViewHolder {
        View viewForeground;
        LinearLayout layoutMain;
        FrameLayout frameLayout;

        ImageView imageViewIcon;
        ImageView transparentImageView;
        ImageView starredStatusIcon;
        ImageView playingOverlay;
        TextView textViewTitle;
        TextView textViewShortDescription;
        TextView textViewTags;
        com.google.android.material.button.MaterialButton buttonMore;

        View viewDetails;
        ViewStub stubDetails;
        com.mikepenz.iconics.view.IconicsImageButton buttonVisitWebsite;
        com.google.android.material.button.MaterialButton buttonBookmark;
        com.google.android.material.button.MaterialButton buttonShare;
        ImageView imageTrend;
        com.google.android.material.button.MaterialButton buttonAddAlarm;
        TagsView viewTags;
        com.google.android.material.button.MaterialButton buttonBufferSettings;
        com.google.android.material.button.MaterialButton buttonEqualizerSettings;
        com.google.android.material.button.MaterialButton buttonPlayInternalOrExternal;
        com.google.android.material.button.MaterialButton buttonRefreshIcon;

        StationViewHolder(View itemView) {
            super(itemView);

            viewForeground = itemView.findViewById(R.id.station_foreground);
            layoutMain = itemView.findViewById(R.id.layoutMain);
            frameLayout = itemView.findViewById(R.id.frameLayout);

            imageViewIcon = itemView.findViewById(R.id.imageViewIcon);
            imageTrend = itemView.findViewById(R.id.trendStatusIcon);
            transparentImageView = itemView.findViewById(R.id.transparentCircle);
            starredStatusIcon = itemView.findViewById(R.id.starredStatusIcon);
            playingOverlay = itemView.findViewById(R.id.playingOverlay);
            textViewTitle = itemView.findViewById(R.id.textViewTitle);
            textViewShortDescription = itemView.findViewById(R.id.textViewShortDescription);
            textViewTags = itemView.findViewById(R.id.textViewTags);
            buttonMore = itemView.findViewById(R.id.buttonMore);
            stubDetails = itemView.findViewById(R.id.stubDetails);

            itemView.setOnClickListener(this);
        }

        @Override
        public void onClick(View view) {
            if (stationActionsListener != null) {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    // Set the current filtered list as the queue for navigation
                    PlayerServiceUtil.setQueue(filteredStationsList, pos);
                    stationActionsListener.onStationClick(filteredStationsList.get(pos), pos);
                }
            }
        }

        @Override
        public View getForegroundView() {
            return viewForeground;
        }
    }

    public ItemAdapterStation(FragmentActivity fragmentActivity, int resourceId) {
        this.activity = fragmentActivity;
        this.resourceId = resourceId;

        stationImagePlaceholder = AppCompatResources.getDrawable(fragmentActivity, R.mipmap.ic_launcher);

        RadioDroidApp radioDroidApp = (RadioDroidApp) fragmentActivity.getApplication();
        favouriteManager = radioDroidApp.getFavouriteManager();
        IntentFilter filter = new IntentFilter();
        filter.addAction(PlayerService.PLAYER_SERVICE_META_UPDATE);
        filter.addAction(DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED);

        this.updateUIReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) {
                    return;
                }

                switch (intent.getAction()) {
                    case PlayerService.PLAYER_SERVICE_META_UPDATE:
                        highlightCurrentStation();
                        break;
                    case DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED:
                        String uuid = intent.getStringExtra(DataRadioStation.RADIO_STATION_UUID);
                        notifyChangedByStationUuid(uuid);
                        break;
                }

            }
        };

        LocalBroadcastManager.getInstance(getContext()).registerReceiver(this.updateUIReceiver, filter);
    }

    public void setStationActionsListener(StationActionsListener stationActionsListener) {
        this.stationActionsListener = stationActionsListener;
    }

    public void setFilterListener(FilterListener filterListener) {
        this.filterListener = filterListener;
    }

    public void enableItemRemoval(RecyclerView recyclerView) {
        if (!supportsStationRemoval) {
            supportsStationRemoval = true;
            this.snackbarRecyclerView = recyclerView;

            RecyclerItemSwipeHelper<StationViewHolder> swipeHelper = new RecyclerItemSwipeHelper<>(getContext(), 0, ItemTouchHelper.LEFT + ItemTouchHelper.RIGHT, this);
            new ItemTouchHelper(swipeHelper).attachToRecyclerView(recyclerView);
        }
    }

    public void enableItemMoveAndRemoval(RecyclerView recyclerView) {
        if (!supportsStationRemoval) {
            supportsStationRemoval = true;
            this.snackbarRecyclerView = recyclerView;

            RecyclerItemMoveAndSwipeHelper<StationViewHolder> swipeAndMoveHelper = new RecyclerItemMoveAndSwipeHelper<>(getContext(), ItemTouchHelper.UP | ItemTouchHelper.DOWN, ItemTouchHelper.LEFT + ItemTouchHelper.RIGHT, this);
            new ItemTouchHelper(swipeAndMoveHelper).attachToRecyclerView(recyclerView);
        }
    }

    public void updateList(FragmentStarred refreshableList, List<DataRadioStation> stationsList) {
        this.refreshable = refreshableList;
        
        // 使用DiffUtil来优化列表更新，减少不必要的刷新
        if (this.stationsList == null) {
            this.stationsList = stationsList;
            this.filteredStationsList = stationsList;
            notifyStationsChanged();
        } else {
            // 如果列表大小差异很大，直接更新
            if (Math.abs(this.stationsList.size() - stationsList.size()) > 50) {
                this.stationsList = stationsList;
                this.filteredStationsList = stationsList;
                notifyStationsChanged();
            } else {
                // 对于小的变化，使用更高效的更新方式
                this.stationsList = stationsList;
                this.filteredStationsList = stationsList;
                highlightCurrentStation();
                notifyDataSetChanged();
            }
        }
    }

    private void notifyStationsChanged() {
        expandedPosition = -1;
        playingStationPosition = -1;

        shouldLoadIcons = Utils.shouldLoadIcons(getContext());

        highlightCurrentStation();

        notifyDataSetChanged();
    }

    @Override
    public StationViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        View v = inflater.inflate(resourceId, parent, false);

        return new StationViewHolder(v);
    }

    @Override
    public void onBindViewHolder(final StationViewHolder holder, int position) {
        final int pos = holder.getBindingAdapterPosition();
        if (filteredStationsList == null || pos < 0 || pos >= filteredStationsList.size()) {
            return;
        }
        final DataRadioStation station = filteredStationsList.get(pos);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(getContext().getApplicationContext());
        boolean useCircularIcons = Utils.useCircularIcons(getContext());
        if (station.DeletedOnServer) {
            holder.itemView.setBackgroundColor(Color.argb(40, 255, 0, 0)); // Light red overlay
        } else if (!station.Working) {
            holder.itemView.setBackgroundColor(Color.argb(40, 255, 255, 0)); // Light yellow overlay
        } else {
            holder.itemView.setBackgroundColor(Color.TRANSPARENT);
        }

        if (!shouldLoadIcons) {
            holder.imageViewIcon.setVisibility(View.GONE);
        } else {
            if (station.hasIcon()) {
                setupIcon(useCircularIcons, holder.imageViewIcon, holder.transparentImageView);
                PlayerServiceUtil.getStationIcon(holder.imageViewIcon, station.IconUrl, station.HomePageUrl, station.StationUuid);
            } else if (!TextUtils.isEmpty(station.HomePageUrl)) {
                setupIcon(useCircularIcons, holder.imageViewIcon, holder.transparentImageView);
                PlayerServiceUtil.getStationIcon(holder.imageViewIcon, null, station.HomePageUrl, station.StationUuid);
            } else {
                holder.imageViewIcon.setImageDrawable(stationImagePlaceholder);
                if (Utils.isDarkTheme(getContext())) {
                    holder.imageViewIcon.setBackgroundColor(getContext().getResources().getColor(R.color.windowBackgroundDark));
                } else {
                    holder.imageViewIcon.setBackgroundColor(getContext().getResources().getColor(android.R.color.white));
                }
                if (useCircularIcons) {
                    holder.transparentImageView.setVisibility(View.VISIBLE);
                    holder.imageViewIcon.getLayoutParams().height = holder.imageViewIcon.getLayoutParams().width;
                }
            }

            if (prefs.getBoolean("compact_style", false))
                setupCompactStyle(holder);

            if (prefs.getBoolean("icon_click_toggles_favorite", true)) {

                final boolean isInFavorites = favouriteManager.has(station.StationUuid);
                holder.imageViewIcon.setContentDescription(getContext().getApplicationContext().getString(isInFavorites ? R.string.detail_unstar : R.string.detail_star));
                holder.imageViewIcon.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        if (favouriteManager.has(station.StationUuid)) {
                            StationActions.removeFromFavourites(getContext(), view, snackbarRecyclerView, station);
                        } else {
                            StationActions.markAsFavourite(getContext(), station);
                        }

                        int currentPos = holder.getBindingAdapterPosition();
                        if (currentPos != RecyclerView.NO_POSITION) {
                            notifyItemChanged(currentPos);
                        }
                    }
                });
            }
        }

        final boolean isExpanded = pos == expandedPosition;
        holder.textViewTags.setVisibility(isExpanded ? View.GONE : View.VISIBLE);

        holder.buttonMore.setIconResource(isExpanded ? R.drawable.ic_expand_less_black_24dp : R.drawable.ic_expand_more_black_24dp);
        holder.buttonMore.setContentDescription(getContext().getApplicationContext().getString(isExpanded ? R.string.image_button_less : R.string.image_button_more));
        holder.buttonMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                // Notify prev item change
                if (expandedPosition != -1) {
                    notifyItemChanged(expandedPosition);
                }

                // Notify current item changed
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos != RecyclerView.NO_POSITION) {
                    expandedPosition = isExpanded ? -1 : currentPos;
                    notifyItemChanged(currentPos);
                }
            }
        });

        // 确保电台名称可见
        holder.textViewTitle.setText(station.Name != null ? station.Name : activity.getString(R.string.unknown_station));

        MetadataPreviewManager previewManager = ((RadioDroidApp) activity.getApplication()).getMetadataPreviewManager();
        StreamLiveInfo currentInfo;

        if (playingStationPosition == pos) {
            currentInfo = PlayerServiceUtil.getMetadataLive();
        } else {
            currentInfo = previewManager.getCachedMetadata(station.StationUuid);
            if (currentInfo == null && station.previewMetadata != null) {
                currentInfo = station.previewMetadata;
            }

            // Auto-fetch preview if not available (only for non-playing)
            if (currentInfo == null && !TextUtils.isEmpty(station.StreamUrl)) {
                boolean previewEnabled = prefs.getBoolean("preview_rds", true);
                if (previewEnabled) {
                    Log.d(TAG, "Fetching preview for " + station.Name);
                    previewManager.fetchMetadata(station, new MetadataPreviewManager.PreviewCallback() {
                        @Override
                        public void onMetadataReceived(@NonNull StreamLiveInfo info) {
                            Log.d(TAG, "Received preview for " + station.Name + ": " + info.getTitle());
                            station.previewMetadata = info;
                            notifyChangedByStationUuid(station.StationUuid);
                        }

                        @Override
                        public void onFailure() {
                            Log.d(TAG, "Failed preview for " + station.Name);
                        }
                    });
                }
            }
        }

        // 设置文本颜色，确保与背景有足够对比度
        boolean isDarkTheme = Utils.isDarkTheme(getContext());
        int highlightColor = Color.parseColor("#FF9800");

        if (playingStationPosition == pos) {
            holder.textViewTitle.setTextColor(highlightColor);
            holder.textViewTitle.setTypeface(null, Typeface.BOLD);
            GradientDrawable borderDrawable = new GradientDrawable();
            borderDrawable.setShape(GradientDrawable.RECTANGLE);
            borderDrawable.setCornerRadius(8 * getContext().getResources().getDisplayMetrics().density);
            borderDrawable.setStroke(3, highlightColor);
            borderDrawable.setColor(Color.TRANSPARENT);
            holder.frameLayout.setBackground(borderDrawable);
            int overlayColor = Color.argb(50, Color.red(highlightColor), Color.green(highlightColor), Color.blue(highlightColor));
            holder.playingOverlay.setBackgroundColor(overlayColor);
            holder.playingOverlay.setVisibility(View.VISIBLE);
        } else {
            if (isDarkTheme) {
                holder.textViewTitle.setTextColor(Color.LTGRAY);
            } else {
                holder.textViewTitle.setTextColor(Color.DKGRAY);
            }
            holder.textViewTitle.setTypeface(holder.textViewShortDescription.getTypeface());
            holder.frameLayout.setBackground(null);
            holder.playingOverlay.setVisibility(View.GONE);
        }

        if (currentInfo != null && (!TextUtils.isEmpty(currentInfo.getTitle()) || currentInfo.hasArtistAndTrack())) {
            String display;
            if (currentInfo.hasArtistAndTrack()) {
                display = getContext().getString(R.string.label_track_display, currentInfo.getArtist(), currentInfo.getTrack());
            } else {
                display = currentInfo.getTitle();
            }
            holder.textViewShortDescription.setText(display);
            holder.textViewShortDescription.setTypeface(null, Typeface.ITALIC);
            holder.textViewShortDescription.setTextColor(isDarkTheme ? Color.WHITE : Color.BLACK);
        } else {
            holder.textViewShortDescription.setText(station.getShortDetails(getContext()));
            holder.textViewShortDescription.setTypeface(null, Typeface.NORMAL);
            if (isDarkTheme) {
                // 暗色主题下使用浅灰色
                holder.textViewShortDescription.setTextColor(Color.LTGRAY);
            }
        }
        
        holder.textViewTags.setText(station.TagsAll.replace(",", ", "));
        
        // 设置简短描述和标签的文本颜色
        if (isDarkTheme) {
            // 暗色主题下使用浅灰色
            holder.textViewTags.setTextColor(Color.LTGRAY);
        }


        boolean inFavourites = favouriteManager.has(station.StationUuid);
        holder.starredStatusIcon.setVisibility(inFavourites ? View.VISIBLE : View.GONE);
        holder.starredStatusIcon.setContentDescription(inFavourites ? getContext().getString(R.string.action_favorite) : "");

        if (prefs.getBoolean("click_trend_icon_visible", true)) {
            if (station.ClickTrend < 0) {
                holder.imageTrend.setImageResource(R.drawable.ic_trending_down_black_24dp);
                holder.imageTrend.setContentDescription(getContext().getString(R.string.icon_click_trend_decreasing));
            } else if (station.ClickTrend > 0) {
                holder.imageTrend.setImageResource(R.drawable.ic_trending_up_black_24dp);
                holder.imageTrend.setContentDescription(getContext().getString(R.string.icon_click_trend_increasing));
            } else {
                holder.imageTrend.setImageResource(R.drawable.ic_trending_flat_black_24dp);
                holder.imageTrend.setContentDescription(getContext().getString(R.string.icon_click_trend_stable));
            }
        } else {
            holder.imageTrend.setVisibility(View.GONE);
        }

        Drawable flag = CountryFlagsLoader.getInstance().getFlag(activity, station.CountryCode);

        if (flag != null && flag.getMinimumHeight() > 0) {
            float k = flag.getMinimumWidth() / (float) flag.getMinimumHeight();
            float viewHeight = holder.textViewShortDescription.getTextSize();
            flag.setBounds(0, 0, (int) (k * viewHeight), (int) viewHeight);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            holder.textViewShortDescription.setCompoundDrawablesRelative(flag, null, null, null);
        } else {
            holder.textViewShortDescription.setCompoundDrawables(flag, null, null, null);
        }

        if (isExpanded) {
            holder.viewDetails = holder.stubDetails == null ? holder.viewDetails : holder.stubDetails.inflate();
            holder.stubDetails = null;
            holder.viewTags = (TagsView) holder.viewDetails.findViewById(R.id.viewTags);
            holder.buttonVisitWebsite = holder.viewDetails.findViewById(R.id.buttonVisitWebsite);
            holder.buttonShare = holder.viewDetails.findViewById(R.id.buttonShare);
            holder.buttonBookmark = holder.viewDetails.findViewById(R.id.buttonBookmark);
            holder.buttonAddAlarm = holder.viewDetails.findViewById(R.id.buttonAddAlarm);
            holder.buttonBufferSettings = holder.viewDetails.findViewById(R.id.buttonBufferSettings);
            holder.buttonEqualizerSettings = holder.viewDetails.findViewById(R.id.buttonEqualizerSettings);
            holder.buttonPlayInternalOrExternal = holder.viewDetails.findViewById(R.id.buttonPlayInRadioDroid);
            holder.buttonRefreshIcon = holder.viewDetails.findViewById(R.id.buttonRefreshIcon);

            holder.buttonVisitWebsite.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
                        StationActions.openStationHomeUrl(activity, station);
                    }
                }
            });

            holder.buttonShare.setOnClickListener(view -> {
                if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
                    StationActions.share(activity, station);
                }
            });

            if (favouriteManager.has(station.StationUuid)) {
                // favorite stations should only be removed in the favorites view
                holder.buttonBookmark.setVisibility(View.GONE);
            } else {
                holder.buttonBookmark.setOnClickListener(v -> {
                    StationActions.markAsFavourite(getContext(), station);
                    int currentPos = holder.getBindingAdapterPosition();
                    if (currentPos != RecyclerView.NO_POSITION) {
                        notifyItemChanged(currentPos);
                    }
                });
            }

            holder.buttonBufferSettings.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
                        BufferSettingsDialog dialog = BufferSettingsDialog.newInstance(station.StationUuid, station.Name);
                        dialog.show(activity.getSupportFragmentManager(), "buffer_settings_dialog");
                    }
                }
            });

            holder.buttonEqualizerSettings.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
                        Intent intent = new Intent(activity, net.programmierecke.radiodroid2.ui.EqualizerActivity.class);
                        intent.putExtra(EqualizerActivity.EXTRA_STATION_UUID, station.StationUuid);
                        intent.putExtra(EqualizerActivity.EXTRA_STATION_NAME, station.Name);
                        activity.startActivity(intent);
                    }
                }
            });

            holder.buttonAddAlarm.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
                        StationActions.setAsAlarm(activity, station);
                    }
                }
            });

            if (prefs.getBoolean("play_external", false)) {
                holder.buttonPlayInternalOrExternal.setOnClickListener(v -> {
                    StationActions.playInRadioDroid(getContext(), station);
                });
            } else {
                Context context = getContext();
                holder.buttonPlayInternalOrExternal.setContentDescription(getContext().getString(R.string.detail_play_in_external_player));
                IconicsDrawable externalIcon = new IconicsDrawable(getContext(), "cmd-play-box-outline");
                com.mikepenz.iconics.utils.IconicsDrawableExtensionsKt.setSize(externalIcon, IconicsSize.dp(24));
                holder.buttonPlayInternalOrExternal.setIcon(externalIcon);
                holder.buttonPlayInternalOrExternal.setOnClickListener(v -> Utils.playAndWarnIfMetered((RadioDroidApp) context.getApplicationContext(), station,
                        PlayerType.EXTERNAL, () -> PlayStationTask.playExternal(station, context).execute()));
            }

            holder.buttonRefreshIcon.setOnClickListener(v -> {
                PlayerServiceUtil.forceRefreshStationIcon(station, holder.imageViewIcon);
            });
            String[] tags = station.TagsAll.split(",");
            holder.viewTags.setTags(Arrays.asList(tags));
            holder.viewTags.setTagSelectionCallback(tagSelectionCallback);
        }
        if (holder.viewDetails != null)
            holder.viewDetails.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
    }

    @Override
    public int getItemCount() {
        if (filteredStationsList != null) {
            return filteredStationsList.size();
        }
        return 0;
    }

    @Override
    public void onSwiped(StationViewHolder viewHolder, int direction) {
        stationActionsListener.onStationSwiped(filteredStationsList.get(viewHolder.getAdapterPosition()));
    }

    @Override
    public void onDragged(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, double dX, double dY) {

    }

    @Override
    public void onMoved(StationViewHolder viewHolder, int from, int to) {
        stationActionsListener.onStationMoved(from, to);
        notifyItemMoved(from, to);
    }

    @Override
    public void onMoveEnded(StationViewHolder viewHolder) {
        stationActionsListener.onStationMoveFinished();
    }

    @Override
    public void onDetachedFromRecyclerView(RecyclerView recyclerView) {
        LocalBroadcastManager.getInstance(getContext()).unregisterReceiver(updateUIReceiver);
    }

    public StationsFilter getFilter() {
        if (filter == null) {
            filter = new StationsFilter(getContext(), new StationsFilter.DataProvider() {
                @Override
                public List<DataRadioStation> getOriginalStationList() {
                    return stationsList;
                }

                @Override
                public void notifyFilteredStationsChanged(StationsFilter.SearchStatus status, List<DataRadioStation> filteredStations) {
                    filteredStationsList = filteredStations;

                    notifyStationsChanged();

                    if (filterListener != null) {
                        filterListener.onSearchCompleted(status);
                    }
                }
            });
        }

        return filter;
    }

    Context getContext() {
        return activity;
    }

    void setupIcon(boolean useCircularIcons, ImageView imageView, ImageView transparentImageView) {
        if (transparentImageView != null) {
            transparentImageView.setVisibility(View.GONE);
        }
        if (useCircularIcons) {
            ((com.google.android.material.imageview.ShapeableImageView) imageView).setShapeAppearanceModel(
                    ((com.google.android.material.imageview.ShapeableImageView) imageView).getShapeAppearanceModel()
                            .toBuilder()
                            .setAllCornerSizes(new com.google.android.material.shape.RelativeCornerSize(0.5f))
                            .build()
            );
        } else {
            float radius = 12 * getContext().getResources().getDisplayMetrics().density;
            ((com.google.android.material.imageview.ShapeableImageView) imageView).setShapeAppearanceModel(
                    ((com.google.android.material.imageview.ShapeableImageView) imageView).getShapeAppearanceModel()
                            .toBuilder()
                            .setAllCornerSizes(radius)
                            .build()
            );
        }
    }

    private void setupCompactStyle(final StationViewHolder holder) {
        holder.layoutMain.setMinimumHeight((int) getContext().getResources().getDimension(R.dimen.compact_style_item_minimum_height));
        holder.frameLayout.getLayoutParams().width = (int) getContext().getResources().getDimension(R.dimen.compact_style_icon_container_width);
        holder.imageViewIcon.getLayoutParams().width = (int) getContext().getResources().getDimension(R.dimen.compact_style_icon_width);

        holder.textViewShortDescription.setVisibility(View.GONE);
        if (holder.transparentImageView.getVisibility() == View.VISIBLE) {
            holder.transparentImageView.getLayoutParams().height = (int) getContext().getResources().getDimension(R.dimen.compact_style_icon_height);
            holder.transparentImageView.getLayoutParams().width = (int) getContext().getResources().getDimension(R.dimen.compact_style_icon_width);
            holder.imageViewIcon.getLayoutParams().height = (int) getContext().getResources().getDimension(R.dimen.compact_style_icon_height);
        }
    }

    private void highlightCurrentStation() {
        if (!PlayerServiceUtil.isPlaying()) {
            if (playingStationPosition != -1) {
                int oldPosition = playingStationPosition;
                playingStationPosition = -1;
                if (oldPosition > -1)
                    notifyItemChanged(oldPosition);
            }
            return;
        }
        if (filteredStationsList == null) return;

        int oldPlayingStationPosition = playingStationPosition;
        playingStationPosition = -1;

        String currentStationUuid = PlayerServiceUtil.getStationId();
        for (int i = 0; i < filteredStationsList.size(); i++) {
            if (filteredStationsList.get(i).StationUuid.equals(currentStationUuid)) {
                playingStationPosition = i;
                break;
            }
        }
        if (playingStationPosition != oldPlayingStationPosition) {
            if (oldPlayingStationPosition > -1)
                notifyItemChanged(oldPlayingStationPosition);
            if (playingStationPosition > -1)
                notifyItemChanged(playingStationPosition);
        }
    }

    private void notifyChangedByStationUuid(String uuid) {
        // TODO: Iterate through view holders instead of whole collection
        for (int i = 0; i < filteredStationsList.size(); i++) {
            if (filteredStationsList.get(i).StationUuid.equals(uuid)) {
                notifyItemChanged(i);
                break;
            }
        }
    }
}
