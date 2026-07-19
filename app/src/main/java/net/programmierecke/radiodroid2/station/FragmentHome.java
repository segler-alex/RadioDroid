package net.programmierecke.radiodroid2.station;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.database.RadioStation;
import net.programmierecke.radiodroid2.database.RadioStationRepository;

import java.util.ArrayList;
import java.util.List;

public class FragmentHome extends Fragment {
    private static final String TAG = "FragmentHome";
    private HomeAdapter adapter;
    private SwipeRefreshLayout swipeRefreshLayout;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.layout_home, container, false);
        RecyclerView recyclerView = v.findViewById(R.id.recyclerViewHome);
        swipeRefreshLayout = v.findViewById(R.id.swiperefresh_home);

        adapter = new HomeAdapter(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
                Utils.showPlaySelection(app, station, getParentFragmentManager());
            }

            @Override public void onStationMoved(int from, int to) {}
            @Override public void onStationSwiped(DataRadioStation station) {}
            @Override public void onStationMoveFinished() {}
        });

        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setAdapter(adapter);

        swipeRefreshLayout.setOnRefreshListener(this::loadData);

        loadData();
        return v;
    }

    private void loadData() {
        RadioDroidApp app = (RadioDroidApp) requireActivity().getApplication();
        RadioStationRepository repo = RadioStationRepository.getInstance(requireContext());

        // Remove all previous observers from the owner to avoid stacking
        repo.getStationsByCountryCodeAll("").removeObservers(getViewLifecycleOwner());
        repo.getStationsByClickCount().removeObservers(getViewLifecycleOwner());

        List<HomeAdapter.Section> sections = new ArrayList<>();

        // Section 1: Recently Played (Quick Pick Grid)
        List<DataRadioStation> history = app.getHistoryManager().getList();
        if (history != null && !history.isEmpty()) {
            sections.add(new HomeAdapter.Section(R.string.dashboard_history, history, HomeAdapter.TYPE_QUICK_GRID));
        }

        // Section 2: Local Stations (Horizontal Squares)
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        String countryOverride = prefs.getString("local_country_override", "auto");
        java.util.Locale locale = java.util.Locale.getDefault();
        String targetCountryRaw = "auto".equals(countryOverride) ? locale.getCountry() : countryOverride;
        final String targetCountry = (targetCountryRaw != null) ? targetCountryRaw.toUpperCase(java.util.Locale.ENGLISH) : "";
        final String targetLanguage = locale.getLanguage();

        repo.getStationsByCountryCodeAll(targetCountry).observe(getViewLifecycleOwner(), stations -> {
            if (stations != null && !stations.isEmpty()) {
                updateLocalSection(sections, stations, app, repo);
            } else {
                // Fallback to language
                String langCode = "zh".equals(targetLanguage) ? "chinese" : targetLanguage;
                repo.getStationsByLanguageExact(langCode).observe(getViewLifecycleOwner(), langStations -> {
                    if (langStations != null && !langStations.isEmpty()) {
                        updateLocalSection(sections, langStations, app, repo);
                    } else {
                        loadGlobalFallback(sections, repo, app);
                    }
                });
            }
            swipeRefreshLayout.setRefreshing(false);
        });

        adapter.updateSections(sections);
    }

    private void updateLocalSection(List<HomeAdapter.Section> sections, List<RadioStation> stations, RadioDroidApp app, RadioStationRepository repo) {
        List<DataRadioStation> dataStations = new ArrayList<>();
        for (int i = 0; i < Math.min(stations.size(), 12); i++) {
            dataStations.add(stations.get(i).toDataRadioStation());
        }
        
        // Ensure we don't duplicate sections if called multiple times due to multiple observers
        sections.removeIf(s -> s.titleResId == R.string.dashboard_top_clicked || s.titleResId == R.string.dashboard_favorites);
        
        sections.add(new HomeAdapter.Section(R.string.dashboard_top_clicked, dataStations, HomeAdapter.TYPE_HORIZONTAL_SQUARES));

        // Section 3: Favorites (Horizontal Circles)
        List<DataRadioStation> favorites = app.getFavouriteManager().getList();
        if (favorites != null && !favorites.isEmpty()) {
            sections.add(new HomeAdapter.Section(R.string.dashboard_favorites, favorites, HomeAdapter.TYPE_HORIZONTAL_CIRCLES));
        }

        adapter.updateSections(sections);
    }

    private void loadGlobalFallback(List<HomeAdapter.Section> sections, RadioStationRepository repo, RadioDroidApp app) {
        repo.getStationsByClickCount().observe(getViewLifecycleOwner(), stations -> {
            if (stations != null && !stations.isEmpty()) {
                updateLocalSection(sections, stations, app, repo);
            }
        });
    }
}
