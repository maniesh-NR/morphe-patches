"""Exercise real Git searches in a disposable checkout."""
import os
from pathlib import Path
import tempfile
import unittest

from trace_setting import git, trace


class TraceTests(unittest.TestCase):
    def setUp(self):
        root = tempfile.TemporaryDirectory()
        self.addCleanup(root.cleanup)
        self.addCleanup(os.chdir, Path.cwd())
        os.chdir(root.name)
        git("init", "-q")
        self.setting = Path("extensions/reddit/src/main/java/Settings.java")
        self.setting.parent.mkdir(parents=True)
        self.setting.write_text('BooleanSetting SHOW_ROW = new BooleanSetting("morphe_show_row", FALSE);\n')
        self.action = self.setting.with_name("RowPatch.java")
        self.action.write_text("return Settings.SHOW_ROW.get();\n")
        patch = Path("patches/src/main/kotlin/RowPatch.kt")
        patch.parent.mkdir(parents=True)
        patch.write_text('val CLASS = "Lapp/morphe/extension/reddit/patches/RowPatch;"\n')
        values = Path("patches/src/main/resources/addresources/values/reddit/strings.xml")
        values.parent.mkdir(parents=True)
        values.write_text('<string name="morphe_show_row_title">Title</string>\n')
        git("add", ".")
        git("-c", "user.name=Test", "-c", "user.email=test@example.invalid",
            "-c", "commit.gpgSign=false", "commit", "-qm", "fixture")

    def test_multiline_enum_and_adjacent_decoys(self):
        self.setting.write_text(
            'FIRST = new StringSetting("morphe_first", "morphe_show_row");\n'
            'SHOW_ROW = new EnumSetting<>(\n "morphe_show_row", State.ON);\n'
            'LAST = new BooleanSetting("morphe_last", FALSE);\n')
        result = trace("morphe_show_row")
        self.assertEqual(result["candidate_fields"], ["SHOW_ROW"])
        self.assertEqual(result["candidate_classes"], ["RowPatch"])
        self.assertTrue(any("Multiple" in note for note in result["notes"]))
        self.assertEqual(trace("morphe_last")["candidate_fields"], ["LAST"])

    def test_duplicate_key_and_comment_only_hook(self):
        self.setting.write_text(
            'A = new BooleanSetting("morphe_show_row", FALSE);\n' + "blank();\n" * 6 +
            'SHOW_ROW = new BooleanSetting("morphe_show_row", TRUE);\n')
        Path("patches/src/main/kotlin/RowPatch.kt").write_text("// RowPatch is gone")
        result = trace("morphe_show_row")
        self.assertEqual(result["candidate_fields"], ["A", "SHOW_ROW"])
        self.assertNotIn("patch_class_reference", result["locations"])
        self.assertTrue(any("Multiple" in note for note in result["notes"]))

    def test_indirect_patch(self):
        result = trace("morphe_show_row", "HEAD")
        self.assertEqual(result["candidate_fields"], ["SHOW_ROW"])
        self.assertEqual(result["candidate_classes"], ["RowPatch"])
        self.assertEqual(result["locations"]["patch_class_reference"], ["patches/src/main/kotlin/RowPatch.kt:1"])
        self.assertEqual(len(result["locations"]["english_resource"]), 1)

    def test_worktree_and_false_matches(self):
        self.action.write_text("return Settings.SHOW_ROW_OTHER.get();\n")
        other = self.action.with_name("OtherPatch.java")
        other.write_text("return Settings.SHOW_ROW.get();\n")
        self.assertEqual(trace("morphe_show_row")["candidate_classes"], ["OtherPatch"])
        self.assertEqual(trace("morphe_show_row", "HEAD")["candidate_classes"], ["RowPatch"])
        self.assertEqual(trace("morphe_show")["locations"], {})

    def test_wrapped_declaration_and_explicit_field(self):
        self.setting.write_text('BooleanSetting SHOW_ROW =\n new BooleanSetting("morphe_show_row", FALSE);')
        self.assertEqual(trace("morphe_show_row")["candidate_fields"], ["SHOW_ROW"])
        self.setting.write_text('register("morphe_show_row", FALSE);')
        self.assertFalse(trace("morphe_show_row")["candidate_fields"])
        self.assertEqual(trace("morphe_show_row", field="SHOW_ROW")["candidate_classes"], ["RowPatch"])
        with self.assertRaises(ValueError):
            trace("morphe_.*")


if __name__ == "__main__":
    unittest.main()
