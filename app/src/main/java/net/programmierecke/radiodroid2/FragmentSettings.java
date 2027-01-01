package net.programmierecke.radiodroid2;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.os.Bundle;

import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.FragmentTransaction;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.Preference.OnPreferenceClickListener;
import androidx.preference.PreferenceScreen;

import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial;
import com.mikepenz.iconics.typeface.library.googlematerial.GoogleMaterial;
import com.bytehamster.lib.preferencesearch.SearchConfiguration;
import com.bytehamster.lib.preferencesearch.SearchPreference;

import net.programmierecke.radiodroid2.favouritelist.FavouriteListSync;
import net.programmierecke.radiodroid2.favouritelist.ServerFavourites;
import net.programmierecke.radiodroid2.favouritelist.ServerFavouritesUi;
import net.programmierecke.radiodroid2.interfaces.IApplicationSelected;
import net.programmierecke.radiodroid2.proxy.ProxySettingsDialog;

import static net.programmierecke.radiodroid2.ActivityMain.FRAGMENT_FROM_BACKSTACK;

public class FragmentSettings extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener, IApplicationSelected, PreferenceFragmentCompat.OnPreferenceStartScreenCallback  {

    public static FragmentSettings openNewSettingsSubFragment(ActivityMain activity, String key) {
        FragmentSettings f = new FragmentSettings();
        Bundle args = new Bundle();
        args.putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, key);
        f.setArguments(args);
        FragmentTransaction fragmentTransaction = activity.getSupportFragmentManager().beginTransaction();
        fragmentTransaction.replace(R.id.containerView, f).addToBackStack(String.valueOf(FRAGMENT_FROM_BACKSTACK)).commit();
        return f;
    }

    @Override
    public boolean onPreferenceStartScreen(PreferenceFragmentCompat preferenceFragmentCompat,
                                           PreferenceScreen preferenceScreen) {
        openNewSettingsSubFragment((ActivityMain) getActivity(), preferenceScreen.getKey());
        return true;
    }

    private boolean isToplevel() {
        return getPreferenceScreen() == null || getPreferenceScreen().getKey().equals("pref_toplevel");
    }

    private void refreshToplevelIcons() {
        findPreference("shareapp_package").setSummary(getPreferenceManager().getSharedPreferences().getString("shareapp_package", ""));
        findPreference("pref_category_ui").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_monitor));
        findPreference("pref_category_startup").setIcon(Utils.IconicsIcon(getContext(), GoogleMaterial.Icon.gmd_flight_takeoff));
        findPreference("pref_category_interaction").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon.cmd_gesture_tap));
        findPreference("pref_category_player").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_play));
        findPreference("pref_category_alarm").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon.cmd_clock_outline));
        findPreference("pref_category_connectivity").setIcon(Utils.IconicsIcon(getContext(), GoogleMaterial.Icon.gmd_import_export));
        findPreference("pref_category_recordings").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_record_rec));
        findPreference("pref_category_mpd").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_speaker_wireless));
        findPreference("pref_category_favourite_list").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon.cmd_cloud_sync));
        findPreference("pref_category_other").setIcon(Utils.IconicsIcon(getContext(), CommunityMaterial.Icon2.cmd_information_outline));
    }

    private void refreshToolbar() {
        ActivityMain activity = (ActivityMain) getActivity();
        final Toolbar myToolbar = activity.getToolbar(); //findViewById(R.id.my_awesome_toolbar);

        if (myToolbar == null || getPreferenceScreen() == null)
            return;

        myToolbar.setTitle(getPreferenceScreen().getTitle());

        if (Utils.bottomNavigationEnabled(activity)) {
            if (isToplevel()) {
                activity.getSupportActionBar().setDisplayHomeAsUpEnabled(false);
                activity.getSupportActionBar().setDisplayShowHomeEnabled(false);
                myToolbar.setNavigationOnClickListener(v -> activity.onBackPressed());
            } else {
                activity.getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                activity.getSupportActionBar().setDisplayShowHomeEnabled(true);
                myToolbar.setNavigationOnClickListener(v -> activity.onBackPressed());
            }
        }
    }

    @Override
    public void onCreatePreferences(Bundle bundle, String s) {
        setPreferencesFromResource(R.xml.preferences, s);
        refreshToolbar();
        if (s == null) {
            refreshToplevelIcons();
            SearchPreference searchPreference = (SearchPreference) findPreference("searchPreference");
            SearchConfiguration config = searchPreference.getSearchConfiguration();
            config.setActivity((AppCompatActivity) getActivity());
            config.index(R.xml.preferences);
        } else if (s.equals("pref_category_player")) {
            findPreference("equalizer").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    Intent intent = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);

                    if (getContext().getPackageManager().resolveActivity(intent, 0) == null) {
                        Toast.makeText(getContext(), R.string.error_no_equalizer_found, Toast.LENGTH_SHORT).show();
                    } else {
                        intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
                        startActivityForResult(intent, ActivityMain.LAUNCH_EQUALIZER_REQUEST);
                    }

                    return false;
                }
            });
        } else if (s.equals("pref_category_connectivity")) {
            //final ListPreference servers = (ListPreference) findPreference("radiobrowser_server");
            //updateDnsList(servers);

            findPreference("settings_proxy").setOnPreferenceClickListener(new OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    ProxySettingsDialog proxySettingsDialog = new ProxySettingsDialog();
                    proxySettingsDialog.setCancelable(true);
                    proxySettingsDialog.show(getFragmentManager(), "");
                    return false;
                }
            });

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN) {
                findPreference("settings_retry_timeout").setVisible(false);
                findPreference("settings_retry_delay").setVisible(false);
            }
        } else if (s.equals("pref_category_mpd")) {
            findPreference("mpd_servers_viewer").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
                    Utils.showMpdServersDialog(radioDroidApp, requireActivity().getSupportFragmentManager(), null);
                    return false;
                }
            });
        } else if (s.equals("pref_category_favourite_list")) {
            findPreference("favourite_list_sync").setOnPreferenceClickListener(preference -> {
                if (ServerFavourites.state(requireContext()) == ServerFavourites.State.ON) {
                    syncFavouriteList();
                } else {
                    new AlertDialog.Builder(requireContext())
                            .setTitle(R.string.settings_favourite_list)
                            .setMessage(R.string.favourite_list_explain)
                            .setPositiveButton(R.string.favourite_list_switch_on, (dialog, which) -> syncFavouriteList())
                            .setNegativeButton(R.string.action_cancel, null)
                            .show();
                }
                return true;
            });
            findPreference("favourite_list_link").setOnPreferenceClickListener(preference -> {
                showFavouriteListLink();
                return true;
            });
            findPreference("favourite_list_adopt").setOnPreferenceClickListener(preference -> {
                askFavouriteListLink();
                return true;
            });
            findPreference("favourite_list_off").setOnPreferenceClickListener(preference -> {
                final RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
                new AlertDialog.Builder(requireContext())
                        .setTitle(R.string.settings_favourite_list_switch_off)
                        .setMessage(R.string.favourite_list_switch_off_explain)
                        .setPositiveButton(R.string.favourite_list_switch_off, (dialog, which) -> {
                            setFavouriteListBusy();
                            ServerFavourites.forget(radioDroidApp, () -> onFavouriteListDone(R.string.favourite_list_switched_off));
                        })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
                return true;
            });
            findPreference("favourite_list_end").setOnPreferenceClickListener(preference -> {
                final RadioDroidApp radioDroidApp = (RadioDroidApp) requireActivity().getApplication();
                new AlertDialog.Builder(requireContext())
                        .setTitle(R.string.settings_favourite_list_end)
                        .setMessage(R.string.favourite_list_end_explain)
                        .setPositiveButton(R.string.favourite_list_end, (dialog, which) -> {
                            setFavouriteListBusy();
                            ServerFavourites.end(radioDroidApp, error ->
                                    onFavouriteListDone(error == null ? R.string.favourite_list_ended_here : ServerFavouritesUi.message(error)));
                        })
                        .setNegativeButton(R.string.action_cancel, null)
                        .show();
                return true;
            });
            refreshFavouriteList(null);
        } else if (s.equals("pref_category_other")) {
            findPreference("show_statistics").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    ((ActivityMain) getActivity()).getToolbar().setTitle(R.string.settings_statistics);
                    FragmentServerInfo f = new FragmentServerInfo();
                    FragmentTransaction fragmentTransaction = getFragmentManager().beginTransaction();
                    fragmentTransaction.replace(R.id.containerView, f).addToBackStack(String.valueOf(FRAGMENT_FROM_BACKSTACK)).commit();
                    return false;
                }
            });

            findPreference("show_about").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    ((ActivityMain) getActivity()).getToolbar().setTitle(R.string.settings_about);
                    FragmentAbout f = new FragmentAbout();
                    FragmentTransaction fragmentTransaction = getFragmentManager().beginTransaction();
                    fragmentTransaction.replace(R.id.containerView, f).addToBackStack(String.valueOf(FRAGMENT_FROM_BACKSTACK)).commit();
                    return false;
                }
            });
        }

        Preference batPref = getPreferenceScreen().findPreference(getString(R.string.key_ignore_battery_optimization));
        if (batPref != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                updateBatteryPrefDescription(batPref);
                batPref.setOnPreferenceClickListener(preference -> {
                    Intent intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                    startActivity(intent);
                    updateBatteryPrefDescription(batPref);
                    return true;
                });
            } else {
                batPref.getParent().removePreference(batPref);
            }
        }
    }

    /**
     * The entries of "Favourites on the servers" say what is the case.
     * @param message what the last sync did, or null
     */
    private void refreshFavouriteList(String message) {
        Preference sync = findPreference("favourite_list_sync");
        Preference link = findPreference("favourite_list_link");
        Preference adopt = findPreference("favourite_list_adopt");
        Preference off = findPreference("favourite_list_off");
        Preference end = findPreference("favourite_list_end");
        if (sync == null || link == null || adopt == null || off == null || end == null || getContext() == null) {
            return;
        }
        ServerFavourites.State state = ServerFavourites.state(getContext());
        if (message != null) {
            sync.setSummary(message);
        } else if (state == ServerFavourites.State.ON) {
            sync.setSummary(R.string.settings_favourite_list_on);
        } else if (state == ServerFavourites.State.ENDED) {
            sync.setSummary(R.string.favourite_list_ended);
        } else {
            sync.setSummary(R.string.settings_favourite_list_off);
        }
        sync.setEnabled(true);
        link.setEnabled(ServerFavourites.link(getContext()) != null);
        adopt.setEnabled(state != ServerFavourites.State.ON);
        off.setEnabled(state == ServerFavourites.State.ON);
        end.setEnabled(state == ServerFavourites.State.ON);
    }

    /** While the servers are asked, nothing else can be started. */
    private void setFavouriteListBusy() {
        for (String key : new String[]{"favourite_list_sync", "favourite_list_link", "favourite_list_adopt", "favourite_list_off", "favourite_list_end"}) {
            findPreference(key).setEnabled(false);
        }
        findPreference("favourite_list_sync").setSummary(R.string.settings_favourite_list_running);
    }

    private void onFavouriteListDone(int text) {
        if (!isAdded()) {
            return;
        }
        refreshFavouriteList(null);
        Toast.makeText(getContext(), text, Toast.LENGTH_LONG).show();
    }

    private void syncFavouriteList() {
        setFavouriteListBusy();
        ServerFavourites.sync((RadioDroidApp) requireActivity().getApplication(), this::onFavouriteListReport);
    }

    private void onFavouriteListReport(ServerFavourites.Report report) {
        if (!isAdded()) {
            return;
        }
        if (report.outcome == FavouriteListSync.Outcome.CONFLICT) {
            refreshFavouriteList(getString(R.string.favourite_list_conflict_title));
            ServerFavouritesUi.askConflict(requireContext(), (RadioDroidApp) requireActivity().getApplication(), report, this::onFavouriteListReport);
            return;
        }

        int text = ServerFavouritesUi.message(report);
        refreshFavouriteList(getString(text));
        Toast.makeText(getContext(), text, Toast.LENGTH_LONG).show();
    }

    /** Asks for the link of the list of another device and takes that list. */
    private void askFavouriteListLink() {
        final Context context = requireContext();
        final EditText input = new EditText(context);
        // the link is a secret: the keyboard shall not learn it or suggest it
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint(R.string.favourite_list_adopt_hint);
        FrameLayout frame = new FrameLayout(context);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        frame.setPadding(padding, 0, padding, 0);
        frame.addView(input);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.settings_favourite_list_adopt)
                .setMessage(R.string.favourite_list_adopt_explain)
                .setView(frame)
                .setPositiveButton(R.string.favourite_list_adopt, (d, which) -> {
                    setFavouriteListBusy();
                    ServerFavourites.adopt((RadioDroidApp) requireActivity().getApplication(), input.getText().toString(), this::onFavouriteListReport);
                })
                .setNeutralButton(R.string.favourite_list_paste, null)
                .setNegativeButton(R.string.action_cancel, null)
                .show();
        // set here and not in the builder: the dialog stays open
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence text = clip.getItemAt(0).coerceToText(context);
                input.setText(text == null ? "" : text.toString().trim());
            }
        });
    }

    private void showFavouriteListLink() {
        final String link = ServerFavourites.link(requireContext());
        if (link == null) {
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.settings_favourite_list_link)
                .setMessage(getString(R.string.favourite_list_link_warning) + "\n\n" + link)
                .setPositiveButton(R.string.favourite_list_link_copy, (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("RadioDroid", link));
                        Toast.makeText(getContext(), R.string.favourite_list_link_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /*
    private void setServersData(String[] list, ListPreference servers) {
        servers.setEntries(list);
        if (list.length > 0){
            servers.setDefaultValue(list[0]);
        }
        servers.setEntryValues(list);
    }

    void updateDnsList(final ListPreference lp){
        final AsyncTask<Void, Void, String[]> xxx = new AsyncTask<Void, Void, String[]>() {
            @Override
            protected String[] doInBackground(Void... params) {
                return RadioBrowserServerManager.getServerList(false);
            }

            @Override
            protected void onPostExecute(String[] result) {
                setServersData(result, lp);
                super.onPostExecute(result);
            }
        }.execute();
    }
    */

    @Override
    public void onResume() {
        super.onResume();
        getPreferenceManager().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);

        refreshToolbar();

        if(isToplevel())
            refreshToplevelIcons();

        if(findPreference("shareapp_package") != null)
            findPreference("shareapp_package").setSummary(getPreferenceManager().getSharedPreferences().getString("shareapp_package", ""));

        Preference batPref = getPreferenceScreen().findPreference(getString(R.string.key_ignore_battery_optimization));
        if (batPref != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) { // the second condition should already follow from the first
            updateBatteryPrefDescription(batPref);
        }
    }

    @Override
    public void onPause() {
        getPreferenceManager().getSharedPreferences().unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @RequiresApi(23)
    private void updateBatteryPrefDescription(Preference batPref) {
        PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
        if (pm.isIgnoringBatteryOptimizations(getContext().getPackageName())) {
            batPref.setSummary(R.string.settings_ignore_battery_optimization_summary_on);
        } else {
            batPref.setSummary(R.string.settings_ignore_battery_optimization_summary_off);
        }
    }

    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences,
                                          String key) {
        if (BuildConfig.DEBUG) {
            Log.d("AAA", "changed key:" + key);
        }
        if (key.equals("alarm_external")) {
            boolean active = sharedPreferences.getBoolean(key, false);
            if (active) {
                ApplicationSelectorDialog newFragment = new ApplicationSelectorDialog();
                newFragment.setCallback(this);
                newFragment.show(getActivity().getSupportFragmentManager(), "appPicker");
            }
        }
        // Android 12 and newer tell an app about a connected Bluetooth device only with this
        // permission, and "Resume on Bluetooth connection" needs to be told.
        if (key.equals("auto_resume_on_bluetooth_a2dp_connection")
                && sharedPreferences.getBoolean(key, false)
                && Build.VERSION.SDK_INT >= 31
                && ContextCompat.checkSelfPermission(requireContext(), "android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 0);
        }
        if (key.equals("theme_name") || key.equals("circular_icons") || key.equals("bottom_navigation")) {
            if (key.equals("circular_icons"))
                ((RadioDroidApp) getActivity().getApplication()).getFavouriteManager().updateShortcuts();
            getActivity().recreate();
        }
    }

    @Override
    public void onAppSelected(String packageName, String activityName) {
        if (BuildConfig.DEBUG) {
            Log.d("SEL", "selected:" + packageName + "/" + activityName);
        }
        SharedPreferences.Editor ed = getPreferenceManager().getSharedPreferences().edit();
        ed.putString("shareapp_package", packageName);
        ed.putString("shareapp_activity", activityName);
        ed.commit();

        findPreference("shareapp_package").setSummary(packageName);
    }
}
