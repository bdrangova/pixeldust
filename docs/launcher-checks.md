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
