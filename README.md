# Pixeldust

An Android launcher for the AYN Thor. The goal is to browse your library on one or two screens, play a game and return to the same selection.

**M5 · Backup and restore preview**. Pixeldust Dev opens as an ordinary Android app. Browse installed apps, keep favorites, change an entry’s role and open it directly. There is no stable release yet.

<img src="docs/launcher.png" width="60%" alt="Apps grid on an Android 13 emulator"> <img src="docs/companion.png" width="38.75%" alt="Linked details on the companion screen">

*The Apps grid on the main screen. The second screen can follow the selection or browse independently.*

## Using the launcher

Tap a tile to select it. Tap it again for details and role changes. Use Open or Play to launch. Change the second screen mode and swap the two panes in Settings. Tap Switch or press the physical Select button to transfer controller focus without swapping screens. Move the D-pad toward the navigation bar from the nearest outer row or column. Move along the bar and confirm, or move back toward the grid. Linked details always use the top bar. With one screen all essential controls stay in the app.

| Action | Controller default | Emulator keyboard |
| --- | --- | --- |
| Move | D-pad | Arrow keys |
| Open or confirm | A | Enter |
| Back | B | Escape |
| Favorite | X | X |
| Details | Y | Y |
| Previous / next tab | L1 / R1 | Shift+Tab / Tab |
| Settings | Start | S |
| Transfer focus | Select | F |

Settings can reverse A/B and X/Y and choose System, Night or Frost. To try Android Home, first open an app and return. Use **Settings → Choose Home app** to open Android’s picker. Return to this picker or Android’s default apps settings to choose your previous Home app.

## Personalize the launcher

Open **Settings → Personalize**. Cycle Palette and Grid density to change both screens. For wallpaper, choose Both, Main or Companion and the scope to edit. Open the desired section or select the game before entering Settings. With independent screens, Both uses the focused screen’s selection to identify the scope.

- Choose Aurora, Sunset or a local still image. Pixeldust keeps a private copy. Game backgrounds take priority over system, section and global backgrounds in that order. Within a scope, a screen-specific choice wins. **Plain** blocks a broader wallpaper and **Inherit** removes that override.
- **Preview** shows the draft on the connected displays. Confirm saves all changes together. Back returns to editing. Back again discards the draft. The preview disables library actions.
- **Import theme** opens a [Pixeldust theme ZIP](packages/theme-contract/README.md). Preview the supplied look or keep your non-default palette, density, layout and style groups plus personal wallpapers and system images. Back from preview keeps the draft for editing. Discard changes to cancel. Saving replaces the previous Undo slot with your last saved look. Imported backgrounds work offline after deleting the ZIP. If an imported image fails, Pixeldust restores the previous look. When both looks share the missing image or Undo is unavailable, only the affected wallpaper assignments are cleared.
- **Undo last save** restores the previous appearance, including after a restart. **Reset to defaults** previews the built-in layout before saving. Changing Appearance directly also counts as a save.
- **Navigation** moves the bar to any edge. Choose a section to rename it, change its order or hide it. Leave a name blank to restore its original label. Keep at least one section visible. Hiding a tab preserves its library data. Start still opens Settings.
- **Grid** adjusts columns, target tile width, artwork height and shape, spacing, fit or crop, and caption placement and alignment. Selecting a width returns columns to Auto. Each screen fits the requested layout to the available space.
- **Scrolling** defaults to Continuous. Paged shows the page number and arrows to adjacent pages. Automatic adds those controls only when the grid overflows. Tap an arrow or use the D-pad to move past the current page’s first or last row.
- **Visual style** changes both displays. Choose System, Serif or Mono, adjust the focus outline and spacing, and try a Console or Pixel frame. Panel opacity applies over wallpaper. Minimal removes the header logo where shown. Panel adds a background to the bar.
- Choose Keycap or Pill buttons, hide controller hints or hide the selection summary. The footer touch shortcut offers Details, Search or Settings. System and collection cards always keep a Details button alongside Search or Settings. Preview summarizes the footer choices above the grid’s lower edge. The controller still opens Details with Y and Settings with Start using default bindings. Settings and preview controls keep the built-in styling.
- To replace a system card image, highlight it in Systems, then open **Settings → Personalize → System image**. Choose a local image, preview and save. A pinned cover stays visible until you unpin it. To edit the underlying artwork, choose **Use default** in System image and save. The change leaves games and smart collections alone.

## Library and runners

