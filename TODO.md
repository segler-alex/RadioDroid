# TODO

Work packages for RadioDroid. This file is always written in English.

## How to use this file

- A feature is written down here as a work package **before** any code is written.
- A work package gets the next free number (`WP-001`, `WP-002`, ...). Numbers are never reused.
- Status is one of: `open`, `in progress`, `done`, `dropped`.
- Finished packages move to the "Done" section at the bottom. What users see of a change is
  written into `CHANGELOG.md`.

## Open

### WP-013: A malformed `ice-audio-info` header

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **Seen:** while reading pull request #1269. Read in the code, not tried, and no user
  reported it.
- `ShoutcastInfo.splitAudioInfo()` splits the stream header `ice-audio-info` at ";" and
  expects a "=" in every part. A part without one (for example `ice-audio-info: foo` or a
  leading ";") makes `substring(0, -1)` throw. The header is set by the station.
- The old player (`StreamProxy`) catches the exception and retries. The ExoPlayer path
  (`IcyDataSource.connect()`) does not catch it; what the player does then was not tried,
  most likely the station does not play.
- **Proposal:** skip a part without "=" (one check in the loop). Pull request #1269
  contains such a check together with a larger feature; it was left open on purpose.

### WP-014: A setting to switch the click off

- **Status:** open (wanted by the maintainer, 2027-01-01; not cut into pieces and not
  built yet)
- **From:** issue #232 (2017), which asks for a privacy setting for the click.
- **Today:** every time a station starts, the app asks the server for the stream address
  with `json/url/<uuid>` (`Utils.getRealStationLink()`; used by playing, the alarm, the
  share action and the external player). That request is what counts as a click. There is
  no setting for it.
- **Wanted:** a setting "Send clicks", on by default. With it switched off the app sends
  no click.
- **To decide before building:**
  - Where the stream address comes from when the setting is off. The station data of a
    list holds one (`StreamUrl`), but a favourite keeps the data from the time it was
    added (issue #154), so its address can be outdated. Reading the station again by its
    uuid gives the current address without a click.
  - Whether the setting gets a section of its own in the settings, as the issue asks.
- **Related:** issue #403. When no server answers, a station does not start, also a
  favourite whose stream address the app has saved: there is no fallback to the saved
  address. The answer to the first question above decides this case too.

### WP-015: A crash after "Allow" when favourites are saved or loaded the first time

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #778 (2020, version 0.82, Android 6 and 9, with a stack trace). Read in
  the code, not tried: there was no old phone and no emulator to try it with.
- `ActivityMain.onRequestPermissionsResult()` calls `SaveFavourites()` or
  `LoadFavourites()` when the storage permission was granted. Both show a dialog fragment
  of the library `file-dialogs`. At this moment the state of the activity is saved, so
  the fragment transaction throws `IllegalStateException: Can not perform this action
  after onSaveInstanceState`. The stack trace of the issue names exactly this path.
- Only the first try is hit: the second one finds the permission granted and shows the
  dialog without the question. And only older Android versions: a current Android does
  not grant `WRITE_EXTERNAL_STORAGE`, and the app uses the file dialog of the system
  (`SaveFavouritesSimple()`, `LoadFavouritesSimple()`).
- **To decide before building:** how the dialog is shown after the question (for example
  only when the activity is resumed again), and how the fix can be tried.

### WP-016: A new recording replaces a file with the same name

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #792 (2020). Read in the code, not tried.
- `RecordingsManager.record()` builds the file name from the name format of the settings
  and opens the file with `new FileOutputStream(filePath)`, which replaces an existing
  file without a question. The time in the name (`timeFormatter`, `HH-mm`) has hours and
  minutes only.
- Two cases. Two recordings of the same station in the same minute (the issue). And the
  name format `${station}_${artist}_${track}` has no date and no time: for a station
  that sends no titles every recording gets the same name, so each one replaces the one
  before (seen while reading, nobody reported it).
- **To decide before building:** what a second file with the same name is called (for
  example a number at the end), and whether the time in the name gets seconds.

### WP-017: The names of the countries are English in every language

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #795 (2020). Read in the code, not tried.
- `CountryCodeDictionary` reads `res/raw/countries.json`, one list with English names,
  and `FragmentCategories` shows the name for the country code of an entry. The names are
  not part of the translations in `values-<language>/`, so a device in another language
  shows "Germany" and "Austria" too.
- **Proposal:** take the name from Android for the language of the device
  (`new Locale("", code).getDisplayCountry()`) and keep the list as the fallback for a
  code that Android has no name for. Not tried: what old Android versions return for the
  codes of the list.
- **To decide before building:** nothing known yet. The list is sorted by the shown name,
  so its order will differ between languages.

### WP-019: Explain the connection settings in the app

- **Status:** open (wanted by the maintainer, 2027-01-01; not cut into pieces and not
  built yet)
- **From:** issue #899 (2020). The issue has the explanation as a comment.
- The five settings of "Connectivity" (`res/xml/preferences.xml`) show a name and a
  value only: "Connection timeout" (`stream_connect_timeout`, 5 s), "Read timeout"
  (`stream_read_timeout`, 10 s), "Retry timeout" (`settings_retry_timeout`, 10 s),
  "Reconnection delay" (`settings_retry_delay`, 100 ms) and "Resume timeout"
  (`settings_resume_within`, 60 s).
- **Wanted:** one sentence per setting that says what it does.
- **To decide before building:** where the sentence is shown, because the summary line
  of each setting shows its value today, and that the new texts are English in the 22
  translations until somebody translates them.

### WP-020: The app does not control a Chromecast after the start

- **Status:** open (wanted by the maintainer, 2027-01-01; not cut into pieces and not
  built yet)
- **From:** issue #906 (the sleep timer does not end a cast station) and issue #647 (the
  player of the app keeps showing the station played before). Read in the code, not
  tried.
