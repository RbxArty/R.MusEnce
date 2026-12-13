# Discord Social SDK integration

The official Discord Social SDK binaries are not vendored in this public repository.

## Android cloud build (GitHub Actions)

The Android workflow downloads the original AAR from a Release in a separate private GitHub repository. The private repository must have a published Release with this exact tag:

`sdk-1.11.25595`

The Release must contain this asset:

`discord_partner_sdk.aar`

Configure these two Actions repository secrets in the public `RbxArty/Y.musence` repository:

- `DISCORD_SDK_REPO`: private repository name in `OWNER/REPOSITORY` format (for example, `RbxArty/Y.MusEnce-SDK`).
- `DISCORD_SDK_REPO_TOKEN`: a fine-grained personal access token that has read-only Contents access to that private repository.

Do not put the token in source code, workflow YAML, commit messages, or chat. Do not grant the token access to unrelated repositories. The workflow reads the Release metadata, downloads the named asset directly into `app/libs/discord_partner_sdk.aar`, and does not upload the SDK itself as an artifact.

If these secrets are not configured, the workflow deliberately falls back to a UI/test APK without native Discord Rich Presence. That APK must not be described as a working Rich Presence build. If only one of the two secrets is configured, the workflow fails rather than silently using an incomplete configuration.

## Local Android build

1. Obtain the official SDK package from the Discord Developer Portal.
2. Copy `discord_partner_sdk.aar` to `app/libs/discord_partner_sdk.aar`.
3. Keep the AAR out of public Git history unless its distribution terms explicitly permit redistribution.
4. Build the Android app. Gradle detects the local AAR, enables Prefab and configures the CMake JNI bridge.

The supplied Release AAR was inspected and contains the Prefab module `discord_partner_sdk` and native libraries for `armeabi-v7a`, `arm64-v8a`, `x86`, and `x86_64`.

## Desktop platform status

The supplied Release archive contains a macOS framework/dylib, a standalone `libdiscord_partner_sdk.so`, and a Windows import library. The inspected Release archive did not contain a Linux `.so` under a Linux-specific architecture directory or a Windows `.dll`. Do not infer platform support from the presence of a generic library filename; verify the SDK's platform package and architecture before linking.

The SDK's C++ header is distributed separately as `discordpp.h`. Desktop integration requires a platform-specific native adapter and runtime library packaging. It is not enabled merely by adding the Android AAR.

## Security and distribution

Do not commit SDK binaries, credentials, or user tokens to this repository. The supplied `License-Notices.txt` lists third-party open-source notices; it is not, by itself, the SDK's redistribution license. Check the Discord Developer Portal terms before redistributing any SDK binary.
