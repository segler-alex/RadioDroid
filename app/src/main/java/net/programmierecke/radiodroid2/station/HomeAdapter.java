package net.programmierecke.radiodroid2.station;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.service.PlayerServiceUtil;

import java.util.ArrayList;
import java.util.List;

public class HomeAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public static final int TYPE_WELCOME = 0;
    public static final int TYPE_QUICK_GRID = 1;
    public static final int TYPE_SECTION_HEADER = 2;
    public static final int TYPE_HORIZONTAL_SQUARES = 3;
    public static final int TYPE_HORIZONTAL_CIRCLES = 4;

    public static class Section {
        int titleResId;
        List<DataRadioStation> stations;
        int type;

        public Section(int titleResId, List<DataRadioStation> stations, int type) {
            this.titleResId = titleResId;
            this.stations = stations;
            this.type = type;
        }
    }

    private final List<Section> sections = new ArrayList<>();
    private final ItemAdapterStation.StationActionsListener listener;

    public HomeAdapter(ItemAdapterStation.StationActionsListener listener) {
        this.listener = listener;
    }

    public void updateSections(List<Section> newSections) {
        sections.clear();
        sections.addAll(newSections);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        if (position == 0) return TYPE_WELCOME;
        
        int sectionIndex = (position - 1) / 2;
        boolean isHeader = (position - 1) % 2 == 0;
        
        if (isHeader) return TYPE_SECTION_HEADER;
        return sections.get(sectionIndex).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        switch (viewType) {
            case TYPE_WELCOME:
                return new WelcomeViewHolder(inflater.inflate(R.layout.item_home_welcome_header, parent, false));
            case TYPE_SECTION_HEADER:
                return new HeaderViewHolder(inflater.inflate(R.layout.item_home_section_header, parent, false));
            default:
                return new ContainerViewHolder(inflater.inflate(R.layout.item_home_horizontal_row, parent, false));
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof WelcomeViewHolder) {
            ((WelcomeViewHolder) holder).bind();
        } else if (holder instanceof HeaderViewHolder) {
            Section section = sections.get((position - 1) / 2);
            ((HeaderViewHolder) holder).title.setText(section.titleResId);
        } else if (holder instanceof ContainerViewHolder) {
            Section section = sections.get((position - 1) / 2);
            ((ContainerViewHolder) holder).bind(section, listener);
        }
    }

    @Override
    public int getItemCount() {
        return 1 + (sections.size() * 2);
    }

    static class WelcomeViewHolder extends RecyclerView.ViewHolder {
        TextView greeting;
        TextView subtitle;
        WelcomeViewHolder(View v) { 
            super(v); 
            greeting = v.findViewById(R.id.textViewGreeting); 
            subtitle = v.findViewById(R.id.textViewSubtitle);
        }
        void bind() {
            int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            int greetingRes;
            if (hour < 12) greetingRes = R.string.welcome_greeting_morning;
            else if (hour < 18) greetingRes = R.string.welcome_greeting_day;
            else greetingRes = R.string.welcome_greeting_evening;
            
            greeting.setText(greetingRes);
            if (subtitle != null) {
                subtitle.setText(R.string.welcome_subtitle);
            }
        }
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        TextView title;
        HeaderViewHolder(View v) { super(v); title = v.findViewById(R.id.textViewSectionTitle); }
    }

    static class ContainerViewHolder extends RecyclerView.ViewHolder {
        RecyclerView rv;
        ContainerViewHolder(View v) { 
            super(v); 
            rv = v.findViewById(R.id.recyclerViewHorizontal);
            v.findViewById(R.id.textViewRowTitle).setVisibility(View.GONE);
        }
        void bind(Section section, ItemAdapterStation.StationActionsListener listener) {
            if (section.type == TYPE_QUICK_GRID) {
                rv.setLayoutManager(new GridLayoutManager(rv.getContext(), 2));
            } else {
                rv.setLayoutManager(new LinearLayoutManager(rv.getContext(), LinearLayoutManager.HORIZONTAL, false));
            }
            rv.setAdapter(new InnerAdapter(section.stations, listener, section.type));
        }
    }

    static class InnerAdapter extends RecyclerView.Adapter<InnerViewHolder> {
        List<DataRadioStation> list;
        ItemAdapterStation.StationActionsListener listener;
        int type;
        
        InnerAdapter(List<DataRadioStation> list, ItemAdapterStation.StationActionsListener listener, int type) {
            this.list = list;
            this.listener = listener;
            this.type = type;
        }

        @NonNull
        @Override
        public InnerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int layout;
            if (type == TYPE_QUICK_GRID) layout = R.layout.item_home_quick_pick;
            else if (type == TYPE_HORIZONTAL_CIRCLES) layout = R.layout.item_station_circle;
            else layout = R.layout.item_home_big_card;
            
            return new InnerViewHolder(LayoutInflater.from(parent.getContext()).inflate(layout, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull InnerViewHolder holder, int position) {
            DataRadioStation s = list.get(position);
            holder.title.setText(s.Name);
            if (holder.subtitle != null) holder.subtitle.setText(s.getShortDetails(holder.itemView.getContext()));
            PlayerServiceUtil.getStationIcon(holder.icon, s.IconUrl, s.HomePageUrl, s.StationUuid);
            holder.itemView.setOnClickListener(v -> listener.onStationClick(s, position));
        }

        @Override
        public int getItemCount() { 
            if (type == TYPE_QUICK_GRID) return Math.min(list.size(), 4);
            return Math.min(list.size(), 12); 
        }
    }

    static class InnerViewHolder extends RecyclerView.ViewHolder {
        ImageView icon;
        TextView title, subtitle;
        InnerViewHolder(View v) {
            super(v);
            icon = v.findViewById(R.id.imageViewIcon);
            title = v.findViewById(R.id.textViewTitle);
            subtitle = v.findViewById(R.id.textViewSubtitle);
        }
    }
}
