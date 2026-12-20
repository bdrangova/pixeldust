#!/usr/bin/env bash
set -euo pipefail
name=Pixeldust_API_33
sdk=${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}
avds=${ANDROID_AVD_HOME:-${ANDROID_USER_HOME:-$HOME/.android}/avd}
case "${1:-}" in
  create)
    if [[ -e "$avds/$name.ini" || -e "$avds/$name.avd" ]]; then
      echo "$name already exists. Leaving it unchanged." >&2
      exit 1
    fi
    case "$(uname -m)" in
      arm64|aarch64) abi=arm64-v8a ;;
      x86_64) abi=x86_64 ;;
      *) echo "Unsupported CPU" >&2; exit 1 ;;
    esac
    echo no | "$sdk/cmdline-tools/latest/bin/avdmanager" create avd \
      --name "$name" --package "system-images;android-33;default;$abi" --device pixel_2
    python3 - "$avds/$name.avd/config.ini" <<'PY'
from pathlib import Path
import sys
config = Path(sys.argv[1])
settings = dict(line.split("=", 1) for line in config.read_text().splitlines() if "=" in line)
settings = {k.strip(): v.strip() for k, v in settings.items()}
settings.update({
    "hw.lcd.width": "1920", "hw.lcd.height": "1080", "hw.lcd.density": "369",
    "hw.initialOrientation": "landscape", "hw.keyboard": "yes", "hw.ramSize": "3072",
    "skin.name": "1920x1080", "skin.path": "1920x1080", "showDeviceFrame": "no",
    "hw.gpu.enabled": "yes", "hw.gpu.mode": "auto",
})
config.write_text("".join(f"{key}={value}\n" for key, value in settings.items()))
PY
    ;;
  single|dual)
    # The emulator persists secondary panels on exit, even with snapshots disabled.
    # Reset just the display fields on our dedicated, stopped profile.
    python3 - "$avds/$name.avd" <<'PYAVD'
from pathlib import Path
import os, sys
root = Path(sys.argv[1])
lock = root / 'hardware-qemu.ini.lock'
pid = lock.read_text().strip("\x00 \n") if lock.is_file() else ""
if pid.isdigit():
    try:
        os.kill(int(pid), 0)
    except ProcessLookupError:
        pass
    else:
        sys.exit("Close the running Pixeldust emulator first.")
config = root / "config.ini"
if not config.exists():
    sys.exit("Run make avd first.")
lines = [line for line in config.read_text().splitlines()
         if not line.startswith(("hw.display1.", "hw.lcd.density"))]
lines.append("hw.lcd.density = 369")
config.write_text("\n".join(lines) + "\n")
PYAVD
    args=(-avd "$name" -no-snapshot -no-boot-anim)
    if [[ "$1" == dual ]]; then args+=(-multidisplay 1,1240,1080,369,0); fi
    shift
    exec "$sdk/emulator/emulator" "${args[@]}" "$@"
    ;;
  *) echo "Usage: $0 create|single|dual" >&2; exit 2 ;;
esac
