"""Run with python3 -B scripts/test_plan.py from the preflight skill directory."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

import plan
import replay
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

    def test_gate_boundaries_do_not_promote_legacy_targets(self):
        diff = "-if (is_9_10_or_greater)\n+if (is_9_11_0_or_greater)\n+ // is_99_1_or_greater"
        gates = plan.version_gates(diff)
        self.assertEqual(gates, ["9_10", "9_11_0"])
        pairs = plan.matrix(TARGETS, gates + ["9_0", "9_13"])["boundary_versions"]
        self.assertEqual(pairs["is_9_10_or_greater"], {"below": "9.9.1", "at_or_above": "9.10.2"})
        self.assertEqual(pairs["is_9_11_0_or_greater"], {"below": "9.10.2", "at_or_above": "9.12.2"})
        self.assertIsNone(pairs["is_9_0_or_greater"]["below"])
        self.assertIsNone(pairs["is_9_13_or_greater"]["at_or_above"])

    def test_content_clues_distinguish_code_from_labels(self):
        self.assertEqual(plan.diff_cases("+if (GmsCoreSupport.isPackageNameOriginal()) {"),
                         ["Identity", "Install"])
        self.assertEqual(plan.diff_cases("-Settings.BLOCKLIST_CACHE.key"),
                         ["Requests", "Settings"])
        self.assertEqual(plan.diff_cases("+JSONObject obj = parseFrom(bytes);"), ["Payloads"])
        self.assertFalse(plan.diff_cases("+// LithoFilter and Settings changed"))

    def test_signal_on_removed_line(self):
        diff = """--- a/Settings.java
+++ b/Settings.java
@@ -6,1 +6,2 @@
-   return Settings.ENABLED.get() && isIncognito();
+   postDelayed(onAttach, DELAY);
+   parseFrom(ByteString.EMPTY);
"""
        self.assertEqual(plan.diff_cases(diff), ["Identity", "Lifecycle", "Payloads", "Settings"])

    def test_diff_noise_and_windows_paths(self):
        self.assertEqual(plan.diff_cases("+++ b/Settings.java\n+ // Settings.isSignedIn()\n"), [])
        self.assertEqual(plan.exported_paths([".\\extensions\\reddit\\MyView.java\n",
                                             "extensions/reddit/MyView.java"]),
                         ["extensions/reddit/MyView.java"])
        for bad in ("../outside", "/tmp/file", "M\tpatches/file", "old => new", "C:\\repo\\file"):
            with self.assertRaises(ValueError):
                plan.exported_paths([bad])

    def test_unknown_versions_are_not_guessed(self):
        for change in (TARGETS.replace("9.9.1", "$VERSION"),
                       TARGETS.replace("minSdk = 26", "minSdk = REQUIRED_SDK"),
                       TARGETS.replace("9.9.1\"", "9.9.1\" + suffix"),
                       TARGETS.replace(".including(", ".instead(")):
            with self.assertRaises(ValueError):
                plan.matrix(change)

    def test_real_diff_and_dirty_checkout(self):
        with tempfile.TemporaryDirectory() as tmp:
            previous = Path.cwd()
            try:
                os.chdir(tmp)
                plan.git("init", "-q")
                def snapshot():
                    plan.git("add", ".")
                    plan.git("-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                             "-c", "commit.gpgSign=false", "commit", "-qm", "example")

                code = Path("extensions/music/src/main/java/Generic.java")
                code.parent.mkdir(parents=True)
                code.write_text("boolean x = Settings.EXAMPLE.get();\n")
                snapshot()
                code.write_text("onPause(); // secondary fetch for feed card\n")
                test = Path("extensions/music/src/test/java/GenericTest.java")
                test.parent.mkdir(parents=True)
                test.write_text("isSignedIn();\n")
                snapshot()
                args = argparse.Namespace(base="HEAD^", head="HEAD", paths_from=None, limit=0)
                code.write_text("sendRequest();\n")
                result = plan.plan(args)
                self.assertEqual(result["diff_clues"], ["Lifecycle", "Settings"])
                self.assertEqual(result["comment_clues"], ["Feed", "Requests"])
                self.assertNotIn("Feed", result["cases"])
                self.assertNotIn("secondary", str(result))
                self.assertTrue(any("Uncommitted" in note for note in result["notes"]))
                self.assertNotIn("EXAMPLE", str(result))
                sha = plan.resolve("HEAD")
                report = replay.evaluate([("stress", sha, "?Requests"), ("negative", sha, "!Identity")],
                                         replay.read_git)
                self.assertEqual(report["failures"], [])
            finally:
                os.chdir(previous)

    def test_prose_has_its_own_channel(self):
        diff = """-// Secondary fetch supplies the saved state.
