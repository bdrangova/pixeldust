"""Prepare and check launcher release numbers without signing, tagging or publishing."""
import argparse
import os
import re
import subprocess
from dataclasses import dataclass
from pathlib import Path
from typing import Optional

ROOT = Path(__file__).resolve().parents[1]
VERSION = ROOT / "apps/launcher/VERSION"
TAG_PREFIX = "launcher-v"
APPLICATION_ID = "io.github.bdrangova.pixeldust"


@dataclass(frozen=True, order=True)
class Version:
    major: int
    minor: int

    def __post_init__(self):
        if not (1 <= self.major <= 209999 and 0 <= self.minor <= 9999):
            raise ValueError("Launcher versions require major 1–209999 and minor 0–9999")

    def __str__(self):
        return f"{self.major}.{self.minor}"

    @property
    def code(self):
        return self.major * 10000 + self.minor

    @classmethod
    def parse(cls, text):
        if not re.fullmatch(r"[1-9][0-9]{0,5}[.](0|[1-9][0-9]{0,3})", text):
            raise ValueError(f"Expected a launcher version such as 2.1, got {text!r}")
        major, minor = text.split(".")
        return cls(int(major), int(minor))


def latest_version(tags):
    versions = (Version.parse(tag[len(TAG_PREFIX):]) for tag in tags if tag.startswith(TAG_PREFIX))
    return max(versions, default=None)


def advance(current: Optional[Version], change: str) -> Version:
    if change == "major":
        return Version(current.major + 1 if current else 1, 0)
    if change == "minor" and current:
        return Version(current.major, current.minor + 1)
    raise ValueError("Use make launcher-major to prepare the first release (1.0)")


def check_candidate(current, latest):
    if current is None:
        raise ValueError("No version prepared. Start with make launcher-major")
    if latest is None:
        valid = current == Version(1, 0)
    else:
        valid = (current.major, current.minor) in {
            (latest.major, latest.minor + 1), (latest.major + 1, 0)
        }
    if not valid:
        raise ValueError(f"{current} is not the next release after {latest or 'unreleased'}. Check launcher tags")


def check_apk(badging, version):
    package = next((line for line in badging.splitlines() if line.startswith("package:")), "")
    fields = dict(re.findall(r"(\w+)='([^']*)'", package))
    expected = {"name": APPLICATION_ID, "versionCode": str(version.code), "versionName": str(version)}
    for key, value in expected.items():
        if fields.get(key) != value:
            raise ValueError(f"APK {key} mismatch. Expected {value}, got {fields.get(key)!r}")
    if "application-debuggable" in badging.splitlines():
        raise ValueError("APK is debuggable")


def run(action, apk=None):
    text = VERSION.read_text(encoding="utf-8").rstrip("\n")
    version = None if text == "unreleased" else Version.parse(text)
    if action != "show":
        tags = subprocess.check_output(
            ["git", "tag", "--list", TAG_PREFIX + "*"], cwd=ROOT, text=True
        )
        latest = latest_version(tags.splitlines())
        if action in ("major", "minor"):
            if version != latest:
                raise ValueError("VERSION already has a candidate or disagrees with the latest launcher tag")
            version = advance(version, action)
            VERSION.write_text(f"{version}\n", encoding="utf-8")
        else:
            check_candidate(version, latest)

    if version is None:
        print("Launcher unreleased. The first public version will be 1.0")
        return
    if apk:
        aapt = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0/aapt2"
        check_apk(subprocess.check_output([aapt, "dump", "badging", apk], text=True), version)
        print(f"Verified release APK metadata for {apk}")
    print(f"Launcher {version} · Android code {version.code} · tag {TAG_PREFIX}{version}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["show", "major", "minor", "check"])
    parser.add_argument("--apk", type=Path, help="Check metadata of an unsigned or signed candidate")
    args = parser.parse_args()
    if args.apk and (args.action != "check" or not os.getenv("ANDROID_HOME")):
        parser.error("--apk requires check and ANDROID_HOME")
    try:
        run(args.action, args.apk)
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"Launcher version check failed. {error}\n")
