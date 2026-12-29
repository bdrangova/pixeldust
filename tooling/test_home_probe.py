import io
import unittest
from contextlib import redirect_stdout

from unittest.mock import Mock

from home_probe import MAIN, measurement, move, report


class HomeReportTest(unittest.TestCase):
    def test_reused_pid_does_not_supply_a_missing_frame(self):
        logs = """old seeded
old cold probe-0000 100 scan=false
old focus probe-0001 11 scan=false
new cold probe-0000 210 scan=false"""
        self.assertEqual(measurement(logs, "new", "cold", False), 210)
        self.assertIsNone(measurement(logs, "new", "focus", False))
        self.assertIsNone(measurement(logs, "new", "cold", True))
        with self.assertRaisesRegex(RuntimeError, "Seed"):
            measurement(logs, "old", "cold", False)

    def test_lost_focus_stops_both_keys(self):
        for direction in ("LEFT", "RIGHT"):
            shell = Mock(return_value="Display: mDisplayId=0\nmCurrentFocus=Window{123 u0 other/App}\n"
                         f"Display: mDisplayId=1\nmCurrentFocus=Window{{abc u0 {MAIN}}}")
            with self.assertRaisesRegex(RuntimeError, "lost focus"):
                move(shell, direction)
            shell.assert_called_once_with("dumpsys", "window", "displays")
        shell = Mock(return_value=f"Display: mDisplayId=0\nmCurrentFocus=Window{{abc u0 {MAIN}}}")
        move(shell, "RIGHT")
        shell.assert_called_with("input", "-d", "0", "keyevent", "KEYCODE_DPAD_RIGHT")

    def test_nearest_rank_and_inclusive_limits(self):
        rows = [(2000, 100, i % 2 == 1) for i in range(20)]
        rows[0] = (2001, 150, False)
        output = io.StringIO()
        with redirect_stdout(output):
            report(rows)
        self.assertEqual(output.getvalue().splitlines(), [
            "cold p95=2000 ms max=2001 ms over 2000 ms=1/20",
            "focus p95=100 ms max=150 ms over 100 ms=1/20",
        ])

    def test_incomplete_or_unbalanced_runs_cannot_pass(self):
        for rows in ([(300, 20, True)] * 10, [(300, 20, False)] * 20):
            with self.assertRaises(ValueError):
                report(rows)


if __name__ == "__main__":
    unittest.main()
