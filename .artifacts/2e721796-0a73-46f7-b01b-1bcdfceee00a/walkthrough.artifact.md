# Version Increment and APK Generation Walkthrough

The application version has been successfully updated and a new APK has been generated.

## Changes Made

### Version Update
In [app/build.gradle](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/build.gradle):
- `versionCode` was changed from `111` to `112`.
- `versionName` was changed from `1.1.2` to `1.1.3`.

## Build Results

The build was executed using the command:
```bash
./gradlew :app:assembleFreeDebug
```

### Generated APK Location
The generated APK file is located at:
[RadioDroid-free-debug-DEV-1.1.3-No commit hash.apk](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/build/outputs/apk/free/debug/RadioDroid-free-debug-DEV-1.1.3-No commit hash.apk)

> [!NOTE]
> The filename includes "No commit hash" because the build environment did not have access to git metadata at the time of the build.
