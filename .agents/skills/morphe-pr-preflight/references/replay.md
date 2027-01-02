# Test the planner against landed changes

Use this when editing the planner or checking what its suggestions can miss. For an actual PR, start with its requirements and the [preflight workflow](../SKILL.md).

## Reproduce the comparison

From a full upstream checkout containing [9358928](https://github.com/MorpheApp/morphe-patches/tree/93589287d5e4834f60526f16535afd9e5ac53e93), set `SKILL` to the absolute path of the trusted preflight skill on the fork. The [replay script](../scripts/replay.py) reads committed objects without checking them out or executing upstream code.

```sh
python3 -B "$SKILL/scripts/replay.py"
python3 -B "$SKILL/scripts/replay.py" --all
```

- The default checks 236 expectations across 231 unique commits. The [manifest](replay.tsv) uses full SHAs. In the stress group a plain label requires a direct match and `?` requires a comment-only suggestion. In negative controls `!` forbids a direct match. The script exits nonzero for violations or unreadable inputs.
- The broad and holdout rows each name one relevant case chosen from the described behavior. Review missing labels in `manual_review`. These samples measure selection of a particular case. Other suggested cases can be useful or irrelevant. A direct hit can come from the path alone.
- `--all` also replays the rest of the snapshot's fix subjects and the 105 `other` rows. Those rows are supplemental repairs under other prefixes, including patching, build, lint, resource and feature fixes. They have no scored expectation. Count each commit once even when several checks refer to it. Compare merge commits with their first parent.

## Results on 2027-01-02

The pinned upstream history contained 5,362 commits. Replayed 2,182 fix subjects and 105 separately selected repairs, for 2,287 unique changes. Two had no changed paths. The other repairs were screened for defect language and chosen by subject. This expands the [earlier inventory](history.md) without treating every non-fix commit as a bug.

The measured run used GitHub file lists and changed lines, with both sides of moves. Seven absent implementation patches were reconstructed from the corresponding file revisions. Test code and qualified translations were excluded from line analysis as in the planner. The local Git command above uses zero-context diffs. Git versions and hunk boundaries can change lexical matches. Compare the same inputs on both versions.

| Sample | Earlier direct matches at [112e39a](https://github.com/maniesh-NR/morphe-patches/commit/112e39a6aa865300e63ee83b5d5d766898b2ee08) | Revised direct matches | Additional comment suggestions | Still missing |
| --- | ---: | ---: | ---: | ---: |
| Development sample | 96 / 128 | 113 / 128 | 8 | 7 |
| Separate comparison sample | 44 / 64 | 46 / 64 | 7 | 11 |
| Combined | 140 / 192 | 159 / 192 | 15 | 18 |

The samples use every 32nd fix in the pinned GitHub listing at offsets 13 and 25 for development and 5 for the separate comparison. The manifest fixes the selected rows after exclusions such as unclear targets, overlaps and CI-only changes. The comparison labels were scored after tuning. These counts measure the selected cases only. They cannot estimate the probability of finding an arbitrary bug. Across the 192 rows the total number of direct case suggestions grew from 790 to 825. No previously matched target label was lost on these rows.

The targeted checks passed **22 direct matches, 10 comment-only suggestions and 12 exclusions**. They were selected to exercise the rules. Some exclusions deliberately revisit the same changes. The earlier 24-case exercise did not preserve its exact inputs, so this is a new benchmark. For example, [secondary post fetch](https://github.com/MorpheApp/morphe-patches/commit/064f453d49bd26bdec58adbf4cc8f922610dfa17) and [remounted comments](https://github.com/MorpheApp/morphe-patches/commit/5546a2b9eaaf18292721d8a0b44ee3b87456faaf) supply useful leads in comments. [Album resolution](https://github.com/MorpheApp/morphe-patches/commit/c0b083f87ee26749084cc781f2fc88116e89ce0e) contains a web lookup as well as JSON decoding. Compare [local settings import](https://github.com/MorpheApp/morphe-patches/commit/1aa80510b10cc6d68494235638bc946763eb21c0) before inferring network traffic.

## Where manual review still matters

The full replay surfaced additional comment clues on 895 commits. Of 61 changes with JSON clues, 23 had at least one file without a recognized owner. These are leads to investigate. A zero-context hunk may start inside an unmarked block, and multiline strings, generated sources and unrelated calls in the same file can mislead the scanner.

| Missing information | Check to add manually |
| --- | --- |
| A caller selects the screen or account | Walk out to the entry point. Compare Home and Subscriptions, active and paused Shorts, account states and the alternate renderer. |
| A removed dependency or flag changes the active route | Compare root and non-root selections where applicable. Repatch without the optional dependency, relaunch twice and exercise the first use. |
| A field or parameter changes meaning without changing type | Follow the IDs to the outgoing request and destination. Check queue order, repeated actions and cached titles. |
| The effect is visible only later | Test a delayed response, restart, restored preference, gesture, permission continuation or animation boundary. Inspect the first frame and final result. |

Use the [adversarial checks](adversarial.md) and [runtime cases](../../morphe-runtime-regression/references/cases.md) before deciding coverage. For future changes preserve a fresh comparison set, report its misses and check for extra false positives. Running the planner provides no evidence that a patch builds, installs or works on Android.
