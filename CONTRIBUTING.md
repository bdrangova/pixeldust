# Contributing to Pixeldust

Start with the setup in [README.md](README.md). Open an issue describing the player experience you want to improve. Include the Android version, display configuration and input method for device reports. Remove account details, device identifiers, library names and private paths from logs and screenshots.

Use a focused branch, add regression coverage and run `make check`. For display changes, compare one and two displays. A physical Thor is optional for contributors. Mark any hardware tests you could not run so maintainers can complete them before closing a milestone.

The project uses GPL-3.0-only. Submit code you have the right to contribute under those terms. Identify any third-party code or assets and include the license and attribution. Keep real games, user libraries, signing keys and provider credentials out of the repository.

Maintainers review changes before merging. CI builds a development APK only. Public releases require a separate approval, a tested signed APK, matching source and build scripts, checksum, signing fingerprint and upgrade notes.