- `CastHandler.play()` hands title, address and icon to the Chromecast with
  `remoteMediaClient.load()`. There is no call that stops or pauses it.
- The sleep timer of `PlayerService` ends with `stop()`, which stops the player in the
  phone only.
- With a Cast connection `Utils.showPlaySelection()` gives the station to the Chromecast
  and not to `PlayerService`, so the small and the full player do not change.
- A branch of 2020 with the standard Cast controls is linked in issue #906. It was not
  merged.
- **To decide before building:** the first small piece (for example: the sleep timer
  also stops the Chromecast). It can be tried only with the `play` build and a
  Chromecast.

### WP-021: Loading favourites adds stations that are in the list already

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #953 (2021, version 0.84). Read in the code, not tried.
- "Load favourites" ends in `StationSaveManager.addMultiple()`, which adds every station
  of the file to the list. It does not look whether a station with the same uuid is in
  the list already, so a station that was a favourite before is there twice.
- Not followed: whether such a double entry also goes into the favourite list on the
  servers.
- **Proposal:** skip a station of the file whose uuid is in the list already (one check
  in the loop).

### WP-022: An alarm is one hour off after a change of the clock

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #990 (2021, version 0.84). Read in the code, not tried.
- `RadioAlarmManager` finds the next time of an alarm by adding `ONE_DAY_IN_MILLIS`
  (24 hours) to a `Calendar`: once when the time of today has passed, and once per day
  while it looks for the next chosen weekday. Across a change between summer and winter
  time a day has 23 or 25 hours, so the alarm is set one hour late or early.
- As read, this hits an alarm that is set before the change of the clock and rings after
  it. The issue describes it as lasting. That was not confirmed.
- Seen while reading, same place: the comment says "add 1 min, to ignore already fired
  events", the code adds 60 milliseconds.
- **Proposal:** `calendar.add(Calendar.DAY_OF_MONTH, 1)` in both places (two lines). It
  can be tried by setting the clock of a phone to the evening before a change.

### WP-023: The "Lyrics" button asks for an app that is not in the stores anymore

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #995 (2021).
- A tap on a track of the track history shows "Lyrics" and "Copy Info"
  (`history/TrackHistoryInfoDialog.java`). "Lyrics" hands artist and title to the app
  QuickLyric (`com.geecko.QuickLyric`). Without that app a dialog asks whether to get it
  from the Google Play Store and opens its page there.
- On 2027-01-01 the pages of QuickLyric at Google Play and at F-Droid both answered with
  404 (only the status was read). So the button leads nowhere for everybody who does not
  have that app already.
