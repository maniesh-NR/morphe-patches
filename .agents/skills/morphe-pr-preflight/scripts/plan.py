#!/usr/bin/env python3
"""Plan tests from a Morphe PR. Read Git objects or an exported list of paths."""
import argparse
import json
from pathlib import Path, PurePosixPath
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
    "Window": (
        r"glass|ambient|theme|inset|layout|orientation|portrait|landscape|fullscreen|statusbar|"
        r"miniplayer|navigation|overlay"
    ),
    "Playback": (
        r"player|playback|autoplay|scrub|shorts|seek|quality|speed|queue|pip\b|pictureinpicture|"
        r"subtitle|captions?|sponsorblock|audio|volume|cast"
    ),
    "Identity": r"account|gms|microg|auth|ghost|history|watched|privacy|incognito|whitelist|login|signin",
    "Payloads": r"\.proto$|protobuf|innertube|storyboard",
    "Lifecycle": r"lifecycle|callback|listener|session|async|coroutine|executor",
    "Requests": (
        r"download|export|network|fetch|request|webpage|client|spoof|stream|api/|cache|http|lyrics|"
        r"translate|commentreader|openchannel"
    ),
}
# Content clues supplement filenames. Only inspect added/deleted implementation lines.
# Never include source text from the candidate in a report.
CLUES = {
    "Settings": r"\b(?:Settings|\w+Setting|SharedPreferences|Preference\w*|\w+Preference|morphe_\w+)\b",
    "Identity": (
        r"\b(?:AuthUtils|authHookPatch|AccountManager|isSignedIn|isLoggedIn|isIncognito|isPremium|"
        r"GmsCore(?:Support)?|MicroG(?:Support)?)\b"
    ),
    "Window": (
        r"\b(?:View|ViewGroup|LayoutParams|onLayout|onDraw|setVisibility|onMeasure|setPadding|"
        r"WindowInsets|RecyclerView|Canvas)\b"
    ),
    "Lifecycle": (
        r"\b(?:on(?:Resume|Pause|Destroy|Stop|Start|DetachedFromWindow|AttachedToWindow|"
        r"ConfigurationChanged|BindViewHolder|SaveInstanceState|ActivityResult)|WeakReference|"
        r"removeCallbacks|postDelayed|synchronized|volatile|Thread|Future|Executor\w*|"
        r"ConcurrentHashMap|CoroutineScope|runOn\w+Thread)\b"
    ),
    "Requests": (
        r"\b(?:HttpURLConnection|URLConnection|OkHttpClient|IOException|fetch|sendRequest|"
        r"setRequestProperty|Requester|HttpClient|openConnection|\w+_CACHE)\b"
    ),
    "Payloads": r"\b(?:JSONObject|JSONArray|parseFrom|parseDelimitedFrom|ByteString|CodedInputStream)\b",
    "Feed": r"\b(?:\w*FilterGroup\w*|LithoFilter|isFiltered|RenderNext\w*|Litho|\w+Filter)\b",
    "Hooks": (
        r"\b(?:\w*Fingerprint|instructionMatches|addInstructions?|addPatchInterface|clearMatch|"
        r"versionCheckPatch|is_\d[\w_]*_or_greater|compatibleWith)\b"
    ),
    "Install": (
        r"\b(?:AndroidManifest|uses-permission|setPackageName|setPackage|providerAuthorities|"
        r"isPackageNameOriginal|firstInstallTime|resourceXml)\b"
    ),
}
CLUES = {name: re.compile(pattern) for name, pattern in CLUES.items()}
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
        if (p in {"gradlew", "gradlew.bat", ".gitmodules"} or p.startswith((".github/", "gradle/"))
                or p.endswith((".gradle.kts", ".gradle", ".properties"))):
            notes.add("Review build or workflow effects and rerun the affected jobs.")
        if p.endswith((".apk", ".apkm", ".aab", ".mpp", ".keystore", ".jks", ".key")):
            notes.add("Potential binary or private material in diff. Verify provenance and remove unintended files.")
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


def changed_code(diff):
    """Use both sides of each hunk, excluding headers, context and comment-only lines."""
    for line in diff.splitlines():
        if not line.startswith(("+", "-")) or line.startswith(("+++ ", "--- ")):
            continue
        code = line[1:].lstrip()
        if not code or code.startswith(("//", "/*", "*", "<!--")):
            continue
        yield code


def version_gates(diff):
    return sorted({gate for code in changed_code(diff)
                   for gate in re.findall(r"\bis_(\d{1,4}(?:_\d{1,4}){1,3})_or_greater\b", code)})


