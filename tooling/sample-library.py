"""Generate disposable index markers in a new directory. No playable content."""
import argparse
from pathlib import Path

TITLES = {
    "gba": ["Afterglow", "Cloud Harbor", "Cobalt Ridge", "Dawn Patrol", "Drift Rally",
            "Ember Woods", "Frost Circuit", "Garden Quest", "Jade Valley", "Lunar Express",
            "Maple Lake", "Moonlight", "Night Courier", "Nova Driftway", "Orchard Story",
            "Pocket Pilot", "River Run", "Solar Skies", "Star Post", "Velvet Coast"],
    "sfc": ["Afterglow", "Astral Pier", "Café Cosmos", "Indigo Rally", "Moonlight II", "Pixel Port"],
    "n64": ["Aero Alps", "Dune Rally", "Echo Canyon", "Lake Sprint", "Skyline 64", "Twin Peaks Kart"],
    "gb": ["Berry Grove", "Castle Rain", "Circuit City", "Moonlight", "Springbound", "Tower Lift"],
    "nds": ["Brush & Bloom", "Echo Arcade", "Moonlight • Side Stories", "Sora — 空",
            "The Unusually Long Journey Back to the Observatory (Europe) (Rev 2)", "Wind Atlas"],
    "md": ["Arc Reactor", "Cinder Coast", "Crystal Rush", "Harbor Run", "Turbo Rally", "Zenith"],
}


def generate(root):
    root.mkdir()  # Never reuse a directory that could contain a real library.
    for extension, names in TITLES.items():
        folder = root / extension.upper()
        folder.mkdir()
        for number, name in enumerate(names, 1):
            (folder / f"{name}.{extension}").write_text(f"PIXELDUST-{extension.upper()}-{number:02}\n{name}\n", encoding="utf-8")

    disc = root / "Disc"
    disc.mkdir()
    for number in (1, 2):
        stem = f"Blue Horizon (Disc {number})"
        (disc / f"{stem}.bin").write_text("Test track\n")
        (disc / f"{stem}.cue").write_text(f'FILE "{stem}.bin" BINARY\n')
    (disc / "Blue Horizon.m3u").write_text("Blue Horizon (Disc 1).cue\nBlue Horizon (Disc 2).cue\n")
    (disc / "Lost Track.cue").write_text('FILE "Absent.bin" BINARY\n')
    (root / "Notes.txt").write_text("Unsupported marker. Generated files contain no game data.\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destination", type=Path, help="New folder in an existing test directory")
    generate(parser.parse_args().destination)
