---
name: morphe-create-patch
description: Design, implement or extend Morphe patches for YouTube, YouTube Music or Reddit. Use for new patch requests, toggles, preferences, Kotlin fingerprints, injected Java extension behavior and cross-app feature work.
---

# Build a Morphe patch

Read the candidate and current upstream `CONTRIBUTING.md`, the issue and PR template. Work on the requested branch or an isolated branch based on the verified upstream target, normally `MorpheApp/morphe-patches:dev`. Respect local edits and stacked dependencies. Keep fork QA files out of the upstream diff.

## Define the behavior

1. Identify the app, exact entry point, positive trigger, intended effect, unaffected sibling, account and version boundaries, default and restart behavior. Write a small before/after table for omitted, all-off, enabled and enabled with a conflicting option. State what would disprove success.
2. Check existing issues and patches. Use an existing patch for a closely related option when it owns the hook and lifecycle. Follow upstream's discussion requirement for new patches and features. If discussion is missing, flag it before upstream submission. Never open an issue or PR without authorization.
3. Find a real nearby implementation and inspect its current call sites. Choose the app's pattern from [implementation routes](references/routes.md). Trace any reused or proposed key from the repository root with `SKILL` pointing to this directory.

```sh
python3 -B "$SKILL/scripts/trace_setting.py" morphe_hide_exit_hint --ref upstream/dev
python3 -B "$SKILL/scripts/trace_setting.py" morphe_hide_exit_hint --field HIDE_EXIT_HINT
```

Replace the example key. Omit `--ref` for the working tree including non-ignored new files. The [tracer](scripts/trace_setting.py) reports locations only. It looks up to three lines back for Java setting constructors, including enum settings. Verify that the matched literal is the first argument. Check wrappers, duplicate fields, aliases, app-specific owners and same-named classes manually. Use `--field` for indirect declarations. Compare both revisions when a key moves. An empty lookup proves neither uniqueness nor absence. Check companion arrays, title, summary, search, import and reset by hand.

## Implement one end-to-end path

1. Establish a failing behavioral test or a reproducible device trigger and a passing control before editing. Specify the smallest data transformation separately from Android rendering. Match the module's existing test framework.
2. Confirm the actual hook on authorized target builds. Record input types, return contract, thread, timing, owner and when instances are reused. Reuse public project helpers. Use the existing shared hook or stable fingerprint and type filters. Avoid copied obfuscated names and guessed offsets. If inputs are missing, implement independently testable logic and state which hook assumptions remain unverified.
3. Wire the Kotlin patch, explicit dependencies, compatibility and version gates. Make UI availability agree with the actual hook. Keep the Java entry point short. Preserve original values, exceptions and side effects on every unaffected path. Check the setting before allocating, fetching, opening storage or registering listeners. Keep request and UI state scoped to current content, screen and account.
4. Add the setting, default, availability and English resources once. Match existing naming and migration conventions. Check localizable text, accessibility labels, tap areas and RTL. For features without settings, state what selects the patch and test the omitted build. Avoid hand-editing generated release data.
5. Run the new test, then deliberately break its core assumption in a disposable test copy. Verify that the test detects the defect and passes again on the real candidate. When mutation is impractical, use a known-bad fixture or parent build and explain the remaining limitation.

## Challenge the design before expanding it

- Trace one complete action in the current tree. At each step name the input, its owner, the effect, and the value returned when the patch is off. For an injected register follow the value to the exact consuming instruction across branches. A nearby register assignment can be dead. See [implementation routes](references/routes.md#trace-the-value-that-actually-arrives).
- Distinguish a preference that persists locally, a server field that arrives on every refresh and a cached projection of either. Decide which wins on restart, reconnect and account change. Use a fixture where their values disagree. A serializer, comment or setting label alone cannot answer this.
- Split rendering from dispatch. Give two rows identical labels and different IDs. Change one ID or reverse two same-typed arguments in a disposable test. Require the assertion to catch the wrong destination even when the visible order stays correct.

## Verify and hand off

Run [patch validation](../morphe-patch-validation/SKILL.md), [runtime cases](../morphe-runtime-regression/SKILL.md) and the [adversarial checks](../morphe-pr-preflight/references/adversarial.md). Compare the final diff with the intended upstream base. Report changes, dependency and target decisions, test evidence and unresolved assumptions using [PR preflight](../morphe-pr-preflight/SKILL.md). For failures switch to [debugging](../morphe-debug-patch/SKILL.md). Keep temporary diagnostics, private inputs and deliberate mutations out of the submitted branch.
