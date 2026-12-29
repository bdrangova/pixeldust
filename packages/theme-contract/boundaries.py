"""Generate v1 limit cases for Android and Studio. No third-party dependencies."""
import json
from pathlib import Path
import struct
import sys
import zipfile
import zlib

root = Path(__file__).parent
limits = json.loads((root / "limits.json").read_text())
output = Path(sys.argv[1])
output.mkdir(parents=True, exist_ok=True)
slots = [screen + ":" + scope for scope in ("global", "tab:Apps", "tab:Games", "tab:Systems", "tab:Favorites")
         for screen in ("Main", "Companion")]
cases = {}


def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))


def png(w, h, size=None, shade=64, level=-1):
    # A private ancillary chunk varies file weight independently of pixel count.
    header = struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)
    rows = b"".join(b"\0" + bytes((shade, 48 + y % 128, 164)) * w for y in range(h))
    image = (bytes.fromhex("89504e470d0a1a0a") + chunk(b"IHDR", header)
             + chunk(b"IDAT", zlib.compress(rows, level)))
    if size is not None:
        image += chunk(b"pdUs", bytes(size - len(image) - 24))
    return image + chunk(b"IEND", b"")


def package(name, count, images, manifest_size=0, stored=False):
    walls = {slot: f"assets/{i}.png" for i, slot in enumerate(slots[:count])}
    manifest = json.dumps(dict(name="Dusk", version=1, revision=1, author="Pixeldust",
                               look=dict(walls=walls))).encode().ljust(manifest_size)
    data = dict(zip(walls.values(), images(len(manifest))))
    assert len(data) == count
    path = output / (name + ".zip")
    with zipfile.ZipFile(path, "w", zipfile.ZIP_STORED if stored else zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("theme.json", manifest)
        for key, value in data.items():
            archive.writestr(key, value)
    cases[name] = dict(accept=not name.startswith("bad-"), archive=path.stat().st_size,
                       expanded=len(manifest) + sum(map(len, data.values())), images=count)
    return cases[name]


package("pair", 2, lambda _: [png(1920, 1080), png(1240, 1080, shade=160)])
package("uncompressed", 2, lambda _: [png(1920, 1080, level=0), png(1240, 1080, shade=160, level=0)],
        stored=True)
package("panoramas", 6, lambda _: [png(8192, 2929)] * 6)
for delta, prefix in enumerate(("", "bad-")):
    package(prefix + "manifest", 0, lambda _: [], limits["manifestBytes"] + delta)
    package(prefix + "image", 1, lambda _: [png(16, 16, limits["imageBytes"] + delta)])
    count = limits["images"] + delta
    package(prefix + "count", count, lambda _: [png(16, 16)] * count)
    package(prefix + "edge", 1, lambda _: [png(limits["sourceEdge"] + delta, 64)])
    package(prefix + "pixels", 1, lambda _: [png(6000, 4000 + delta)])
    package(prefix + "decoded", 5 + delta, lambda _: [png(1024, 1920)] * 4 + [png(512, 1024)] + [png(1, 1)] * delta)
    # Multiplying by a rounded scale factor first loses one pixel per side at 2148.
    package(prefix + "scaled", 3 + delta, lambda _: [png(2148, 2148)] * 2 + [png(1024, 992)] + [png(1, 1)] * delta)
    total = limits["expandedBytes"] + delta
    case = package(prefix + "expanded", 3, lambda n: [png(16, 16, limits["imageBytes"])] * 2
                   + [png(16, 16, total - n - 2 * limits["imageBytes"])])
    assert case["expanded"] == total
    # Size the stored ZIP using the actual container overhead.
    name = prefix + "archive"
    overhead = package(name, 2, lambda _: [b"", b""], stored=True)["archive"]
    total = limits["archiveBytes"] + delta
    half = total // 2
    case = package(name, 2, lambda _: [png(1920, 1080, half), png(1240, 1080, total - overhead - half)],
                   stored=True)
    assert case["archive"] == total

(output / "cases.json").write_text(json.dumps(cases, indent=2) + "\n")
