"""Exercise overlapping, misleading and sensitive log lines."""
import json
import unittest

from triage import scan


class TriageTests(unittest.TestCase):
    def test_wrapped_crash_after_success(self):
        lines = ["BUILD SUCCESSFUL", "FATAL EXCEPTION: main",
                 "Caused by: java.lang.VerifyError: Verifier rejected class example"]
        result = scan(lines)
        self.assertEqual(result["status"], "CLUES ONLY")
        self.assertEqual(set(result["signals"]), {"crash", "cause", "verifier"})
        self.assertEqual(result["signals"]["verifier"]["first_lines"], [3])

    def test_no_verdict_for_silence_or_negatives(self):
        for lines in [[], ["42 tests completed, 0 failed", "Fingerprint matched 1 method"]]:
            self.assertEqual(scan(lines)["signals"], {})
            self.assertEqual(scan(lines)["status"], "CLUES ONLY")

    def test_ambiguous_and_skipped(self):
        log = ["SomeFingerprint matches 2 methods", "Patch requires Reddit 2026.40.0 or newer",
               "> Task :extensions:music:testDebugUnitTest NO-SOURCE", "BUILD SUCCESSFUL"]
        self.assertEqual(set(scan(log)["signals"]), {"fingerprint", "version-gate", "missing-task-output"})

    def test_bounded_counts_without_private_values(self):
        line = "HTTP 403 private@example.invalid Authorization: PRIVATE"
        result = scan([line] * 9)
        self.assertEqual(result["signals"]["request"], {
            "count": 9, "first_lines": [1, 2, 3, 4, 5], "last_line": 9})
        self.assertNotIn("PRIVATE", json.dumps(result))
        self.assertNotIn("@", json.dumps(result))

    def test_task_and_device_stages(self):
        log = ["\x1b[31mBUILD FAILED\x1b[0m",
               "error: cannot find symbol", "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
               "ANR in test", "java.lang.NoSuchMethodError", "AAPT: error: missing resource",
               "Could not resolve all files", "3 tests completed, 1 failed"]
        self.assertEqual(set(scan(log)["signals"]), {"build-failure", "compile", "install",
                         "thread-or-window", "linkage", "resources", "dependency", "tests"})


if __name__ == "__main__":
    unittest.main()
