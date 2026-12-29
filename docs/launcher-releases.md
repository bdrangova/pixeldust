# Preparing a launcher release

Players see two numbers, `MAJOR.MINOR`. Use a minor release for fixes and smaller improvements, and a major release for a large upgrade. Each major starts at zero.

| Last published launcher | Command | Next version | Android code |
| --- | --- | --- | --- |
| None | `make launcher-major` | 1.0 | 10000 |
| 2.1 | `make launcher-minor` | 2.2 | 20002 |
| 2.2 | `make launcher-minor` | 2.3 | 20003 |
| 2.3 | `make launcher-major` | 3.0 | 30000 |

[apps/launcher/VERSION](../apps/launcher/VERSION) starts as `unreleased`. Only prepare a number when planning to publish. The file records the version for that source revision. A candidate becomes public when the maintainer publishes the approved release. Studio, the landing site and theme formats have independent versions.

## Prepare and verify a candidate

1. Start on a release branch from current main. Run `git fetch origin --tags` and `make launcher-version`. Check the latest public launcher release against the local tags. The commands work offline and rely on a complete local set of `launcher-vMAJOR.MINOR` tags. Reserve this prefix for published releases.
2. Run **one** command from the table. It edits only the version file. Review and commit that change with the release notes. The command refuses to advance again until the file matches the latest launcher tag. To fix an unpublished candidate, rebuild with the same number.
3. Run `make check`, then `make launcher-release`. The latter requires the next minor or major version, builds the unsigned APK and checks its application ID, public name, Android code and debug flag. The file is `apps/launcher/app/build/outputs/apk/release/app-release-unsigned.apk`.
4. Sign in a trusted environment. Keep keys out of the repository and pull request jobs. With `ANDROID_HOME` set, run `python3 tooling/launcher_version.py check --apk path/to/signed.apk` to recheck the metadata. Also verify the signature and signing certificate separately.
5. Follow the [launcher checks](launcher-checks.md) on the emulator, then on the Thor. Test clean installation. For updates, install over the last signed public version, verify settings, favorites and the library survive and confirm Obtainium recognizes the upgrade.
6. Record the tested commit, APK SHA-256, signing fingerprint and upgrade notes. Refresh tags and repeat the signed metadata check before publication. Obtain the owner's explicit approval for that exact signed APK. Publish it with matching source and build scripts at the corresponding tag, for example `launcher-v2.2`. Never replace an already published APK.

These commands do not sign, tag or publish. To rebuild an older release, check out its tag and run `./gradlew :app:assembleRelease` from `apps/launcher`. The candidate check deliberately rejects a version already published.

## Android update order

Gradle uses the file for the release `versionName` and calculates `versionCode = major × 10000 + minor`. For example, `2.9` → `2.10` increases the code from 20009 to 20010. The bounds of 1–209999 for major and 0–9999 for minor keep codes distinct and within the [Android version code limit](https://developer.android.com/studio/publish/versioning).

The release application ID is `io.github.bdrangova.pixeldust`. Pixeldust Dev keeps its separate `.dev` ID, code 1 and name `0.1.0-dev`, even while a candidate is being tested. Identify test builds by Git commit. Ordinary builds, CI runs and milestones never increment a public number.

## Private signed upgrade rehearsal

Run `make rehearsal` from a reviewed checkout with Git 2.38+ and the Android build tools used by the launcher. Inspect `git status` and `git diff --cached` first. The command builds from **the Git index**, including staged changes. It rejects unstaged tracked edits. Untracked files are excluded. In a clean checkout the tree matches HEAD. Keep the resulting directory private.

The command archives one source tree and adds its Git tree ID and archive SHA-256 to a generated asset in both non-debuggable APKs. It then generates a fresh temporary signing key for the pair. Verification checks the signed asset in each APK against the reviewed source, even if the external record changes. It checks each signature against the certificate exported from that key. The key is discarded after signing. The private app ID ends in `.rehearsal`, the Android codes are 1 and 2, and the app has no internet permission. Each invocation has a different signer. Use both APKs from the same directory. Dev, public numbering and production credentials are independent.

Keep the printed fingerprint separately. Each `build/rehearsals/pair-*` directory contains the APKs, corresponding `source.tar` and `compatibility.json` with SHA-256 digests, Git tree, versions, SDK levels and format compatibility. Recheck the pair against that tree and the independently recorded fingerprint before installation. Use the same Git version for archive comparison.

```sh
export ANDROID_HOME="$HOME/Library/Android/sdk"  # adjust for your SDK
# Set JAVA_HOME to the JDK used for the launcher.
python3 -B tooling/rehearsal.py --verify "$PAIR" --fingerprint "$FINGERPRINT"
adb -s "$SERIAL" install "$PAIR/upgrade-1.apk"
```

### Upgrade and interrupt

Use a fresh test package and a new folder containing one synthetic `.gb` file. Stop if the test package already exists. Always select the device explicitly. Run on the named single and dual emulators before an approved physical install.

1. Open **Pixeldust Upgrade Test**. The first build uses a legacy Night palette and reversed detail buttons. Favorite an app with Y, open Android Settings from Apps and return to establish history. Add the test folder with the Android picker, accept the scan and verify its title. Retain the legacy appearance on at least one run. On another, save a custom look and verify Undo survives.
2. With explicit permission, record the current Home and use Choose Home app to switch temporarily. Confirm a working route to Android Settings. Open another app before installing the upgrade. Check the original package UID, signing certificate and version.
3. Run `adb -s "$SERIAL" install -r "$PAIR/upgrade-2.apk"` without clearing data. Open the launcher and check the current process using the command below after each launch. Check only the newest messages from the process you just started. The first upgraded process stages the structured look and library in the inactive preference bank. At `staged` it deliberately keeps using the old bank. Add another favorite and pause the app so the edit is persisted.
4. Run `adb -s "$SERIAL" shell am force-stop io.github.bdrangova.pixeldust.rehearsal`. Relaunch and verify `validated` followed by `recovered`. This exercises process death between staging and activation. The retry rebuilds from the latest original settings and uses the launcher's atomic restore switch. Force-stop immediately after activation and restart again for `current`. The app commits the validation flag inside the new bank before switching. A fresh install of build 2 or a pre-existing portable restore shows `unprepared`. A failed comparison shows `rejected` and leaves the original bank active. Neither is an upgrade pass. Verify both favorites, history, button override, look, folder access without another grant, selection, Home routing and companion when present. Check the installed APK hash against the record.
5. Restore and verify the original Home before uninstalling the test package. Remove only the synthetic files. Record results including any missed checks. Do not mix this pair with published builds.

```sh
pkg=io.github.bdrangova.pixeldust.rehearsal
pid=$(adb -s "$SERIAL" shell pidof "$pkg") || exit 1
adb -s "$SERIAL" logcat -d --pid "$pid" -s PixeldustUpgrade:I | tail -n 2
```

The migration driver exists only in this test variant. This rehearsal covers private upgrade mechanics. A production candidate still needs its own protected signing key, backup, signed artifact verification, client checks and explicit publication approval. Repeat against the first public version when its successor is ready.
