"""Summarize one complete ThemeProbe log against its generated cases.json."""
import json
from pathlib import Path
import sys

cases = json.loads(Path(sys.argv[1]).read_text())
rows = {name: [] for name in cases}
complete = False
for line in sys.stdin:
    if "ThemeProbe: " not in line:
        continue
    name, *fields = line.split("ThemeProbe: ", 1)[1].split()
    if complete:
        sys.exit("Multiple runs in log")
    if name == "complete":
        complete = True
        continue
    sample = dict(field.split("=") for field in fields)
    if name not in cases or "decodeUs" not in sample:
        sys.exit("Log does not match the probe version or cases.json")
    if int(sample["run"]) != len(rows[name]):
        sys.exit(f"Missing or duplicate {name} sample. Supply one fresh run.")
    if sample["accepted"] != str(cases[name]["accept"]).lower():
        sys.exit(f"Unexpected result for {name}")
    rows[name].append(sample)

if not complete:
    sys.exit("Probe did not confirm successful completion")

print("| Fixture | ZIP bytes | Expanded bytes | Bitmap bytes summed | Largest bitmap | Import ms | Decode ms |")
print("| --- | ---: | ---: | ---: | ---: | ---: | ---: |")
for name, case in cases.items():
    samples = rows[name]
    if len(samples) != (4 if case["accept"] else 1):
        sys.exit(f"Incomplete run for {name}")
    measured = samples[1:] if case["accept"] else samples
    times = [sorted(int(s[key]) for s in measured)[len(measured) // 2] / 1000
             for key in ("us", "decodeUs")]
    sizes = [max(int(s[key]) for s in measured) for key in ("total", "largest")]
    print(f"| {name} | {case['archive']} | {case['expanded']} | {sizes[0]} | {sizes[1]} | "
          f"{times[0]:.2f} | {times[1]:.2f} |")
