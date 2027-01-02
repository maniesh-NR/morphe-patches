#!/usr/bin/env python3
"""Replay fixed test-selection expectations in a full upstream Git checkout."""
import argparse
from collections import Counter, defaultdict
import csv
import json
from pathlib import Path
import re

from plan import CASES, FIX, analyze_diff, classify, git, implementation_diff, resolve

SNAPSHOT = "93589287d5e4834f60526f16535afd9e5ac53e93"
SUITE = Path(__file__).resolve().parents[1] / "references" / "replay.tsv"


def expectations(path=SUITE):
    seen = set()
    with path.open(encoding="utf-8", newline="") as stream:
        reader = csv.reader(stream, delimiter="\t")
        if next(reader, []) != ["group", "commit", "expectation"]:
            raise ValueError("invalid replay header")
        for group, sha, rule in reader:
            label = rule[1:] if rule.startswith(("!", "?")) else rule
            if (not re.fullmatch("[0-9a-f]{40}", sha) or (group, sha) in seen
                    or group not in {"broad", "holdout", "stress", "negative", "other"}
                    or (group == "other" and rule != "-")
                    or (group != "other" and label not in {*CASES, "Hooks", "Install"})
                    or (group == "negative") != rule.startswith("!")
                    or (rule.startswith("?") and group != "stress")):
                raise ValueError(f"invalid or duplicate expectation on line {reader.line_num}")
            seen.add((group, sha))
            yield group, sha, rule
    if not seen:
        raise ValueError("empty replay suite")


def read_git(sha):
    parent = resolve(sha + "^1")
    paths = git("diff", "--no-renames", "--name-only", "-z", parent, sha, "--").split("\0")
    return [p for p in paths if p], implementation_diff(parent, sha)


def evaluate(rows, read, fixes=None):
    """Score cases without feeding the expected labels or commit subjects to the planner."""
    selected = defaultdict(list)
    for group, sha, rule in rows:
        if group == "other":
            if fixes is not None:
                selected.setdefault(sha, [])  # Separately screened repairs.
        else:
            selected[sha].append((group, rule))
    if fixes is not None:
        for sha in fixes:
            selected.setdefault(sha, [])
    results = defaultdict(Counter)
    misses, failures = [], []
    totals = Counter()
    for sha, checks in selected.items():
        paths, diff = read(sha)
        direct, review, _, routes = analyze_diff(diff)
        cases = set(classify(paths)[1]).union(direct)
        hints = set(review) - cases
        totals["commits"] += 1
        totals["empty_paths"] += int(not paths)
        totals["with_comment_clues"] += bool(hints)
        totals["with_json_clues"] += bool(routes)
        totals["unresolved_json"] += "unresolved" in routes
        for group, rule in checks:
            label = rule.lstrip("?!")
            found = "direct" if label in cases else "review" if label in hints else "missing"
            if group in ("broad", "holdout"):
                results[group][found] += 1
                if found == "missing":
                    misses.append([sha, rule])
                continue
            if rule.startswith("!"):
                ok = found != "direct"
            else:
                ok = found == ("review" if rule.startswith("?") else "direct")
            results[group]["pass" if ok else "fail"] += 1
            if not ok:
                failures.append([sha, rule, found])
    return {"totals": totals, "scores": results, "manual_review": misses, "failures": failures}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--all", action="store_true", help="include all snapshot fixes and supplemental repairs")
    args = parser.parse_args()
    try:
        if git("rev-parse", "--show-prefix").strip():
            raise ValueError("run from the repository root")
        fixes = None
        if args.all:
            if git("rev-parse", "--is-shallow-repository").strip() == "true":
                raise ValueError("full upstream history required")
            log = git("log", "--format=%H%x09%s", resolve(SNAPSHOT), "--")
            fixes = [sha for sha, title in (line.split("\t", 1) for line in log.splitlines())
                     if FIX.match(title)]
        report = evaluate(expectations(), read_git, fixes)
        print(json.dumps(report, indent=2, sort_keys=True))
        return int(bool(report["failures"]))
    except (ValueError, OSError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    raise SystemExit(main())
