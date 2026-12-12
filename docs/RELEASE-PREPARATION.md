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

## Release checklist

- [ ] Verify the source snapshot and confirm ownership and third-party distribution obligations.
- [ ] Build and test the Windows agent.
- [ ] Build a release-signed Android APK; keep signing keys outside the repository.
- [ ] Package and test the Chrome and Edge extension.
- [ ] Validate pairing, reconnection, window controls, multi-monitor behavior and browser tab interactions.
- [ ] Document PWA compatibility and known limitations.
- [ ] Review local network security, pairing behavior and any firewall requirements.
- [ ] Add genuine screenshots of the Android interface and Windows agent.
- [ ] Prepare a short demonstration video using the actual application interface.
- [ ] Publish installation and removal instructions.
- [ ] Confirm software distribution terms, third-party notices and support expectations.
- [ ] Publish compatible artifacts to GitHub Releases with version notes and SHA-256 checksums.

## Availability and licensing

Free-of-charge distribution does not automatically make software open source. Source publication, redistribution and modification rights are separate decisions. No new license is granted by this document.

Until release artifacts are actually published, this repository remains a documentation showcase. Do not treat the checklist as evidence that any particular build has been tested or released.

## Feedback

GitHub Issues can be used to report feedback if enabled. Reports should include the affected component, its version, the operating system and steps to reproduce the issue, without credentials, pairing secrets or private information.

## Author

Developed by [EddyDoss](https://github.com/EddyDoss).
