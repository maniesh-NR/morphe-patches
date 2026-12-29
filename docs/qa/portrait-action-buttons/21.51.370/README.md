# YouTube 21.51.370 – signed-in Revyl checks

Pixel 7 / Android 14. Morphe MicroG 8 installed and account signed in by owner. Crops omit account, channel identity and video metadata; avatars masked. No subscription or notification changes.

| Case | Result |
|---|---|
| c0b50c6: Two-row, subscribed, count under compact bell | [Pass](2151-two-sub.png) |
| c0b50c6: Two-row, unsubscribed, count under Subscribe | [Pass](2151-two-unsub.png) |
| c0b50c6: Single-row, unsubscribed, suffix, both compact spacing switches on | [Pass](2151-single-unsub.png) |
| c0b50c6: Single-row, subscribed with membership Join control | [Regression: overlaps Join](2151-single-sub-regression.png) |
| 42fe8970: Single-row, subscribed with membership Join control, dark theme | [Pass](2151-single-sub-fixed-dark.png) |
| 42fe8970: Same configuration, light theme | [Pass](2151-single-sub-fixed-light.png) |
| 42fe8970: Single-row, unsubscribed, suffix and both compact spacing switches on | [Pass](2151-single-unsub-fixed.png) |
| 42fe8970: Two-row, unsubscribed, full count suffix below Subscribe | [Pass](2151-two-unsub-fixed.png) |
| 42fe8970: Two-row, subscribed, full count suffix below compact bell | [Pass](2151-two-sub-fixed.png) |

Native notification sheet opened and dismissed on c0b50c6 in two rows without changing settings. [Candidate 42fe8970](https://github.com/maniesh-NR/morphe-patches/commit/42fe8970d91237843e8e931b02c7c8a272d251d0) protects the native sibling boundary and passed [CI](https://github.com/maniesh-NR/morphe-patches/actions/runs/52481076547), CLI patch/rebuild, same-key installation and the live membership regression in both themes. Hierarchy confirms non-overlapping Join, bell, Like and Dislike bounds. No touch was attempted on overlapping controls; single-row bell touch remains unverified. Revyl corrected build ID: 0bbcd574-9236-4926-b2bb-ff952aa9dfbc.
