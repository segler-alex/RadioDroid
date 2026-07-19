# Implementation Plan - Final Polish, Warning Resolution, and Language Addition

This plan aims to provide a perfectly clean codebase and fulfill the user request to add Polish to the language selection menu.

## User Review Required

> [!IMPORTANT]
> I will be migrating `onBackPressed()` to the modern `OnBackPressedDispatcher` in `ActivityMain.java`. This is required for Android 13+ "Predictive Back" support.
> I will also be adding "Polish" to the app language settings, which involves modifications to XML resource files and Java logic.

## Proposed Changes

### 🇵🇱 Language Selection: Polish Addition

#### [MODIFY] [arrays.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/values/arrays.xml)
- Add `@string/language_polish` to `language_entries`.
- Add `pl` to `language_values`.

#### [MODIFY] [strings.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/values/strings.xml)
- Add `<string name="language_polish">Polish</string>`.

#### [MODIFY] [values-pl/strings.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/values-pl/strings.xml)
- Add `<string name="language_polish">Polski</string>`.

#### [MODIFY] [ActivityMain.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ActivityMain.java)
- Update `initAppLanguage()` to handle the `pl` case.

#### [MODIFY] [FragmentSettings.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/FragmentSettings.java)
- Update `updateAppLanguage()` to handle the `pl` case.

### 🛡️ Security and Permissions

#### [MODIFY] [HeadsetConnectionReceiver.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/service/HeadsetConnectionReceiver.java)
- Add runtime check for `Manifest.permission.BLUETOOTH_CONNECT` before accessing Bluetooth device names.

#### [MODIFY] [EqualizerActivity.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ui/EqualizerActivity.java)
- Set package on broadcast intents to fix `UnsafeImplicitIntentLaunch`.

### 🚀 Modernizing APIs (Deprecations)

#### [MODIFY] [ActivityMain.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ActivityMain.java)
- Migrate `onBackPressed()` to `OnBackPressedDispatcher`.

#### [MODIFY] [PlayerSelectorAdapter.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/players/selector/PlayerSelectorAdapter.java)
- Fix `WrongViewCast` (AppCompatImageButton -> ImageButton).

#### [MODIFY] [ItemAdapterStation.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/station/ItemAdapterStation.java)
- Fix RecyclerView position warning by using `getBindingAdapterPosition()`.

### 🧹 General Cleanup

#### [MODIFY] Multiple Files
- Replace `.commit()` with `.apply()` in SharedPreferences.
- Fix `DefaultLocale` warnings by specifying `Locale.ROOT` or `Locale.getDefault()`.
- Replace `...` with `…` in `strings.xml` files.
- Replace redundant `left/right` attributes with `start/end` in layout XMLs.

## Verification Plan

### Automated Tests
- Run `gradlew assembleFreeDebug` to ensure compilation success.
- Run `gradlew lintFreeDebug` and verify that critical errors are gone.

### Manual Verification
- **Language Settings**: Verify that selecting "Polski" in settings actually changes the app language.
- **Back Button**: Test back navigation from player sheet and activity.
- **Bluetooth**: Verify headset connect/disconnect logic still works.
