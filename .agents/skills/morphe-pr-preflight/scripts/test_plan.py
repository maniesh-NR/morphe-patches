"""Run with python3 -B scripts/test_plan.py from the preflight skill directory."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

import plan
from inventory import scan


TARGETS = """
val COMPATIBILITY_REDDIT = Compatibility(targets = listOf(
  AppTarget(version = "9.9.1", minSdk = 26),
  // AppTarget(version = "1.0", minSdk = 21),
  AppTarget(version = "9.12.2", minSdk = 28, isExperimental = true),
  AppTarget(version = "9.10.2", minSdk = 28)
))
val COMPATIBILITY_REDDIT_INCLUDING_LEGACY = COMPATIBILITY_REDDIT.including(
  AppTarget(version = "8.0", minSdk = 26)
)
"""


class PlannerTests(unittest.TestCase):
    def test_targets(self):
        versions = plan.matrix(TARGETS)
        self.assertEqual(versions["min"]["version"], "9.9.1")
        self.assertEqual(versions["max"]["version"], "9.10.2")
        self.assertEqual(versions["latest_experimental"]["version"], "9.12.2")
        self.assertEqual(versions["check_separately"][0]["version"], "8.0")
        with self.assertRaises(ValueError):
            plan.matrix(TARGETS.replace("true", "flag"))

    def test_shared_and_cross_app(self):
        shared = "extensions/shared-youtube/library/src/main/Settings.java"
        self.assertEqual(plan.classify([shared])[0], ["music", "youtube"])
        self.assertEqual(set(plan.classify(["extensions/shared/Foo.java"])[0]), set(plan.APPS))
        self.assertEqual(plan.classify(["AGENTS.md"])[0], [])
        self.assertTrue(plan.classify([".agents/skills/example/SKILL.md"])[2])

    def test_selection(self):
        paths = ["extensions/youtube/comments/CommentReader.java",
                 "extensions/youtube/FeedFlyoutOrderPatch.java",
                 "patches/src/main/kotlin/app/morphe/patches/youtube/CommentSortingPatch.kt",
                 "patches/src/main/resources/addresources/values-fr/youtube/strings.xml"]
        apps, cases, notes = plan.classify(paths)
        self.assertEqual(apps, ["youtube"])
        self.assertTrue({"Baseline", "Actions", "Comments", "Feed", "Requests",
                         "Hooks", "Settings"}.issubset(cases))
        self.assertTrue(any("Crowdin" in note for note in notes))

    def test_release_dedup_and_scope(self):
        a, b = "a" * 40, "b" * 40
        log = (f"### Bug Fixes\n* **YouTube:** Feed icon ([a](/commit/{a}))\n"
               f"### Features\n* Feed ([b](/commit/{b}))\n"
               f"### 🐛 Bug Fixes\n* Older ([a](/commit/{a}))\n")
        self.assertEqual(plan.released(log), {a: "YouTube: Feed icon"})
        fixes = {a: "Reddit: Feed", b: "YouTube Music: Feed", "c": "YouTube: Feed"}
        matches = plan.related(["extensions/youtube/FeedPatch.java"], ["youtube"], fixes, None, 3)
        self.assertEqual([m["subject"] for m in matches], ["YouTube: Feed"])

    def test_inventory(self):
        a, b, c = "a" * 40, "b" * 40, "c" * 40
        log = (f"\x1e{a}\t fix: button\n\nextensions/reddit/Post.java\n"
               "patches/PostHeaderFingerprints.kt\n"
               f"\x1e{b}\tFix startup\n\x1e{c}\tchore: build\n")
        changelog = (f"### Bug Fixes\n* Button ([a](/commit/{a}))\n"
                     f"* Old ([d](/commit/{'d' * 40}))\n")
        counts, rows = scan(log, changelog)
        self.assertEqual(counts["commits"], 3)
        self.assertEqual(counts["fix_subjects"], 2)
        self.assertEqual(counts["both"], 1)
        self.assertEqual(counts["fingerprints"], 1)
        self.assertEqual(counts["empty"], 1)
        self.assertEqual(counts["unresolved_links"], 1)
        self.assertEqual([r[1] for r in rows], ["fix+log", "fix", "unresolved-link"])

    def test_committed_tree_and_rename(self):
        with tempfile.TemporaryDirectory() as tmp:
            previous = Path.cwd()
            try:
                os.chdir(tmp)
                def commit(message):
                    plan.git("add", ".")
                    plan.git("-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                             "-c", "commit.gpgSign=false", "commit", "-qm", message)

                subprocess.run(["git", "init", "-q"], check=True)
                old = Path("extensions/music/Lyrics.java")
                new = Path("extensions/reddit/Post.java")
                old.parent.mkdir(parents=True)
                old.write_text("first")
                commit(" fix(Music): recover failed lyrics")
                base = plan.resolve("HEAD")
                args = argparse.Namespace(base=base, head="HEAD", paths_from=None, limit=5)
                with self.assertRaisesRegex(ValueError, "empty diff"):
                    plan.plan(args)
                new.parent.mkdir(parents=True)
                old.rename(new)
                constants = Path(plan.CONSTANTS.format("reddit"))
                constants.parent.mkdir(parents=True)
                constants.write_text(TARGETS)
                commit("feat: move code")
                constants.write_text("dirty")
                result = plan.plan(args)
                self.assertEqual(result["files"], 3)
                self.assertIsNone(result["targets"]["music"])
                self.assertEqual(result["targets"]["reddit"]["max"]["version"], "9.10.2")
                self.assertEqual(result["related_fixes"][0]["match"], "file")
                self.assertEqual(result["status"], "PLAN ONLY")
            finally:
                os.chdir(previous)


if __name__ == "__main__":
    unittest.main()
