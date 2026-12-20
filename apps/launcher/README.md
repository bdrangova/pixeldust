# Pixeldust for Android

Start with the [repository setup](../../README.md) and [launcher checks](../../docs/launcher-checks.md). The launcher is a single Android application module. Its development variant is installed as Pixeldust Dev.

## Source layout

[MainActivity](app/src/main/java/io/github/bdrangova/pixeldust/MainActivity.kt) owns Android lifecycle events, display windows and platform actions. Both windows use the same session.

| Package | Responsibility |
| --- | --- |
| [library](app/src/main/java/io/github/bdrangova/pixeldust/library) | Discover Android launcher activities, preserve component and publisher identity, cache icons and manage favorites and roles |
| [navigation](app/src/main/java/io/github/bdrangova/pixeldust/navigation) | Route input, coordinate the session and track each pane’s selection, scroll and active actions |
| [launch](app/src/main/java/io/github/bdrangova/pixeldust/launch) | Recheck the requested activity and publisher, and limit launch requests to one at a time |
| [storage](app/src/main/java/io/github/bdrangova/pixeldust/storage) | Implement the library and session storage interfaces using Android preferences |
| [ui](app/src/main/java/io/github/bdrangova/pixeldust/ui) | Render the Compose header, app grid, actions, icons and palettes |

The [JVM tests](app/src/test/java/io/github/bdrangova/pixeldust) mirror the packages they exercise. Use the in-memory store in SessionTest to reproduce interactions across panes, refreshes and launches without a device.

## Behavior to preserve

- The cursor belongs to the logical pane. Swapping the windows keeps both cursors. Transferring focus changes who receives input.
- A title or icon update can move an app within the grid. Launches and favorites follow the signed Android component.
- The session reserves a launch before writing the return selection. Rejected requests release it for retry. A return from another app does not establish that a specific game was played.
- Android owns Home selection. Pixeldust temporarily offers its Home component only when the owner opens the picker after a successful handoff. Cancelling leaves the current Home in place.
