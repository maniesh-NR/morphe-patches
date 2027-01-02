# Upstream fixes and what to test

Use the [planner](../scripts/plan.py) to search the current base. Read the relevant fix and compare its assumptions with the PR. These counts guide test selection. They measure changes, not the number of distinct bugs or the likelihood of a failure.

## Scope and reconciliation

The 2027-01-02 snapshot covers [dev at 0eb0fca](https://github.com/MorpheApp/morphe-patches/tree/0eb0fca231b51a0d9ee267a8623b268712156e76) back to its root and includes [main at 99002f1](https://github.com/MorpheApp/morphe-patches/tree/99002f12e624a9003d5379faf25a22adb9d04aa1). The only additional commit on [crowdin](https://github.com/MorpheApp/morphe-patches/commit/5fe370ddec006df6cae84685d39f3f6958fbc21e) was a translation sync. Archived predecessor projects, issue reports and unmerged PRs are outside the landed history.

- Scanned 5,354 reachable commits. Counted 2,180 subjects beginning with fix, including leading spaces and one plain-language Fix. Two had empty file lists. Examined changed paths and available diff hunks programmatically and inspected representative code changes for the cases below.
- Cross-checked both changelogs. The [dev changelog](https://github.com/MorpheApp/morphe-patches/blob/0eb0fca231b51a0d9ee267a8623b268712156e76/CHANGELOG.md) contained 4,122 Bug Fixes entries with 2,169 distinct commit links, covering all 2,025 distinct main links. Of those 2,169, exactly 2,117 were in the reachable history. Compared the other 52 to reachable changes by file, status, line counts and available patches. Fifty matched directly and two differed only in hunk locations. Do not add these links to the reachable total.
- Screened 182 further candidates separately from other commit types, including fixes bundled into features, build repairs and preventive changes. Examples include a [Music verifier crash](https://github.com/MorpheApp/morphe-patches/commit/adb02054688101b73f37613ced61039c6cb8a9c3) and [dependency ordering](https://github.com/MorpheApp/morphe-patches/commit/69b4632abef9bbd1a720ce6516b336b0edebca3b). Selection used defect language in subjects and bodies plus manual screening. Unlabelled fixes can escape that search. A revert or follow-up can describe the same incident twice.

The [later adversarial replay](replay.md) uses a newer snapshot and a separately scored sample. Keep its counts separate from this inventory.

## Where the changes landed

Each row counts reachable fix subjects once if any changed path matches. Rows overlap. File presence cannot establish cause or prove whether someone tested the change.

| Changed paths | Commits | How to use the observation |
| --- | ---: | --- |
| extensions/ | 1,906 | Verify live behavior and lifecycle, including the same operation after leaving the screen. |
| patches/ | 1,022 | Confirm the correct hook executes on every supported branch. |
| Both trees | 760 | Compare the Kotlin injection contract with the packaged extension and exercise the actual call. |
| Names ending in Fingerprint.kt or Fingerprints.kt | 574 | Check uniqueness and version boundaries. Repeat with interacting patches. |
| extensions/shared* or a patches/shared directory | 430 | Trace consumers across apps and test unaffected call sites. |
| res or resources directories | 193 | Check localized formatting, themes, import and upgrade state. |
| src/test or src/androidTest | 111 | Look for missing behavioral coverage. A passing pre-existing suite may never exercise the trigger. |
| .proto files | 82 | Exercise missing fields, alternative renderers, repeated items and mixed payload shapes. |

## Translate recurring failures into tests

| Historical scope | Trigger to add to the PR's tests |
| --- | --- |
| YouTube hide layout components (148) | One rule matches both a target and a sibling. Compare toolbar, feed, playlist and offline results while changing only that rule. |
| YouTube navigation bar (82) | Rotate or change tab while a panel is open, then dismiss it. Recheck focus, indicators, bottom spacing and Back. |
| YouTube ambient mode (55) and theme (54) | Compare day, night and minimum API while entering, scrolling and leaving a screen. Include first launch before settings are available. |
| YouTube feed card layout (54) | Open actions on two different recycled cards. Match the second thread or destination to the second item. |
| YouTube Music third-party lyrics (49) | Fail one lookup, retry, change track before completion, seek and close fullscreen. |
| YouTube miniplayer (44) | Expand from a minimized state in landscape. Tap underlying controls and repeat after keyboard dismissal. |

Use [code review checks](../../morphe-patch-validation/references/review.md) and [device cases](../../morphe-runtime-regression/references/cases.md) for actions, controls and linked fixes across all apps, including Reddit. Include cases outside these frequent scopes whenever the diff warrants them.

## Refresh the evidence

From a full clone at the candidate root, use a verified, fresh upstream ref. Set `SKILL` to the preflight directory. Keep inventory output outside the upstream diff.

```sh
python3 -B "$SKILL/scripts/inventory.py" --ref upstream/dev
python3 -B "$SKILL/scripts/inventory.py" --ref upstream/dev --tsv
```

The first command reports coverage. The second emits one row per reachable fix or additional changelog link, with paths and suggested cases where available. For out-of-history links, compare the actual changed lines before counting a separate incident. Also inspect relevant commits under other prefixes with `git log -i --grep='fix\|crash\|regression\|fail' upstream/dev -- path/to/component`. Revisit thresholds, constants, workflow and examples after upstream changes. New data can change the ranking.
