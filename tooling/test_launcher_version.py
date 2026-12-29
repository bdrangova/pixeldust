import tempfile
import unittest
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from unittest.mock import patch

import launcher_version as launcher
from launcher_version import Version, advance, check_apk, check_candidate, latest_version


class ReleaseVersionTest(unittest.TestCase):
    def test_published_sequence(self):
        current = None
        for change, expected in [
            ("major", "1.0"), ("major", "2.0"), ("minor", "2.1"),
            ("minor", "2.2"), ("minor", "2.3"), ("major", "3.0"),
        ]:
            candidate = advance(current, change)
            self.assertEqual(str(candidate), expected)
            check_candidate(candidate, current)
            self.assertGreater(candidate.code, current.code if current else 1)
            current = candidate
        with self.assertRaises(ValueError):
            advance(None, "minor")

    def test_numerical_tag_order_and_independent_web_tags(self):
        tags = ["launcher-v2.10", "launcher-v2.9", "studio-v12.0", "landing-v3", "v4.0"]
        self.assertEqual(latest_version(tags), Version(2, 10))
        self.assertEqual(advance(Version(2, 9), "minor"), Version(2, 10))
        self.assertGreater(Version(2, 10).code, Version(2, 9).code)
        self.assertLess(Version(2, 9999).code, Version(3, 0).code)
        self.assertLessEqual(Version(209999, 9999).code, 2100000000)
        with self.assertRaises(ValueError):
            advance(Version(2, 9999), "minor")
        with self.assertRaises(ValueError):
            advance(Version(209999, 0), "major")

    def test_canonical_public_numbers_only(self):
        for text in ["0.0", "1", "1.0.0", "1.0-dev", " 1.0", "2.03", "02.3",
                     "2.-1", "1.10000", "210000.0", "２.３", "1.0\n2.0"]:
            with self.subTest(text=text), self.assertRaises(ValueError):
                Version.parse(text)
        with self.assertRaises(ValueError):
            latest_version(["launcher-v1.0-dev"])

    def test_duplicate_stale_and_skipped_releases_fail(self):
        for candidate in [None, Version(1, 0), Version(2, 1), Version(2, 3), Version(3, 1)]:
            with self.subTest(candidate=candidate), self.assertRaises(ValueError):
                check_candidate(candidate, Version(2, 1))
        with self.assertRaises(ValueError):
            check_candidate(Version(2, 1), None)

    def test_repeated_builds_dont_change_unpublished_candidate(self):
        with tempfile.TemporaryDirectory() as directory, redirect_stdout(StringIO()):
            path = Path(directory) / "VERSION"
            path.write_text("unreleased\n")
            with patch.object(launcher, "VERSION", path), patch.object(
                launcher.subprocess, "check_output", return_value=""
            ) as tags:
                launcher.run("show")
                tags.assert_not_called()
                launcher.run("major")
                launcher.run("check")
                launcher.run("check")
                with self.assertRaises(ValueError):
                    launcher.run("minor")
                self.assertEqual(path.read_text(), "1.0\n")
                tags.return_value = "launcher-v1.0\n"
                launcher.run("minor")
                self.assertEqual(path.read_text(), "1.1\n")

    def test_apk_must_match_public_package_name_and_code(self):
        version = Version(2, 10)
        good = "package: name='io.github.bdrangova.pixeldust' versionCode='20010' versionName='2.10'"
        check_apk(good, version)
        for bad in [
            "", good.replace("pixeldust", "pixeldust.dev"), good.replace("20010", "20009"),
            good.replace("2.10", "2.10-dev"), good + "\napplication-debuggable\n",
        ]:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                check_apk(bad, version)
