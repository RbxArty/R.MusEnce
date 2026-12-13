# Discord Social SDK integration

The official Discord Social SDK binaries are not vendored in this repository.

## Android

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
