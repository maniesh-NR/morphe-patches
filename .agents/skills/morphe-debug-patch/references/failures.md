# Discriminating tests for common failures

Start at the earliest relevant difference. Use [setting tracing](../../morphe-create-patch/SKILL.md) and [hook review](../../morphe-patch-validation/references/review.md) for the suspected path.

| Symptom or log signal | Experiment and interpretation |
| --- | --- |
| Dependency or compilation | Run the same Gradle task on the base with the same JDK, SDK and dependency access. An identical resolution failure points to inputs. A candidate-only unresolved symbol points to module wiring or API drift. Inspect the first compiler diagnostic before the summary. |
| Resource or test failure | Check English string names, escapes, placeholder types, arrays and scope. Compare the failing locale and default. Run the exact failing test alone and in suite order to expose leaked static state. Check skipped tasks, empty reports, filters and actual assertion counts. |
| Green build, missing DEX or feature | Inspect the exact .mpp and digest after all tasks. Compare packaging last with the failing task order. Verify the chosen patch, extension, original target, dependency inclusion and CLI skip messages before changing code. |
| No fingerprint match, ambiguous match or wrong target | Compare owner, return type, stable anchors, match count and matched instruction on both sides of a version boundary. Repeat with other mutators absent and present. A changed index only after the second patch implicates stale matches or ordering. A missing method below a known boundary calls for a gate or legacy fingerprint. |
| Install failure | Check the final package id, minSdk, ABI, splits, signature and installed version against the exact device. Compare a fresh disposable profile. Preserve the signed-in install. Check root versus non-root behavior for added manifest components. |
| VerifyError, linkage or startup crash | Inspect the first rejected method in the final DEX. Trace each branch, exception edge, receiver, wide pair, move-result, cast, return type and injected descriptor. Confirm the extension class is packaged and available on the device API. Exercise the first lazy-load route as well as launch. |
| Toggle absent or ineffective | Trace inclusion, preference category, key, typed setting, availability, restart rule and hook read. Compare old preferences to a disposable fresh profile. If the read is correct but the handler never runs, check the active renderer and the actual injected path. |
| Wrong item, disappearing control or duplicate action | Distinguish selection from dispatch. Compare two visually identical items with different IDs. Record anonymous A/B bindings, rerender, scroll and retry while the first response is delayed. Check listeners, stable identifiers, stale caches and filters on adjacent surfaces. |
| Blank list, stalled playback or failed lookup | Replay a known-good local response and malformed or absent data. Separate request failure, parsing, caching, renderer and account dependence. Verify retry after recovery and no stale writes after leaving. A server outage does not explain a candidate-only crash on a valid fixture. |
| ANR, freeze or intermittent restart | Check process lifetime, main-thread stacks, GC pressure, window ownership and repeated listeners. Compare rapid close/reopen with an idle sequence. Distinguish app process death, planned restart and emulator disconnect using device uptime, PID and crash evidence. |

## Separate data errors from transport errors

| Competing explanations | Controlled test | First useful difference |
| --- | --- | --- |
| Local import vs failed request | Feed the importer a valid object and then a valid prefix followed by an invalid field, with networking absent. | Check the original state immediately and after relaunch. A partial write before rejection points to validation order. |
| Missing result vs provider outage | Compare a documented empty result, a 404 with the provider's normal error shape, an HTML error page and a successful transport carrying an error field. Then replay a valid result for the same item. | Check retry and fallback decisions, including whether a transient failure was cached as a permanent miss. See [lyrics lookup](https://github.com/MorpheApp/morphe-patches/commit/50117da2e8e07bc105835da073978a750934f230). |
| Stale account event vs malformed JSON | With synthetic identities, deliver an initial snapshot, a partial update and a delayed update from the retired session. | Check whether the bad state starts in decoding, event ownership or a later outgoing write. A valid partial update can omit an unchanged field. See [Music presence](https://github.com/MorpheApp/morphe-patches/commit/c54576a84848c751d83dde30d93f7f71d3548f79). |
| Wrong argument vs wrong selection | Use distinct sentinel values of the same type for source and destination. Compare the binding, injected arguments and serialized request in a local fake. | A correct menu with reversed identifiers points to the handoff. See [playlist save](https://github.com/MorpheApp/morphe-patches/commit/a8d1732d41d4e7f007e8d1d6f95dc67d8ccdb6b5). |

On a late crash or lost update, distinguish a destroyed activity from the same activity with a recycled view. Record which generation owned the callback, which thread ran it and whether a replacement owner was present. Confirm the original owner still works while attached.
