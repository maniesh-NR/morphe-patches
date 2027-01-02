---
name: morphe-runtime-regression
description: Run live Android regression tests for Morphe YouTube, YouTube Music and Reddit PRs. Use for signed-in or signed-out testing, settings, feeds, menus, comments, playback, rendering, lifecycle, network and cross-patch interactions on emulators or devices.
---

# Exercise the patched app

Read the PR acceptance criteria, the [preflight plan](../morphe-pr-preflight/SKILL.md) and the [validated bundle and version matrix](../morphe-patch-validation/SKILL.md). Use the [case library](references/cases.md) for every applicable case. Treat the linked fixes as examples of triggers to reproduce.

## Baseline

1. Record base, head, build ID, bundle and patched app digests, package, version, API, ABI, window size, locale, theme, network, renderer, account state, selected patches and setting values. Check the installed package and version on the intended device. Verify the feature exists in that build. Reuse a matched upstream control with the same app, settings and content.
2. For a fix, reproduce the original trigger on the control, then on the candidate. If the original issue is intermittent, record attempts and observations for each build. For a feature, define observable expected behavior, an unaffected neighboring action and the off state. Confirm the underlying action and destination, beyond the visible button.
3. Compare patch omitted, present with all options off, enabled, then disabled again. Test the default and the interacting setting or patch most likely to conflict. Reopen and cold-start after each restart-required setting. For persisted state, upgrade without clearing data, relaunch twice and check reset on a disposable profile. Watch for extra requests, listeners, threads and storage when off.
4. Repeat a real A → B → A transition with distinct items. Scroll away and back to force recycling, rotate, background and resume, use Back, reopen and repeat rapidly. Check identity, focus, scroll anchor, duplicate events, playback and responsive touch targets. Capture log output for the operation, including startup and process death. Inspect crashes, ANRs, verifier errors, failed hooks, repeated exceptions and stale callbacks.
5. Test minimum and maximum recommended app versions. Exercise API or app-version boundaries touched by the change, plus experimental device coverage when available. Prioritize pairs that share a hook, setting or cache. Record precise gaps for unavailable server variants, signed-in states, form factors or targets.

## Challenge a live pass

Use [adversarial checks](../morphe-pr-preflight/references/adversarial.md) to challenge the likeliest confounder. Compare A and B by their anonymous stable identity, not a recycled position or shared label. Verify a positive effect and its nearest negative control. Distinguish a hidden view from a removed action and an empty screen from an empty data set. A logged click proves invocation only. If an action is unapproved, record that its effect remains untested.

For intermittent failures, use the same sequence and timing on the control and candidate. Record failures over attempts on each. A clean rerun does not erase an observed failure. Follow [debugging](../morphe-debug-patch/SKILL.md) to separate the app, the emulator and server behavior.

### Replay the ambiguous route

For each relevant `comment_clues` or `json_clues` entry, choose the paired tests in [the case library](references/cases.md#when-the-diff-hides-the-trigger). Confirm which renderer, input source and owner were actually active. If the exact variant is unavailable, record the fixture result and the live gap separately.

Compare the initial state, first bind, completion, dismissal and next bind. Use distinguishable anonymous A and B identifiers. For events that may fire twice, count effects and identify their recipients. A final screenshot can hide an incorrect intermediate write, duplicate dispatch or background retry.

## Device evidence

Use authorized devices and accounts. Preserve sign-in and existing data. Prefer a separate test profile for destructive flows. Never clear app data, remove accounts or change live history, posts, votes, subscriptions or playlists without applicable authorization. If the action would change account data, validate the non-mutating portion and record the remaining gap. Avoid collecting credentials, identifiers and tokens.

For ADB, set `SERIAL` and `PKG` explicitly. Start a time-bounded capture just before the trigger. Keep raw logs private and stop capture after reproduction. A process-only filter can miss early crashes and restarts.

```sh
adb -s "$SERIAL" shell getprop ro.build.version.sdk
adb -s "$SERIAL" shell dumpsys package "$PKG" | grep -E 'versionName=|versionCode='
adb -s "$SERIAL" logcat -v threadtime -T 1 AndroidRuntime:E ActivityManager:W ActivityTaskManager:W '*:S'
```

Add relevant app log tags from the tested checkout. Check the app's own error reports if available. Use redacted before/after screenshots, short recordings, sanitized logs or test output tied to the exact build. Never publish raw device dumps. Mark synthetic views and fixtures as such. Require an observed server-delivered surface to claim live coverage.

Report the [preflight evidence table](../morphe-pr-preflight/SKILL.md). State which action and outcome each artifact proves, which failed, and what remains unobserved.
