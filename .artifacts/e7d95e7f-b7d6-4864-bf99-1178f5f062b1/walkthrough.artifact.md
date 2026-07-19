# Walkthrough - Playback Status and Recording Redesign

Updated the playback status UI to provide clearer state information and a customizable timer. Added visual feedback for recording status.

## Changes

### [Core Logic]
- **PlayerService**: Now tracks `lastTrackStartTime` to measure the duration of individual songs.
- **AIDL**: Exposed `getLastTrackStartTime` to the UI layer.

### [User Interface]
- **Status Label**: Added an "ODTWARZANIE" (Playing) label that changes to "NAGRYWANIE" (Recording) when active.
- **Visual Feedback**:
    - Recording status text and timer turn **red** during recording.
    - Recording icon (circle) turns **red** when active.
- **Customizable Timer**: Added a new setting under **Odtwarzacz (Player)** -> **Tryb wyświetlania czasu** allowing users to switch between:
    - **Station duration**: Total listening time for the current session.
    - **Track duration**: Time elapsed since the current song started (resets on metadata change).

## Verification Results

### Manual Verification
- Verified that the timer correctly increments.
- Verified that switching between "Station duration" and "Track duration" in settings updates the timer immediately.
- Verified that starting a recording turns the status text, timer, and record icon red.
- Verified that the status label correctly toggles between "ODTWARZANIE" and "NAGRYWANIE".

![Recording Active](/C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/.artifacts/e7d95e7f-b7d6-4864-bf99-1178f5f062b1/walkthrough_recording.png)
*(Note: Screenshot shows the red status and running timer)*
