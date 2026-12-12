# Taskbar Touch — Installation guide

[Back to overview](../README.md) · [Release preparation](RELEASE-PREPARATION.md)

**Status:** installation procedure based on the recovered R10.2-HF2 source and component configuration. The public release files are not yet published. This guide does not certify that the current Android or Windows build has passed native testing.

## 1. Requirements

- Windows PC, x64, with a compatible Windows environment for the .NET 8 agent.
- Android 8.0 (API 26) or later (minimum configured version; not a tested compatibility guarantee).
- A trusted local network connecting the phone and PC. The computer can use Ethernet and the phone Wi-Fi if both can reach each other.
- Optional browser integration: Chrome 116 or later, or compatible Chromium-based Microsoft Edge. Browser compatibility must be validated.
- Matching components: Windows agent 0.4.2.1 (HF2 source), Android 0.4.2-r10.2-hf1 (version code 23), browser extension 0.4.2.1 (HF1, unchanged in HF2).

## 2. Install and start the Windows agent

Once the compatible portable release is available:

1. Download the Windows executable from the project's [Releases](https://github.com/EddyDoss/Taskbar-Touch/releases).
2. Verify its published SHA-256 checksum. Keep the executable in a stable local folder.
3. Start `TaskbarTouch.Agent.exe` in your interactive Windows session. The intended win-x64 self-contained package does not require a separate .NET runtime installation.
4. Open the agent's gear icon in the Windows notification area and locate the connection page. It displays the temporary pairing code and HTTPS certificate fingerprint.
5. If required, allow local communication through the Windows firewall on a trusted private network only. Do not disable the firewall or expose the agent to the internet.

## 3. Install and pair the Android app

1. Download the matching release-signed APK once published; verify its checksum.
2. Open it on Android. If Android asks to allow installation from the chosen source, grant this only for the trusted file source, then disable that permission after installation.
3. Open Taskbar Touch and connect to the same reachable local network as your PC.
4. Select the discovered computer. If discovery fails, enter the PC's local IP address and port 18766 manually.
5. Compare the HTTPS certificate fingerprint shown on the phone with the fingerprint in the Windows agent. Continue only if they match.
6. Enter the temporary pairing code displayed by the agent. If expired, generate a new one in the Windows connection page.
7. Check that the open Windows applications appear and that a tap activates the intended window.

The agent remembers trusted devices; the app stores pairing information for reconnecting. Revoke a device from the Windows connection page if it is lost or no longer authorized. If a certificate changes unexpectedly, verify the cause before pairing again.

## 4. Optional Chrome / Edge integration

This component adds browser-tab interaction. It is not needed for basic native Windows window controls.

1. Extract the matching browser extension ZIP into a permanent local folder.
2. Open `chrome://extensions` in Chrome or `edge://extensions` in Edge.
3. Enable Developer mode, select Load unpacked, and choose the folder containing `manifest.json`.
4. Open the Windows agent's Chrome / Edge page and use its automatic detection / repair action.
5. If the automatic link fails, copy the extension ID from the browser extensions page into the corresponding Chrome or Edge field in the agent, then associate the IDs and repair the connection.
6. Open browser tabs and verify that the extension popup indicates a working connection and that browser tabs appear on the phone.

Only the authorized extension IDs should be registered. The bridge uses Chromium native messaging and a local Windows agent; no internet port forwarding is required.

## 5. Using Taskbar Touch

- Tap an application or window to activate it.
- Use the available controls to minimize, maximize or move windows.
- Expand supported browser groups to access tabs.
- Use numbered display targets to send a window to another monitor.
- Use the in-app tutorial and preferences to discover available gestures and layout options.

PWA behavior, application grouping and foreground activation can vary with the Windows and browser environment.

## 6. Troubleshooting

| Symptom | Check |
| --- | --- |
| PC not discovered | Same reachable network, Windows agent running, local IP and firewall. Guest Wi-Fi or client isolation may block traffic. Try manual IP and port 18766. |
| Pairing fails | Renew expired PIN, verify the certificate fingerprint and check network reachability. |
| Browser tabs missing | Extension enabled, correct profile and ID, native messaging bridge detected or repaired. |
| A window does not activate | Windows foreground restrictions, application state and PWA identity may affect behavior. |
| Connection interrupted | Check the PC agent, Wi-Fi and network isolation; reconnect using the existing trusted pairing if possible. |

Network ports used by the source: TCP 18766 (HTTPS), UDP 18767 (discovery fallback), UDP 5353 (mDNS). Restrict access to trusted private networks; consult your IT administrator on managed devices. Do not globally open mDNS without reviewing existing policy.

## 7. Uninstall

- Revoke the phone from the Windows agent's trusted-device list, then quit the agent completely from its UI.
- Disable any configured startup option and remove the portable executable when it is no longer running.
- Remove the extension from Chrome/Edge and remove its associated files when no longer needed.
- Uninstall Taskbar Touch on Android using the system application settings.
- Remove only firewall rules specifically added for Taskbar Touch if no longer required. Do not delete unrelated system or browser data.

## 8. Build notes for the maintainer

The recovered R10.2-HF2 project is a source snapshot, not an installer. On Windows, run `BUILD-WINDOWS.cmd` using the .NET 8 SDK; expected output is `TaskbarTouch-Windows-VisualStudio/SORTIE/TaskbarTouch.Agent.exe`. Run `BUILD-ANDROID.cmd` with JDK 17 and Android SDK platform 36; the existing script produces a debug APK, not a production-signed release. Prepare a release-signed build separately and retain its signing identity securely. Run `PACKAGER-EXTENSION.cmd` to package the extension. Never publish signing keys or private local settings.

Native installation, signing, compatibility and functional tests must be completed before announcing a public release.
