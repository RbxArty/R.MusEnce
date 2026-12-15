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
sudo apt install playerctl libsecret-tools
```

Other distributions provide `playerctl` and `libsecret-tools` through their package managers. `libsecret-tools` supplies `secret-tool`, which is required for encrypted desktop device-token storage on Linux.

### Windows support

Windows media detection uses the built-in System Media Transport Controls API via PowerShell/WinRT. Supported players must publish a Windows media session.

## Shared Rich Presence format

The shared mapper handles track title, artist, album, source application, playback state, elapsed/remaining timestamps, artwork URL validation and supported service links. Native media discovery remains platform-specific.

## Build

- Java 17
- Android SDK 36 for Android builds
- GitHub Actions workflows build Android APKs and Windows/Linux desktop installers.


## Legal documents and licensing

The official English-language legal pages are stored in the `docs/` directory. To publish them, open **Repository Settings → Pages**, choose **Deploy from a branch**, select branch `main` and folder `/docs`, then save. GitHub Pages will publish the site at `https://rbxarty.github.io/R.MusEnce/`:

- [Privacy Policy](https://rbxarty.github.io/R.MusEnce/privacy.html)
- [Terms of Use](https://rbxarty.github.io/R.MusEnce/terms.html)
- [License & Copyright](https://rbxarty.github.io/R.MusEnce/license.html)

Both the Android and Desktop clients require acceptance of the Privacy Policy and Terms of Use before the user can continue. Acceptance is stored against a document version so a future material update can request consent again. The repository source code is licensed under the MIT License in `LICENSE`. The R.MusEnce/Y.MusEnce names, official logos, app icons, original brand artwork and visual identity are reserved separately; the MIT License does not grant rights to those brand assets. Third-party components retain their own licenses and notices in `NOTICE`.

## Privacy

- Android media access requires the user to explicitly enable Notification access.
- Desktop media data is read locally from the operating system's media-session APIs.
- Discord Desktop connectivity uses local IPC. R.MusEnce does not request a Discord password or user token.
- Current playback metadata is not uploaded by the desktop media monitor.
- Cloud sync transfers only saved Rich Presence profiles and shared preferences after device pairing and when the user requests a sync. It does not transfer Discord credentials, Discord account IDs or live playback data.

## Device pairing and cloud sync (in progress)

The shared module contains a Supabase RPC client for code-based device pairing. The database migration is in `supabase/migrations/202612150001_device_pairing_sync.sql`.

- A paired device can generate a one-time 12-character hexadecimal pairing code.
- Pairing codes expire after five minutes and are consumed atomically on first use.
- Each installation has its own random 256-bit device token. The database stores only its SHA-256 hash.
- Profiles and shared preferences are stored as a versioned JSON document (maximum 256 KiB).
- Optimistic revision checks return the current document instead of silently overwriting concurrent edits.
- A device can revoke another device in the same sync group.
- Discord account identity, OAuth credentials and Discord user tokens are not part of the sync protocol.

**Backend activation is still required:** apply the SQL migration to the linked Supabase project's SQL Editor before pairing can work. The Android and Desktop clients now include pairing UI, platform-secure token storage, and manual profile/settings sync. Automatic background sync and full multi-device management are still pending. The database migration has not been applied to the live Supabase project yet, so cloud pairing is not available until the migration is deployed and end-to-end testing is completed.

