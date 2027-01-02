# Choose the implementation route

Treat these paths as search anchors. Confirm the current API in the target checkout. Begin under `patches/src/main/kotlin/app/morphe/patches/` and `extensions/<app>/src/main/java/app/morphe/extension/<app>/`. For each dependency find the provider and see who else consumes it.

| Route | Example to inspect | Important distinction |
| --- | --- | --- |
| YouTube option on an existing hook | `youtube/interaction/doubletap/DisableChapterSkipDoubleTapPatch.kt`, its `Fingerprints.kt` and `DisableDoubleTapActionsPatch.java` | A filename, public patch name and extension descriptor can all differ. Trace the actual method. Check the two original Boolean values and both preference values. |
| Music option | `music/layout/captions/DisableAutoCaptionsPatch.kt` and `DisableAutoCaptionsPatch.java` | Compare automatic selection with an explicit user selection. When editing multiple sites in one method, preserve indices by inserting from later sites first or reacquiring matches. |
| Shared implementation | `shared/misc/audio/focus/IgnoreAudioFocusPatch.kt`, `youtube/video/audio/`, `music/video/audio/` and `extensions/shared-youtube/library/` | The shared definition accepts an app-specific block and preference container. Verify each wrapper's compatibility, settings, dependencies and build task independently. |
| Reddit option | `reddit/layout/exithint/HideExitHintPatch.kt`, `HideExitHintPatch.java`, `settings/preference/categories/GeneralPreferenceCategory.java` | Trace `setExtensionIsPatchIncluded`, the extension's rewritten inclusion method and the conditional category. A false source stub can be intentional. Test both category visibility and the actual switch. |
| Resource or version-specific change | `reddit/misc/autocaptions/AutoCaptionsPatch.kt`, per-app `shared/Constants.kt` and `VersionCheckPatch.kt` | Identify the minimum functional version separately from the app's recommended range. Log and return when unsupported before mutating resources. Check root installs if the manifest matters. |

## Follow the contract across files

- Find the named public `patch(...)` or its owning patch before adding an internal helper. Verify `dependsOn`, `compatibleWith`, extension packaging, version checks and preference registration at the correct level. Trace the patched method, matched instruction, insertion point, live registers, injected descriptor and Java implementation. Follow the [hook checklist](../../morphe-patch-validation/references/review.md).
- Match the preference key to its typed setting, default and English strings under `patches/src/main/resources/addresources/values/<scope>/`. Preserve existing keys across upgrades. Check activation of dependent settings and behavior with stale data after repatching. Test every entry point that opens the same setting.
- Keep new feature logic in the narrowest existing module. Distinguish `extensions/shared/library`, `extensions/shared-youtube/library` and the app extensions. For shared changes trace real callers before narrowing coverage.
- Put pure logic tests under the owning module's `src/test`. For example, a feed action should preserve identity across reorder, filter, recycling and delayed callbacks. Test the destination ID, not just the row count. Validate both the owner and its dependencies in the final Android bundle.

## Trace the value that actually arrives

1. At the injection point identify the receiver and argument slots, including wide values. Follow moves, casts and branches back to the producer used there. Check the Patcher version in the target checkout for `findRegisterSource` and `findAllParameterUses` or their applicable variants. Inspect all relevant uses and the failure contract of nullable helpers. See the [upstream register refactor](https://github.com/MorpheApp/morphe-patches/commit/93589287d5e4834f60526f16535afd9e5ac53e93).
2. If a register is overwritten before use or resolves differently on two branches, exercise both paths. For a shared fingerprint repeat after another patch edits the method. Recompute the match and inspect the final invocation.
3. For tap, permission and network callbacks, store the identity that initiated the action and its owner. Invalidate pending work on dismissal or rebinding. Exercise denial, cancellation, retry and a late duplicate completion. The [Reddit quick action](https://github.com/MorpheApp/morphe-patches/commit/e3280840d0536eedab7b0ba3355af88722aa4fc0) needs the result owner to survive until permission is returned.
4. For an option such as Reddit's exit hint, isolate the visual effect from the original action. Check both affected toast sites across the version gate. Hiding a hint must leave the intended Back behavior intact. For wrapped declarations compare the field in Music's `Settings.java` with the label and the code that reads it, including any import/export exclusion.
