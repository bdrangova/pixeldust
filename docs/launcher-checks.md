# Launcher verification

Run `make check` at the repository root. Start the dedicated Android 13 AVD with `make dual` and install with `make run`. App browsing needs no folder permission. File tests use only the selected directory. Keep a second terminal open and use the exact emulator serial printed by Make. The physical Thor is a separate manual test.

## Input and display changes

1. On a fresh install, check Apps and Settings work without setup. Open Favorites while it is empty. Confirm one focus ring surrounds Browse Apps and confirm returns to Apps.
2. Tap a tile away from the right edge, then press Right once. Selection must move by one tile. Holding a direction should repeat. Holding Favorite must toggle the star only once.
3. In Linked mode, check the selected title on both displays. Press Select. Only the companion action should have a ring. Press Select again. Check the original tile still has focus. Repeat via Up from the first row, Right to Switch and confirm. Down should return from the header to the same tile.
4. Open Settings with Start. Choose Independent. Keep different items in Apps and Favorites. Swap screens and verify the selections move with their browsers. Switch modes twice and check the independent position returns.
5. Keep Settings open on the companion and remove it. Switch back to Linked on the remaining display and press Back. Expect the browser with the original selection. Restore the second display and check input again.

For a running dual AVD, replace `emulator-NNNN` with the verified serial. The console panel number below belongs to this AVD only. Android display IDs can change.

```sh
adb -s emulator-NNNN emu avd name
adb -s emulator-NNNN emu multidisplay del 1
adb -s emulator-NNNN emu multidisplay add 1 1240 1080 369 0
```

6. Repeat in Night and Frost on the same selection. Check system bar contrast, the full title, 1.3× font size, scrolling and empty states. Restore preferences.
7. On Thor, repeat with real controls and touch on both screens. Sleep and wake. Verify the first direction moves exactly once.

## Native app handoff

- Use two launcher activities from a test package. Star only one and change its role. Update its label without changing the component or signing identity. Remove the app and check its unavailable favorite retains the latest label. Reinstall and check the favorite and role return.
- Open a safe app from Favorites with a quick double press. Verify one activity starts. Return, then restart Pixeldust. Check section, selection, scroll and both panes. Repeat after exchanging confirm and back in Settings.
- On the emulator only, remove the selected test package while Pixeldust is foregrounded. Try opening the stale tile. Check the error and retry after reinstalling the same build. Never open a different package with the same name.
- Verify Android settings remain reachable. Check Choose Home app is hidden before a successful handoff and return. Open the Android picker afterward and cancel. Check the original Home app is unchanged. Never switch defaults on another person's device without permission.
- On Thor, launch a permitted Android game from Favorites, identify its title screen and return without changing saved data. Distinguish opening the app from verified gameplay. Report PC client routes separately.

For each pass record the commit, Android version, display count, input source and any unverified checks. Share emulator captures only. Keep physical screenshots, device IDs and account details private.

## Disposable emulator fixture

Run `make fixture` to build two debug APKs locally. This command does not touch any device. On the named AVD only, install version 1, favorite Atlas 1, and set its role to Game. Switch away and return to Pixeldust after each package change to refresh the grid. Check the long-title entry remains separate. Update to version 2 and verify Atlas 2 retains its favorite and role. Remove the fixture, then check unavailable Favorites and reinstall version 2 to confirm restoration. Unstar the fixture before the final uninstall.

```sh
adb -s emulator-NNNN install build/launcher-fixture/1.apk
adb -s emulator-NNNN install -r build/launcher-fixture/2.apk
adb -s emulator-NNNN uninstall test.pixeldust.fixture
adb -s emulator-NNNN install build/launcher-fixture/2.apk
adb -s emulator-NNNN uninstall test.pixeldust.fixture
```

## Selection regression checks

The fixture also adds 36 entries to exercise scrolling. Start with version 1. Swipe far enough to hide the original selection, then wait for the grid to settle. The outline should be on a visible tile. Transfer focus twice, open and close Settings, then restart Pixeldust. Check the same tile and scroll offset survive each step.

