# Free distribution — release preparation

[Back to project overview](../README.md)

Taskbar Touch is planned for distribution free of charge. This page tracks preparation for a public download; it is not an announcement that installers are already available.

## Release components

The application consists of three cooperating components:

| Component | Planned deliverable |
| --- | --- |
| Android companion | Signed APK |
| Windows agent | Portable Windows executable or package |
| Chrome / Edge integration | Chromium extension package or documented unpacked installation |

The intended release will identify compatible versions of all three components, provide installation and pairing instructions, and document supported environments and known limitations.

## Recovered materials

- R10.2-HF2 unified source archive: Android and Windows source plus an existing browser extension package; no APK or EXE included.
- Browser extension 0.4.2.1: ready-to-load ZIP recovered, SHA-256 `d94c133599b9b4f143af38da3359f0a26d54e4a943fd343b7122d0e6241f1713`. The recovered source's 64 JavaScript tests passed with simulated browser APIs; this is not live browser integration testing.
- Visual references: Android compact-list and grouped-browser mockups, branding boards, English browser popup fixtures (light and dark), and English 30-second promotional video. Not yet uploaded to GitHub.

## Release checklist

- [ ] Verify the source snapshot and confirm ownership and third-party distribution obligations.
- [ ] Build and test the Windows agent.
- [ ] Build a release-signed Android APK; keep signing keys outside the repository.
- [ ] Package and test the Chrome and Edge extension.
- [ ] Validate pairing, reconnection, window controls, multi-monitor behavior and browser tab interactions.
- [ ] Document PWA compatibility and known limitations.
- [ ] Review local network security, pairing behavior and any firewall requirements.
- [ ] Add genuine screenshots of the Android interface and Windows agent.
- [x] Recover the existing English promotional video and Android design references; label them as illustrative.
- [ ] Prepare or capture a demonstration using the actual released application interface.
- [x] Publish draft [installation and removal instructions](INSTALLATION.md) based on the recovered source; validate against released builds before launch.
- [ ] Confirm software distribution terms, third-party notices and support expectations.
- [ ] Publish compatible artifacts to GitHub Releases with version notes and SHA-256 checksums.

## Availability and licensing

Free-of-charge distribution does not automatically make software open source. Source publication, redistribution and modification rights are separate decisions. No new license is granted by this document.

Until release artifacts are actually published, this repository remains a documentation showcase. Do not treat the checklist as evidence that any particular build has been tested or released.

## Feedback

GitHub Issues can be used to report feedback if enabled. Reports should include the affected component, its version, the operating system and steps to reproduce the issue, without credentials, pairing secrets or private information.

## Author

Developed by [EddyDoss](https://github.com/EddyDoss).
