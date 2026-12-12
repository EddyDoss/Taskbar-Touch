# Taskbar Touch — R10.2-HF2 source snapshot

This package contains the Android application, Windows agent and Chrome/Edge extension from the recovered R10.2-HF2 source archive. It is not a new or validated build.

## Components

- `TaskbarTouch-Android/`: Kotlin 2.0.21, Android Gradle Plugin 8.10.1, Gradle 8.11.1, JDK 17; minimum Android API 26, compile/target API 36; version 0.4.2-r10.2-hf1 (code 23).
- `TaskbarTouch-Windows-VisualStudio/`: C# 12, .NET 8 Windows Forms, Windows agent version 0.4.2.1.
- `TaskbarTouch-Browser/`: Chromium Manifest V3 extension version 0.4.2.1; minimum Chrome version 116 in the manifest.

## Build and installation

On Windows, install JDK 17 and Android SDK platform 36. Run `BUILD-ANDROID.cmd` from the package root. The script bootstraps the pinned Gradle wrapper and expects `TaskbarTouch-Android/SORTIE/TaskbarTouch-debug.apk` on success. A debug APK is not a production-signed release. Retain the same signing identity for updates.

Install the .NET 8 SDK on Windows and run `BUILD-WINDOWS.cmd` for the portable Windows agent. Run `PACKAGER-EXTENSION.cmd` to package the extension, or load the `TaskbarTouch-Browser` folder as an unpacked extension in Chrome or Edge. Use matching component versions and follow the agent's pairing instructions. Verify the certificate fingerprint on first pairing.

## Scope

Source files and build scripts are preserved from the recovered archive. Historical documentation, diagnostic logs, design references, packaging records and personal workstation paths are omitted. Component-level protocol documentation and tests are retained where appropriate. This package has not been compiled or independently security-audited in the current environment. No private signing keys, APK or EXE are included. No new license is assigned by this packaging operation; copyright and third-party rights remain applicable.

Project: https://github.com/EddyDoss/Taskbar-Touch