Select Aardvark, put Pixeldust in the background, and update to version 2. Aardvark becomes Zebra at the opposite end of the grid. Check the new title is still selected and in view. Badge keeps its name and changes from a camera to a compass.

Open a fixture entry’s details, background the launcher, uninstall the fixture and return. Confirm must never open the first unrelated app. In Favorites, confirming twice on an unavailable entry should preserve its star. Check Retry after reinstalling. Remove the fixture after the checks.

## M2 upgrade and collections

1. On M1, star an installed app, mark it as Game, and keep an unavailable favorite on the other pane. Record both positions in Independent mode. Install M2 in place, reopen and cold start. Compare the selections, roles and stars.
2. In Details, add one game to two manual collections. Change and undo its role, including on the Games tab. Press confirm after Undo and check the focused action remains valid.
3. Save a partial title search with a role filter as a smart collection. Swap screens, disconnect the companion, and restart. Check the query and result. Hide the title and restore it from Manage hidden.
4. Open an app twice. Verify one recent tile. Disable history and clear it. A later handoff should leave recent items empty.

## Five tabs and sample library

Use a disposable emulator with an empty library. The generator creates text markers in a new directory and refuses to reuse one. The markers exercise indexing only. They contain no games, artwork or save data.

```sh
sample=$(mktemp -d)
python3 tooling/sample-library.py "$sample/PixelSamples"
adb -s emulator-NNNN push "$sample/PixelSamples" /sdcard/Documents/
```

1. On the preceding build record Apps and Favorites selections. Upgrade in place. Check selection and stars. Starting at Apps, R1 should visit Games, Systems, Collections, Favorites and Apps. L1 should reverse the sequence. Start a menu and confirm both buttons leave it open.
2. Open Settings → Game folders → Add folder. Choose PixelSamples, preview and import. Expect 52 titles across seven systems, one unsupported note, and one unavailable title (Lost Track). Blue Horizon should appear once, with its playlist and both track sets.
3. Favorite only the GBA copy of Afterglow. Add both copies to a manual collection using Details → Collections. Check one star, two distinct entries, and a count of two. Remove a member and check the count updates. Use Collections → + New to create an empty collection and check its instructions.
4. Open Systems → Disc and return. Search Games for Rally. Expect four results. Save as a smart collection and search within it for Drift. Reset the search, show results and check all four return. Back should restore the selected card. Press L1 or R1 inside a card and check navigation starts from its parent tab.
5. From Weekend choose the SFC copy of Afterglow. With the alpha test receiver below, use Open once and verify `PIXELDUST-SFC-01`. Back should return to that copy. The GBA copy should instead show `PIXELDUST-GBA-01`.
6. Assign a safe app the System role. Check its icon and action in Systems. Choose a catalog, verify Browse opens that platform, and check Details still offers Open app. Undo the role change.
7. Scroll Games to a later row and switch away and back. Restart with different views on each pane. Check both selections, filters and scroll. Repeat with the companion disconnected. Verify all five tab names and Settings on the compact display, including Collections. Restore the original emulator state and revoke the test folder grant when done.

## M2 file routing

Use a disposable emulator with dedicated empty test folders. Run `make runner-fixture` and install the two generated receivers on the selected AVD. These receivers display the test marker and never emulate a game.

```sh
adb -s emulator-NNNN install build/runner-fixture/alpha.apk
adb -s emulator-NNNN install build/runner-fixture/beta.apk
adb -s emulator-NNNN shell 'mkdir -p /sdcard/Documents/PixeldustM2A /sdcard/Documents/PixeldustM2B'
adb -s emulator-NNNN shell 'echo PIXELDUST-A > /sdcard/Documents/PixeldustM2A/Moon.gba'
adb -s emulator-NNNN shell 'echo PIXELDUST-B > /sdcard/Documents/PixeldustM2B/Moon.gba'
```

