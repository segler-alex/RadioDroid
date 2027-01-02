# Changelog
All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [Unreleased]

### Added
- The theme "System default": the app is dark when the phone is in its dark mode and light otherwise. It is the choice of a new install; an installed app keeps the theme it has. Android before 10 has no dark mode, there it is light.

### Fixed
- "About RadioDroid" in the settings opens the About screen again. In 0.88 a tap on it did nothing.
- "Load favourites" takes the stations of an M3U file again. In 0.88 it loaded none.
- "Next" and "previous" go through the favourites again, as before 0.88. In 0.88 they could play stations of another list, jump between two stations or crash.
- The full player updates again while it is open: the time played, the data volume and the size of a running recording count up, and a finished recording shows in the list at once. Before, they only did after the app came back to the foreground.
- Android 4 to 7: a long text at the top of the full player shrinks to fit again instead of being cut off.
- "Resume on Bluetooth connection" works again on Android 12 and newer. The app asks for the permission it needs ("Nearby devices") when the setting is switched on; who has it on already switches it off and on once.
- Google Play version on Android 17 and newer: the Cast button shows again. The app asks at its start for the access to devices in the local network ("Nearby devices"), without it Android does not let the app find Cast devices. In 0.88 the button was missing.
- The chosen theme is not lost anymore when the language of the phone changes. The setting stored the translated name of the theme ("Dark", "Dunkel"); it stores a fixed word now, and a stored name is converted at the first start.
- The chosen start view ("Start action") is not lost anymore when the language of the phone changes, for the same reason as the theme. The app started the last view then, whatever was chosen.
- A proxy with user name and password works: the login of the proxy settings is sent to the proxy when it asks for it. Before, the proxy never got it.
- A possible crash of the small player at the bottom when it is updated while it is not on the screen (pull request #1272).
- The "Add to favorites" button of an opened station row was missing for some stations that are no favourites, more often with many favourites.
- "Load favourites" no longer adds a station that is in the favourites already.
- A station whose stream header `ice-audio-info` has a part without "=" no longer makes the reading of the stream headers fail.

### Changed
- The "+" of the alarm screen no longer adds an alarm for the station played last; without a history it did nothing and said nothing. It now says that an alarm is added with the alarm clock of a station.

### Removed
- The unfinished support for Android Auto. 0.88 announced the app to Android Auto, but the part that offers the stations there was switched off, so it could not work.
- The ten bundled stations of 0.88. A voice search looks in the favourites and the history only, as before 0.88; in 0.88 it played one of these ten stations when the phone had neither.

## [0.88] - 2026-12-31
### Added
- Favourites on the servers (settings, "Favourites on the servers"). The favourites can be kept on the Radio Browser servers as a private list, so that they survive a new phone and can be shared with other devices and with the website www.radio-browser.info. The list is encrypted on the phone, the servers can not read it. Once switched on, the app syncs when it is opened and a minute after the favourites were changed. If two devices have changed the list, the app asks which favourites shall stay, nothing is mixed. A second device takes over the list with its link. The link is the secret of the list: who has it can read and change the list. It can be switched off for one phone, or the list can be ended for all devices. It is off until it is switched on.

### Changed
- The app targets Android 17 (API level 37, before 13). A current phone does not warn at the install anymore that the app was built for an older version of Android. The oldest supported version is still Android 4.1.
- On Android 17 and newer the app asks for the access to the local network when MPD is switched on. Without it Android does not let the app reach an MPD server.
- The build uses Gradle 8.14 and the Android Gradle plugin 8.13 and runs with Java 17 and 21. Before it needed Java 11, which the build server of F-Droid does not have anymore. Nothing changes in the app: the same Android versions are supported.

## [0.87] - 2026-12-28
### Fixed
- Connection to the radio browser servers on Android before 7.1.1. These versions do not know the root certificate of the servers, so they use http instead of https now.
- Recording on Android 13 and newer. The write permission can not be granted there anymore and is not needed.
- Building works again. Two libraries could not be downloaded anymore.
- Requests to the radio browser servers send `hidebroken` and `reverse` as json booleans, not as text.
- The list of tags is complete again. The servers send only 1000 entries if no limit is asked for, so most tags were missing.

## [0.86] - 2023-09-28
### Added
- Auto stop support for auto start-play

### Changed
- Enabled android tv again
- Distribute package as AAB on play store from now on
- Sorting of entries from loaded files is now the same as the file

## [0.85] - 2023-09-27
### Fixed
- Building works again
- File dialog on android 13 uses system dialog and works now

### Added
- Translations: norwegian(nb), basque(eu)

### Changed
- Server fallback should work now even when the server return 502

## [0.84] - 2020-12-28
### Added
- Refreshable favorites and history lists
- Mark removed stations red, and broken stations yellow
- Translation updates
- Adaptive launcher icon
- Testing framework
- Stop button to MPD
- Very basic android TV support
- LastFM Api key changeable by user in settings menu

### Fixed
- Recording in android 10
- Correctly display audio players in list of external play
- Play audio warnings as music and not as alarm
- False negatives in hls stream detection

## [0.83] - 2020-04-15
### Changed
- "Remove from favorites" usability
- Track history with icons disabled (#774)

### Fixed
- Added fallback if dns resolve does not return anything
- Fix state updating of record button (#785)
- Show previously picked time when editing alarm's time (#784)
- Start recording after storage permissions are granted (#783)

## [0.82] - 2020-03-07
### Fixed
- Audio focus on pause
- Sudden stop of playback after it beeing resumed after connection loss

### Changed
- Swap station name and track name in full screen player

## [0.81] - 2020-03-03
### Added
- Export history to m3u

### Fixed
- Make sure all.api.radio-browser.info is not used directly
- Play time in fullscreen player
- Some crashes
- Stop notification relaunch after stop
- External player interactions
- Autostart of notification

### Changed
- Library: material 1.2.0-alpha05
- Library: gson 2.8.6
- Library: cast 18.1.0
- Library: lifecycle 2.2.0
- Library: searchpreference 2.0.0

## [0.80] - 2020-02-10
### Added
- Fullscreen player
- Password support for MPD
- Show warning for use of metered connections
- Flag symbols in countries tab
- History of the played tracks
- Stations search now shows results as you type
- Option to resume on wired or bluetooth device reconnection

### Fixed
- Connection issues with android 4 for most people

### Changed
- Library: OKhttp 3.12.8
- Library: Cast 18.0.0
- Use countrycode field from API instead of country field
- Reworked user interface for MPD which now allows explicit management of several servers
- Improved user interface of recordings

### Removed
- Server selection from settings. There is an automatic fallback now.
- Old main server is not used anymore (www.radio-browser.info/webservice)

