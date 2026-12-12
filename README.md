# Y.musence

**Y.musence** is a free, open-source Android app for building custom Discord Rich Presence experiences.

## Core directions

- **Music presence** — read the currently active Android media session.
- **Custom presence** — build and manage custom presence profiles.
- **Automation** — define rules for changing presence automatically.

## Project status

Early foundation / 0.1.0.

Implemented:
- Kotlin + Jetpack Compose dark cosmic-style home screen.
- Android media-session access through a user-enabled notification listener.
- Active track title, artist, album, source package, and playback state are exposed to the app UI.
- Russian and English strings for the media-access flow.

Still in development:
- Custom presence editor and saved profiles.
- Automation rules and scheduling.
- Discord publishing / connection.
- Full localization and expanded settings.

## Technical baseline

- Android 14+ (min SDK 34)
- Kotlin, Jetpack Compose, Material 3
- Gradle Kotlin DSL + Version Catalog
- Java 17, Android SDK 36
- Russian and English
- Dark theme only

## Media access and privacy

To read active media sessions, the user must explicitly enable Y.musence in Android's **Notification access** settings. The app does not silently grant itself this access. Media metadata is currently kept in process memory and is not uploaded by this feature.

The project will not extract or store Discord user tokens. Discord connectivity must use a supported, documented integration route. Until that route is confirmed, local functionality is developed independently.

## Build

Open the repository in Android Studio with Android SDK 36 installed, sync the Gradle project, and run the app configuration. A GitHub Actions workflow also runs a debug build on pushes and pull requests.