1. Add A through the picker. Discard its preview, verify nothing was imported, then add and accept both folders. Check each Moon shows its source. Group the two copies, check both remain selectable and split them again.
2. Set alpha as the system default, then set beta on B. Confirm each receiver shows its own marker before and after restart. Open A once with beta and verify that the next launch uses alpha again.
3. Remove beta. B should offer repair without starting alpha. Reinstall beta and retry. Request a companion launch with one screen and check for display repair.
4. Disconnect B, restart and verify A still opens. Regrant B, verify one known file and zero new files, then open it again. Also move a test file out of its folder, rescan, restore it and rescan. Keep one copy and its original choice.
5. Check a playlist with a CUE and referenced track, a missing track, an unsupported document, overlapping folders and cancellation. Never send an unrelated document to a receiver.
6. On an authorized Thor, repeat checks using dedicated test data. Exercise removable storage loss during scanning with the owner. Verify a supported emulator with a permitted playable title before reporting gameplay or core support. Keep actual library data and device captures out of commits.

## M2 review regressions

- During a cold start, cached items must stay out of the grid until the installed app scan completes. Restore a linked selection with an unrelated favorite and verify no false Retry appears.
- Use two folders with the same name and equal filenames. Preview each scan explicitly. Check that the labels stay distinct after restart. Remove access to one while its Details page is open in an available-only view. Confirm must never open the other copy.
- Edit an accepted playlist to reference a new disc while leaving the old one in place. Check Play requests a rescan without dispatching the obsolete tracks. An incomplete GDI must not be playable.
- Give an app an additional System role and select a catalog. Verify Browse, Open app and Choose copy remain reachable after grouping. Check Manage hidden can restore an excluded item.
- Clear recent items and restart. Keep the labels of unavailable Favorites and manual collection entries. Check unrelated recent names were removed.

## Emulator profiles

Use the disposable receivers and a synthetic GBA file from the previous section. Check both single and dual displays. Keep Home unchanged.

1. Before importing a profile, launch the GBA file with generic alpha. Confirm its marker and **View**. Return to the same selection.
2. Push `build/runner-fixture/alpha.json` and `beta.json` to the emulator's Documents directory. Import each through **Settings → Emulators**. Check cancel, duplicate rejection and restart persistence. The two test receivers should be detected. Remove and reinstall one while the list is visible.
3. Try **Sample alpha → Open once**. Verify the marker and **MainUriExtra**. Remember it for that copy. For **Sample beta**, choose **mgba** and expect **RetroArch mgba**. The fixture checks the game path shape and core argument without reading the raw path.
4. Change the system default. Check that the copy override survives and another game with a different system gets no sample profile suggestions. Remove the chosen receiver and try the saved copy. Verify a repair prompt and no automatic substitution. Reinstall, retry and remove the custom profile. Verify the stale choice needs attention.
5. With alpha's profile removed, use **Add custom emulator** on the GBA file and choose Runner alpha. Try the VIEW URI argument `bootPath`, then the path argument `ROM_PATH`, removing the profile between attempts. Expect **UriExtra** with the correct marker and **PathExtra** respectively.
6. Restore the original grants, preferences and display configuration. Remove the temporary receivers, JSON and synthetic game files. A receiver test only verifies intent delivery. Repeat with an approved game and emulator on the Thor before claiming actual playback.

### Profile review regressions

- On the dedicated AVD, leave Android’s picker open while importing `alpha.json`. Have Android reclaim the stopped launcher process using `adb -s emulator-NNNN shell am kill io.github.bdrangova.pixeldust.dev`. Verify the PID changes when you select the file. The profile should reach **Review profile** and wait for confirmation.
- Keep Sample alpha details open while uninstalling and reinstalling its test receiver. Its status should change in place without moving the selected row. Repeat on the import preview and verify its status changes while the chosen action stays selected. A removal confirmation should stay open.
- After importing Sample alpha, select a GBA file. Both **Sample alpha** and **Runner alpha · Android file handler** should be available. Verify the same exact activity on the confirmation page. Try each with **Open once**. Expect the same marker with **MainUriExtra** and **View** respectively.

## GameNative Steam links

