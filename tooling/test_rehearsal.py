from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

from rehearsal import PACKAGE, SOURCE_ASSET, check_signer, check_source, metadata, source_marker


class RehearsalTest(unittest.TestCase):
    def test_source_must_match_inside_each_apk(self):
        with tempfile.TemporaryDirectory() as work:
            apk = Path(work) / "upgrade.apk"
            marker = source_marker("tree", "digest")
            with ZipFile(apk, "w") as package:
                package.writestr(SOURCE_ASSET, marker)
            check_source(apk, marker)
            for stale in (source_marker("old", "digest"), source_marker("tree", "other")):
                with self.assertRaisesRegex(ValueError, "reviewed source"):
                    check_source(apk, stale)
            with ZipFile(apk, "w"):
                pass
            with self.assertRaisesRegex(ValueError, "reviewed source"):
                check_source(apk, marker)

    def test_exact_identity_order_and_isolation(self):
        good = (f"package: name='{PACKAGE}' versionCode='1' versionName='0.1.0-rehearsal.1'\n"
                "minSdkVersion:'33'\ntargetSdkVersion:'36'")
        self.assertEqual(metadata(good, 1), "0.1.0-rehearsal.1")
        for bad in (good.replace(".rehearsal", ""), good.replace("33", "32"),
                    good.replace("rehearsal.1", "rehearsal.2"), good + "\napplication-debuggable",
                    good + "\nuses-permission: name='android.permission.INTERNET'"):
            with self.assertRaises(ValueError):
                metadata(bad, 1)
        with self.assertRaises(ValueError):
            metadata(good, 2)

    def test_rejects_missing_different_or_extra_signer(self):
        expected = "a" * 64
        line = "Signer #1 certificate SHA-256 digest: " + expected
        check_signer(line, expected)
        for report in ("", line.replace(expected, "b" * 64), line + "\n" + line.replace("#1", "#2")):
            with self.assertRaises(ValueError):
                check_signer(report, expected)
