# Launcher verification

Run `make check` at the repository root. Start the dedicated Android 13 AVD with `make dual` and install with `make run`. The app requests no optional permissions. Keep a second terminal open and use the exact emulator serial printed by Make. The physical Thor is a separate manual test.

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
