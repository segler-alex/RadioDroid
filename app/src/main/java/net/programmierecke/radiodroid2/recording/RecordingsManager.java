package net.programmierecke.radiodroid2.recording;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

import net.programmierecke.radiodroid2.BuildConfig;
import net.programmierecke.radiodroid2.R;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Observable;

/* TODO: Actually have info about recording by storing them in the database and matching with files on disk.
 */
public class RecordingsManager {
    private final static String TAG = "Recordings";
    private DateFormat dateFormatter = new SimpleDateFormat("yyyy.MM.dd", Locale.US);
    private DateFormat timeFormatter = new SimpleDateFormat("HH.mm", Locale.US);

    private class RecordingsObservable extends Observable {
        @Override
        public synchronized boolean hasChanged() {
            return true;
        }
    }

    private Observable savedRecordingsObservable = new RecordingsObservable();

    private class RunningRecordableListener implements RecordableListener {
        private RunningRecordingInfo runningRecordingInfo;
        private boolean ended;
        private long lastFlushBytes;

        private RunningRecordableListener(@NonNull RunningRecordingInfo runningRecordingInfo) {
            this.runningRecordingInfo = runningRecordingInfo;
        }

        @Override
        public void onBytesAvailable(byte[] buffer, int offset, int length) {
            try {
                runningRecordingInfo.getOutputStream().write(buffer, offset, length);
                runningRecordingInfo.setBytesWritten(runningRecordingInfo.getBytesWritten() + length);

                if (runningRecordingInfo.getBytesWritten() - lastFlushBytes >= 65536) {
                    runningRecordingInfo.getOutputStream().flush();
                    lastFlushBytes = runningRecordingInfo.getBytesWritten();
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "Recording flushed, total bytes: " + runningRecordingInfo.getBytesWritten());
                    }
                }
            } catch (IOException e) {
                Log.e(TAG, "Error writing recording bytes: " + e.getMessage());
                runningRecordingInfo.getRecordable().stopRecording();
            }
        }

        @Override
        public void onRecordingEnded() {
            if (ended) {
                return;
            }

            ended = true;

            try {
                runningRecordingInfo.getOutputStream().flush();
                runningRecordingInfo.getOutputStream().getFD().sync();
            } catch (IOException e) {
                Log.e(TAG, "Error flushing recording: " + e.getMessage());
            }

            try {
                runningRecordingInfo.getOutputStream().close();
            } catch (IOException e) {
                Log.e(TAG, "Error closing recording: " + e.getMessage());
            }

            RecordingsManager.this.stopRecording(runningRecordingInfo.getRecordable());
        }
    }

    private Map<Recordable, RunningRecordingInfo> runningRecordings = new HashMap<>();
    private ArrayList<DataRecording> savedRecordings = new ArrayList<>();

    public void record(@NonNull Context context, @NonNull Recordable recordable) {
        if (!recordable.canRecord()) {
            Log.w(TAG, "Cannot record: canRecord() returned false");
            return;
        }

        if (!runningRecordings.containsKey(recordable)) {
            Log.d(TAG, "Starting new recording...");
            RunningRecordingInfo info = new RunningRecordingInfo();

            info.setRecordable(recordable);
            info.setStartTimeMillis(System.currentTimeMillis());

            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());

            final Map<String, String> formattingArgs = new HashMap<>(recordable.getRecordNameFormattingArgs());

            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(System.currentTimeMillis());

            final Date currentTime = calendar.getTime();

            String dateStr = dateFormatter.format(currentTime);
            String timeStr = timeFormatter.format(currentTime);

            List<String> nameParts = new ArrayList<>();
            if (prefs.getBoolean("record_name_include_station", true)) {
                String val = formattingArgs.get("station");
                if (!TextUtils.isEmpty(val) && !"-".equals(val)) nameParts.add(val);
            }
            if (prefs.getBoolean("record_name_include_artist", true)) {
                String val = formattingArgs.get("artist");
                if (!TextUtils.isEmpty(val) && !"-".equals(val)) nameParts.add(val);
            }
            if (prefs.getBoolean("record_name_include_track", true)) {
                String val = formattingArgs.get("track");
                if (!TextUtils.isEmpty(val) && !"-".equals(val)) nameParts.add(val);
            }
            if (prefs.getBoolean("record_name_include_date", false)) {
                nameParts.add(dateStr);
            }
            if (prefs.getBoolean("record_name_include_time", false)) {
                nameParts.add(timeStr);
            }

            String recordTitle;
            if (nameParts.isEmpty()) {
                recordTitle = context.getString(R.string.recording_fallback_name);
            } else {
                recordTitle = TextUtils.join(" - ", nameParts);
            }

            //TODO: check available disk space here

            String saveDir = RecordingsManager.getRecordDir();
            if (prefs.getBoolean("recording_separate_folders", false)) {
                String stationName = formattingArgs.get("station");
                if (stationName != null && !stationName.isEmpty()) {
                    File stationFolder = new File(saveDir, stationName);
                    if (!stationFolder.exists()) {
                        if (!stationFolder.mkdirs()) {
                            Log.e(TAG, "could not create station dir:" + stationFolder.getAbsolutePath());
                        } else {
                            saveDir = stationFolder.getAbsolutePath();
                        }
                    } else {
                        saveDir = stationFolder.getAbsolutePath();
                    }
                }
            }

            String extension = recordable.getExtension();
            String fileName = String.format(Locale.US, "%s.%s", recordTitle, extension);
            File file = new File(saveDir, fileName);
            int n = 1;
            while (file.exists()) {
                fileName = String.format(Locale.US, "%s (%d).%s", recordTitle, n++, extension);
                file = new File(saveDir, fileName);
            }

            info.setTitle(recordTitle);
            info.setFileName(fileName);

            String filePath = file.getAbsolutePath();
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Starting recording to: " + filePath);
            }
            try {
                info.setOutputStream(new FileOutputStream(filePath));
            } catch (FileNotFoundException e) {
                Log.e(TAG, "Recording file not found: " + filePath, e);
                return;
            }

            recordable.startRecording(new RunningRecordableListener(info));

            runningRecordings.put(recordable, info);
            Log.d(TAG, "Recording started successfully: " + info.getFileName());
        }
    }

    public boolean isRecording(@NonNull Recordable recordable) {
        return runningRecordings.containsKey(recordable);
    }

    public long getRecordingStartTimeMillis(@NonNull Recordable recordable) {
        RunningRecordingInfo info = runningRecordings.get(recordable);
        if (info != null) {
            return info.getStartTimeMillis();
        }
        return 0;
    }

    public void stopRecording(@NonNull Recordable recordable) {
        recordable.stopRecording();

        runningRecordings.remove(recordable);

        updateRecordingsList();
    }

    public RunningRecordingInfo getRecordingInfo(Recordable recordable) {
        return runningRecordings.get(recordable);
    }

    public Map<Recordable, RunningRecordingInfo> getRunningRecordings() {
        return Collections.unmodifiableMap(runningRecordings);
    }

    public List<DataRecording> getSavedRecordings() {
        return new ArrayList<>(savedRecordings);
    }

    public Observable getSavedRecordingsObservable() {
        return savedRecordingsObservable;
    }

    public static String getRecordDir() {
        String pathRecordings = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC) + "/Recordings";
        File folder = new File(pathRecordings);
        if (!folder.exists()) {
            if (!folder.mkdirs()) {
                Log.e(TAG, "could not create dir:" + pathRecordings);
            }
        }
        return pathRecordings;
    }

    public void updateRecordingsList() {
        String path = getRecordDir();
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Updating recordings from " + path);
        }

        savedRecordings.clear();

        File folder = new File(path);
        addRecordingsFromFolder(folder);

        Collections.sort(savedRecordings, (o1, o2) -> {
            if (o1.Time == null) return 1;
            if (o2.Time == null) return -1;
            return Long.compare(o2.Time.getTime(), o1.Time.getTime());
        });

        savedRecordingsObservable.notifyObservers();
    }

    private void addRecordingsFromFolder(File folder) {
        File[] files = folder.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) {
                    addRecordingsFromFolder(f);
                } else if (f.isFile() && !f.getName().startsWith(".")) {
                    DataRecording dr = new DataRecording();
                    dr.Name = f.getName();
                    dr.FilePath = f.getAbsolutePath();
                    dr.Time = new Date(f.lastModified());
                    savedRecordings.add(dr);
                }
            }
        } else {
            Log.e(TAG, "Could not enumerate files in folder: " + folder.getAbsolutePath());
        }
    }
}
