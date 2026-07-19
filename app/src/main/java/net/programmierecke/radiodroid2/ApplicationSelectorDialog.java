package net.programmierecke.radiodroid2;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.fragment.app.DialogFragment;

import net.programmierecke.radiodroid2.interfaces.IApplicationSelected;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class ApplicationSelectorDialog extends DialogFragment {

    private IApplicationSelected callback;

    public void setCallback(IApplicationSelected callback) {
        this.callback = callback;
    }

    private static class AppInfo {
        String appName;
        String packageName;
        String activityName;
        Drawable icon;
    }

    private class AppAdapter extends BaseAdapter {
        private final List<AppInfo> appList;
        private final LayoutInflater inflater;

        AppAdapter(Context context, List<AppInfo> appList) {
            this.appList = appList;
            this.inflater = LayoutInflater.from(context);
        }

        @Override
        public int getCount() {
            return appList.size();
        }

        @Override
        public Object getItem(int position) {
            return appList.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = inflater.inflate(R.layout.list_item_app_selector, parent, false);
            }

            AppInfo appInfo = appList.get(position);
            ImageView imageView = convertView.findViewById(R.id.appIcon);
            TextView textView = convertView.findViewById(R.id.appName);

            imageView.setImageDrawable(appInfo.icon);
            textView.setText(appInfo.appName);

            return convertView;
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        PackageManager pm = context.getPackageManager();

        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> resolveInfos = pm.queryIntentActivities(intent, 0);
        List<AppInfo> appList = new ArrayList<>();

        for (ResolveInfo resolveInfo : resolveInfos) {
            AppInfo appInfo = new AppInfo();
            appInfo.appName = resolveInfo.loadLabel(pm).toString();
            appInfo.packageName = resolveInfo.activityInfo.packageName;
            appInfo.activityName = resolveInfo.activityInfo.name;
            appInfo.icon = resolveInfo.loadIcon(pm);
            appList.add(appInfo);
        }

        Collections.sort(appList, Comparator.comparing(a -> a.appName.toLowerCase(Locale.getDefault())));

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context, Utils.getAlertDialogThemeResId(context));
        builder.setTitle(R.string.alert_select_external_alarm_app);

        if (appList.isEmpty()) {
            builder.setMessage(R.string.no_audio_apps_found);
        } else {
            ListView listView = new ListView(context);
            listView.setAdapter(new AppAdapter(context, appList));
            listView.setOnItemClickListener((parent, view, position, id) -> {
                AppInfo selectedApp = appList.get(position);
                if (callback != null) {
                    callback.onAppSelected(selectedApp.packageName, selectedApp.activityName);
                }
                dismiss();
            });
            builder.setView(listView);
        }

        builder.setNegativeButton(android.R.string.cancel, (dialog, which) -> {
            if (callback != null) {
                callback.onAppSelectionCancelled();
            }
            dismiss();
        });

        return builder.create();
    }
}
