---
name: morphe-patch-validation
description: Validate Morphe Android patch and extension PRs. Use when reviewing fingerprints, smali hooks, resources, settings, patch dependencies, version gates, Gradle CI, .mpp builds or Morphe Desktop CLI checks before upstream submission.
---

# Validate the patch and its bundle

Read upstream `CONTRIBUTING.md` and the current build workflow. Use the [preflight planner](../morphe-pr-preflight/SKILL.md) to identify the candidate, apps and example failures. Keep the source SHA, bundle digest, patch selection and input app versions together.

## Hooks

Trace each edited Kotlin patch from registration to the injected call and the Java/Kotlin extension implementation. Apply the [review checks](references/review.md) to touched paths. Check the same call with optional dependencies absent and with other patches modifying the same method. Verify every branch has a valid return type and live registers. Add a regression test that fails for the old defect and exercises the fix, including a negative control. Keep existing tests meaningful.

### Challenge the hook

- Write a short table of original input, setting state and expected return for every branch. Include null or empty data when allowed. Inspect the transformed method after all patches. A unique fingerprint can select the wrong method.
- Compare the patched output for the lowest functional version with the closest unsupported version. For each supported version prove an observable effect with the feature on. Check for an expected skip only on the unsupported side. Compare both sides of any changed compatibility declaration with the base.
- Challenge the test with an old build or a broken fixture. A check for a source string, a green task with no executed assertions or a screenshot of a toggle cannot verify dispatch. For a missing preference use [setting tracing](../morphe-create-patch/SKILL.md). Route unexpected skips or verifier failures to [debugging](../morphe-debug-patch/SKILL.md).

### Verify data flow and persistence

Use [the adversarial review matrix](references/review.md#try-a-plausible-wrong-implementation) on the final transformed method and packaged resources. Trace one actual input through the disputed branch, including where the value is overwritten or forwarded. Pair a positive test with a nearby input that should bypass the hook. Exercise both supported paths if the same behavior has independent implementations.

For JSON changes identify whether the match is an instruction descriptor, a local reader or writer, a remote request or an event callback. Require evidence at the appropriate boundary. Test missing and malformed fields separately. For imports compare stored state before rejection, after rejection and after restart. For remote data verify the outgoing arguments and the response owner on retry.

## Build

Use the PR checkout and the Gradle wrapper with JDK 21 for the audited workflow. Compare with the current workflow. Run the corresponding commands in order. If a task is missing on an older fork, identify that difference and test the integration with the intended target in an isolated checkout.

```sh
./gradlew :patches:checkStringResources --no-daemon
./gradlew :patches:test \
  :extensions:shared:library:testDebugUnitTest \
  :extensions:shared-youtube:library:testDebugUnitTest \
  :extensions:assistant:library:testDebugUnitTest \
  :extensions:reddit:testDebugUnitTest \
  :extensions:youtube:testDebugUnitTest \
  :extensions:music:testDebugUnitTest --no-daemon
./gradlew :patches:buildAndroid -PpatchesName="Morphe Test Build" --no-daemon
```

Check actual reports for the expected suite and failing-before/passing-after behavior. Separate cached results from fresh execution. Inspect test counts, failures, skipped tests, missing inputs and `NO-SOURCE`. Resolve dependency access through existing authorized configuration. Report unavailable credentials without printing them. Run Android packaging **last** because later JVM tasks can overwrite the archive without DEX. Identify the freshly built .mpp in `patches/build/libs`, inspect its DEX entries with `unzip -l` and record its SHA-256. Repackage after any further JVM work. When using CI, verify the job, SHA and downloaded artifact first.

## Compatibility

1. Check `patches/src/main/kotlin/app/morphe/patches/{youtube,music,reddit}/shared/Constants.kt` at the candidate and each patch's actual `compatibleWith`, targets, version checks and dependencies. Note minSdk, APK versus APKM, extra legacy targets and each version split. Select authorized unmodified inputs. Do not commit binaries.
2. Test minimum and maximum recommended targets per affected app. On the latest non-experimental **and** latest experimental target where declared, patch with Morphe Desktop CLI `--validate`. Confirm the installed CLI syntax via its help. Record version, inputs, switches, selections and the full validation outcome. Fail on errors or ambiguous single-target fingerprints. Review intentional multi-matches. Slow fingerprints alone are advisory. Keep optional experimental device testing separate from required CLI validation.
3. Confirm the hook actually ran. A version gate may log and skip. Exercise both sides of changed boundaries. When determining the earliest working target, use an isolated diagnostic build with the gate removed and CLI `-f` as upstream describes. Retest the unmodified candidate and keep diagnostic edits out of the PR.
4. Apply a normal selection, then a minimal selection with only required dependencies and an interacting selection. Include exclude/repatch cases where settings or optional patches changed. Compare logs, output and fresh startup. Record failures by stage, including patching, verification, install and first affected screen.

## Install

Check installation mode, package id, signatures, split completeness, API and ABI. For manifest-sensitive changes test the claimed install modes. Root mounting keeps the stock manifest. Verify startup and the first touched route without relying on a newly added component, permission or provider there. Preserve existing accounts and data. Use separate disposable profiles for clean-install or incompatible signatures.

Continue with [runtime regression](../morphe-runtime-regression/SKILL.md). Report build, CLI and device results independently as specified in [preflight](../morphe-pr-preflight/SKILL.md).
