#!/usr/bin/env python3
"""Find candidate setting, preference, extension and injection locations in Morphe."""
import argparse
from collections import defaultdict
import json
from pathlib import PurePosixPath
import re
import subprocess

SOURCES = [":(glob)extensions/**/*.java", ":(glob)extensions/**/*.kt",
           ":(glob)patches/**/*.kt", ":(glob)patches/**/values/**/*.xml"]


def git(*args, grep=False):
    proc = subprocess.run(["git", *args], capture_output=True)
    if proc.returncode and not (grep and proc.returncode == 1):
        raise ValueError(proc.stderr.decode(errors="replace").strip() or "Git command failed")
    return proc.stdout.decode(errors="replace")


def locations(terms, ref):
    if not terms:
        return
    flags = [x for term in sorted(terms) for x in ("-e", term)]
    scope = [] if ref else ["--untracked"]
    hits = git("grep", "-I", "-n", "-z", "--no-color", "--no-textconv", "-F",
               *scope, *flags, *([ref] if ref else []), "--", *SOURCES, grep=True)
    for row in hits.split("\n"):
        if not row:
            continue
        path, number, text = row.split("\0", 2)
        if ref:
            path = path[len(ref) + 1:]
        yield path, int(number), text


def trace(key, ref=None, field=None):
    if not re.fullmatch(r"morphe_[a-zA-Z0-9_]+", key):
        raise ValueError("supply the exact morphe_ setting key")
    if field and not re.fullmatch(r"[A-Z][A-Z0-9_]*", field):
        raise ValueError("expected a constant such as HIDE_EXIT_HINT")
    if git("rev-parse", "--show-prefix").strip():
        raise ValueError("run from the repository root")
    if ref:
        ref = git("rev-parse", "--verify", "--end-of-options", ref + "^{commit}").strip()
    hits = defaultdict(set)
    fields = {field} if field else set()
    classes = set()

    def record(path, line, kind):
        if "/src/test/" in path or "/src/androidTest/" in path:
            kind = "test"
        hits[kind].add(f"{path}:{line}")

    for path, number, text in locations({key}, ref):
        if text.lstrip().startswith(("//", "*", "/*", "<!--")):
            continue
        if path.endswith(".xml"):
            if re.search(r'\bname="' + key + r'(?:_(?:title|summary(?:_on|_off)?|entries|entry_values))?"', text):
                record(path, number, "english_resource")
        elif '"' + key + '"' in text:
            if path.startswith("patches/"):
                record(path, number, "patch_key")
            else:
                record(path, number, "extension_key")
                name = re.search(r"\b([A-Z][A-Z_0-9]*)\s*=\s*new\s+\w*Setting\b", text)
                if name and "/src/main/" in path:
                    fields.add(name[1])

    for path, number, text in locations(fields, ref):
        if not any(re.search(r"\b" + name + r"\b", text) for name in fields):
            continue
        if text.lstrip().startswith(("//", "/*", "*")):
            continue
        record(path, number, "field_reference")
        if path.startswith("extensions/") and "/src/main/" in path:
            stem = PurePosixPath(path).stem
            if stem.endswith("Patch"):
                classes.add(stem)

    for path, number, text in locations(classes, ref):
        if any(re.search(r"\b" + re.escape(name) + r"\b", text) for name in classes):
            if path.startswith("patches/") or "/src/test/" in path or "/src/androidTest/" in path:
                record(path, number, "patch_class_reference")

    notes = []
    if not fields:
        notes.append("No field inferred. Inspect multiline declarations or supply --field.")
    if not hits.get("english_resource"):
        notes.append("Check inherited, generated or missing English strings.")
    if not (hits.get("patch_key") or hits.get("patch_class_reference")):
        notes.append("Trace indirect registration, shared hooks and patch inclusion manually.")
    if not hits.get("test"):
        notes.append("No direct test reference found. Check behavior-level tests separately.")
    return {"source": ref or "working tree including non-ignored untracked source",
            "key": key, "candidate_fields": sorted(fields), "candidate_classes": sorted(classes),
            "locations": {k: sorted(v) for k, v in sorted(hits.items())}, "notes": notes}


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("key")
    cli.add_argument("--field", help="supplement inferred fields with an exact constant")
    cli.add_argument("--ref", help="committed ref to search instead of the working tree")
    args = cli.parse_args()
    try:
        print(json.dumps(trace(args.key, args.ref, args.field), indent=2))
    except (ValueError, OSError) as error:
        cli.error(str(error))