- **To decide:** what happens with the button, for example to remove it with its dialog
  and its texts.

### WP-024: Station icons in the SVG format are not shown

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #1023 (2021), also seen in issue #951. Read in the code, not tried.
- The app loads icons with Picasso 2.8 (`Picasso.get().load(station.IconUrl)`), which
  reads PNG, JPEG, GIF and WebP. For an icon in the SVG format the row of the station
  shows the placeholder. The website shows these icons.
- Not counted: how many stations of the database have an SVG icon.
- **To decide before building:** whether it is worth one more library. An SVG file is
  XML from a foreign server, so the reader must be safe with a file made to harm:
  references to other files or addresses inside it, a very large size, deep nesting.
  Not looked up: which library works with `minSdk` 16.

### WP-026: Nothing shows whether the sleep timer is running

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #1054 (2021). Read in the code, not tried.
- The dialog of the sleep timer (`ActivityMain.changeTimer()`) has a slider, "Apply" and
  "Clear". With a running timer the slider shows the minutes that are left, without one
  it shows the duration used last (`sleep_timer_default_minutes`). The two cases look
  the same, so "Clear" seems to do nothing.
- Nothing else shows a running timer: the handlers of `PLAYER_SERVICE_TIMER_UPDATE` in
  both player fragments are commented out.
- **To decide:** where a running timer is shown, for example in the title of the dialog
  ("stops in 12 minutes" or "no timer is running") or at the hourglass icon.

### WP-027: Load a list without station ids by asking the server for each address

- **Status:** open (proposal of 2027-01-01, an idea of the maintainer, nothing decided)
- **From:** the issues #1085 and #1059 (a list written by hand or by another program
  loads nothing).
- Today `StationSaveManager.LoadM3UReader()` takes only the lines `#RADIOBROWSERUUID:`
  of a file and fetches these stations with `json/stations/byuuid`. An entry without
  such a line is skipped.
- **Idea:** for an entry without an id, ask the server with `json/stations/byurl` for
  its address. A station that is in the database becomes a favourite with the data of
  the database, an address that is not in the database is skipped. Streams that are not
  in the database stay out of the app.
- **To think through before building:**
  - Only an exact match is found: another scheme (`http`, `https`) or another address of
    the same station finds nothing. Not tried how much of a foreign list is found.
  - One request per entry (`byuuid` takes all ids in one request), so a limit for the
    number of entries is needed.
  - Every address of the file is sent to a public server, also a private one, for
    example with a key in it. The user has to know that before the file is loaded.
  - The user should see how many entries were found.

### WP-028: No title for HLS streams

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #1149 (2023), which names a station with both kinds of stream. Read in
  the code, not tried.
- `ExoPlayerWrapper.onMetadata()` gets three kinds of entries from the player. `IcyInfo`
  (the title of a plain stream) and `IcyHeaders` are used. An `Id3Frame`, in which an
  HLS stream sends its title, is only written to the log.
- The title would come from the connection that plays anyway.
- **Proposal:** read artist and title from the text frames of the ID3 metadata and hand
  them on like the title of a plain stream. Not looked up: which frames real stations
  send (for example `TIT2` and `TPE1`).
- Same place, from issue #1209 (2024): titles inside an Ogg stream (its comment fields
  `title` and `comment`) are not read either. Not looked up: whether the player hands
  changing Ogg comments to the app at all. The issue links how another app solved it.

### WP-029: The "Add to favorites" button is missing for stations that are no favourites

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #1196 (2023), where it looked like a limit of about 100 favourites.
  There is no such limit. Read in the code, not tried.
- In the opened row of a station `ItemAdapterStation` hides `buttonBookmark` when the
  station is a favourite (`setVisibility(View.GONE)`). The other branch only sets the
  click listener, so the button is never shown again. The rows of a list are reused
  while scrolling: a row that was opened once for a favourite has no button for every
  station shown in it later. With many favourites that happens more often.
- **Proposal:** `holder.buttonBookmark.setVisibility(View.VISIBLE)` in the other branch
  (one line). To try: open the row of a favourite in a long list, scroll on and open
  the rows of other stations.

