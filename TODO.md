# TODO

Work packages for RadioDroid. This file is always written in English.

## How to use this file

- A feature is written down here as a work package **before** any code is written.
- A work package gets the next free number (`WP-001`, `WP-002`, ...). Numbers are never reused.
- Status is one of: `open`, `in progress`, `done`, `dropped`.
- Finished packages move to the "Done" section at the bottom. What users see of a change is
  written into `CHANGELOG.md`.

## Open

### WP-002: Streams and devices in the local network on Android 17

- **Status:** open
- **Branch:** –
- **Goal:** A station whose stream is in the local network plays on Android 17 and newer.
- **Background:** Since the app targets Android 17, a connection into the local network needs
  the permission `ACCESS_LOCAL_NETWORK`. The app asks for it only when MPD is switched on.
- **Scope:** ask for the permission when a stream in the local network is played. Cast in
  the `play` flavor is WP-008.

### WP-003: Start playing when a Bluetooth headset connects

- **Status:** open
- **Branch:** –
- **Goal:** Find out whether this still works on Android 12 and newer, and repair it if not.
- **Background:** Read in the code, not tried: the broadcasts about Bluetooth connections
  need the permission `BLUETOOTH_CONNECT` since Android 12, and the app does not ask for it.

### WP-004: The unit tests do not run

- **Status:** open
- **Branch:** –
- **Goal:** `./gradlew test` runs the tests in `app/src/test`.
- **Background:** The tests are written for JUnit 5, the build says `useJUnit()`, so the test
  tasks find no test.

### WP-005: A finished recording is missing in the list until a reload

- **Status:** open
- **Branch:** –
- **Goal:** A recording shows up in the list of the player as soon as it has ended.
- **Background:** Seen on Android 17. The list is read again when the recording ends, and
  the new file is not in it yet.

### WP-006: Try the build on an old phone

- **Status:** open
- **Branch:** –
- **Goal:** Know that the app still starts and plays on an old version of Android after the
  change to Gradle 8 and to target 37.
- **Background:** Tried so far on Android 17 only. The favourite lists of the servers
  (WP-001) too: their cryptography and their requests did not run on an old phone.

## Done

### WP-008: The Cast button is missing on Android 17

- **Status:** done (2027-01-01)
- **Branch:** `wp-008-cast-local-network`, merged into `master`
- Reported by the maintainer for 0.88: Cast devices are in the same Wi-Fi, the `play` flavor
  does not show the Cast button.
- Cause: since the app targets Android 17, Android blocks its access to the local network
  until the user allows it (`ACCESS_LOCAL_NETWORK`, shown as "Nearby devices"). Cast devices
  are found in the local network, and the button shows only when one is found. The app
  asked for the permission only when MPD is switched on.
- `CastHandler` of the `play` flavor asks for the permission at the start of the app, on
  Android 17 and newer, when Google Play services are there and the permission is missing,
  once per start. Cast is started only when the permission is there, and the main activity
  is built again once after "Allow". Two things were seen on the phone before that: with
  Cast started before the permission, and with Cast started right after it, the button
  stayed away until the phone was rotated or the app came back from the background.
  The `free` flavor has no Cast and does not ask.
- Not done: the output switcher of Android instead of the own Cast button, a newer Cast
  library (21.2.0 is in use).
- Tried by the maintainer on a phone with Android 17: the question comes, the button shows
  by itself after "Allow", casting works.

### WP-007: "About RadioDroid" in the settings does nothing

- **Status:** done (2027-01-01)
- **Branch:** `wp-007-about-screen`, merged into `master`
- Reported by the maintainer for 0.88: a tap on "About RadioDroid" (Settings, Other) did
  nothing.
- Cause: a pull request of October 2023 (#1174) commented out the click listener of the
  entry, with the note that `Preference.OnPreferenceClickListener` is deprecated. Deprecated
  is the class of `android.preference`; the settings use the one of `androidx.preference`.
  The change was in `master` since then, 0.88 is the first release that has it.
- The ten lines in `FragmentSettings.java` are code again. Tried by the maintainer on a
  phone: the About screen opens.
- Open: the other changes of that pull request (22 files) are in 0.88 too and were not
  looked through.

### WP-001: Favourite lists of the servers

- **Status:** done (2026-12-31)
- **Branch:** `wp-001-favourite-format`, merged into `master`
- The favourites of the app can be kept on the Radio Browser servers as a private, encrypted
  list, in the format of the servers, version 1 (`docs/favourite-lists.md` in
  `radiobrowser-api-rust`). Settings, "Favourites on the servers": sync by hand, the link
  of the list, use the list of another device (the link is pasted), switch off on this
  phone, end the list for all devices. Once switched on, the app syncs when the main screen
  comes to the front (at most every 15 minutes) and one minute after the last change of
  the favourites. When two devices have changed the list, the user is asked which
  favourites shall stay; nothing is merged.
- Code: `favouritelist/` (`FavouriteListFormat` the bytes, `FavouriteList` and
  `FavouriteListSync` the state and the calls, `OkHttpTransport`, `ServerFavourites` and
  `ServerFavouritesUi` the part of the app), `FragmentSettings.java`, `ActivityMain.java`.
  Tests: `./gradlew testFreeDebugUnitTest --tests '*favouritelist*'`;
  `FavouriteListLiveTest` runs only against an own test server that
  `RADIODROID_FAVOURITES_TEST_SERVER` names, never against a public server.
- Decided: the cryptography comes from BouncyCastle (`bcprov-jdk15to18`), the same on every
  version of Android (the release APK grew by 2.3 MB). Of a list only the uuids are taken:
  the data of a station comes from the phone or from the database of the servers. No QR
  scanner: it would need the camera permission and a scanner library.
- Tried on a phone with Android 17, together with the website: all entries of the settings,
  the sync on its own, the question. Not tried on an old phone (see WP-006).
- Left out: public lists; the pairing of the website; a way to get back the favourites that
  were saved before a version of a server replaced them (they are kept in the preferences
  under `favourites_before_server_version`).

### Build with Gradle 8 and target Android 17

- **Status:** done (2026-12-31)
- **Branch:** `gradle-8`, `target-37`, both merged into `master`
- Gradle 8.14, Android Gradle plugin 8.13, the build runs with Java 17 and 21. Target API
  level 37, so that Google Play Protect does not warn at the install on a current phone.
  Tried on a phone with Android 17: install, look, notification, alarm, recording.
