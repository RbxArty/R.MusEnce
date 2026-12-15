# R.MusEnce

**R.MusEnce** is a free, open-source Discord Rich Presence project for Android, Windows and Linux.

## Platforms

- **Android** — reads media sessions through the Android Notification Listener permission.
- **Windows** — reads the current system media session through Windows System Media Transport Controls (SMTC).
- **Linux** — reads MPRIS media sessions through `playerctl`.

The Android and Desktop clients use the shared Kotlin `:shared` module for the common track model and Discord presence mapping. Platform-specific media adapters translate native playback metadata into that shared model.

## Desktop automatic music presence

1. Open the Discord desktop client on the same computer.
2. Enter the Discord Application ID in R.MusEnce Desktop and connect.
3. Start playback in a player that exposes a system media session.

Desktop checks media sessions periodically and updates the activity when the track or playback state changes. A paused track remains visible for up to five minutes. Stopped or unavailable sessions are cleared after a short disconnect grace period.

### Linux requirement

Install `playerctl` and use a music player that exposes an MPRIS session. For Debian/Ubuntu:

```bash
sudo apt install playerctl
```

Other distributions provide `playerctl` through their package managers.

### Windows support

Windows media detection uses the built-in System Media Transport Controls API via PowerShell/WinRT. Supported players must publish a Windows media session.

## Shared Rich Presence format

The shared mapper handles track title, artist, album, source application, playback state, elapsed/remaining timestamps, artwork URL validation and supported service links. Native media discovery remains platform-specific.

## Build

- Java 17
- Android SDK 36 for Android builds
- GitHub Actions workflows build Android APKs and Windows/Linux desktop installers.

## Privacy

- Android media access requires the user to explicitly enable Notification access.
- Desktop media data is read locally from the operating system's media-session APIs.
- Discord Desktop connectivity uses local IPC. R.MusEnce does not request a Discord password or user token.
- Media metadata is not uploaded to a R.MusEnce server by the desktop media monitor.
