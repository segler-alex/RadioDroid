package net.programmierecke.radiodroid2.utils;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;

import org.json.JSONObject;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class AppUpdateManager {
    private static final String TAG = "AppUpdate";
    private static final String UPDATE_JSON_URL = "https://raw.githubusercontent.com/daniellos525/RadioDroid-daniellos525/main/update.json";

    public static void checkForUpdates(Context context, boolean showNoUpdateToast) {
        RadioDroidApp app = (RadioDroidApp) context.getApplicationContext();
        OkHttpClient client = app.getHttpClient();

        Request request = new Request.Builder().url(UPDATE_JSON_URL).build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e(TAG, "Update check failed: " + e.getMessage());
                if (showNoUpdateToast) {
                    new Handler(Looper.getMainLooper()).post(() -> 
                        Toast.makeText(context, R.string.error_list_update, Toast.LENGTH_SHORT).show());
                }
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                if (!response.isSuccessful()) return;
                try (ResponseBody body = response.body()) {
                    if (body == null) return;
                    
                    String jsonData = body.string();
                    JSONObject json = new JSONObject(jsonData);
                    int serverVersionCode = json.getInt("versionCode");
                    String serverVersionName = json.getString("versionName");
                    String downloadUrl = json.getString("url");
                    String changelog = json.optString("changelog", "");

                    PackageManager pm = context.getPackageManager();
                    PackageInfo pInfo = pm.getPackageInfo(context.getPackageName(), 0);
                    
                    long currentVersionCode;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        currentVersionCode = pInfo.getLongVersionCode();
                    } else {
                        currentVersionCode = pInfo.versionCode;
                    }

                    if (serverVersionCode > currentVersionCode) {
                        new Handler(Looper.getMainLooper()).post(() -> 
                            showUpdateDialog(context, serverVersionName, downloadUrl, changelog));
                    } else if (showNoUpdateToast) {
                        new Handler(Looper.getMainLooper()).post(() -> 
                            Toast.makeText(context, R.string.network_check_ok, Toast.LENGTH_SHORT).show());
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Failed to parse update JSON: " + e.getMessage());
                }
            }
        });
    }

    private static void showUpdateDialog(Context context, String versionName, String downloadUrl, String changelog) {
        new AlertDialog.Builder(context)
                .setTitle("Nowa wersja: " + versionName)
                .setMessage("Dostępna jest nowa wersja aplikacji. Czy chcesz ją pobrać?\n\n" + changelog)
                .setPositiveButton("Pobierz", (dialog, which) -> downloadAndInstall(context, downloadUrl, versionName))
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private static void downloadAndInstall(Context context, String url, String versionName) {
        Toast.makeText(context, "Rozpoczynanie pobierania...", Toast.LENGTH_SHORT).show();
        
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
        request.setTitle("RadioDroid Update " + versionName);
        request.setDescription("Pobieranie nowej wersji...");
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "RadioDroid_Update_" + versionName + ".apk");
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);

        DownloadManager manager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) return;
        
        long downloadId = manager.enqueue(request);

        BroadcastReceiver onComplete = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (downloadId == id) {
                    installApk(context, manager.getUriForDownloadedFile(downloadId));
                    context.unregisterReceiver(this);
                }
            }
        };
        
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        ContextCompat.registerReceiver(context, onComplete, filter, ContextCompat.RECEIVER_EXPORTED);
    }

    private static void installApk(Context context, Uri apkUri) {
        if (apkUri == null) return;
        
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        context.startActivity(intent);
    }
}
