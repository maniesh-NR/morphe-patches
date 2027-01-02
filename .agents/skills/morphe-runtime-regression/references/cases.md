# Regression cases by trigger

Use the matching sections with Baseline. Test the positive case and its nearest unaffected control. Use synthetic inputs for deterministic edge cases, then verify the real route. Follow the PR's specified behavior for defaults and persistence.

## Settings

- Search and navigate to the same setting. Toggle its parent, reopen children and check availability, preview, summary, default and restart semantics. Test settings retained after a patch is removed. Exercise a clean install and an upgrade with retired enum values or added list entries.
- On a disposable profile round-trip a valid export. Supply malformed, unknown and out-of-range values. Verify the documented rejection or fallback and no partial mutation on rejection. Test RTL, long labels, non-ASCII digits, formatting and light/dark dialogs. See [import validation](https://github.com/MorpheApp/morphe-patches/commit/1aa80510b10cc6d68494235638bc946763eb21c0) and [color reset](https://github.com/MorpheApp/morphe-patches/commit/0578e5cd2872a586a2d9194b682772be086d59a3).

## Feed

- Compare Home, Subscriptions, Search, related videos and channel pages as applicable. Include native and converted cards, Litho and RenderNext where available, plus a playlist, mix, Shorts shelf and community post. Filter one item. Check adjacent items, spacing, scroll position and tap destinations before and after fast reverse scrolling.
- Rebind a card across content types while an image or metadata request is pending. The earlier item must never supply the later item's action or badge. Test top-level and **genuine nested** community shelves independently. For an image viewer compare the full image bounds with the source, swipe multiple images, close and check the original feed and scroll anchor. Test text expansion and ordinary post taps separately. See [reused buttons](https://github.com/MorpheApp/morphe-patches/commit/01b2be43a658d62de7812b9211aa909e55c58c8f) and [post images](https://github.com/MorpheApp/morphe-patches/commit/6fa7b438583afe5a9593c8003df0da16027db457).

## Comments

- Enter from a video, a post and a comment shortcut on a feed card when supported. Use A then B with different threads. Check the target ID, title, loaded page and Back destination on every switch. Return to A while B is still loading. Open top-level replies, search, clear, paginate, collapse and reopen. Include empty, disabled and unavailable comments.
- For sorting, verify each control independently. Compare Top and Newest with native order. For Popular and Oldest, check numeric likes descending and creation time ascending across page boundaries using known fixtures. Include ties, missing or abbreviated counts, replies, pinned comments and duplicate continuations. Confirm the intended scope (loaded pages versus whole thread). Report limits when the UI hides exact values. Switch sort rapidly and reject stale results. See [wrong thread](https://github.com/MorpheApp/morphe-patches/commit/2c69395261a8929aa713f2595615a77762cbcee2) and [reply linkage](https://github.com/MorpheApp/morphe-patches/commit/f156e6106a2375f98d9de8539611d85e8a598883).

## Actions

- Open feed, player, playlist and toolbar menus with different item sets. Test signed-out and authorized signed-in states, localized labels, iconless items and delayed titles. Keep toolbar search and settings reachable when filtering flyouts. Check short and long taps, overflow, scrolling, dismissal and Back.
- Reorder a native and an added row, hide one, reopen, unhide, restart and reset. Compare visible order, unique rows and action targets to expected behavior. Include absent optional patches. Confirm a channel lookup opens the tapped channel and failed lookup returns safely. Test a non-mutating action after rebinding. Inspect account-changing actions only within authorization. See [toolbar overlap](https://github.com/MorpheApp/morphe-patches/commit/ff402fb774c2ad11f5de132100c72fd5d94b136a) and [hidden Save](https://github.com/MorpheApp/morphe-patches/commit/72dc3eaaeed881a87d745a0399fb323fd9af951a).

## Window

- Cycle portrait, landscape, fullscreen, miniplayer, floating window and full size. Repeat on phone and tablet where layout branches differ. Test system gestures and buttons, cutouts, keyboard, snackbar, large text, dark/light, RTL and animation disabled. Check hit regions as well as pixels.
- Scroll bars in and out, open a panel, go Back during animation, then reopen. Look for stuck overlays, gaps, clipping, transparent text, stale tint and extra layout passes. Verify lower-API fallbacks with unsupported graphics effects. See [untappable tablet controls](https://github.com/MorpheApp/morphe-patches/commit/7983c24ed6e5b1c53903941065b087131fdb5e86) and [touch listener removal](https://github.com/MorpheApp/morphe-patches/commit/d6fc32f028b37a7938d33e66eeb2d77eee7401ae).

## Playback

- Start ordinary video A, change speed, quality, captions or audio, enter Shorts B, hold and release a side control, then return. Check A's expected progress, speed, volume, captions and play state. Repeat with a second video, playlist, live content and an interruption when relevant. Include seek, skip, end of queue and autoplay.
- Test screen-off, audio focus loss, background, PiP and resume. Verify media controls, notification metadata and Cast routing when changed. Look for two simultaneous players, a silent first frame, infinite buffering or playback that resumes without intent. See [speed leakage](https://github.com/MorpheApp/morphe-patches/commit/528f4ffdf4afea490c836b80e19c756273ca685b) and [volume carryover](https://github.com/MorpheApp/morphe-patches/commit/8e4cedc1a4c0cbaf7e25223d0c4a4ef8349c8f97).

## Identity

- Compare signed-out, signed-in and incognito or Ghost mode where supported. Use only authorized profiles for account transitions. Reopen a cached list and verify avatars, active account, visible actions, navigation and history isolation. Check that a private mode produces its documented side effects only.
- Test absent or unavailable MicroG on a disposable setup if touched. Verify startup, recovery paths and duplicate prompts. Check caches and logs for cross-account exposure. See [incognito switcher](https://github.com/MorpheApp/morphe-patches/commit/284acbce3ead0287bd22c933c5a62ffebd33beb6) and [notifications](https://github.com/MorpheApp/morphe-patches/commit/6fd4abbc831c3996e9886b6f9cd7b8ba81e2c7cb).

## Requests

- Compare cold, warm, offline, slow and recovered connections. Use local fixtures for malformed data, empty responses, timeouts and rate limits. Switch items while the response is pending. Require bounded retries, cancellation on dismissal, correct cache keys, a responsive UI and recovery after a transient failure.
- For authorized downloads on disposable media, test denial, grant, interruption, retry and mode changes. Verify identity, audio, duration and one output. Confirm no unintended repeat on cancel or removal. See [repeat download](https://github.com/MorpheApp/morphe-patches/commit/2742c56e4fac0d2fae3786936456bf8d746eb4ac) and [wrong song](https://github.com/MorpheApp/morphe-patches/commit/7259e27ade3bd1f76cd89f2ecad07d86f39d0335).

## Music

- Open Now Playing directly and from mini controls. Switch track mid-request, seek, crossfade, skip and return. Compare titles, artwork, playback, queue and media session metadata. Include a track lacking lyrics and one with timed vocals. Retry after a failed lookup and exercise tap-to-seek, fullscreen Back, landscape and RTL. See [retry](https://github.com/MorpheApp/morphe-patches/commit/50117da2e8e07bc105835da073978a750934f230) and [lyrics Back](https://github.com/MorpheApp/morphe-patches/commit/fca0e8619461377effad5093df1c2909ea168dcb).

## Reddit

- Compare Home, subreddit, comments and profile with ordinary and recycled post cards. Test modern and legacy layouts where supported. Hide one target and check neighboring posts, navigation, floating bars, system Back and returned scroll position.
- For quick actions compare in-app and system share sheets. Cancel, deny, then grant media access on a test profile and verify exactly one intended action resumes. Exercise older layout and permission paths independently. See [permission continuation](https://github.com/MorpheApp/morphe-patches/commit/e3280840d0536eedab7b0ba3355af88722aa4fc0) and [system share sheet](https://github.com/MorpheApp/morphe-patches/commit/18b693487cf4c0e63f05d57550de4c0a51ae1c6e).

## Lifecycle

- Force a delayed result for A. Open B, complete B first, then release A. Close the screen before a third request completes and rotate while reopening. Check the owner and generation when applying results. Confirm listeners detach, timers stop and repeated entry does not multiply callbacks. Verify the UI thread stays responsive.
- For preview or playback work, compare cached and fresh media, foreground and background, and a newly bound card during a retry. Include incognito if caching depends on account state. See [thumbnail scrubbing](https://github.com/MorpheApp/morphe-patches/commit/4dae8261e3af4c10d0abb5ebe818edf0c4254a67).

## Payloads

- Use synthetic old, new, partial, empty, unknown-field and mixed-item fixtures. For a reader, check missing optional fields and safe fallback. For a transformation, compare all unrelated fields and repeated item order before and after. Verify the disabled path preserves its input. Keep captured private responses out of the repo.
- Replay a real supported surface. A passing parser fixture alone cannot verify renderer routing. Test presence and absence of optional identifiers or icons. See [Reddit search tabs](https://github.com/MorpheApp/morphe-patches/commit/53e140a8286ee52f4529ebcef151fd388e131461).

## When the diff hides the trigger

| Trigger | Pair and expected observation |
| --- | --- |
| A secondary fetch completes after the first bind | With [Reddit post previews](https://github.com/MorpheApp/morphe-patches/commit/064f453d49bd26bdec58adbf4cc8f922610dfa17), compare a preview without saved state to a full post with known state. Rebind its row to B before A completes. B keeps its own state. Inspect the action without changing a live account. |
| A renderer mounts content twice | Open comments from a feed card and then the watch page. Compare [reused drawables](https://github.com/MorpheApp/morphe-patches/commit/5546a2b9eaaf18292721d8a0b44ee3b87456faaf) in each theme. Check the color after remount and the next card as well as first paint. Compare like counts on icon-only and combined controls using the [two rendering paths](https://github.com/MorpheApp/morphe-patches/commit/343208faa5d95d4b89f9dbd94285bf42f27926e3). |
| JSON crosses an owner boundary | Reopen a saved queue offline. Verify order and current item after restart. Separately replay a late gateway event for a previous identity. Check that a partial update preserves unrelated fields and the next outgoing event reflects the active identity only. Use local fakes for status writes. |
| Network lookup returns a plausible wrong item | For [Music album lookup](https://github.com/MorpheApp/morphe-patches/commit/c0b083f87ee26749084cc781f2fc88116e89ce0e) compare two tracks with similar titles in different albums. Include a missing card, a timeout and a late result after a track change. Verify the exact selected song and safe fallback. |
| An action is deferred | On a disposable profile exercise permission granted up front, denied, granted after the request and dismissed while pending. Expect exactly one completion for the correct surviving owner and no replay on another row or after restart. |
| The setting or ID never appears in the changed method | Follow the caller and consumer. Compare the same Subscriptions content in a bottom tab and a Home tab. With playlist fixtures verify the queue source and destination independently. For a Shorts badge compare paused and playing states. |

When an effect depends on timing, make the difference measurable. For example, compare an already visible row with one partly outside the viewport, release the delayed response once, and count how many times the row updates. Include the case where the owner is gone.
