# Edge-to-Edge Layout Adaptation

Modern Android versions (Android 15+) enforce edge-to-edge display. This plan aims to properly adapt the application to this mode, ensuring that content flows behind system bars while remaining accessible and properly padded.

## User Review Required

> [!IMPORTANT]
> This change will enable full "Edge-to-Edge" support. The status bar and navigation bar will become transparent/translucent, and the app will manage its own padding for these areas. This provides a more modern look but requires careful management of UI insets.

## Proposed Changes

### [Dependencies]

#### [MODIFY] [build.gradle (app)](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/build.gradle)
- Add `androidx.activity:activity:1.9.0` (or latest stable) to support `EdgeToEdge.enable()`.

### [Activity Main]

#### [MODIFY] [ActivityMain.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ActivityMain.java)
- Call `EdgeToEdge.enable(this)` in `onCreate` before `setContentView`.
- Use `ViewCompat.setOnApplyWindowInsetsListener` on the root view to:
    - Apply top padding (status bar) to the `AppBarLayout`.
    - Apply bottom padding (navigation bar) to the `BottomNavigationView`.
    - Handle the display cutout (notch) for the full-screen player bottom sheet.

### [Layouts]

#### [MODIFY] [layout_main.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/layout/layout_main.xml)
- Ensure root containers don't use `fitsSystemWindows="true"` if we are handling insets manually in code, or ensure they propagate them correctly.
- Set `android:clipToPadding="false"` where necessary to allow background elements to flow behind bars.

#### [MODIFY] [layout_player_full.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/layout/layout_player_full.xml)
- Update layout to account for top and bottom insets dynamically.
- Specifically, the top info area and the bottom playback controls should respect system insets.

## Verification Plan

### Automated Tests
- Build verification: `./gradlew assembleDebug`

### Manual Verification
- Verify on Samsung S23 (or emulator with Android 15/16).
- Check that the Status Bar is transparent and the app background flows behind it.
- Check that the Navigation Bar is transparent and content/background flows behind it.
- Ensure the Toolbar/AppBar has correct top padding (doesn't overlap with time/battery icons).
- Ensure the Bottom Navigation has correct bottom padding (doesn't overlap with the gesture handle).
- Expand the player bottom sheet and verify it respects the bottom gesture area.