- The default order is **Games → Systems → Collections → Favorites → Apps**. Press R1 to move right or L1 to move left, wrapping at either end and skipping hidden sections. Tap a tab to jump to it. Each pane remembers its selection, scroll and filters per tab.
- **Games** includes imported titles and Android entries with the Game role. Open **Systems** to browse games by platform. **Apps** includes installed Android launchers, including Android games. Select a system or collection and press A, or tap its card. Back returns to that card.
- Choose **Collections → + New** to create a manual or smart collection. Use **Details → Collections** on any title to add or remove a shortcut. Smart collections follow saved filters. For example, search Games for “Rally” and choose **Save smart collection** to follow every matching game.
- The magnifying glass searches the current view. Choose **Show results** to apply changes or **Reset → Show results** to clear them. In Systems and Collections it searches card names. Inside a card it narrows that card’s contents. Find **All titles** and **Recently opened** under **Settings → Library settings**.
- Open **Details → Organize** to group copies, split a group or hide an item. Use **Settings → Library settings → Manage hidden** to bring it back. Changing and undoing a role keeps the title’s favorite and memberships. For Android apps, **Organize → Roles & action** adds visible roles. Give an app the System role to choose a game catalog as its primary action. Details still offers Open app and access to grouped copies.
- Choose **Settings → Game folders → Add folder** and select a dedicated game folder in Android’s picker. Choose **Preview scan**, check the system mapping, then select **Import library**. A storage folder supplies files. Collections organize shortcuts without moving those files.
- Select an imported file and use **Details → Emulator**. Pick a trusted app, then open once, remember it for this copy, or set a default for that system. A one-time choice takes priority, followed by the copy and then the system. The app checks the selected display, activity, publisher and files before opening.
- Disconnect a folder to release its saved read permission. Grant access to the same folder and rescan to reconnect it. Missing entries retain their metadata. Use **Settings → Library settings → Remember opened items** to disable future history or **Clear recent items** to clear it.

Open **Settings → Emulators** to see detected apps and the systems each profile covers. Pixeldust includes nine [emulator profiles](docs/emulator-profiles.md). Compatible installed activities appear automatically. Other Android file handlers are labeled separately. Detection alone cannot confirm game or core compatibility.

Recently opened items track handoffs and returns, without claiming verified play time.

## Linking Steam games with GameNative

1. Set up a game in GameNative first. Open **Settings → GameNative** in Pixeldust to check the detected client version and whether it accepts game requests.
2. Choose **Systems → GameNative → Link Steam game**. Enter the title and either its numeric Steam app ID or its Steam store URL. Check the ID before choosing **Save link** or **Save and test launch**. Use **+ Link** for additional games.
3. Find the game in **Games** or **Systems → GameNative**. Press X to star it, then A in **Favorites** to request that game. **Open GameNative** opens the client separately.
4. Use **Settings → GameNative** and choose a linked title to rename, test or remove the shortcut. Removal leaves the game and saves in GameNative.

Pixeldust detects the client automatically. You add game links manually. A linked game indicates a saved shortcut. GameNative manages the installed library, account, configuration and save sync. If the client becomes unavailable or its publisher changes, Pixeldust keeps your links and offers repair. Only confirm a publisher change for an installation you trust.

## Using stock GameHub

Check **Settings → GameHub** for the detected version. Choose **Open GameHub** to open the client, then choose your game inside GameHub. Pixeldust does not import the GameHub library, open game pages or start individual games through this action. It sends no Steam ID and records only the client in Recently opened. GameHub Lite is a separate app.

Use **Systems → GameHub → Link Steam game** to keep a shortcut in Games and Favorites. Enter the Steam ID or store URL, then choose **Save link** or **Save and open GameHub**. A link does not confirm that a game is installed.

With both clients installed, choose **Details → Manage Steam link → Use GameHub** or **Use GameNative** and review the change. Saving moves just that shortcut between systems. Favorites and collection memberships stay with the Steam ID. If the chosen client disappears, repair the link or explicitly choose another client.

## Artwork

Choose **Details → Artwork → Choose local image** on a game, app or system. Preview the image and choose **Use artwork**. Pixeldust keeps its own copy. **Pin cover** protects the displayed image when you clear downloads. Unpin it before replacing it. Removing a local image reveals any downloaded cover, then the original app icon or title placeholder.

