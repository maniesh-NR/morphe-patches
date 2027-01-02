#!/usr/bin/env python3
"""Plan tests from a Morphe PR. Read Git objects or an exported list of paths."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import sys

APPS = ("youtube", "music", "reddit")
CONSTANTS = "patches/src/main/kotlin/app/morphe/patches/{}/shared/Constants.kt"
# These labels match headings in the two companion skills.
CASES = {
    "Settings": r"settings|preference|strings\.xml|arrays\.xml|resources/|locale|dialog",
    "Feed": r"feed|litho|rendernext|filter|shelf|thumbnail|postimage|posttext|community|cardlayout",
    "Comments": r"comment|repl(?:y|ies)|livechat",
    "Actions": r"flyout|menu|toolbar|navigation|actionbar|button|openchannel|markaswatched",
    "Window": r"glass|ambient|theme|inset|layout|orientation|portrait|landscape|fullscreen|statusbar|miniplayer|navigation|overlay",
    "Playback": r"player|playback|shorts|seek|quality|speed|queue|pip\b|pictureinpicture|subtitle|captions?|sponsorblock|audio|volume|cast",
    "Identity": r"account|gms|microg|auth|ghost|history|watched|privacy|incognito|whitelist|login|signin",
    "Requests": r"download|export|network|fetch|request|webpage|client|spoof|stream|api/|cache|http|lyrics|translate|commentreader|openchannel",
}
FIX = re.compile(r"^\s*fix(?:\(|!?:|\s)", re.I)
URL = "https://github.com/MorpheApp/morphe-patches/commit/"


def git(*args):
    result = subprocess.run(["git", *args], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if result.returncode:
        raise ValueError(result.stderr.decode(errors="replace").strip() or "Git command failed")
    return result.stdout.decode(errors="replace")


def resolve(ref):
    return git("rev-parse", "--verify", "--end-of-options", ref + "^{commit}").strip()


def classify(paths):
    apps, cases, notes = set(), set(), set()
    for path in paths:
        p = path.lower()
        if p.startswith(".agents/") or p.endswith(".md"):
            continue
        if re.search(r"/values-[^/]+/(?:.*/)?(?:strings|arrays)\.xml$", p):
            notes.add("Inspect qualified resources. Leave translations to Crowdin.")
        if p in {"patches-list.json", "patches-bundle.json"}:
            notes.add("Check generated release metadata for unintended changes.")
        if p.startswith((".github/", "gradle/")) or p.endswith((".gradle.kts", ".gradle", ".properties")):
            notes.add("Review build or workflow effects and rerun the affected jobs.")
        if not p.startswith(("extensions/", "patches/")):
            continue
        # Prefer the module over embedded package names and test fixture names.
        module = re.search(r"^(?:extensions/|patches/src/[^/]+/kotlin/app/morphe/patches/|"
                           r"patches/src/[^/]+/resources/addresources/values[^/]*/)([^/]+)/", p)
        area = module[1] if module else None
        if area in APPS:
            apps.add(area)
        elif area in ("shared-youtube", "sponsorblock"):
            apps.update(("youtube", "music"))
        else:
            apps.update(APPS)
            notes.add("Trace shared or unmapped paths to consumers and narrow the matrix with evidence.")
        if p.startswith("patches/") and p.endswith(".kt"):
            cases.add("Hooks")
        if "androidmanifest" in p or "gms" in p or "microg" in p or "packagename" in p:
            cases.add("Install")
        for name, pattern in CASES.items():
            if re.search(pattern, p):
                cases.add(name)
    if apps:
        cases.add("Baseline")
    if "music" in apps:
        cases.add("Music")
    if "reddit" in apps:
        cases.add("Reddit")
    if not apps:
        notes.add("No app path detected. Check for indirect effects before scoping out device tests.")
    if any(p == "AGENTS.md" or p.startswith(".agents/") for p in paths):
        notes.add("Fork tooling in diff. Exclude it from the upstream feature PR.")
    return sorted(apps), sorted(cases), sorted(notes)


def matrix(source):
    """Extract literal AppTarget declarations, keeping opt-in legacy targets separate."""
    source = re.sub(r"//[^\n]*|/\*.*?\*/", "", source, flags=re.S)
    groups = re.split(r"\bval\s+COMPATIBILITY_\w+\s*=", source)[1:]
    if not groups:
        raise ValueError("no compatibility declaration")
    stable, experimental, extra = [], [], []
    for i, group in enumerate(groups):
        bodies = re.findall(r"\bAppTarget\s*\(([^()]*)\)", group)
        if not bodies or len(bodies) != len(re.findall(r"\bAppTarget\s*\(", group)):
            raise ValueError("unrecognized AppTarget declaration")
        for body in bodies:
            version = re.search(r'\bversion\s*=\s*"(\d+(?:\.\d+)+)"\s*(?:,|$)', body)
            sdk = re.search(r"\bminSdk\s*=\s*(\d+)\s*(?:,|$)", body)
            flag = re.search(r"\bisExperimental\s*=\s*(true|false)\s*(?:,|$)", body)
            if not version or not sdk or ("isExperimental" in body and not flag):
                raise ValueError("nonliteral target")
            target = {"version": version[1], "minSdk": int(sdk[1])}
            if i:
                extra.append(target)
            elif flag and flag[1] == "true":
                experimental.append(target)
            else:
                stable.append(target)
    if not stable:
        raise ValueError("no recommended versions")

    def key(t):
        return tuple(map(int, t["version"].split(".")))

    return {"min": min(stable, key=key), "max": max(stable, key=key),
            "latest_experimental": max(experimental, key=key) if experimental else None,
            "check_separately": extra}


def released(changelog):
    """Index both old and new section headings. Prefer the newest mention."""
    fixes = {}
    active = False
    for line in changelog.splitlines():
        if line.startswith("#"):
            active = line.startswith("### ") and line.endswith("Bug Fixes")
        elif active and line.startswith("* "):
            link = re.search(r"/commit/([0-9a-f]{40})", line)
            if link:
                title = line[2:].split(" ([")[0].replace("**", "")
                fixes.setdefault(link[1], title)
    return fixes


def related(paths, apps, fixes, base, limit):
    # Ignore common aggregation files so settings and translations do not swamp the results.
    files = [p for p in paths if p.startswith(("patches/", "extensions/"))
             and Path(p).name not in {"Settings.java", "strings.xml", "arrays.xml", "Constants.kt"}]
    if not files or not limit:
        return []
    result = {}
    if base:
        log = git("--literal-pathspecs", "log", "--no-merges", "--format=%H%x09%s",
                  base, "--", *files)
        for row in log.splitlines():
            sha, _, title = row.partition("\t")
            if sha in fixes or FIX.match(title) or re.search(r"\b(fix(es|ed)?|crash(es)?|fails?)\b", title, re.I):
                result[sha] = {"match": "file", "subject": title, "url": URL + sha}
    words = set()
    for path in files:
        stem = re.sub(r"(?:Patch|Filter|Test|Utils|Fingerprint[s]?)$", "", Path(path).stem)
        words.update(x.lower() for x in re.findall(r"[A-Z]?[a-z]+", stem) if len(x) >= 4)
    words -= {"patch", "test", "utils", "view", "settings", "shared", "helper", "video", "layout"}

    def score(title):
        return len(words.intersection(re.findall(r"[a-z]+", title.lower())))

    def compatible(title):
        lower = title.lower()
        named = set()
        if re.search(r"\breddit\b", lower):
            named.add("reddit")
        if re.search(r"\b(?:youtube|yt) music\b", lower):
            named.add("music")
        if re.search(r"\b(?:youtube|yt)\b(?! music)", lower):
            named.add("youtube")
        return not named or bool(named.intersection(apps))

    matches = [(score(title), sha, title) for sha, title in fixes.items()
               if sha not in result and compatible(title)]
    for n, sha, title in sorted(matches, key=lambda row: -row[0]):
        if n < 1:
            break
        result[sha] = {"match": "topic", "subject": title, "url": URL + sha}
    return sorted(result.values(), key=lambda r: (r["match"] != "file", -score(r["subject"])))[:limit]


def plan(args):
    if args.paths_from:
        if args.head:
            raise ValueError("--head requires --base")
        source = sys.stdin if args.paths_from == "-" else Path(args.paths_from).open(encoding="utf-8")
        with source:
            paths = [line.rstrip("\r\n") for line in source if line.strip()]
        base = head = merge = None

        def read(path):
            return Path(path).read_text(encoding="utf-8")
    else:
        base, head = resolve(args.base), resolve(args.head or "HEAD")
        try:
            merge = git("merge-base", base, head).strip()
        except ValueError as error:
            raise ValueError("no merge base, fetch the full PR and base history") from error
        changed = git("diff", "--no-renames", "--name-only", "-z", merge, head, "--")
        paths = [p for p in changed.split("\0") if p]

        def read(path):
            return git("show", head + ":" + path)
    if not paths:
        raise ValueError("empty diff or path list, verify base and head")
    apps, cases, notes = classify(paths)
    versions = {}
    for app in apps:
        try:
            versions[app] = matrix(read(CONSTANTS.format(app)))
        except (OSError, ValueError) as error:
            versions[app] = None
            notes.append(f"{app} targets unknown. Inspect Constants.kt manually ({error}).")
    try:
        changelog = git("show", base + ":CHANGELOG.md") if base else read("CHANGELOG.md")
        fixes = released(changelog)
    except (OSError, ValueError):
        fixes = {}
    if not fixes:
        notes.append("No release index. Consult references/history.md and upstream history.")
    if base is None:
        notes.append("Path list only. Confirm SHAs and read target files from the PR checkout.")
    elif git("rev-parse", "--is-shallow-repository").strip() == "true":
        notes.append("Shallow repository. Fetch full history before relying on file matches.")
    if base and merge != base:
        notes.append("Base has advanced. Review integration against its tip before submission.")
    matches = related(paths, apps, fixes, base, args.limit)
    if base and apps and args.limit and not any(row["match"] == "file" for row in matches):
        notes.append("No exact-file fix found in the supplied base. Check its history and review topic matches manually.")
    return {"status": "PLAN ONLY", "base": base, "head": head, "merge_base": merge,
            "files": len(paths), "cases": cases, "targets": versions, "notes": notes,
            "related_fixes": matches}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--base", help="exact upstream base ref or SHA")
    mode.add_argument("--paths-from", help="one repository-relative path per line, or - for stdin")
    parser.add_argument("--head", help="committed PR ref or SHA (default HEAD)")
    parser.add_argument("--limit", type=int, default=6, help="maximum related fixes")
    args = parser.parse_args()
    if args.limit < 0:
        parser.error("--limit must be nonnegative")
    try:
        print(json.dumps(plan(args), indent=2, ensure_ascii=False))
    except (OSError, ValueError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
