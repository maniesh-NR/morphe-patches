#!/usr/bin/env python3
"""Find candidate setting, preference, extension and injection locations in Morphe."""
import argparse
from collections import defaultdict, deque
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


def locations(terms, ref, before=0):
    if not terms:
        return
    flags = [x for term in sorted(terms) for x in ("-e", term)]
    scope = [] if ref else ["--untracked"]
    hits = git("grep", "-I", "-n", "-z", "--no-color", "--no-textconv", "-F",
               "-B", str(before), *scope, *flags, *([ref] if ref else []), "--", *SOURCES, grep=True)
    previous = deque(maxlen=before)
    for row in hits.split("\n"):
        if not row or row == "--":
            continue
        path, number, text = row.split("\0", 2)
        if ref:
            path = path[len(ref) + 1:]
        number = int(number)
        if previous and previous[-1][:2] != (path, number - 1):
            previous.clear()
        if not before or any(term in text for term in terms):
            prefix = " ".join(item[2] for item in previous
                              if not item[2].lstrip().startswith(("//", "*", "/*")))
            yield path, number, text, prefix
        previous.append((path, number, text))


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

    # Require the key as the first constructor argument. A nearby default, a
    # second declaration on this line or another file must not donate its field.
    declaration = re.compile(
        r'\b([A-Z][A-Z_0-9]*)\s*=\s*new\s+\w*Setting\s*(?:<[^<>;]*>)?\s*\(\s*"' + key + r'"'
    )
    for path, number, text, prefix in locations({key}, ref, before=3):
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
                if "/src/main/" in path:
                    for name in declaration.finditer(prefix + " " + text):
                        if name.end() > len(prefix):
                            fields.add(name[1])

    for path, number, text, _ in locations(fields, ref):
        if not any(re.search(r"\b" + name + r"\b", text) for name in fields):
            continue
        if text.lstrip().startswith(("//", "/*", "*")):
            continue
        record(path, number, "field_reference")
        if path.startswith("extensions/") and "/src/main/" in path:
            stem = PurePosixPath(path).stem
            if stem.endswith("Patch"):
                classes.add(stem)

    for path, number, text, _ in locations(classes, ref):
        if text.lstrip().startswith(("//", "/*", "*")):
            continue
        if any(re.search(r"\b" + re.escape(name) + r"\b", text) for name in classes):
            if path.startswith("patches/") or "/src/test/" in path or "/src/androidTest/" in path:
                record(path, number, "patch_class_reference")

    notes = []
    if len(hits.get("extension_key", ())) > 1 or len(fields) > 1:
        notes.append("Multiple key locations or fields. Check the app, owner and migration before following references.")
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