### WP-030: The country of the "Local" tab can not be chosen

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** the issues #1198 (the tab shows another country), #1207 and #1253 (the tab
  is empty on a tablet and in a car). Read in the code, not tried.
- `FragmentTabs.getCountryCode()` takes the country of the mobile network, then the one
  of the SIM card, then the region of the language settings of the device. Without a
  SIM the region setting decides. When none of the three gives a country, the tab asks
  for `bycountrycodeexact/` without a code and stays empty.
- **Proposal:** a setting for the country of the "Local" tab, with "automatic" as it is
  today as the default.
- **To decide:** where the country is chosen (the settings, or a button in the empty
  tab) and what the empty tab says when no country is known.

### WP-031: The metered connection warning comes on Wi-Fi and stops playing

- **Status:** open (proposal of 2027-01-01, nothing decided)
- **From:** issue #1210 (2024, Android 14). Seen once with the current version on
  Android 17 (2027-01-01): with the setting "Off-Wi-Fi warning" switched on and Wi-Fi
  and mobile data both active, the warning came every time and the station did not
  play, also after "OK". After a restart it did not happen again. The setting is off
  by default.
- Read in the code: while a station plays, `ConnectivityChecker.startListening()`
  registers a callback for all networks (`registerNetworkCallback` with an empty
  request) and takes every network without `NET_CAPABILITY_NOT_METERED` as the
  connection in use. A mobile network that is up next to the Wi-Fi then pauses the
  player and raises the warning, and "OK" starts the same again. That this is the
  cause is a reading, not measured.
- **To look at:** listening only to the network in use (`registerDefaultNetworkCallback`
  exists from Android 7.0 on, older versions need another way).

### WP-032: A favourite is removed by one accidental swipe

- **Status:** open (proposal of 2027-01-02, nothing decided)
- **From:** issue #1238 (2024): favourites keep disappearing, most likely by a touch
  while the phone is unlocked. Read in the code, not tried.
- A swipe to the side on a row of the favourites calls
  `StationActions.removeFromFavourites()` at once. A bar with "Undo" is shown for six
  seconds, after that the favourite is gone. There is no question before and no lock.
- With the favourite lists of the servers the removal travels to the other devices of
  the user.
- **To decide:** what makes it harder without getting in the way: a question before
  the removal, a setting that switches the swipe off, a longer "Undo", or a swipe only
  after a long press (that one is the drag to reorder today).

## Done

### WP-025: User name and password of the proxy are not sent to the proxy

- **Status:** done (2027-01-02)
- **Branch:** `wp-025-proxy-login`, merged into `master`
- From issue #1030 (2021, version 0.84). `Utils.setOkHttpProxy()` handed its
  `Authenticator` over with `builder.authenticator(...)`, which OkHttp calls for an answer
  401 of a website. For an answer 407 of a proxy it calls the one set with
  `builder.proxyAuthenticator(...)`. So a proxy that asks for a login always refused.
- The login is handed over with `builder.proxyAuthenticator(...)` now (one word).
- Checked with a unit test against a local test server (`ProxyLoginTest`, with
  `mockwebserver` as a test dependency): it failed with the old line and passes with the
  new one. Not tried on a phone with a real proxy.

### WP-033: The start view is lost when the language of the phone changes

- **Status:** done (2027-01-02)
- **Branch:** `wp-033-start-view-language`, merged into `master`
- Seen while building WP-018. The setting "Start action" (`startup_action`: history,
  favourites, all stations, last view) stored the translated text of the chosen entry,
  and `ActivityMain` compared it with the texts of the current language. After a change
  of the language of the phone, or of one of these translations, no text matched: the
  app started the last view, whatever was chosen, and the setting showed no choice.
- It stores the fixed words `history`, `favorites`, `all_stations` and `last_view` now.
  A stored text is converted at the first start (`Utils.startupActionFromStoredValue()`,
  with a unit test); a text that matches no entry of the current language becomes
  `last_view`, which is what the app did with it before.
- Tried by the maintainer on a phone.

### WP-018: A theme that follows the dark mode of the system