**SteamGridDB is optional**. Add your personal [API key](https://www.steamgriddb.com/profile/preferences/api) in **Settings → Artwork**. The key stays in private app preferences excluded from Android backup. Remove it in the same menu. No key is required to browse offline or use existing art.

1. Choose **Details → Artwork → Find artwork** for a Steam link or an existing match. For other titles, use **Search SteamGridDB** and confirm the game by name and year. Changing the artwork match leaves the launch ID unchanged.
2. **Square** opens first. Use L1/R1 or tap a tab to switch between Square, Portrait, Landscape, Icon, Hero and Logo. Move through thumbnails with the D-pad and confirm to preview. Back restores the selected thumbnail. An empty tab leaves the other categories available.
3. Choose **Use artwork** to set the tile. For a rectangular image, **Crop to square** lets you cycle through three positions or restore the full frame. **Saved artwork** offers the last downloaded choice in each format offline. A square crop of downloaded art keeps the original in its own category.
4. **Settings → Artwork → Preferred artwork** changes the starting tab and the format for automatic downloads. **Fill missing artwork** previews the games without art. Start sends saved artwork IDs, Steam IDs or game titles to SteamGridDB. Missing formats and ambiguous matches are skipped. Pause takes effect after the current game. Cancel keeps completed downloads. Run again to fill remaining gaps.
5. **Clear downloaded artwork** keeps pins, local copies and match IDs. Use **Forget match and cached artwork** on a title to reset its association. A timeout gets one retry. If the service rate limits requests, wait before trying again.

For offline testing, `make art-fixture` builds `build/art-fixture/launcher.apk` with a separate application ID and synthetic responses. Use only dummy input. Enter `test`, search for `Twins`, choose 2010 and save the teal square. Check the broken second image, switch to Portrait, crop it and verify both formats under Saved artwork after restart. Dummy key `empty` gives an empty Square tab. Keys `invalid`, `slow` and `offline` simulate authentication, throttling and connection failures. The fixture cannot verify the live service.

## Back up and restore

Open **Settings → Backup and restore → Back up**. Choose whether to include recently opened titles, review the reconnect list and save a `.pdxb` file with Android’s picker. Keep this unencrypted file private. It can contain game names, folder identifiers and emulator choices.

- Version 1 includes display and controller settings, favorite and hidden items, roles, collections, groups, Steam links, runner and folder rules, preferred artwork format and the current theme with wallpapers and system images.
- Credentials, game files, saves, client data, installed apps, cover images, folder scans and Android permissions stay on the device. Use **Game folders** to grant access and rescan the original folders. Matching folder identifiers recover their rules. Reapply missing local and pinned covers through Artwork.
- Choose **Restore** and select a trusted file. **Review changes** compares favorites and settings. Opened titles stay local unless you explicitly select **Replace**. The backup’s recording preference applies either way. Check **Remember opened items** under **Review changes** before confirming. Cancel leaves the library intact. **Replace and restart** replaces the listed settings and clears the previous theme Undo slot. Back up your current settings first.
- The launcher checks the version, lengths, checksum and images before confirmation. It accepts up to 4 MiB of metadata and 256 images of up to 20 MiB each, with a combined payload limit of 128 MiB. A checksum detects accidental damage. It cannot identify the author of the file.

## Build and check

Use JDK 17 or Android Studio’s bundled JDK, Android SDK Platform 36, Build Tools 36.0.0, platform tools, Node.js 22.14 or newer within 22.x, pnpm 11.25.0, Python 3 and Make. Android 13 (API 33) is the minimum runtime. The first supported device is the AYN Thor.

Open `apps/launcher` in Android Studio or use the repository root in a terminal. On macOS, Make defaults to the SDK in `~/Library/Android/sdk` and the JDK in Android Studio. Set `ANDROID_HOME` and `JAVA_HOME` if yours differ. On Linux, set both variables before running the commands.

| Command | Result |
| --- | --- |
| `make check` | Run workspace checks, Android unit tests, lint and the debug build |
| `make android` | Build the debug APK in `apps/launcher/app/build/outputs/apk/debug/` |
| `make fixture` | Build and verify two versions of an emulator-only test app, without installing them |
| `make runner-fixture` | Build two read-only file receivers for disposable routing tests |
| `make gamenative-fixture` | Build and verify an isolated test launcher and Steam request receiver for the AVD |
| `make check-workspace` | Install the locked workspace and validate shared examples and project instructions |
| `make check-android` | Run Android checks independently |

See [launcher releases](docs/launcher-releases.md) for public version numbers and the private signed upgrade rehearsal.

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
