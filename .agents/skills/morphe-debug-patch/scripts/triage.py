#!/usr/bin/env python3
"""Scan private build, patcher or Android logs on stdin. Emit labels and line numbers only."""
import json
import re
import sys

# Multiple signals can occur in the same run. Avoid blanket matches on "error" and "failed".
RULES = {
    "dependency": (
        r"could not resolve (?:all |[\w.-]+:)|could not (?:get|download) .+\b(?:401|403)\b|"
        r"could not find [\w.-]+:[\w.-]+:"
    ),
    "compile": (
        r"compilation (?:error|failed)|\berror: (?:cannot find symbol|incompatible types)|"
        r"\bunresolved reference\b|\bduplicate class\b"
    ),
    "resources": (
        r"android resource (?:linking|compilation) failed|AAPT2?: error:|"
        r"checkStringResources\s+FAILED|Resources\$NotFoundException|IllegalFormat\w*Exception"
    ),
    "tests": (
        r"\b[1-9]\d* (?:tests? failed|failed\b)|no tests found for given includes|"
        r"\btest\S*\s+>\s+.+\s+FAILED$"
    ),
    "missing-task-output": r"(?:^|\s)> Task .+ (?:NO-SOURCE|SKIPPED)\s*$|\b0 tests? (?:completed|executed|run)\b",
    "build-failure": r"BUILD FAILED\b|execution failed for task|\bFAILURE: Build failed",
    "fingerprint": (
        r"fingerprint.{0,150}(?:does not match|failed to match|not found|no match|match(?:es|"
        r"ed)? (?:multiple|more than one|[2-9]\d*|1\d+|0)\b)|(?:failed to (?:match|resolve)|"
        r"no matching) .{0,90}fingerprint"
    ),
    "patching": r"\bpatch(?:ing)? failed\b|\b(?:PatchException|PatcherException|Failed to apply patch)\b",
    "version-gate": (
        r"\brequires (?:Reddit|YouTube(?: Music)?) [0-9]|\bskipping (?:the )?patch\b|"
        r"\bunsupported (?:app )?version\b"
    ),
    "install": r"\bINSTALL_(?:FAILED|PARSE_FAILED)_\w+|\bFailure \[INSTALL_|\badb: failed to install\b",
    "verifier": r"\bVerifyError\b|\bVerifier rejected class\b|\bRejecting invocation\b",
    "linkage": (
        r"\b(?:NoSuchMethodError|NoSuchFieldError|ClassNotFoundException|NoClassDefFoundError|"
        r"IncompatibleClassChangeError|UnsatisfiedLinkError|AbstractMethodError)\b"
    ),
    "crash": r"\bFATAL EXCEPTION:|\bFatal signal \d+\b|\bOutOfMemoryError\b",
    "cause": r"\bCaused by:\s+\S+",
    "thread-or-window": (
        r"\b(?:CalledFromWrongThreadException|BadTokenException|NetworkOnMainThreadException|WindowLeaked|"
        r"ConcurrentModificationException)\b|\bANR in\b|Input dispatching timed out"
    ),
    "request": (
        r"\b(?:UnknownHostException|SocketTimeoutException|ConnectException|SSLHandshakeException)\b|"
        r"\bHTTP(?:/\d(?:\.\d)?)?\s+[45]\d\d\b"
    ),
    "payload": (
        r"\b(?:JSONException|JsonSyntaxException|JsonParseException|MalformedJsonException|"
        r"InvalidProtocolBufferException|JsonDataException)\b"
    ),
}
PATTERNS = {name: re.compile(regex, re.I) for name, regex in RULES.items()}
COLOR = re.compile(r"\x1b\[[0-9;]*[A-Za-z]")


def scan(lines):
    signals = {}
    total = 0
    for total, line in enumerate(lines, 1):
        clean = COLOR.sub("", line.rstrip())
        for name, regex in PATTERNS.items():
            if regex.search(clean):
                group = signals.setdefault(name, {"count": 0, "first_lines": [], "last_line": 0})
                group["count"] += 1
                if group["count"] <= 5:
                    group["first_lines"].append(total)
                group["last_line"] = total
    return {"status": "CLUES ONLY", "lines_read": total, "signals": signals}


if __name__ == "__main__":
    sys.stdin.reconfigure(errors="replace")
    print(json.dumps(scan(sys.stdin), indent=2))
