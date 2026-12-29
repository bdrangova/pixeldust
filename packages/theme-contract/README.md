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

## V1 limits

Use [limits.json](limits.json) for Studio export checks. The Android unit suite compares the same values with the importer. These limits are inclusive.

| Check | Maximum |
| --- | ---: |
| ZIP including container overhead | 16 MiB |
| Sum of uncompressed entries including the manifest | 24 MiB |
| UTF-8 manifest | 32 KiB |
| Each PNG file | 8 MiB |
| Distinct PNG paths | 8 |
| Either source dimension | 8,192 px |
| Source area per image | 24,000,000 px |
| Combined decoded cost | 32 MiB |

Use still PNGs under `assets/`, with 1–48 ASCII letters, digits, underscores or hyphens before `.png`. Omit directory records. Count a reused path once. Identical images under different paths count separately.

For decoded cost, read the source dimensions and bit depth from each PNG header. If the longest side exceeds 1920, compute each scaled dimension as `Math.max(1, Math.floor(side * 1920 / longest))`. Multiply before dividing. Precomputing the scale factor can round a 2148 px square down to 1919 px instead of 1920. Multiply the resulting area by eight bytes for 16-bit PNGs or four bytes otherwise, then sum across paths. This portable estimate excludes temporary decoder buffers, screen copies and other app memory. Pixeldust validates one bitmap at a time and releases it before staging the next.

Two 1920 × 1080 and 1240 × 1080 8-bit backgrounds together cost 13,651,200 bytes. A highly compressible image can still exceed the decoded limit.

## Reproduce the measurements

For Studio alone, run `python3 packages/theme-contract/boundaries.py /tmp/theme-boundaries`. Each entry in the generated `cases.json` identifies a ZIP by stem and gives its expected outcome, archive bytes, expanded bytes and image count. Use a separate directory from the sample themes.

For Android, run `make theme-probe` from the repository root. Gradle uses Python 3 to generate the same fixtures under the app build directory and packages them in the instrumentation APK only. After starting a single or dual emulator, replace SERIAL with its explicit identifier.

```sh
make run
adb -s SERIAL install -r apps/launcher/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
start=$(adb -s SERIAL shell date +%s.000 | tr -d '\r')
adb -s SERIAL shell am instrument -w -e class io.github.bdrangova.pixeldust.personalization.ThemeProbe io.github.bdrangova.pixeldust.dev.test/androidx.test.runner.AndroidJUnitRunner
adb -s SERIAL logcat -T "$start" -d ThemeProbe:I '*:S' > /tmp/theme-probe.log
python3 packages/theme-contract/report.py apps/launcher/app/build/themeCases/cases.json < /tmp/theme-probe.log
adb -s SERIAL uninstall io.github.bdrangova.pixeldust.dev.test
```

Use only the current run's 57 sample rows and final completion marker. For accepted cases discard run 0 and report the median of runs 1–3. Each rejected input runs once. Times in microseconds cover reading from test assets, ZIP checks, decoding, recycling and writing temporary files. The decodeUs field isolates bitmap decoding. Times exclude the Android file picker, preview and cleanup. The total and largest allocations are bitmap bytes, measured before recycling. The probe runs without an Activity. Check preview and rejection separately through the picker on each layout.

The archive, image and expanded cases use padding to isolate byte limits. The uncompressed case stores the same pixels as the display pair without PNG or ZIP compression. The pixel pair uses 6000 × 4000 and one extra row. The decoded pair adds one 1 × 1 image beyond 32 MiB. The scaled pair repeats that boundary with two 2148 px squares and a 1024 × 992 wallpaper. The panorama stress case decodes six 8192 × 2929 PNGs. Synthetic results describe this workload only.

## Emulator and AYN Thor measurements

Android 13 ARM64 on a 3072 MiB emulator and a physical AYN Thor. Both used the debug build on d191137 with M4-03 changes (APK SHA-256 prefix `3d46ac82`, test APK `af921bb1`). All 12 valid and nine over-limit cases produced the expected result on the single and dual emulator layouts and on the dual-screen Thor. The table shows warm median import times without UI rendering.

| Fixture | ZIP bytes | Expanded bytes | Sum of bitmap bytes | AVD single ms | AVD dual ms | Thor ms |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Display pair | 5,628 | 17,918 | 13,651,200 | 7.66 | 7.29 | 11.55 |
| Same pixels uncompressed | 10,241,945 | 10,241,627 | 13,651,200 | 22.06 | 18.32 | 28.30 |
| Six panoramas | 39,557 | 482,538 | 31,610,880 | 221.52 | 240.84 | 335.85 |
| Decoded limit | 17,303 | 55,737 | 33,554,432 | 23.33 | 16.80 | 27.27 |
| Scaled decoded limit | 10,780 | 48,888 | 33,554,432 | 40.84 | 34.52 | 62.42 |
| Padded archive limit | 16,777,216 | 16,776,898 | 13,651,200 | 1,837.33 | 1,741.40 | 4,205.28 |
| Padded expanded limit | 25,527 | 25,165,824 | 3,072 | 2,576.49 | 2,598.34 | 6,191.70 |

The 32 MiB budget accommodates two 1920 × 1920 8-bit backgrounds (28.125 MiB). At the exact limit the largest single bitmap measured 7,864,320 bytes in the unscaled case and 14,745,600 bytes in the scaled case. The Thor rejected one additional pixel in both cases. The expanded package one byte over the limit was rejected in 0.42 ms before any bitmap allocation.

Large ancillary PNG chunks can make an otherwise valid theme slow to import. On the Thor, the padded expanded case spent 6,051.59 ms in the decoder. The 10 MB uncompressed display pair took 28.30 ms to import. Keep the byte and decoded limits separate and omit unnecessary PNG metadata from Studio exports.
