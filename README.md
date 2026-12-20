# Pixeldust

An Android launcher for the AYN Thor. The goal is to browse your library on one or two screens, play a game and return to the same selection.

**M1 · Development preview**. Pixeldust Dev opens as an ordinary Android app. Browse installed apps, keep favorites, change an entry’s role and open it directly. There is no stable release yet.

<img src="docs/launcher.png" width="60%" alt="Apps grid on an Android 13 emulator"> <img src="docs/companion.png" width="38.75%" alt="Linked details on the companion screen">

*The Apps grid on the main screen. The second screen can follow the selection or browse independently.*

## Using the launcher

Tap a tile to select it. Tap it again for details and role changes. Use Open or Play to launch. Change the second screen mode and swap the two panes in Settings. Tap Switch or press the physical Select button to transfer controller focus without swapping screens. Press Up from the first row to reach the header, then Left or Right and confirm. Press Down to return to the grid. With one screen all essential controls stay in the app.

| Action | Controller default | Emulator keyboard |
| --- | --- | --- |
| Move | D-pad | Arrow keys |
| Open or confirm | A | Enter |
| Back | B | Escape |
| Favorite | X | X |
| Details | Y | Y |
| Apps or Favorites | L1 / R1 | Tab |
| Settings | Start | S |
| Transfer focus | Select | F |

Settings can reverse A/B and X/Y and choose System, Night or Frost. To try Android Home, first open an app and return. Use **Settings → Choose Home app** to open Android’s picker. Return to this picker or Android’s default apps settings to choose your previous Home app.

The preview is limited to installed Android activities. ROM libraries, per-title PC client links and custom themes are future milestones.

## Build and check

Use JDK 17 or Android Studio’s bundled JDK, Android SDK Platform 36, Build Tools 36.0.0, platform tools, Node.js 22.14 or newer within 22.x, pnpm 11.25.0, Python 3 and Make. Android 13 (API 33) is the minimum runtime. The first supported device is the AYN Thor.

Open `apps/launcher` in Android Studio or use the repository root in a terminal. On macOS, Make defaults to the SDK in `~/Library/Android/sdk` and the JDK in Android Studio. Set `ANDROID_HOME` and `JAVA_HOME` if yours differ. On Linux, set both variables before running the commands.

| Command | Result |
| --- | --- |
| `make check` | Run workspace checks, Android unit tests, lint and the debug build |
| `make android` | Build the debug APK in `apps/launcher/app/build/outputs/apk/debug/` |
| `make fixture` | Build and verify two versions of an emulator-only test app, without installing them |
| `make check-workspace` | Install the locked workspace and validate shared examples and project instructions |
| `make check-android` | Run Android checks independently |

## Try a virtual Thor

In Android Studio’s SDK Manager, install Android Emulator, Android SDK Command-line Tools (latest) and the standard Android 13 AOSP image for your CPU. Choose ARM64 on Apple Silicon or x86_64 on an Intel or AMD host. The scripts use the `default` image variant.

1. Run `make avd` once. It creates `Pixeldust_API_33` without replacing an existing profile.
2. Run `make dual` and wait for Android to boot. Use `make single` instead for one display. Close the emulator before switching profiles.
3. In a second terminal run `make run`. It selects the named emulator even with a physical device attached.

The emulator models landscape displays of 1920 × 1080 and 1240 × 1080 at 369 dpi. The windows may sit side by side. Use the [launcher verification guide](docs/launcher-checks.md) for screen changes, launch recovery and real-device checks.

## Project layout

- [Android launcher](apps/launcher) uses Kotlin and Jetpack Compose.
- [Theme examples](packages/theme-contract) provide shared test data.
- [Pixeldust Studio](apps/studio) and the [landing site](apps/landing) are reserved for later milestones.

See the [contribution guide](CONTRIBUTING.md) and [GPL v3 license](LICENSE). Project code uses GPL-3.0-only. The Pixel Spark icon comes from the Pixeldust project artwork. Gradle wrapper files retain their upstream license notices.
