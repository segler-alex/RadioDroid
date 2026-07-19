# Application Modernization and Cleanup

This plan expands on the initial crash fixes to include a broader modernization of the UI to Material 3 and cleanup of obsolete code/settings.

## User Review Required

> [!IMPORTANT]
> Some hardcoded colors in layouts will be replaced with theme attributes. This ensures consistent look between light/dark modes but might slightly change some specific UI shades.

## Proposed Changes

### [app] Core & Infrastructure

#### [MODIFY] [Utils.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/Utils.java)
- Fix `getAlertDialogThemeResId` to return valid resources (`R.style.AlertTheme`).
- Fix `getThemeResId` logic if needed for better M3 support.

#### [MODIFY] [styles.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/values/styles.xml)
- Add missing AppCompat compatibility attributes (`alertDialogTheme`, `windowActionBar`, `windowNoTitle`).
- Standardize `AlertTheme` and `DialogTheme`.

### [app] UI Modernization (Material 3)

#### [MODIFY] [list_item_station.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/layout/list_item_station.xml)
- Replace hardcoded hex colors (`#FFFFFF`, `#B0BEC5`) with M3 theme attributes (`?attr/colorOnSurface`, `?attr/colorOnSurfaceVariant`).

#### [MODIFY] [layout_player_full.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/layout/layout_player_full.xml)
- Replace hardcoded background colors with `?attr/colorSurface`.
- Replace legacy `CardView` with `MaterialCardView`.
- Update text colors to use `?attr/colorOnSurface` tokens.

#### [MODIFY] [ItemAdapterStation.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/station/ItemAdapterStation.java)
- Replace hardcoded colors for station status (deleted/broken) with theme-aware colors or alpha-blended values.
- Clean up `setupIcon` manual background setting.

#### [MODIFY] [DatabaseUpdateProgressDialog.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ui/DatabaseUpdateProgressDialog.java)
- Switch to `MaterialAlertDialogBuilder`.
- Remove manual color/background settings that are now handled by the M3 theme.

### [app] Settings Cleanup

#### [MODIFY] [FragmentSettings.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/FragmentSettings.java)
- Migrate all remaining `AlertDialog.Builder` calls to `MaterialAlertDialogBuilder`.
- Ensure settings like `circular_icons` interact correctly with M3 `ShapeableImageView`.

#### [MODIFY] [FragmentPlayerFull.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/FragmentPlayerFull.java)
- Enhance URL validation for Picasso (Fix for "Path must not be empty").

## Verification Plan

### Automated Tests
- Run Gradle build to ensure no resource or code errors.

### Manual Verification
- **Settings**: Verify that changing theme, circular icons, and compact style still reflects in the UI.
- **Player**: Open full player, verify background and text legibility in both light and dark modes.
- **Dialogs**: Trigger database update, sort menu, and sleep timer. Ensure no crashes and M3 styling.