+/* Litho card in landscape
+  isSignedIn() is_99_9_or_greater
+ */ onClick(v); // delayed replies
+<!-- Settings import -->
+ * A RenderNext label
+performClick();
"""
        strong, review, gates, routes = plan.analyze_diff(diff)
        self.assertEqual(strong, ["Actions"])
        self.assertTrue({"Feed", "Requests", "Window", "Identity", "Comments", "Settings"} <= set(review))
        self.assertEqual((gates, routes), ([], []))

    def test_strings_and_imports_do_not_activate_cases(self):
        diff = '''+import org.json.JSONObject;
+String example = "https://example.invalid// Settings is_93_1_or_greater";
+log("/* isSignedIn() onPause() */");
+return fetch("https://example.invalid"); // onDestroy()
+if (is_9_10_or_greater) return;
'''
        self.assertEqual(plan.analyze_diff(diff), (["Hooks", "Requests"], ["Lifecycle"], ["9_10"], []))

    def test_comment_state_is_per_side_and_hunk(self):
        diff = """@@ -1,2 +1,2 @@
-/* isSignedIn()
-onPause()
+Settings.NEW.get()
+/* performClick()
@@ -10 +10 @@
-onResume()
+seekTo(0)
"""
        strong, review, _, _ = plan.analyze_diff(diff)
        self.assertEqual(strong, ["Lifecycle", "Playback", "Settings"])
        self.assertEqual(review, ["Actions", "Identity"])

    def test_local_network_and_hook_json(self):
        cases = [
            ('+Settings.QUEUE.save(new JSONArray());', ["Payloads", "Settings"], ["Settings"]),
            ('-JSONObject response = requestWebRemix(url, body);', ["Payloads", "Requests"], ["Requests"]),
            ('+val smali = "Lorg/json/JSONObject;->put"', ["Hooks"], ["Hooks"]),
            ('+return new JSONObject(input);', ["Payloads"], ["unresolved"]),
            ('+JSONObject userSettings = data.optJSONObject(key);\n+listener.onStatusChanged();',
             ["Identity", "Lifecycle", "Payloads"], ["Identity", "Lifecycle"]),
        ]
        for diff, expected, routes in cases:
            with self.subTest(diff=diff):
                self.assertEqual(plan.analyze_diff(diff), (expected, [], [], routes))

    def test_unrelated_transport_does_not_own_json(self):
        diff = """diff --git a/A.java b/A.java
+JSONObject obj = readFile(); // sendRequest()
diff --git a/B.java b/B.java
+sendRequest()
"""
        self.assertEqual(plan.analyze_diff(diff), (["Payloads", "Requests"], [], [], ["unresolved"]))
        self.assertEqual(plan.diff_cases("+throw new IOException();"), [])

    def test_changed_register_sources_and_callbacks(self):
        self.assertEqual(plan.diff_cases('-findRegisterSource(r);\n+findAllParameterUses(p);'), ["Hooks"])
        self.assertEqual(plan.diff_cases('+name = "onConfigurationChanged",'), ["Lifecycle"])
        self.assertEqual(plan.diff_cases('+view.setOnLongClickListener(v);\n-openCommentsPanel();'),
                         ["Actions", "Comments"])

    def test_prose_homonyms_and_lifecycle(self):
        self.assertEqual(plan.analyze_diff("+// Future notes about synchronized lyrics"),
                         ([], [], [], []))
        self.assertEqual(plan.diff_cases("+activity.isFinishing() || activity.isDestroyed()"),
                         ["Lifecycle"])
        self.assertEqual(plan.diff_cases('+name = "onLayoutChange"'), ["Window"])

    def test_replay_scores_are_separate_and_deduplicated(self):
        calls = []

        def read(sha):
            calls.append(sha)
            return ["extensions/music/src/main/java/Foo.java"], "+onPause(); // secondary fetch"

        rows = [("broad", "a", "Lifecycle"), ("stress", "a", "?Requests"),
                ("negative", "a", "!Requests"), ("negative", "b", "!Lifecycle"),
                ("holdout", "b", "Feed"), ("other", "c", "-")]
        report = replay.evaluate(rows, read, fixes=["b", "c", "d"])
        self.assertEqual(len(calls), 4)
        self.assertEqual(report["failures"], [["b", "!Lifecycle", "direct"]])
        self.assertEqual(report["manual_review"], [["b", "Feed"]])
        self.assertEqual(report["scores"]["negative"], {"pass": 1, "fail": 1})
        self.assertEqual(report["scores"]["stress"], {"pass": 1})

    def test_replay_manifest(self):
        rows = list(replay.expectations())
        self.assertEqual(len(rows), 341)
        self.assertEqual(len({sha for group, sha, _ in rows if group != "other"}), 231)
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "bad.tsv"
            header = "group\tcommit\texpectation\n"
            row = "stress\t" + "a" * 40 + "\t?Requests\n"
            for bad in ("", row + row, row.replace("Requests", "Bogus"), row.replace("a" * 40, "--help")):
                path.write_text(header + bad)
                with self.assertRaises(ValueError):
                    list(replay.expectations(path))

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