def diff_cases(diff):
    cases = set()
    for code in changed_code(diff):
        for case, pattern in CLUES.items():
            if case not in cases and pattern.search(code):
                cases.add(case)
    return sorted(cases)


def exported_paths(lines):
    paths = []
    for line in lines:
        raw = line.rstrip("\r\n").replace("\\", "/")
        if not raw.strip():
            continue
        path = PurePosixPath(raw)
        if (path.is_absolute() or ".." in path.parts or not path.name
                or re.match("^[a-zA-Z]:", raw) or "\t" in raw or " => " in raw):
            raise ValueError("export one repository-relative path per line, both sides of moves")
        paths.append(str(path))
    return list(dict.fromkeys(paths))


def matrix(source, gates=()):
    """Extract literal AppTarget declarations, keeping opt-in legacy targets separate."""
    source = re.sub(r"//[^\n]*|/\*.*?\*/", "", source, flags=re.S)
    groups = re.split(r"\bval\s+COMPATIBILITY_\w+\s*=", source)[1:]
    if len(groups) != len(re.findall(r"\bval\s+COMPATIBILITY_", source)):
        raise ValueError("unsupported compatibility declaration")
    if not groups:
        raise ValueError("no compatibility declaration")
    stable, experimental, extra = [], [], []
    for i, group in enumerate(groups):
        if i and ".including(" not in group:
            raise ValueError("unrecognized alternative compatibility group")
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

    pairs = {}
    candidates = sorted(stable + experimental, key=key)
    for gate in gates:
        split = tuple(map(int, gate.split("_")))
        below = [t for t in candidates if key(t) < split]
        above = [t for t in candidates if key(t) >= split]
        pairs[f"is_{gate}_or_greater"] = {
            "below": below[-1]["version"] if below else None,
            "at_or_above": above[0]["version"] if above else None,
        }
    return {"min": min(stable, key=key), "max": max(stable, key=key),
            "latest_experimental": max(experimental, key=key) if experimental else None,
            "check_separately": extra, "boundary_versions": pairs}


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
        if args.paths_from == "-":
            paths = exported_paths(sys.stdin)
        else:
            with Path(args.paths_from).open(encoding="utf-8-sig") as source:
                paths = exported_paths(source)
        base = head = merge = None

        def read(path):
            return Path(path).read_text(encoding="utf-8")
    else:
        if git("rev-parse", "--show-prefix").strip():
            raise ValueError("run the planner from the repository root")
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
    signals, gates = [], []
    if head:
        if resolve("HEAD") != head:
            notes.append("Checked-out HEAD differs from the planned SHA. Verify the actual build input.")
        if git("status", "--porcelain", "--untracked-files=normal"):
            notes.append("Uncommitted or untracked files are outside this plan. Isolate the build inputs.")
        if apps:
            diff = git("diff", "--no-ext-diff", "--no-textconv", "--no-renames", "--no-color",
                       "--unified=0", merge, head, "--", "patches/src/main", "extensions",
                       ":(exclude,glob)**/src/test/**", ":(exclude,glob)**/src/androidTest/**",
                       ":(exclude,glob)**/values-*/**")
            signals = diff_cases(diff)
            gates = version_gates(diff)
            if gates and len(apps) > 1:
                notes.append("Assign version gates to their actual app before selecting boundary versions.")
            cases = sorted(set(cases).union(signals))
    versions = {}
    for app in apps:
        target_path = CONSTANTS.format(app)
        if target_path in paths:
            notes.append(f"{app} compatibility changed. Compare old and new targets, SDKs and version gates.")
        try:
            versions[app] = matrix(read(target_path), gates if len(apps) == 1 else ())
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
        notes.append("Path list only. No changed-line checks. Verify SHAs, completeness and target files in the PR checkout.")
    elif git("rev-parse", "--is-shallow-repository").strip() == "true":
        notes.append("Shallow repository. Fetch full history before relying on file matches.")
    if base and merge != base:
        notes.append("Base has advanced. Review integration against its tip before submission.")
    matches = related(paths, apps, fixes, base, args.limit)
    if base and apps and args.limit and not any(row["match"] == "file" for row in matches):
        notes.append("No exact-file fix found in the supplied base. Check its history and review topic matches manually.")
    return {"status": "PLAN ONLY", "base": base, "head": head, "merge_base": merge,
            "files": len(paths), "cases": cases, "diff_clues": signals if head else None,
            "gate_clues": [f"is_{g}_or_greater" for g in gates], "targets": versions, "notes": notes,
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
