# Add Navigation Shortcuts to Home Screen

Introduce a row of interactive navigation shortcuts on the Home screen to quickly access Favorites, Recently Played, and Local stations.

## User Review Required

> [!NOTE]
> The shortcuts will be placed immediately below the personalized greeting on the Home screen.

## Proposed Changes

### [UI Components]

#### [NEW] [item_home_navigation_shortcuts.xml](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/res/layout/item_home_navigation_shortcuts.xml)
- A horizontal layout containing three items:
    - **Ulubione** (Star icon)
    - **Ostatnie** (History/Clock icon)
    - **Lokalne** (Globe or List icon)
- Each item will have a subtle background and vertical orientation (icon above text).

### [Logic]

#### [MODIFY] [HomeAdapter.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/station/HomeAdapter.java)
- Add a new view type `TYPE_NAVIGATION_SHORTCUTS`.
- Implement a `ShortcutViewHolder` to handle the new layout.
- Pass a callback to handle shortcut clicks.

#### [MODIFY] [FragmentHome.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/station/FragmentHome.java)
- Register the new `TYPE_NAVIGATION_SHORTCUTS` in the adapter.
- Implement the click logic to call `ActivityMain.onNavigationItemSelected` or equivalent to switch tabs.

#### [MODIFY] [ActivityMain.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ActivityMain.java)
- Ensure `selectMenuItem(id)` or `onNavigationItemSelected(menuItem)` is accessible or expose a helper method to switch fragments from within fragments.

## Verification Plan

### Manual Verification
- Open the Home screen.
- Verify the three shortcuts are visible under the greeting.
- Click each shortcut and verify it navigates to the correct tab (Ulubione, Historia, Stacje/Lokalne).
