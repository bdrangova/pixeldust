# Emulator profiles

## Play a game

1. Install and set up an emulator you trust. In Pixeldust, open **Settings → Emulators**. A detected profile means Android exposes the configured activity on this device. Choose its row to inspect the package, method, systems and formats.
2. Add a game folder. Check the system during the preview. For example, an ISO can belong to multiple platforms. Choose **PSP** for a dedicated folder of PSP images to narrow the suggestions.
3. Choose a file in **Games** and press **A**, or use **Y → Emulator** to change a saved choice. Try **Open once** first. An app can appear twice if it accepts both a profile request and standard Android file opening. The **Android file handler** row lets you try the standard method. Confirm the package and activity before sending the file.
4. Choose **Remember for this copy** or **Set default** once you have seen the right game start. A copy choice wins over its system default. A profile default only covers its listed formats at the time you save it. Check the preview for copies that will ask again.
5. For RetroArch, choose an edition and a core installed in that edition. Pixeldust suggests core filenames per system. It cannot inspect private core files. A path-based receiver needs its own access to the game folder. Cloud documents may require a URI-based app instead.

If the wrong activity opens or you return to its library, go back to **Details → Emulator** and try another option. Check the system, emulator setup and file access. **Retry detection** refreshes the list. Reinstalling a package signed by a different publisher requires a fresh choice. Removing a local profile leaves its app and games intact. Use **Clear copy choice** or **Clear system default** to reset a stale preference.

## Add an emulator

For an installed app that accepts games through its launcher activity, choose **Details → Emulator → Add custom emulator**. Select the app, launch method and any required argument key. Review the package and activity before confirming. This shortcut covers the selected system and file extension.

For other exported activities or multiple systems, import a UTF-8 JSON file through **Settings → Emulators → Import profile**. Choose **Add profile** only after reviewing the target. Importing a profile does not install an emulator or send it any files. A profile can be saved before installing the app.

```json
{
  "name": "Example Player",
  "packageName": "org.example.player",
  "activity": "org.example.player.GameActivity",
  "games": {
    "Game Boy Advance": ["gba"],
    "Game Boy Color": ["gbc"]
  },
  "route": { "method": "MainUriExtra", "extra": "bootPath" }
}
```

Replace the example identifiers and arguments with the app's documented values. Use one profile per package, a fully qualified activity, a name of 1–60 characters and at most 16 KiB per document. Use exact system names and lowercase extensions without dots from [the library index](../apps/launcher/app/src/main/java/io/github/bdrangova/pixeldust/sources/Index.kt). Argument keys start with an ASCII letter, then use letters, digits or underscores, up to 64 characters total. Remove an existing custom profile before replacing it. A saved local profile takes precedence if a later update bundles the same package.

| Method | Android request | Argument |
| --- | --- | --- |
| `View` (default) | VIEW with the selected content URI as data | Omit `extra` |
| `UriExtra` | VIEW with a content URI string | Required `extra` key |
| `MainUriExtra` | MAIN with a content URI string | Required `extra` key |
| `PathExtra` | VIEW with a shared storage path | Required `extra` key |
| `RetroArch` | MAIN with a game path in `ROM` and core library path in `LIBRETRO` | Omit `extra` |

URI methods include temporary read access to the selected document and its indexed companions. A receiving app still needs to understand playlists and resolve related tracks. Paths are limited to recognized Android external storage documents. A profile cannot supply an arbitrary path, script or custom Android flags. Use only trusted apps and check the package shown when choosing a receiver.

## Contribute a built-in profile

Add `<packageName>.json` to [the emulator assets](../apps/launcher/app/src/main/assets/emulators/). Existing methods need only data. New methods or core options require implementation and tests. Check [Android's intent filter rules](https://developer.android.com/guide/components/intents-filters) and confirm that the receiving activity is exported and visible. Run `make check`, then follow [the verification guide](launcher-checks.md#emulator-profiles). Include the tested emulator version, Android version, system, format, launch result and return behavior. Keep games, keys, private file paths and saves out of the PR.

These are initial profiles for testing. A successful handoff only proves Android accepted a request. Verify a playable title on the target device before reporting support.

| Candidate | Starting point for verification |
| --- | --- |
| PPSSPP and PPSSPP Gold | [VIEW and content URIs](https://github.com/hrydgard/ppsspp/blob/master/android/AndroidManifest.xml) |
| melonDS | [Emulator activity](https://github.com/rafaelvcaetano/melonDS-android/blob/master/app/src/main/java/me/magnum/melonds/ui/emulator/EmulatorActivity.kt) |
| Dolphin | [MAIN activity](https://github.com/dolphin-emu/dolphin/blob/master/Source/Android/app/src/main/AndroidManifest.xml) and [startup arguments](https://github.com/dolphin-emu/dolphin/blob/master/Source/Android/app/src/main/java/org/dolphinemu/dolphinemu/utils/StartupHandler.kt) |
| RetroArch, RetroArch 32 and RetroArch 64 | [Game and core arguments](https://github.com/libretro/RetroArch/blob/master/pkg/android/phoenix/src/com/retroarch/browser/retroactivity/RetroActivityFuture.java) |
| DuckStation and AetherSX2 | Experimental `bootPath` routes. Check the specific build and activity on hardware. |
