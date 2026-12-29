# Pixeldust theme v1

A portable theme is a ZIP containing a UTF-8 `theme.json` at its root and exactly the PNGs referenced by that manifest. Use [Paper](examples/minimal.json) for a minimal starting point and [Twilight](examples/rich.json) for a two-screen example. The separate display examples are emulator canvases. Fit the actual displays at runtime.

Generate sample ZIPs outside the checkout with `python3 packages/theme-contract/fixtures.py /tmp/pixeldust-themes`. Import them in Settings → Personalize → Import theme. Paper uses Frost. Twilight uses Night, four columns, bottom navigation, the Search shortcut, a gradient PNG and a separate companion background. It should announce the static fallback for motion and audio. Every file beginning with `bad-` should leave the current look and Undo unchanged.

## Manifest

- Provide integer `version` 1, nonblank `name` and `author` of up to 40 characters each, positive integer `revision`, and a `look` object.
- Optional arrays `required` and `optional` list capability identifiers. Supported identifiers are `grid`, `style` and `wallpapers`. An unsupported required feature blocks preview. Optional features must include a usable v1 fallback in the look. Unknown fields are rejected even for optional features.
- The first choice below is the default unless specified. Names are case sensitive. Omit unused properties. Do not include library identifiers, private filenames, code, URLs as assets, or launch targets.

| Look property | Allowed values |
| --- | --- |
| palette | System, Night, Frost |
| density | Standard, Compact, Spacious |
| walls | Map from screen and scope to Plain, Aurora, Sunset or an asset path |
| layout | Grid and navigation settings below |
| styling | Visual settings below |

Use a screen of Both, Main or Companion and a scope of global or tab followed by a section, for example `Both:global` or `Companion:tab:Apps`. A section takes precedence over global. Within a scope, a specific screen wins over Both. Local game and system overrides stay on the device.

**layout** supports edge (Top, Right, Bottom, Left), paging (Continuous, Automatic, Paged), columns (0 for auto or 2–8), width (0, 96, 128, 160, 192), height (0, 48, 64, 84, 112, 144), gap (4, 0, 8, 12, 16), shape (Square, Portrait, Landscape), crop (false), caption (Bottom, Top, Off) and align (Center, Start, End). Dimensions use dp. The order array must contain Games, Systems, Collections, Favorites and Apps exactly once. The hidden array must leave a visible section. The labels map accepts section names and nonblank labels of up to 20 characters.

**styling** supports font (System, Serif, Mono), focus (Standard, Bold, Square), spacing (Normal, Tight, Wide), header (Standard, Minimal, Panel), panels (Standard, Solid, Glass), frame (None, Console, Pixel), buttons (Standard, Keycap, Pill), shortcut (Details, Search, Settings), details (true) and hints (true). The launcher owns action labels and behavior.

## Provisional development limits

Use up to eight still PNGs under `assets/`, with 1–48 ASCII letters, digits, underscores or hyphens before `.png`. Omit directory records. The importer checks a 16 MiB archive limit, 24 MiB total expanded data, 32 KiB manifest and 8 MiB per image. Each image must decode within 24 million pixels and 8192 pixels per side. M4-03 will measure final budgets.