The [GameNative 1.4.2 manifest](https://github.com/utkarshdalal/GameNative/blob/v1.4.2/app/src/main/AndroidManifest.xml) separates the app icon alias from the launch activity. The [request parser](https://github.com/utkarshdalal/GameNative/blob/v1.4.2/app/src/main/java/app/gamenative/utils/IntentLaunchManager.kt#L35-L106) accepts the action `app.gamenative.LAUNCH_GAME`, integer `app_id` and string `game_source` set to `STEAM`. Pixeldust checks the active client and saved signer on each request. It sends no account data, file grants or container overrides.

### Emulator

1. Run `make run` with the named AVD and no GameNative installed. Check **Settings → GameNative** for setup guidance on one and two displays. Other games should remain accessible.
2. Run `make gamenative-fixture`. The two APKs target disposable package names. Before installing, verify the AVD name and confirm both package queries below return no paths. If either package already exists, use a fresh AVD.

```sh
serial=emulator-NNNN
adb -s "$serial" emu avd name
adb -s "$serial" shell pm path io.github.bdrangova.pixeldust.gncheck
adb -s "$serial" shell pm path test.pixeldust.pc
```

3. Install both APKs and open **Pixeldust PC Test**. Keep the existing Home app.

```sh
adb -s "$serial" install build/gamenative-fixture/launcher.apk
adb -s "$serial" install build/gamenative-fixture/receiver.apk
activity=io.github.bdrangova.pixeldust.gncheck/io.github.bdrangova.pixeldust.MainActivity
adb -s "$serial" shell am start -n "$activity"
```

4. In **Systems → GameNative**, link Sky Harbor with ID 123456 and choose **Save link**. Check **Games**, star it and launch from **Favorites**. Expect **Cold · STEAM 123456 · Request 1**. The receiver checks the payload and never starts a game.
5. Bring the test launcher forward again with the same `am start` command, keeping the receiver task alive. Save Moon Lake with ID 654321. Launch it and expect **Warm · STEAM 654321 · Request 2**. Return and verify the selection after a launcher restart. **Settings → GameNative → Open GameNative** should show **Client only**.
6. Uninstall only `test.pixeldust.pc` from that AVD. Try opening a linked title, then choose **Repair Steam link**. Reinstall the receiver with the menu open. Check that the warning clears and focus stays on **Rename link** while **Test launch** appears. Launch again and check the ID. Repeat with both display layouts.
7. Remove the two disposable apps created above with `adb -s "$serial" uninstall test.pixeldust.pc` and `adb -s "$serial" uninstall io.github.bdrangova.pixeldust.gncheck`. Confirm both paths are gone and restore the original display configuration.

### Thor

With owner approval, upgrade Dev in place. Record the Android and client versions, check that GameHub can coexist and verify a Steam title already set up in GameNative. Confirm the ID for the installed edition. From Favorites, check the actual title screen once with GameNative closed and once with it running at its library. Return after each launch, then restart Pixeldust and check the selection. Stop for the owner at login, sync, save or setup prompts. Never terminate an active game to manufacture a cold start. Record a client screen, a request delivery and a playable title as distinct outcomes.

### GameNative review regressions

- Favorite the disposable client, give it the System role and link a game. Remove the receiver. Expect one GameNative catalog in Systems. Keep the missing client favorite separate. Repeat with a different launcher alias.
- In the game’s Details, focus **Repair Steam link**. Reinstall the original receiver. Confirm must now open **Manage Steam link** without launching. Repeat with focus on the linked companion.
- Start linking under the original receiver, then replace it with an isolated receiver signed by another test key. Verify the publisher warning defaults to **Cancel**, including after an invalid ID and retry. Existing links must require individual review.
- Save a smart collection filtered to GameNative and a title. Rename the game so the collection has no matches. Expect collection navigation without **+ Link**. The GameNative system must still offer **+ Link**.
- With the receiver absent, filter **Games → Search → Availability** to **Unavailable**. Focus **Repair Steam link** in Details and reinstall the receiver. The game leaves the filter. Confirm should return to the library without offering Retry or launching anything. Repeat on the linked companion.
- Group the Steam link under an Android game. With the receiver absent, filter **Games** to **GameNative** and **Unavailable**. Check that Details describes the unavailable copy without suggesting you reinstall the Android game. Reinstall the receiver while **Choose copy** has focus. Confirm must return to the library without starting the Android game or the receiver.
- Repeat with **Choose copy** already open. Focus the missing Steam copy, then reinstall. The stale chooser must close. Confirm returns to the library without starting either title, even when the group still matches an unfiltered view.

### Stock GameHub client fallback

1. On each emulator layout, check **Settings → GameHub** before installing a client. Use the isolated PC Test steps above. Before cleanup, run `adb -s "$serial" install build/gamenative-fixture/hub.apk` on that same AVD.
2. Keep one title on GameNative. Link another in **Systems → GameHub**, star it and choose **Open GameHub**. Expect **Client only** on the Hub test receiver. Check Recently opened for the client and verify the title gained no history.
3. Restart the launcher and check both choices. Switch an existing link via **Manage Steam link**, save and check Favorites and collection membership. Remove only `test.pixeldust.hub` and check that a Hub link offers repair without opening the other client. Finish the PC Test cleanup above.
4. After both layouts pass, test the stock app with permission on the Thor. Record client version, cold and warm opens, Home return and restart. Leave existing links untouched. Stop at account, update or sync prompts. Track real title launch separately.

### GameHub review regressions

- Favorite both the Hub receiver and a shortcut assigned to it. In Favorites, select the shortcut and choose **Details → Manage Steam link → Open GameHub**. On return the shortcut should stay selected. Check the same behavior after Retry. If the shortcut changed before retrying, reselect it first.
- With only one Steam link, switch clients, restart Pixeldust PC Test and replace the original disposable receiver with one signed by a different test key. Switch back. Expect the publisher warning with **Cancel** focused. Repeat in the other direction. Never replace a real client.
- Group another available copy under a Hub shortcut and uninstall the Hub test receiver. Both the grid and Details should offer **Choose copy**. Check that the chooser lists copies without launching one automatically.

## Artwork recovery

Run `make art-fixture` and install the isolated Art Test APK only on your test device. Use dummy input only. These checks do not require a provider account.

- Choose a local image for one entry. While Android Files is foreground, use Android's background process kill on the test package (not force-stop), confirm the process exited, then select an image. Preview and save should still target the original entry.
- Assign two other apps the Game role and enter the dummy key `review`. Fill missing artwork. The first title has three invalid images. The second has a malformed address, a broken image and then a teal square. Expect one skip and one save.
- The fixture delays cache sizing by one second. After a cold start, open Artwork settings and press Back while loading. Check that the prior page stays visible. Reopening after a completed measurement should reuse it until a change.
- Confirm Clear cache and press Back during the two-second fixture delay. There is no Cancel action after confirmation. The downloaded image should disappear without restarting. Local and pinned art should remain.
- Remove the test app and sample files. Repeat on one and two displays before a physical pass.
- With an unrelated app selected, open Settings → Artwork → Fill missing artwork and review a game. Both Back and **Back to missing artwork** should restore the list with that game focused. Save an image, then return and confirm that game drops out. After the last save, expect Artwork settings with no missing games.

## Personalization

- Record the current selection, favorites, roles and launch choices. Preview a different palette, density and wallpaper on one screen. Press Start in the editor and again in preview. Confirm the draft survives and only Save shows the confirm button. Tap a game during preview. Verify nothing launches. Back out twice and check the original layout.
- Save, cold restart and undo. Confirm the original selections and library settings survive both changes.
- In dual mode set a global background, then a different Main background. Switch between Linked and Independent and swap panes. Physical wallpaper targets should stay on their displays.
- Check game, system, section and global precedence. Test Plain, Inherit and a local image after its source is removed. Keep Settings reachable via touch and Start.
- In a disposable library, group a GameNative copy under an Android game. Open the group through Systems → GameNative. The editor should target GameNative and the game override should still use the group ID.
- Import a local wallpaper and recreate the activity in the editor and again in preview. Check the draft, scope and image. Replace and discard the image and check private wallpaper file counts before restarting. An image needed for Undo must survive.
- With a harmless sample selected, confirm preview by controller while tapping Save. A late Save tap must never invoke the selected entry.

### Grid and navigation

- On both emulator layouts, then on Thor, test the top, right, bottom and left edges. Move from an outer tile into navigation and back. Reach Settings by controller and touch. Check an empty section, the shorter final row, and linked details.
- Move and rename a section, hide the active one and preview. Cancel and check the original selection. Save and restart. Check the visible order with L1 and R1, including wraparound. Confirm the final visible tab cannot be hidden. Undo and check names, visibility and ordering.
- Use two columns and enough apps for multiple pages. Cross a page boundary with the D-pad, tap a page arrow, open Details and go back. Verify the selected item, page and linked details agree. Compare Paged with Automatic on a short list and check touch scrolling in Continuous.
- Compare wide and portrait art at Fit and Crop. Try top, bottom and hidden captions, all alignments, spacing and automatic width. Check each pane in Independent mode, including the narrower pane with side navigation.
- With two columns, 84 dp artwork height and 4 dp spacing, page forward and back over short and wrapping titles. Check that the page count stays fixed and adjacent pages never skip entries. Repeat with Automatic.
- Hide Systems and browse linked games from Settings. Check the visible parent and the Link action after restart. Go back and cycle sections in both directions. With Collections hidden, save a smart collection and check its contents. With Games hidden, import a test folder and verify that Back returns to a visible tab.
- Rename Apps to Tools. Check the wallpaper scope in the draft and the Search heading after saving. A previously saved section wallpaper should still apply.

### Visual style and system images

- On a populated grid, choose a wallpaper, Mono, Square focus, Wide spacing, Panel header, Glass panels, Pixel frame and Pill buttons. Preview, return to editing and try Serif, Bold focus, Console and Keycap. Check contrast and focus on a selected tab, a tile and linked actions. Touch the frame and confirm no action fires.
- Hide selection details and button hints. Save and cold restart. Check the footer and linked subtitle are hidden while the title and actions remain identifiable. Open Details by controller, then Settings via Start and via the navigation bar. Check built-in controls and undo after restart.
- Choose Search and then Settings as the touch shortcut. Each should open the named screen on the correct pane. Verify preview blocks those touches. Repeat with independent screens and a narrow side rail.
- In a disposable library, choose a local image for one system. Check the system card and linked icon after removing the source and restarting. Confirm games and a smart collection with the same system filter retain their artwork. Try Use default, Undo and discard. Verify only unreferenced private copies are removed.
- With Search or Settings selected, confirm the preview reports the shortcut and both visibility choices. Save, then open a directory’s Details by touch without browsing. Check this on one screen and on the narrower independent grid.
- On a disposable system card, pin a local cover, then save a different system image. Check that the pin stays visible on both screens. Unpin to reveal the system image. Verify Artwork explains how to restore the underlying cover and prevents hidden edits. Choose Use default in System image and save to reveal the original local cover.

## Backup and restore

Use a disposable library on both emulator layouts before testing on the Thor. Keep the owner’s real data out of test exports. Exercise both history choices and inspect the reconnect list. Export a favorite, a group, an emulator mapping and a theme image. Choose a different favorite and palette. Confirm Review changes distinguishes equal counts. Cancel once, then confirm and cold restart. Reconnect a synthetic folder and rescan it. Try a truncated copy and an unsupported version. Check both the original file and saved state after rejection.

Build the instrumentation APK with `make theme-probe`. Install the matching debug and test APKs on the selected emulator. Set `SERIAL` to that emulator and run the following in Bash. The probes use separate preference files and private test directories.

```bash
set -eu
pkg=io.github.bdrangova.pixeldust.dev
probe() {
    adb -s "${SERIAL:?}" shell am force-stop "$pkg"
    adb -s "$SERIAL" shell am instrument -w \
        -e class "io.github.bdrangova.pixeldust.backup.$1" -e phase "$2" \
        "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | grep -F 'OK (1 test)'
}
probe BackupProbe storage
probe RestartProbe stage
probe RestartProbe publish
probe RestartProbe verify
```

The storage probe checks exclusions, history, mappings and consecutive restores. Stage prepares a replacement without activating it. Publish checks the old state in a new process and switches banks. Verify checks the new state in another process and removes the test data. After an interrupted test run `probe RestartProbe clean` before uninstalling the test APK.

### Backup regression checks

- With a wallpaper staged on the restore screen, press Start or S. Confirm the preview stays open. Cancel, then check that the temporary copy is gone.
- Restore a backup with a different recording preference. Check **Review changes → Remember opened items** and keep local opened titles. After restart, verify that the recording preference changed and the old list is intact.
- Use a joined emoji in a personal tab name. Verify it survives export and restore. Imported public theme ZIPs retain their own label rules.
- The storage probe also exercises declined history titles, disconnected folder rules, pinned system and collection cards, duplicate cover names and a damaged private image. The damaged image should stop export before the app opens its output stream.

## Home and focus timing

Run on the dedicated single and dual AVDs first. Use a fresh **Pixeldust Home Test** install. This debug-derived variant has its own data and no internet permission. It creates 1,000 offline Game Boy records in its private index on first launch. Leave the first tile selected. Never use this probe as the default Home during the timing loop.

```sh
make home-probe
adb -s "$SERIAL" install apps/launcher/app/build/outputs/apk/homeProbe/app-homeProbe.apk
adb -s "$SERIAL" shell am start -W -n io.github.bdrangova.pixeldust.homeprobe/io.github.bdrangova.pixeldust.MainActivity
# Wait for Orbit probe-0000 and confirm the focus outline.
python3 tooling/home_probe.py "$SERIAL"
adb -s "$SERIAL" uninstall io.github.bdrangova.pixeldust.homeprobe
```

Record the APK SHA-256, OS, hardware, displays and every sample. The runner force-stops only the probe and requires 20 cold process starts. Every other run repeats the production indexer on synthetic documents in a background thread. This stresses CPU and allocation without measuring storage or provider speed. Both frame callbacks must observe the expected scan state. Every launch has a fresh identifier so a reused process ID cannot supply an old result. Before each arrow key the runner checks that Home Test has focus on display 0. If another window takes focus, the runner stops. A missing sample invalidates the run. Investigate it before repeating the entire series.

- Cold measures Android process start to the committed frame with the first selected game after catalog discovery. Target at most 2,000 ms. Count every miss.
- Focus measures the injected Right event timestamp to the committed frame selecting the second game. Compare the 19th sorted value out of 20 to 100 ms. Report the maximum and individual misses too.
- Frame submission approximates visible response. It excludes panel latency. Confirm the ring visually and check the linked pane follows. These explicit LAUNCHER starts exclude time before process creation. They cannot establish boot time, default Home routing or release performance.

### Hardware recovery

With owner approval, record the original Home component and confirm access to Android Settings before changing defaults. Use Dev for the following checks, separately from the timing loop.

1. Open a title and return. Confirm selection and Settings access. Use Choose Home app to select Dev temporarily.
2. Press Home repeatedly from another app and from Pixeldust. Check for one launcher task, responsive focus, linked details and a working Settings route.
3. Check sleep and wake, process recovery and a real cold boot through unlock. Include a disconnected start. Confirm library and selection survive. Record any unlock, network or firmware limitations.
4. Restore the original Home via Android settings and verify the resolved component and Home key. Remove the isolated test install. Record any outstanding checks individually.

### Regression check for two launcher tasks

Use a disposable emulator library with two unstarred entries and an owner-approved temporary Home switch. Record the original Home first.

1. Select the second entry in ordinary Dev, then choose Dev as Home. In Home, move to the first entry and favorite it.
2. Open Android Settings, press Home, then repeat Home four times. Open Recents. If the Home picker thumbnail remains, open it and back out. The earlier Dev session must never resume with the second selection.
3. Return Home and favorite the second entry. Both entries must remain in Favorites after reboot. Verify both displays when available. Remove the two test favorites and restore the original Home.
