"""Generate disposable v1 theme fixtures outside the checkout."""
import json
from pathlib import Path
import struct
import sys
import zipfile
import zlib

examples = Path(__file__).parent / "examples"
output = Path(sys.argv[1])
output.mkdir(parents=True, exist_ok=True)
minimal = json.loads((examples / "minimal.json").read_text())
rich = json.loads((examples / "rich.json").read_text())


def chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))


def package(name, manifest, **assets):
    with zipfile.ZipFile(output / (name + ".zip"), "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("theme.json", json.dumps(manifest))
        for path, data in assets.items():
            archive.writestr(path, data)


signature = bytes.fromhex("89504e470d0a1a0a")
rows = b"".join(bytes([0, 40 + y, 56, 188]) for y in range(160))
sky = (signature + chunk(b"IHDR", struct.pack(">IIBBBBB", 1, 160, 8, 2, 0, 0, 0))
       + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))
package("minimal", minimal)
package("rich", rich, **{"assets/sky.png": sky})
package("bad-image", rich, **{"assets/sky.png": signature + b"broken"})
package("bad-script", minimal, **{"script.js": b"// inert"})
package("bad-path", dict(minimal, look={"walls": {"Both:global": "../sky.png"}}))
package("bad-required", dict(minimal, required=["motion"]))
package("bad-action", dict(minimal, look={"styling": {"shortcut": "Launch"}}))
