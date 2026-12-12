# Taskbar Touch

> Interactive Windows taskbar mirroring and control from a smartphone.

**Repository status:** Public project showcase · Documentation only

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

Android, C#/.NET (Windows agent in the reviewed revision), Windows APIs and Chromium browser extensions.

## Engineering Focus

Cross-platform integration, Windows window management, Chromium browser integration and touch interface design. PWA-specific behavior remains a separate compatibility validation topic.

### Implementation details

A previously reviewed development revision (0.4.1 R10.1) combined a native Android application, a C#/.NET Windows agent and Chromium browser extensions.

- **Desktop integration:** the Windows agent represents desktop windows and display information for the mobile interface.
- **Window management:** native Windows window handles (HWND) are relevant to identifying individual windows and applying window actions. Windows foreground-activation policies can affect whether an action succeeds.
- **Browser integration:** Chrome and Edge extensions complement native window information with browser tab data.
- **Display management:** multi-monitor selection and display-aware presentation organize the available desktop controls.
- **Mobile interface:** touch-oriented controls and adaptive presentation support interaction without streaming a full desktop session.

### Engineering challenges

Application identity is not always equivalent to process identity: Chromium PWAs may share browser processes. Earlier development investigated AppUserModelID, window-specific icon handling and application grouping to address this distinction. Complete PWA compatibility remains a validation topic, not a universal support claim. Exact current framework versions and communication details await the latest source review.

## Operational Value

A smartphone provides an additional touch-oriented control surface for desktop windows, displays and browser tabs without occupying the primary display.

- Alternative navigation between desktop applications and browser tabs.
- Touch-oriented window and display controls.
- Keeps the main screen available for the primary task.

See the [workflow and operational impact case study](docs/BUSINESS-IMPACT.md) for a representative workflow, process diagrams, limitations and evaluation criteria.

## Screenshots & Demonstrations

Visual demonstrations and screenshots will be added as the public documentation evolves.

## Project Status

**Functional application.**

This repository is a public documentation showcase, not a software distribution. Source code, installers and downloadable builds are not included. Functional status does not imply universal hardware compatibility or independent certification.

## Roadmap

Document the interaction model, refine synchronization and add visual demonstrations.

## Availability & Licensing

The application source code and binaries are not distributed through this repository. No software license or permission to use the underlying application is granted by this showcase.

## Author

Developed by [EddyDoss](https://github.com/EddyDoss).
