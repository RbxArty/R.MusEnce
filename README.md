# Y.musence

**Y.musence** is a free, open-source Android application for creating and managing Discord Rich Presence.

## Core directions

- **Music presence** — display currently playing media.
- **Custom presence** — build a custom Rich Presence profile.
- **Automation** — define rules for changing presence automatically.

## Project status

Early foundation / 0.1.0.

The repository contains the initial Android application scaffold and a dark cosmic-style Compose home screen. Feature cards are UI placeholders; media detection, presence publishing, custom editing, automation, and Discord connection are not implemented yet.

## Technical baseline

- Android 14+ (min SDK 34)
- Kotlin, Jetpack Compose, Material 3
- Gradle Kotlin DSL + Version Catalog
- Java 17, Android SDK 36
- Russian and English localization planned
- Dark theme only

## Privacy and integration

The project will not extract or store Discord user tokens. Discord connectivity must use a supported, documented integration route. Until that route is confirmed, the app's editor and local functionality can be developed independently.

## Build

Open the repository in a recent Android Studio version with Android SDK 36 installed, sync the Gradle project, and run the app configuration.

A Gradle wrapper is not included in this initial scaffold.
