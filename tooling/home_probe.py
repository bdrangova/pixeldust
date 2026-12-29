"""Measure the isolated Home build on one explicitly selected Android device."""
import argparse
import re
import secrets
import subprocess
import time

PACKAGE = "io.github.bdrangova.pixeldust.homeprobe"
MAIN = PACKAGE + "/io.github.bdrangova.pixeldust.MainActivity"


def report(rows):
    if len(rows) != 20 or sum(scan for _, _, scan in rows) != 10:
        raise ValueError("Expected 20 complete samples including 10 background scans")
    for name, column, limit in (("cold", 0, 2000), ("focus", 1, 100)):
        values = sorted(row[column] for row in rows)
        misses = sum(value > limit for value in values)
        print(f"{name} p95={values[18]} ms max={values[-1]} ms over {limit} ms={misses}/20")


def measurement(logs, token, kind, scan):
    lines = [line.removeprefix(token + " ") for line in logs.splitlines()
             if line.startswith(token + " ")]
    if "seeded" in lines:
        raise RuntimeError("Seed run cannot count as a sample")
    tile = {"cold": "probe-0000", "focus": "probe-0001"}[kind]
    pattern = rf"{kind} {tile} (\d+) scan={str(scan).lower()}"
    for line in lines:
        match = re.fullmatch(pattern, line)
        if match:
            return int(match[1])
    return None


def move(shell, direction):
    displays = shell("dumpsys", "window", "displays")
    focus = next((block for block in re.split(r"Display: mDisplayId=", displays)[1:]
                  if re.match(r"0\b", block)), "")
    if not re.search(r"mCurrentFocus=Window\{\S+ u\d+ " + re.escape(MAIN) + r"\}", focus):
        raise RuntimeError("Home Test lost focus, stopping before input")
    shell("input", "-d", "0", "keyevent", "KEYCODE_DPAD_" + direction)


def run(serial):
    def shell(*args):
        return subprocess.check_output(["adb", "-s", serial, "shell", *args],
                                       timeout=20, text=True).strip()

    def start(token):
        shell("am", "force-stop", PACKAGE)
        # Only a generated hex token and the fixed package name reach the shell.
        shell(f"echo {token} | run-as {PACKAGE} tee files/sample")
        result = shell("am", "start", "-W", "-a", "android.intent.action.MAIN",
                       "-c", "android.intent.category.LAUNCHER", "-n", MAIN)
        if "Status: ok" not in result or "LaunchState: COLD" not in result:
            raise RuntimeError(result)
        pid = shell("pidof", PACKAGE)
        if not pid.isdecimal():
            raise RuntimeError("Probe process missing")
        return pid

    def wait(pid, token, kind, scan):
        deadline = time.monotonic() + 12
        while time.monotonic() < deadline:
            logs = shell("logcat", "-d", "--pid", pid, "-v", "raw", "PixeldustHome:I", "'*:S'")
            value = measurement(logs, token, kind, scan)
            if value is not None:
                return value
            time.sleep(0.1)
        raise RuntimeError(f"Missing {kind} frame")

    rows = []
    print("run,scan,cold_ms,focus_ms", flush=True)
    for i in range(20):
        scan = bool(i % 2)
        shell("run-as", PACKAGE, "touch" if scan else "rm -f", "files/scan")
        token = secrets.token_hex(16)
        pid = start(token)
        cold = wait(pid, token, "cold", scan)
        move(shell, "RIGHT")
        focus = wait(pid, token, "focus", scan)
        rows.append((cold, focus, scan))
        print(f"{i+1},{int(scan)},{cold},{focus}", flush=True)
        move(shell, "LEFT")
    report(rows)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    run(parser.parse_args().serial)
