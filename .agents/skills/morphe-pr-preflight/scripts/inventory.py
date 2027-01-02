#!/usr/bin/env python3
"""Recount upstream fixes or stream a tab-separated regression inventory."""
import argparse
from collections import Counter
import csv
import json
import re
import sys

from plan import FIX, classify, git, released, resolve

PATH_GROUPS = {
    "extensions": r"^extensions/",
    "patches": r"^patches/",
    "fingerprints": r"Fingerprints?\.kt$",
    "shared": r"^extensions/shared|/patches/shared/",
    "resources": r"/res(?:ources)?/",
    "tests": r"/src/(?:test|androidTest)/",
    "proto": r"\.proto$",
}


def scan(history, changelog):
    releases = released(changelog)
    rows = []
    counts = Counter(dict.fromkeys(
        ["fix_subjects", "linked_reachable", "empty", "both", *PATH_GROUPS], 0))
    commits = 0
    for record in history.split("\x1e"):
        if not record.strip():
            continue
        header, *paths = record.splitlines()
        sha, _, subject = header.partition("\t")
        paths = [path for path in paths if path]
        commits += 1
        linked = sha in releases
        labeled = bool(FIX.match(subject))
        if not (linked or labeled):
            continue
        releases.pop(sha, None)
        if labeled:
            counts["fix_subjects"] += 1
            if not paths:
                counts["empty"] += 1
            groups = {group for group, pattern in PATH_GROUPS.items()
                      if any(re.search(pattern, p) for p in paths)}
            if {"patches", "extensions"} <= groups:
                groups.add("both")
            counts.update(groups)
        if linked:
            counts["linked_reachable"] += 1
        source = ("fix+log" if linked else "fix") if labeled else "log"
        apps, cases, _ = classify(paths)
        rows.append([sha, source, subject, ",".join(apps), ",".join(cases), "|".join(paths)])
    for sha, subject in releases.items():
        rows.append([sha, "unresolved-link", subject, "", "", ""])
    counts["commits"] = commits
    counts["unresolved_links"] = len(releases)
    counts["unique_log_links"] = counts["linked_reachable"] + len(releases)
    return counts, rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", required=True, help="upstream ref or full SHA")
    parser.add_argument("--tsv", action="store_true", help="print cases instead of totals")
    args = parser.parse_args()
    try:
        if git("rev-parse", "--is-shallow-repository").strip() == "true":
            parser.error("full history required, use an unshallow checkout")
        sha = resolve(args.ref)
        log = git("log", "--format=%x1e%H%x09%s", "--name-only", "--no-renames", sha, "--")
        changelog = git("show", sha + ":CHANGELOG.md")
        counts, rows = scan(log, changelog)
    except (ValueError, OSError) as error:
        parser.error(str(error))
    if args.tsv:
        out = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
        out.writerow(["sha", "source", "subject", "apps", "cases", "paths"])
        out.writerows(rows)
    else:
        print(json.dumps({"ref": sha, **counts}, indent=2, sort_keys=True))


if __name__ == "__main__":
    main()
