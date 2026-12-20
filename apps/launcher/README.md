# Pixeldust for Android

Start with the [repository setup](../../README.md) and [launcher checks](../../docs/launcher-checks.md). The launcher is a single Android application module. Its development variant is installed as Pixeldust Dev.

## Source layout

[MainActivity](app/src/main/java/io/github/bdrangova/pixeldust/MainActivity.kt) owns Android lifecycle events, display windows and platform actions. Both windows use the same session.

| Package | Responsibility |
| --- | --- |
| [library](app/src/main/java/io/github/bdrangova/pixeldust/library) | Discover Android launcher activities, preserve component and publisher identity, cache icons, group copies and filter library views |
| [navigation](app/src/main/java/io/github/bdrangova/pixeldust/navigation) | Route input, coordinate the session and track each pane’s selection, scroll and active actions |
| [launch](app/src/main/java/io/github/bdrangova/pixeldust/launch) | Recheck the requested activity and publisher, and resolve per-copy and system choices, validate documents and limit launch requests to one at a time |
| [sources](app/src/main/java/io/github/bdrangova/pixeldust/sources) | Read approved document trees, preview systems and reconcile complete scans by source |
| [storage](app/src/main/java/io/github/bdrangova/pixeldust/storage) | Implement the library and session storage interfaces with separate Android preferences for the folder index and user choices |
| [ui](app/src/main/java/io/github/bdrangova/pixeldust/ui) | Render the Compose header, app grid, actions, icons and palettes |

The [JVM tests](app/src/test/java/io/github/bdrangova/pixeldust) mirror the packages they exercise. Use the in-memory store in SessionTest to reproduce interactions across panes, refreshes and launches without a device.

## Behavior to preserve

- The cursor belongs to the logical pane. Swapping the windows keeps both cursors. Transferring focus changes who receives input.
- A title or icon update can move an app within the grid. Launches and favorites follow the signed Android component.
- The session reserves a launch before writing the return selection. Rejected requests release it for retry. A return from another app does not establish that a specific game was played.
- Android owns Home selection. Pixeldust temporarily offers its Home component only when the owner opens the picker after a successful handoff. Cancelling leaves the current Home in place.

## Identity and access

The Android activity and signing identity remain the keys for M1 entries. Imported copies use the document provider authority and document ID. A title group references its members without changing their IDs. Recent entries remember which copy was opened. A folder scan cannot remove a saved choice.

Folder access uses the Android system picker. An accepted preview persists only the read permission. A file handoff targets one signed activity and includes read access to the selected document and its enumerated companion tracks. The scanner recognizes relative M3U, CUE and GDI references. Unsupported or incomplete sets must be checked before use.

The catalog and saved views use Kotlin serialization with the Kotlin serialization compiler plugin 2.3.10 and kotlinx-serialization-json 1.10.0 (Apache 2.0). The storage format is a development format. Measure import and startup on large libraries before treating it as stable.

## Tab navigation

The five tabs share the same order for controller and touch input. Each logical pane stores a cursor with per-tab filters and positions. The internal Library section represents a nested result grid. Its parent controls Back and the starting point for L1/R1. The base view keeps a system or collection in scope when a search is reset. Older M2 installs read the original cursor keys until the new cursor is saved.

Directory cards are derived from visible titles. They are never sent to Android or saved as favorites. The Systems tab also includes signed app entries with the System role. These retain their configured launch or browse action.
