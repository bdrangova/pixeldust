#!/usr/bin/env bash
set -euo pipefail
adb="${ANDROID_HOME:?Set ANDROID_HOME}/platform-tools/adb"
target=
while read -r serial state _; do
    [[ "$serial" =~ ^emulator-[0-9]+$ && "$state" == device ]] || continue
    name=$("$adb" -s "$serial" emu avd name | tr -d '\r' | head -n 1)
    if [[ "$name" == Pixeldust_API_33 ]]; then
        if [[ -n "$target" ]]; then echo "Multiple Pixeldust emulators found" >&2; exit 1; fi
        target=$serial
    fi
done < <("$adb" devices)
if [[ -z "$target" ]]; then echo "Start the Pixeldust emulator first." >&2; exit 1; fi
if [[ "$("$adb" -s "$target" shell getprop sys.boot_completed | tr -d '\r')" != 1 ]]; then
    echo "Wait for the emulator to finish booting." >&2
    exit 1
fi
echo "Installing the development build on $target"
"$adb" -s "$target" install -r apps/launcher/app/build/outputs/apk/debug/app-debug.apk
"$adb" -s "$target" shell am start -W -n io.github.bdrangova.pixeldust.dev/io.github.bdrangova.pixeldust.MainActivity
