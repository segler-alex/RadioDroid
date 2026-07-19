package net.programmierecke.radiodroid2.station;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.Observer;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import net.programmierecke.radiodroid2.ActivityMain;
import net.programmierecke.radiodroid2.FragmentBase;
import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;
import net.programmierecke.radiodroid2.Utils;
import net.programmierecke.radiodroid2.CountryCodeDictionary;
import net.programmierecke.radiodroid2.database.RadioStation;
import net.programmierecke.radiodroid2.database.RadioStationRepository;
import net.programmierecke.radiodroid2.interfaces.IFragmentSearchable;
import net.programmierecke.radiodroid2.station.DataRadioStation;
import net.programmierecke.radiodroid2.station.ItemAdapterStation;
import net.programmierecke.radiodroid2.utils.DatabaseEmptyHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class FragmentLocalStations extends FragmentBase implements IFragmentSearchable {
    private static final String TAG = "FragmentLocalStations";

    public static final int SORT_NAME = 1;
    public static final int SORT_CLICK_COUNT = 2;
    public static final int SORT_VOTES = 3;
    public static final int SORT_RECENT = 4;
    private static final String PREF_SORT_MODE = "local_stations_sort_mode";
    private static final String PREF_SORT_ASCENDING = "local_stations_sort_ascending";

    private RecyclerView rvStations;
    private SwipeRefreshLayout swipeRefreshLayout;
    private LinearLayout layoutError;
    private TextView textErrorMessage;
    private MaterialButton btnRetry;
    private FloatingActionButton fabScrollToTop;

    private ItemAdapterStation stationListAdapter;
    private RadioStationRepository repository;
    private StationsFilter.SearchStyle lastSearchStyle = StationsFilter.SearchStyle.ByName;
    private int currentSortMode = SORT_CLICK_COUNT;
    private boolean sortAscending = false;
    private static final int MAX_DISPLAY_STATIONS = 1000;
    private List<DataRadioStation> allStations = new ArrayList<>();

    public int getCurrentSortMode() {
        return currentSortMode;
    }

    public boolean isSortAscending() {
        return sortAscending;
    }

    public void setSortMode(int mode) {
        if (currentSortMode == mode) {
            sortAscending = !sortAscending;
        } else {
            currentSortMode = mode;
            sortAscending = true;
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(getContext());
        prefs.edit()
                .putInt(PREF_SORT_MODE, currentSortMode)
                .putBoolean(PREF_SORT_ASCENDING, sortAscending)
                .apply();
        applySortAndRefresh();
    }

    private void applySortAndRefresh() {
        if (allStations.isEmpty()) return;
        List<DataRadioStation> sorted = getSortedStations();
        stationListAdapter.updateList(null, sorted);
    }

    private List<DataRadioStation> getSortedStations() {
        List<DataRadioStation> sorted = new ArrayList<>(allStations);
        Comparator<DataRadioStation> comparator = null;
        switch (currentSortMode) {
            case SORT_NAME -> comparator = Comparator.comparing(s -> s.Name.toLowerCase());
            case SORT_CLICK_COUNT -> comparator = Comparator.comparingInt(s -> s.ClickCount);
            case SORT_VOTES -> comparator = Comparator.comparingInt(s -> s.Votes);
            case SORT_RECENT ->
                    comparator = Comparator.comparing(s -> s.LastChangeTime, Comparator.nullsLast(Comparator.reverseOrder()));
        }
        if (comparator != null) {
            if (!sortAscending) {
                comparator = comparator.reversed();
            }
            Collections.sort(sorted, comparator);
        }
        if (sorted.size() > MAX_DISPLAY_STATIONS) {
            sorted = new ArrayList<>(sorted.subList(0, MAX_DISPLAY_STATIONS));
        }
        return sorted;
    }

    private void updateStationsList(List<DataRadioStation> stations) {
        allStations = new ArrayList<>(stations);
        List<DataRadioStation> displayList = getSortedStations();
        stationListAdapter.updateList(null, displayList);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_stations, container, false);

        rvStations = view.findViewById(R.id.recyclerViewStations);
        swipeRefreshLayout = view.findViewById(R.id.swiperefresh);
        layoutError = view.findViewById(R.id.layoutError);
        textErrorMessage = view.findViewById(R.id.textErrorMessage);
        btnRetry = view.findViewById(R.id.btnRetry);
        fabScrollToTop = view.findViewById(R.id.fabScrollToTop);

        // Initialize RecyclerView
        if (getContext() != null) {
            rvStations.setLayoutManager(new LinearLayoutManager(getContext()));
            rvStations.addItemDecoration(new DividerItemDecoration(getContext(), DividerItemDecoration.VERTICAL));
        }

        rvStations.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (fabScrollToTop != null) {
                    boolean canScrollUp = recyclerView.canScrollVertically(-1);
                    fabScrollToTop.setVisibility(canScrollUp ? View.VISIBLE : View.GONE);
                }
            }
        });

        if (fabScrollToTop != null) {
            fabScrollToTop.setOnClickListener(v -> {
                if (rvStations != null) {
                    rvStations.smoothScrollToPosition(0);
                }
            });
        }
        
        // Initialize Repository
        repository = RadioStationRepository.getInstance(requireContext());

        // Initialize Adapter
        stationListAdapter = new ItemAdapterStation(requireActivity(), R.layout.list_item_station);
        stationListAdapter.setStationActionsListener(new ItemAdapterStation.StationActionsListener() {
            @Override
            public void onStationClick(DataRadioStation station, int pos) {
                FragmentLocalStations.this.onStationClick(station, pos);
            }

            @Override
            public void onStationSwiped(DataRadioStation station) {}

            @Override
            public void onStationMoved(int from, int to) {}

            @Override
            public void onStationMoveFinished() {}
        });
        rvStations.setAdapter(stationListAdapter);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        currentSortMode = prefs.getInt(PREF_SORT_MODE, SORT_CLICK_COUNT);
        sortAscending = prefs.getBoolean(PREF_SORT_ASCENDING, false);

        // Set SwipeRefreshLayout
        swipeRefreshLayout.setEnabled(true);
        swipeRefreshLayout.setOnRefreshListener(() -> {
            loadDataWithSystemCountryPriority();
            swipeRefreshLayout.setRefreshing(false);
        });
        
        btnRetry.setOnClickListener(v -> loadData());

        loadData();

        return view;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        rvStations = null;
        swipeRefreshLayout = null;
        layoutError = null;
        textErrorMessage = null;
        btnRetry = null;
        fabScrollToTop = null;
    }

    private void loadData() {
        // Check if repository is initialized
        if (repository == null) {
            if (getContext() != null) {
                repository = RadioStationRepository.getInstance(getContext());
            } else {
                showError(getString(R.string.error_repository_not_initialized));
                return;
            }
        }
        
        // Check for empty database
        DatabaseEmptyHelper.checkAndShowEmptyDatabaseError(this, layoutError, rvStations, 
            new DatabaseEmptyHelper.DatabaseCheckCallback() {
                @Override
                public void onCheckCompleted(boolean isEmpty, int count) {
                    if (!isEmpty) {
                        // Database has data, continue loading
                        if (getActivity() != null) {
                            // Get system country and language or user override
                            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
                            String countryOverride = prefs.getString("local_country_override", "auto");
                            
                            java.util.Locale locale = java.util.Locale.getDefault();
                            String targetCountryRaw = "auto".equals(countryOverride) ? locale.getCountry() : countryOverride;
                            final String targetCountry = (targetCountryRaw != null) ? targetCountryRaw.toUpperCase(java.util.Locale.ENGLISH) : "";
                            String systemLanguage = locale.getLanguage();
                            
                            // Ensure loading on main thread
                            getActivity().runOnUiThread(() -> {
                                // Load data based on current search style
                                if (lastSearchStyle == StationsFilter.SearchStyle.ByLanguageExact) {
                                    // If already searching by language, just load
                                    loadAllStations();
                                } else {
                                    // Default: try loading stations for target country
                                    loadStationsBySystemCountry(targetCountry, systemLanguage);
                                }
                            });
                        } else {
                            Log.e(TAG, "Activity is null, cannot load stations");
                        }
                    }
                }

                @Override
                public void onCheckError(String error) {
                    if (getActivity() != null) {
                        Log.e(TAG, "Error checking station count", null);
                        showError(getString(R.string.error_checking_local_db, error));
                    } else {
                        Log.e(TAG, "Activity is null, cannot show error message: " + error);
                    }
                }
            });
    }

    private void loadStationsBySystemCountry(String systemCountry, String systemLanguage) {
        Log.d(TAG, "Loading stations for system country(" + systemCountry + ")");
        
        // Try loading stations for system country
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                repository.getStationsByCountryCodeAll(systemCountry).observe(getViewLifecycleOwner(), radioStations -> {
                    if (radioStations != null && !radioStations.isEmpty()) {
                        hideError();
                        // Convert to DataRadioStation
                        List<DataRadioStation> dataStations = new ArrayList<>(radioStations.size());
                        for (RadioStation radioStation : radioStations) {
                            if (radioStation != null) {
                                DataRadioStation dataStation = radioStation.toDataRadioStation();
                                if (dataStation != null) {
                                    dataStations.add(dataStation);
                                }
                            }
                        }
                        
                        if (!dataStations.isEmpty()) {
                            updateStationsList(dataStations);
                            Log.d(TAG, "Loaded " + dataStations.size() + " stations for country(" + systemCountry + ")");
                        } else {
                            // Fallback to system language if no stations for country
                            loadStationsBySystemLanguage(systemLanguage);
                        }
                    } else {
                        // Fallback to system language if no stations for country
                        loadStationsBySystemLanguage(systemLanguage);
                    }
                });
            });
        } else {
            Log.e(TAG, "Activity is null, cannot load stations by system country");
        }
    }
    
    private void loadStationsBySystemLanguage(String systemLanguage) {
        // Special handling for Chinese language code
        final String languageCode = "zh".equals(systemLanguage) ? "chinese" : systemLanguage;
        
        Log.d(TAG, "Loading stations for system language(" + languageCode + ")");
        
        final String systemCountry = java.util.Locale.getDefault().getCountry();
        Log.d(TAG, "System country code: " + systemCountry);
        
        // Try loading stations for system language and country
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                repository.getStationsByLanguageAndCountry(languageCode, systemCountry).observe(getViewLifecycleOwner(), radioStations -> {
                    if (radioStations != null && !radioStations.isEmpty()) {
                        hideError();
                        // Convert to DataRadioStation
                        List<DataRadioStation> dataStations = new ArrayList<>(radioStations.size());
                        for (RadioStation radioStation : radioStations) {
                            if (radioStation != null) {
                                DataRadioStation dataStation = radioStation.toDataRadioStation();
                                if (dataStation != null) {
                                    dataStations.add(dataStation);
                                }
                            }
                        }
                        
                        if (!dataStations.isEmpty()) {
                            updateStationsList(dataStations);
                            String countryName = CountryCodeDictionary.getInstance().getCountryByCode(systemCountry);
                            if (countryName == null) countryName = systemCountry;
                            String msg = getString(R.string.loading_stations_for_language_and_country, dataStations.size(), languageCode, countryName);
                            Log.d(TAG, msg);
                        } else {
                            // Fallback to language only if no country stations
                            loadStationsByLanguageOnly(languageCode);
                        }
                    } else {
                        // Fallback to language only if no country stations
                        loadStationsByLanguageOnly(languageCode);
                    }
                });
            });
        } else {
            Log.e(TAG, "Activity is null, cannot load stations by system language and country");
        }
    }
    
    private void loadStationsByLanguageOnly(String languageCode) {
        Log.d(TAG, "Loading stations for language(" + languageCode + ") without country restriction");
        
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                // Try loading stations for system language (no country restriction)
                repository.getStationsByLanguageAll(languageCode).observe(getViewLifecycleOwner(), radioStations -> {
                    if (radioStations != null && !radioStations.isEmpty()) {
                        hideError();
                        // Convert to DataRadioStation
                        List<DataRadioStation> dataStations = new ArrayList<>(radioStations.size());
                        for (RadioStation radioStation : radioStations) {
                            if (radioStation != null) {
                                DataRadioStation dataStation = radioStation.toDataRadioStation();
                                if (dataStation != null) {
                                    dataStations.add(dataStation);
                                }
                            }
                        }
                        
                        if (!dataStations.isEmpty()) {
                            updateStationsList(dataStations);
                            Log.d(TAG, "Loaded " + dataStations.size() + " stations for language(" + languageCode + ")");
                        } else {
                            // If system language has no stations, load all stations
                            String languageName = new java.util.Locale(languageCode).getDisplayLanguage();
                            showError(getString(R.string.no_stations_found_for_language, languageName));
                            new android.os.Handler().postDelayed(() -> loadAllStations(), 1500);
                        }
                    } else {
                        // If system language has no stations, load all stations
                        String languageName = new java.util.Locale(languageCode).getDisplayLanguage();
                        showError(getString(R.string.no_stations_found_for_language, languageName));
                        new android.os.Handler().postDelayed(() -> loadAllStations(), 1500);
                    }
                });
            });
        } else {
            Log.e(TAG, "Activity is null, cannot load stations by language only");
        }
    }

    private void loadAllStations() {
        Log.d(TAG, "Loading all local stations");
        
        // Check if repository is initialized
        if (repository == null) {
            showError(getString(R.string.error_repository_not_initialized));
            return;
        }
        
        repository.getAllStationsByClickCount().observe(getViewLifecycleOwner(), radioStations -> {
            if (radioStations != null && !radioStations.isEmpty()) {
                hideError();
                // Convert to DataRadioStation
                List<DataRadioStation> dataStations = new ArrayList<>(radioStations.size());
                for (RadioStation radioStation : radioStations) {
                    if (radioStation != null) {
                        DataRadioStation dataStation = radioStation.toDataRadioStation();
                        if (dataStation != null) {
                            dataStations.add(dataStation);
                        }
                    }
                }
                
                if (!dataStations.isEmpty()) {
                    updateStationsList(dataStations);
                    Log.d(TAG, "Loaded " + dataStations.size() + " stations");
                } else {
                    showError(getString(R.string.no_valid_stations_in_db));
                }
            } else {
                showError(getString(R.string.no_stations_in_db));
            }
        });
    }

    private void showError(String message) {
        if (layoutError != null && textErrorMessage != null && rvStations != null) {
            textErrorMessage.setText(message);
            layoutError.setVisibility(View.VISIBLE);
            rvStations.setVisibility(View.GONE);
        } else {
            Log.e(TAG, "Error: " + message);
        }
    }

    private void hideError() {
        if (layoutError != null && rvStations != null) {
            layoutError.setVisibility(View.GONE);
            rvStations.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void search(StationsFilter.SearchStyle searchStyle, String query) {
        lastSearchStyle = searchStyle;
        
        // Check if repository is initialized
        if (repository == null) {
            if (getContext() != null) {
                repository = RadioStationRepository.getInstance(getContext());
            } else {
                showError(getString(R.string.error_repository_not_initialized));
                return;
            }
        }
        
        if (query != null && !query.isEmpty()) {
            // Perform search
            repository.searchStations(query).observe(getViewLifecycleOwner(), radioStations -> {
                if (radioStations != null && !radioStations.isEmpty()) {
                    hideError();
                    // Convert to DataRadioStation
                    List<DataRadioStation> dataStations = new ArrayList<>();
                    for (RadioStation radioStation : radioStations) {
                        if (radioStation != null) {
                            DataRadioStation dataStation = radioStation.toDataRadioStation();
                            if (dataStation != null) {
                                dataStations.add(dataStation);
                            }
                        }
                    }
                    
                    if (!dataStations.isEmpty()) {
                        updateStationsList(dataStations);
                    } else {
                        showError(getString(R.string.error_no_valid_stations_found));
                    }
                } else {
                    showError(getString(R.string.error_no_matching_stations));
                }
            });
        } else {
            // If no search query, load data
            loadData();
        }
    }
    
    private void onStationClick(DataRadioStation station, int pos) {
        if (getActivity() == null) {
            Log.e(TAG, "Activity is null, cannot play station");
            return;
        }
        
        RadioDroidApp radioDroidApp = (RadioDroidApp) getActivity().getApplication();
        if (radioDroidApp == null) {
            Log.e(TAG, "RadioDroidApp is null, cannot play station");
            return;
        }
        
        Utils.showPlaySelection(radioDroidApp, station, getActivity().getSupportFragmentManager());
    }

    private void loadDataWithSystemCountryPriority() {
        if (repository == null) {
            if (getContext() != null) {
                repository = RadioStationRepository.getInstance(getContext());
            } else {
                showError(getString(R.string.error_repository_not_initialized));
                return;
            }
        }

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(requireContext());
        String countryOverride = prefs.getString("local_country_override", "auto");
        
        java.util.Locale locale = java.util.Locale.getDefault();
        String targetCountryRaw = "auto".equals(countryOverride) ? locale.getCountry() : countryOverride;
        final String targetCountry = (targetCountryRaw != null) ? targetCountryRaw.toUpperCase(java.util.Locale.ENGLISH) : "";
        String systemLanguage = locale.getLanguage();

        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> loadStationsBySystemCountry(targetCountry, systemLanguage));
        } else {
            Log.e(TAG, "Activity is null, cannot load stations");
            showError(getString(R.string.error_activity_not_available));
        }
    }
}