- **Status:** done (2027-01-02)
- **Branch:** `wp-018-theme-follows-system`, merged into `master`
- From issue #852 (2020). The setting "Theme" has a third choice, "System default": the
  dark theme when the phone is in its dark mode, the light one otherwise. No new colours.
  It is the default of a new install; an installed app has its theme stored since its
  first start and keeps it. Android before 10 has no dark mode, there it is light. The
  text is in English and German; other languages show the English text until it is
  translated.
- Fixed with it: the setting stored the translated text of the chosen entry ("Dark",
  "Dunkel"), so a dark theme was lost when the language of the phone changed. It stores
  the fixed words `light`, `dark` and `system` now, and a stored text is converted at the
  first start (`Utils.themeFromStoredValue()`, with a unit test).
- Tried by the maintainer on a phone: an update keeps a dark theme, the app follows the
  dark mode of the phone, a change of the language keeps the theme.

### WP-012: The "+" of the alarm screen

- **Status:** done (2027-01-01)
- **Branch:** `alarm-add-hint`, merged into `master`
- Found by pull request #1271: the "+" of the alarm screen asked for a time and then added
  an alarm for the station played last; without a history it added nothing and said
  nothing.
- Decided by the maintainer: the "+" adds no alarm anymore. It shows a hint that an alarm
  is added with the alarm clock of a station. The hint is in English and German; other
  languages show the English text until it is translated.
- Tried by the maintainer on a phone: the hint shows, an alarm added at a station is in the
  list, the time of an alarm can be changed as before.

### WP-011: The rest of pull request #1174

- **Status:** done (2027-01-01); the rest is dropped
- **Done: Android Auto is removed** (decided by the maintainer, 2027-01-01: it can not be
  tried here). Branch `wp-011-remove-android-auto`, merged into `master`: the entries in
  the manifest that announce Android Auto, the media browser action of the player service,
  `RadioDroidBrowserService`, `RadioDroidBrowser`, `automotive_app_desc.xml`, the icon only
  they used, and playing by media id. Tried by the maintainer on a phone: pause and next
  from the lock screen, from the notification and with the buttons of a Bluetooth headset
  work as before.
- **Done: the voice search as in 0.87** (decided by the maintainer, 2027-01-01). Branch
  `wp-011-voice-search`, merged into `master`. The request had switched on
  `MEDIA_PLAY_FROM_SEARCH` for the main activity, which does not read the query, let a
  search without a match play the closest of ten bundled stations of 2023
  (`res/raw/fallback_stations.json`) and removed the check for "no station found". All
  three are as in 0.87 again; the bundled stations are removed. The voice search itself
  was not tried: the assistant of the test phone did not find the app. Tried: the app
  starts and plays a favourite.
- **Done**, branch `wp-011-text-size-and-dialog`, merged into `master`: the text view at
  the top of the full player used `android:autoSize…` instead of `app:autoSize…`, so the
  automatic text size worked only from Android 8 on (the app supports Android 4.1); and
  opening a recording showed a dialog "Loading..." that was closed in the same call and
  never drawn. Both files are as in 0.87 again. Tried by the maintainer on Android 17: a
  recording opens as before, the text looks as before. Not tried on Android 4 to 7.
- Small and fine as they are: the search starts at two letters instead of three, a null
  check in the history screen, "Countries/Regions" as the name of the tab.
- **Dropped** (decided by the maintainer, 2027-01-01): the field `DataRadioStation.queue`
  and the code that fills it (`StationSaveManager`, `FavouriteManager`, a list per tab in
  `FragmentStations`) are unused since WP-010 and stay as they are. Nothing of it shows;
  taking it out would touch the code of the favourites.
- Fixed already: the click listener of "About RadioDroid" (WP-007), loading favourites from
  a file (WP-009), "next" and "previous" (WP-010).

### WP-005: The full player does not update while it is open

- **Status:** done (2027-01-01)
- **Branch:** `wp-005-player-updates`, merged into `master`
- Seen by the maintainer on Android 17: with the full player open, the time played, the
  data volume and the size of a running recording stood still, and a finished recording
  was missing in the list. After the phone woke up or the app came back to the foreground
  everything ran, until the player was closed and opened again.
- Cause: `FragmentPlayerFull.startUpdating()` returned early unless `isVisible()`. The
  fragment library in use (`androidx.fragment` 1.3.6, read in its code) calls
  `onHiddenChanged(false)` before it makes the view visible, so the check failed whenever
  the player was opened: no timer, no receiver, no observer of the recordings. Older
  versions of the library did it the other way round; the newer one came with the
  dependencies of 0.85.
