# Taskbar Touch

<img src="docs/assets/taskbar-touch-logo.svg" width="96" alt="Taskbar Touch logo">

> Interactive Windows taskbar mirroring and control from a smartphone.

**Repository status:** Public source snapshot R10.2-HF2 · Free binary distribution in preparation

## Overview

Taskbar Touch extends the desktop experience to a smartphone by providing a live view of the Windows taskbar and a mobile interaction interface. The project explores a more direct way to interact with a desktop workspace from a secondary screen.

## Key Features

- Live Windows taskbar visualization on a smartphone.
- Mobile interaction with the desktop taskbar.
- Integration of a Windows agent, a Chrome extension and a mobile application.
- Companion interface designed for everyday desktop workflows.
- Chrome and Microsoft Edge tab integration.
- Window activation, minimization, maximization and movement.
- Multi-monitor awareness and display selection.
- Collapsible groups and touch-oriented interaction.

## Use Cases

- Desktop companion interface.
- Secondary-screen interaction with Windows.
- Mobile-assisted workstation workflows.

## Technical Architecture

The project combines a Windows agent, a Google Chrome extension and a smartphone application. These components work together to provide a desktop-to-mobile interaction experience.

The solution includes an Android application, a Windows agent and Chrome/Edge browser extensions. The agent handles desktop windows and display information while the browser integration exposes tab interactions.

```mermaid
flowchart LR
    A[Android touch interface] <--> W[Windows agent]
    W <--> B[Chrome / Edge extension]
    W --> D[Windows desktop / displays]
```

## Technology Stack

The recovered R10.2-HF2 source snapshot confirms the following component versions and build configuration.

| Component | Technology | Version |
| --- | --- | --- |
| Android application | Kotlin 2.0.21, Android Gradle Plugin 8.10.1, Gradle 8.11.1, JDK 17 | 0.4.2-r10.2-hf1 (version code 23) |
| Windows agent | C# 12, .NET 8, Windows Forms, ASP.NET Core framework | 0.4.2.1 |
| Browser extension | JavaScript, Chromium Manifest V3, native messaging | 0.4.2.1 |

The Android build configuration specifies minimum API 26 and compile/target API 36. The extension manifest specifies Chrome 116 or later. These are configuration requirements, not a fully tested compatibility matrix.

## Engineering Focus

Cross-platform integration, Windows window management, Chromium browser integration and touch interface design. PWA-specific behavior remains a separate compatibility validation topic.

### Implementation details

The R10.2-HF2 source snapshot combines a native Android application, a C#/.NET Windows agent and Chromium browser extensions. HF2 targets Windows compilation repairs while retaining the Android and extension versions from HF1.

- **Desktop integration:** the Windows agent represents desktop windows and display information for the mobile interface.
- **Window management:** native Windows window handles (HWND) are relevant to identifying individual windows and applying window actions. Windows foreground-activation policies can affect whether an action succeeds.
- **Browser integration:** Chrome and Edge extensions complement native window information with browser tab data.
- **Display management:** multi-monitor selection and display-aware presentation organize the available desktop controls.
- **Mobile interface:** touch-oriented controls and adaptive presentation support interaction without streaming a full desktop session.

### Engineering challenges

Application identity is not always equivalent to process identity: Chromium PWAs may share browser processes. Earlier development investigated AppUserModelID, window-specific icon handling and application grouping to address this distinction. Complete PWA compatibility remains a validation topic, not a universal support claim. The recovered snapshot uses LAN discovery through Android DNS-SD/mDNS with UDP broadcast fallback, HTTPS with certificate fingerprint verification and pinning, and Android Keystore-backed AES-GCM protection of locally stored pairing information. The extension uses Chromium native messaging. These mechanisms were identified by static source inspection, not by an independent security audit.

## Operational Value

A smartphone provides an additional touch-oriented control surface for desktop windows, displays and browser tabs without occupying the primary display.

- Alternative navigation between desktop applications and browser tabs.
- Touch-oriented window and display controls.
- Keeps the main screen available for the primary task.

See the [workflow and operational impact case study](docs/BUSINESS-IMPACT.md) for a representative workflow, process diagrams, limitations and evaluation criteria.

## Screenshots & Demonstrations

The following recovered concept views illustrate the intended mobile experience. They are design mockups, not live screenshots of the current build.

| Compact taskbar view | Expanded browser group |
| --- | --- |
| <img src="docs/assets/android-compact-list-mockup.jpg" width="240" alt="Compact taskbar list mockup"> | <img src="docs/assets/android-browser-group-mockup.jpg" width="240" alt="Expanded browser group mockup"> |

See the [visual gallery](docs/VISUALS.md) for additional browser extension fixtures and a promotional preview. The full promotional video has been recovered but is not published here.

## Project Status

**Functional application.**

This repository contains the recovered R10.2-HF2 source snapshot and project documentation. Compiled Windows and Android releases are not yet available. Functional status does not imply universal hardware compatibility or independent certification.

## Roadmap

Prepare a free public release, document the interaction model, refine synchronization and add genuine visual demonstrations.

See the [release preparation checklist](docs/RELEASE-PREPARATION.md) for planned deliverables, validation and publication steps.

## Installation

See the [installation and pairing guide](docs/INSTALLATION.md) for requirements, local network configuration, Android pairing, optional Chrome/Edge setup and troubleshooting. Downloadable Windows and Android builds are not yet published.

## Source and build status

The R10.2-HF2 source snapshot is now available in the repository. See the [source snapshot and build notes](docs/SOURCE-SNAPSHOT.md).

| Component | Source directory |
| --- | --- |
| Android | [TaskbarTouch-Android](TaskbarTouch-Android/) |
| Windows agent | [TaskbarTouch-Windows-VisualStudio](TaskbarTouch-Windows-VisualStudio/) |
| Chrome / Edge | [TaskbarTouch-Browser](TaskbarTouch-Browser/) |

The source was transferred with file-level Git blob verification. No new native builds were compiled or validated during publication.

The Android build script expects JDK 17 and Android SDK platform 36. It invokes the Gradle wrapper to produce a debug APK. The Windows build targets .NET 8 and provides a portable executable publishing script. The browser component can be loaded as an unpacked Chrome/Edge extension. Matching versions of the three components should be used.

No new APK or Windows executable has been compiled or validated during this documentation update. A debug APK is not a production-signed release.

## Availability & Licensing

Taskbar Touch is planned to be available free of charge. The source snapshot is publicly viewable; compiled release downloads are not yet published. Public source visibility and free-of-charge distribution do not imply an open-source license. No new software license is granted by this publication; copyright and third-party rights remain applicable.

## Author

Developed by [EddyDoss](https://github.com/EddyDoss).
