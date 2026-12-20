# Pixeldust

An Android launcher for the AYN Thor. The goal is to browse your library on one or two screens, play a game and return to the same selection.

**M0 · Development preview**. The first build is a display diagnostic. It reports the connected displays and updates as they change. It does not replace Android Home. There is no stable release yet.

![Pixeldust display diagnostic on an Android 13 emulator](docs/display-check.png)

*The development app on the main screen lists both emulated displays.*

## Build and check

Use JDK 17 or Android Studio’s bundled JDK, Android SDK Platform 36, Build Tools 36.0.0, platform tools, Node.js 22.14 or newer within 22.x, pnpm 11.25.0, Python 3 and Make. Android 13 (API 33) is the minimum runtime. The first supported device is the AYN Thor.

Open `apps/launcher` in Android Studio or use the repository root in a terminal. On macOS, Make defaults to the SDK in `~/Library/Android/sdk` and the JDK in Android Studio. Set `ANDROID_HOME` and `JAVA_HOME` if yours differ. On Linux, set both variables before running the commands.

| Command | Result |
| --- | --- |
| `make check` | Run workspace checks, Android unit tests, lint and the debug build |
| `make android` | Build the debug APK in `apps/launcher/app/build/outputs/apk/debug/` |
| `make check-workspace` | Install the locked workspace and validate shared examples and project instructions |
| `make check-android` | Run Android checks independently |

## Try a virtual Thor

In Android Studio’s SDK Manager, install Android Emulator, Android SDK Command-line Tools (latest) and the standard Android 13 AOSP image for your CPU. Choose ARM64 on Apple Silicon or x86_64 on an Intel or AMD host. The scripts use the `default` image variant.

1. Run `make avd` once. It creates `Pixeldust_API_33` without replacing an existing profile.
2. Run `make dual` and wait for Android to boot. Use `make single` instead for one display. Close the emulator before switching profiles.
3. In a second terminal run `make run`. It selects the named emulator even with a physical device attached.

The emulator models landscape displays of 1920 × 1080 and 1240 × 1080 at 369 dpi. The windows may sit side by side. Hardware input, rotation, Home behavior and performance still need real-device checks.

## Project layout

- [Android launcher](apps/launcher) uses Kotlin and Jetpack Compose.
- [Theme examples](packages/theme-contract) provide shared test data.
- [Pixeldust Studio](apps/studio) and the [landing site](apps/landing) are reserved for later milestones.

See the [contribution guide](CONTRIBUTING.md) and [GPL v3 license](LICENSE). Project code uses GPL-3.0-only. The Pixel Spark icon comes from the Pixeldust project artwork. Gradle wrapper files retain their upstream license notices.