- The check is now "has a view and is not hidden". One place.
- Tried by the maintainer on a phone: the values count up, a recording shows in the list
  when it ends, also after the player was closed and opened again.

### WP-002: Streams and devices in the local network on Android 17

- **Status:** dropped (2027-01-01)
- The package wanted the app to ask for the permission `ACCESS_LOCAL_NETWORK` when a stream
  in the local network is played. Dropped: the app plays stations of the Radio Browser
  servers only, and those are not in a private network. MPD asks for the permission
  already, Cast since WP-008.

### WP-003: Start playing when a Bluetooth headset connects

- **Status:** done (2027-01-01)
- **Branch:** `wp-003-bluetooth-resume`, merged into `master`
- With "Resume on Bluetooth connection" switched on (Settings, Player), playback that paused
  because the Bluetooth headset went away did not resume when it came back. Since Android 12
  an app is told about a connected Bluetooth device only with the permission
  `BLUETOOTH_CONNECT`, which the app did not have. Releases up to 0.84 targeted Android 10,
  so this was probably broken since 0.85.
- The manifest names `BLUETOOTH_CONNECT`, and the settings ask for it when the setting is
  switched on. Nothing changed in the receiver or the player.
- Tried by the maintainer on a phone with Android 17: playback resumes. No question came,
  because "Nearby devices" was allowed for Cast already; the question itself was not seen.
- Not done: a user who has the setting on already is not asked. Switching it off and on
  once asks.

### WP-006: Try the build on an old phone

- **Status:** dropped (2027-01-01)
- The goal was to know that the app still starts and plays on an old version of Android
  after the change to Gradle 8 and to target 37. Dropped by the maintainer: there is no old
  phone to try it on. The app was tried on Android 17 only.

### WP-010: "Next" and "previous" can crash or jump between two stations

- **Status:** done (2027-01-01)
- **Branch:** `wp-010-next-previous`, merged into `master`
- Since pull request #1174 (October 2023, first released with 0.88) the player service took
  the next station from the list a station was first seen in (`DataRadioStation.queue`).
  Read in the code: a station from a search, an alarm or a link that is already in the
  history has no list, which `next()` and `previous()` did not check, and for a station of
  the history "next" led back and forth between two stations. Seen by the maintainer on a
  phone: a station started from the favourites, and "next" played stations that are not
  favourites; the cause of that is not known for sure.
- Decided by the maintainer: "next" and "previous" always go through the favourites, as in
  0.87. `next()` and `previous()` of `PlayerService` are the same as in 0.87 again. The
  field `DataRadioStation.queue` stays and is not used by them anymore.
- Tried by the maintainer on a phone: from a favourite, "next" plays the favourites in
  their order.

### WP-004: The unit tests do not run

- **Status:** done (2027-01-01)
- **Branch:** `wp-004-unit-tests`, merged into `master`
- The build said `useJUnit()`, which runs tests of JUnit 4 only. Two test classes are
  written for JUnit 5 (`UtilsTest`, `IcyDataSourceTest`) and were never run; the tests of
  the favourite lists are JUnit 4 and ran.
- `useJUnitPlatform()` in `app/build.gradle`, one line. `./gradlew test` runs 46 tests
  instead of 41, none fails (`FavouriteListLiveTest` is skipped without a test server).
- The GitHub workflows were removed the same day on the maintainer's word: the tests are
  started by hand.

### WP-009: Loading favourites from a file loads nothing

- **Status:** done (2027-01-01)
- **Branch:** `wp-009-load-favourites-file`, merged into `master`
- Since pull request #1174 (October 2023, first released with 0.88)
  `StationSaveManager.LoadM3UReader` did not collect the uuids of the file anymore. It asked
  the server for every station alone and put the answer into a list that was `null`; the
  error was caught and logged, and the result was "0 stations loaded".
- The loop collects the uuids again; the function is the same as in 0.87. No unit test: the
  function needs the app and asks the server.
- Tried by the maintainer on a phone: favourites saved to a file are loaded again.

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
