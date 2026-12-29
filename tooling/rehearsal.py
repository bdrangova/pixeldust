"""Build two private upgrade APKs from a single Git tree, or verify an existing pair."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import tempfile
from zipfile import ZipFile

from launcher_version import APPLICATION_ID, ROOT

PACKAGE = APPLICATION_ID + ".rehearsal"
CODES = (1, 2)
SOURCE_ASSET = "assets/rehearsal-source.json"


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def output(*args):
    return subprocess.check_output(args, cwd=ROOT, text=True).strip()


def metadata(badging, code):
    fields = dict(re.findall(r"(\w+)='([^']*)'", badging.splitlines()[0]))
    name = f"0.1.0-rehearsal.{code}"
    if (fields.get("name"), fields.get("versionName"), fields.get("versionCode")) != (PACKAGE, name, str(code)):
        raise ValueError("Unexpected rehearsal identity or version")
    if "application-debuggable" in badging or "android.permission.INTERNET" in badging:
        raise ValueError("Expected offline, non-debuggable APK")
    if not {"minSdkVersion:'33'", "targetSdkVersion:'36'"} <= set(badging.splitlines()):
        raise ValueError("Unexpected SDK compatibility")
    return name


def check_signer(report, expected):
    signers = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})$", report, re.M)
    if signers != [expected]:
        raise ValueError("Missing or unexpected signing certificate")


def source_marker(tree, source_digest):
    return json.dumps({"gitTree": tree, "sourceSha256": source_digest}, sort_keys=True).encode()


def check_source(apk, expected):
    with ZipFile(apk) as package:
        if package.namelist().count(SOURCE_ASSET) != 1 or package.read(SOURCE_ASSET) != expected:
            raise ValueError(f"{apk.name} does not match the reviewed source")


def inspect(folder, tree, fingerprint):
    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0"
    source_digest = digest(folder / "source.tar")
    builds = []
    for code in CODES:
        apk = folder / f"upgrade-{code}.apk"
        report = output(tools / "apksigner", "verify", "--print-certs", apk)
        check_signer(report, fingerprint)
        check_source(apk, source_marker(tree, source_digest))
        name = metadata(output(tools / "aapt2", "dump", "badging", apk), code)
        builds.append(dict(file=apk.name, versionCode=code, versionName=name, sha256=digest(apk)))
    return dict(package=PACKAGE, gitTree=tree, sourceSha256=source_digest,
                signerSha256=fingerprint, minSdk=33, targetSdk=36, themeFormat=1, backupFormat=1,
                clientScope={"GameNative": "Direct Steam links require a compatible client",
                             "GameHub": "Stock client library only"},
                purpose="Private upgrade test only", builds=builds)


def archive(tree, destination):
    subprocess.run(["git", "archive", "--format=tar", "--mtime=2000-01-01T00:00:00Z",
                    "-o", destination, tree], cwd=ROOT, check=True)


def sign(work, folder):
    # The disposable key lives outside the repository and only exists after both builds.
    keytool = Path(os.environ["JAVA_HOME"]) / "bin/keytool"
    signer = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0/apksigner"
    key = work / "test.p12"
    env = dict(os.environ, REHEARSAL_PASSWORD=secrets.token_hex(32))
    common = ["-alias", "rehearsal", "-keystore", key, "-storepass:env", "REHEARSAL_PASSWORD"]
    subprocess.run([keytool, "-genkeypair", *common, "-storetype", "PKCS12", "-keyalg", "RSA",
                    "-keysize", "3072", "-validity", "365", "-dname", "CN=Pixeldust Upgrade Test"],
                   env=env, check=True)
    cert = subprocess.check_output([keytool, "-exportcert", *common], env=env)
    for code in CODES:
        subprocess.run([signer, "sign", "--ks", key, "--ks-pass", "env:REHEARSAL_PASSWORD",
                        "--v4-signing-enabled", "false", "--out", folder / f"upgrade-{code}.apk",
                        work / f"{code}.apk"], env=env, check=True)
    return hashlib.sha256(cert).hexdigest()


def build(tree):
    root = ROOT / "build/rehearsals"
    root.mkdir(parents=True, exist_ok=True)
    folder = Path(tempfile.mkdtemp(prefix="pair-", dir=root))
    archive(tree, folder / "source.tar")
    with tempfile.TemporaryDirectory() as temp:
        work = Path(temp)
        subprocess.run(["tar", "-xf", folder / "source.tar"], cwd=work, check=True)
        launcher = work / "apps/launcher"
        # Include the archive identity in each signed APK, outside the archive itself.
        marker = launcher / "app/src/rehearsal" / SOURCE_ASSET
        marker.parent.mkdir(exist_ok=True)
        with marker.open("xb") as asset:
            asset.write(source_marker(tree, digest(folder / "source.tar")))
        for code in CODES:
            subprocess.run(["./gradlew", ":app:assembleRehearsal", f"-PrehearsalCode={code}"],
                           cwd=launcher, check=True)
            shutil.copyfile(launcher / "app/build/outputs/apk/rehearsal/app-rehearsal-unsigned.apk",
                            work / f"{code}.apk")
        fingerprint = sign(work, folder)
    record = inspect(folder, tree, fingerprint)
    (folder / "compatibility.json").write_text(json.dumps(record, indent=2) + "\n")
    print(f"Verified private pair {folder}\nCertificate SHA-256 {fingerprint}")


def verify(folder, tree, fingerprint):
    with tempfile.TemporaryDirectory() as temp:
        source = Path(temp) / "source.tar"
        archive(tree, source)
        if digest(source) != digest(folder / "source.tar"):
            raise ValueError("Source archive differs from the staged tree")
    if inspect(folder, tree, fingerprint) != json.loads((folder / "compatibility.json").read_text()):
        raise ValueError("Compatibility record does not match the signed artifacts")
    print(f"Verified signed APKs and source for tree {tree}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", type=Path)
    parser.add_argument("--fingerprint")
    args = parser.parse_args()
    if bool(args.verify) != bool(args.fingerprint):
        parser.error("Use --verify and --fingerprint together")
    tree = output("git", "write-tree")
    if args.verify:
        verify(args.verify.resolve(), tree, args.fingerprint)
    else:
        subprocess.run(["git", "diff", "--exit-code", "--quiet"], cwd=ROOT, check=True)
        build(tree)
