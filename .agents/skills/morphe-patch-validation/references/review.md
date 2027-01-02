# Review the paths a patch changes

| Risk | What to inspect | How to expose a regression |
| --- | --- | --- |
| Ambiguous match | Use stable strings, types and built-in instruction filters. Avoid obfuscated names, hand scans, arbitrary first matches and silent null returns. Scope siblings with class fingerprints. | Inspect the intended method on both target shapes. Check count, signature and call site even when compilation passes. See [feed refresh](https://github.com/MorpheApp/morphe-patches/commit/0246ee246fd6258fd841233d2622079412719b0a). |
| Version drift | Separate incompatible legacy shapes with version checks. Keep immediately adjacent filters for required pairs. Allow bounded spacing for harmless moves. | Patch just below and above the split. Confirm the logged skip below the minimum and an executed hook above it. |
| Shared mutations | Verify declared dependencies, clear stale shared matches after code insertion, and inspect final instruction indices. Use matched method/field helpers. | Apply without unrelated patches, then together. [Series tracker](https://github.com/MorpheApp/morphe-patches/commit/69b4632abef9bbd1a720ce6516b336b0edebca3b) depended on an unrelated patch running first. |
| DEX verifier | Check receiver, parameter widths, invoke-range, move-result adjacency, null paths, branch targets, try ranges and return opcodes. Prefer temporary registers, p0Register, registersUsed and addPatchInterface. | Open the hooked screen and exercise all early exits. Look for VerifyError and linkage errors. See [Music browse](https://github.com/MorpheApp/morphe-patches/commit/adb02054688101b73f37613ced61039c6cb8a9c3). |
| Optional state | Check the setting before expensive work, lazy initialization or listener registration. Make the disabled path a true no-op. Verify off, omitted and persisted-then-excluded states. | Compare UI, requests, allocations, database access, threads and hooks to a build without the patch. Check optional icons and startup before settings initialize. See [PiP icon](https://github.com/MorpheApp/morphe-patches/commit/09023263cd73e85a3a0ea975c5ec514e0aa116f9). |
| Resources | Follow a key from English values through registration, defaults, dependencies, search and summary. Check arrays, escapes, placeholders and missing or obsolete values. Leave translations to Crowdin. | Use plain %s for one generic argument and indexed placeholders for multiple. Test long, reordered and RTL strings, import/reset and an update preserving preferences. |
| Extension boundary | Check minimum SDK, nullable data, main-thread UI, callback ownership, cache keys and cancellation. Log exceptions at injection boundaries without exposing credentials. | Close the owner before a callback, change content or account and reopen. Confirm no stale UI, leaked listener, crash, repeated work or blocking network call. |

Prefer behavioral tests in existing suites. A source-text assertion cannot prove that an injected method verifies, a fingerprint is unique or an app interaction works.

## Try a plausible wrong implementation

| Looks correct because | Break one assumption in a disposable fixture | Evidence to require |
| --- | --- | --- |
| A fingerprint has one match | Reuse the same register for a different object before the call or use a second predecessor. | Follow the live producer at the use site and verify the receiver and each argument on all reachable branches. Compare the final method after both patches. See [register tracing](../../morphe-create-patch/references/routes.md#trace-the-value-that-actually-arrives). |
| Two arguments have the right type | Swap two real but distinct argument values. | Validate the decoded request or final destination against the initiating item. A valid descriptor and verifier pass cannot catch the swap. |
| The code mentions `JSONObject` | Remove or move the matched invocation in a small test target. | If it anchors a fingerprint, check match precision, insertion location and downstream effect. The [MicroG token hook](https://github.com/MorpheApp/morphe-patches/commit/6fd4abbc831c3996e9886b6f9cd7b8ba81e2c7cb) targets a JSON write. Check consistent version handling across both clients and compare an ordinary update with a replaced installation using disposable state. |
| A setting round-trips | Add a stale enum or malformed final item to the export. | Check every field that could already have been written, then restart and verify a valid retry. For an import-excluded setting check that it stays untouched. |
| Both renderers show the same row | Disable the hook on just one route in a fixture. | An assertion must fail specifically on the affected renderer. Check compiled inclusion flags and each version branch separately. |

Keep a short record of the producer, consumer, changed instruction, rejection path and observed result. Mark unavailable targets explicitly. Restore the unmodified build before collecting final evidence.
