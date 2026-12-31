# TODO

Work packages for RadioDroid. This file is always written in English.

## How to use this file

- A feature is written down here as a work package **before** any code is written.
- A work package gets the next free number (`WP-001`, `WP-002`, ...). Numbers are never reused.
- Status is one of: `open`, `in progress`, `done`, `dropped`.
- Finished packages move to the "Done" section at the bottom. What users see of a change is
  written into `CHANGELOG.md`.

## Open

### WP-001: Favourite lists of the servers

- **Status:** in progress
- **Branch:** `wp-001-favourite-format` (all pieces, with the changelog entry, not merged)
- **Goal:** The favourites of the app can be kept on the Radio Browser servers as a private,
  encrypted list, so that they survive a new phone and can be shared with the website and with
  other devices.
- **Background:** The format is the one of the servers, version 1
  (`docs/favourite-lists.md` in `radiobrowser-api-rust`). The stations are encrypted on the
  phone, a server stores bytes it can not read. The website and the Rust library
  `radiobrowser` already use it.
- **Scope**, proposal (Claude, 2026-12-31), in pieces that are finished one after the other:
  1. The format in Java without any screen: the keys from the seed, the envelope, encryption
     and decryption. Checked against the test vectors of the server
     (`docs/favourite-lists-vectors.json`).
     **Built** (2026-12-31): `favouritelist/FavouriteListFormat.java` with 12 tests that run
     with `./gradlew testFreeDebugUnitTest`. Nothing in the app uses it yet.
  2. The calls to a server: read, write, and the rule for a conflict (the version of the
     server wins or the user is asked, nothing is merged). Tried against a local server with a
     throwaway database, never against the public servers.
     **Built** (2026-12-31): `FavouriteList` (the secret, the stations of the device and what
     is known about the copy of the servers, stored as one text, the link),
     `FavouriteListSync` (the exchange and its outcomes: unchanged, uploaded, downloaded,
     conflict, ended) and `OkHttpTransport`. 23 tests against servers in memory, and
     `FavouriteListLiveTest` against a local server (it runs only when
     `RADIODROID_FAVOURITES_TEST_SERVER` names one). Nothing in the app uses it yet.
  3. In the app: switching it on, the exchange when the favourites change and at the start,
     the question when two devices have changed the list. The local favourites are saved
     before a version of a server replaces them. In two pieces:
     - 3a, by hand. **Built** (2026-12-31). Tried on a phone (Android 17): making the list
       and opening its link in a browser on the phone, the website shows the favourites;
       a change on both sides brings the question, and with "This phone" the website
       gets the favourites of the phone; a station added on the website arrives in the
       favourites of the phone. Not tried: "Servers" in the question. The entry "Favourites
       on the servers" in the settings with "Sync favourites now" (makes the list at the
       first time, asks when two devices have changed it) and "Link of the list"
       (`favouritelist/ServerFavourites.java`, `FragmentSettings.java`). Of a list only
       the uuids are taken; the data of a station comes from the phone or from the
       database of the servers.
     - 3b, on its own. **Built** (2026-12-31), tried on a phone (Android 17, all four
       cases: at the start, after a change, a change of the website, the question): the
       exchange when
       the main screen comes to the front (at most every 15 minutes) and one minute after
       the last change of the favourites. What does not work is not told. A conflict is
       asked by the main screen, also when it was found while the app was not in front
       (decided 2026-12-31).
     - 3c, switching it off. **Built** (2026-12-31), both tried on a phone (Android 17):
       "Switch off on this phone" (the phone forgets the list, the list stays on the
       servers) and "End
       the list for all devices" (`FavouriteListSync.end()`, tried against a local server).
     - Open for piece 3: no way to get back the favourites that were saved before a
       version of a server replaced them (they are kept in the preferences under
       `favourites_before_server_version`).
  4. A second device: take over a list from a link.
     **Built** (2026-12-31), works on a phone (Android 17): "Use the list of another device" in
     the settings, the link is pasted. A phone with favourites gets the question which ones
     shall stay. No QR scanner (decided 2026-12-31): it would need the camera permission
     and a scanner library, and the camera app of a phone reads the QR code of the website
     and gives the link.
- **Out of scope:** public lists; the pairing of the website (later, as its own package).
- **Decided** (2026-12-31): the cryptography comes from BouncyCastle
  (`bcprov-jdk15to18`), not from the platform, so that it is the same on every version of
  Android and can be tested without a phone. The release APK grows by 2.3 MB (10.4 to
  12.7 MB). The feature is offered on every version the app supports.
- **Acceptance:** a list made on the phone can be read on the website with its link and the
  other way round; a change on one device arrives on the other; a conflict loses no
  favourites without a question.

### WP-002: Streams and devices in the local network on Android 17

- **Status:** open
- **Branch:** –
- **Goal:** A station whose stream is in the local network plays on Android 17 and newer.
- **Background:** Since the app targets Android 17, a connection into the local network needs
  the permission `ACCESS_LOCAL_NETWORK`. The app asks for it only when MPD is switched on.
- **Scope:** ask for the permission when a stream in the local network is played; look at
  Cast in the `play` flavor for the same rule.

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
- **Background:** Tried so far on Android 17 only.

## Done

### Build with Gradle 8 and target Android 17

- **Status:** done (2026-12-31)
- **Branch:** `gradle-8`, `target-37`, both merged into `master`
- Gradle 8.14, Android Gradle plugin 8.13, the build runs with Java 17 and 21. Target API
  level 37, so that Google Play Protect does not warn at the install on a current phone.
  Tried on a phone with Android 17: install, look, notification, alarm, recording.
