# Implementation Plan - Fix Database Update Crash and Memory Issues

The application crashes when starting a database update due to a theme/inflation issue in the progress dialog. Additionally, there are potential issues with foreground service declarations for Android 14+ and high memory usage during the update process.

## User Review Required

> [!IMPORTANT]
> The fix involves changing the `DatabaseUpdateProgressDialog` to use `androidx.appcompat.app.AlertDialog` instead of `android.app.AlertDialog`. This is necessary for compatibility with the Material 3 theme.

## Proposed Changes

### UI Fixes

#### [MODIFY] [DatabaseUpdateProgressDialog.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ui/DatabaseUpdateProgressDialog.java)
- Change imports from `android.app.AlertDialog` and `android.app.Dialog` to `androidx.appcompat.app.AlertDialog` and `androidx.appcompat.app.Dialog`.
- Ensure the dialog is created using the AppCompat builder.

### Database Sync Optimization

#### [MODIFY] [RadioStationRepository.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/database/RadioStationRepository.java)
- Optimize `syncAllStationsFromNetworkInternal` to insert stations into the temporary database in batches *during* the download process instead of collecting all 60,000+ stations in an `ArrayList` in memory.
- This will significantly reduce memory pressure and prevent the app from being killed by the Low Memory Killer (LMK).

### Manifest Fixes

#### [MODIFY] [AndroidManifest.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/AndroidManifest.xml)
- Double-check and ensure `SystemForegroundService` is correctly declared with `android:foregroundServiceType="dataSync"`.
- Ensure `FOREGROUND_SERVICE_DATA_SYNC` permission is present (already verified).

## Verification Plan

### Automated Tests
- Build the project to ensure no compilation errors: `./gradlew assembleDebug`

### Manual Verification
1. Deploy the app to the device.
2. Go to Settings -> Local Database -> Update Database.
3. Verify that the progress dialog appears without crashing.
4. Verify that the update process completes successfully.
5. Monitor memory usage during the update to ensure it stays within reasonable limits.
