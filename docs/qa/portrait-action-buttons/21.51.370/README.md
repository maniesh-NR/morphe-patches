# YouTube 21.51.370 – signed-in Revyl checks

Pixel 7 / Android 14, candidate c0b50c6. Morphe MicroG 8 installed and account signed in by owner. Crops omit account, channel identity and video metadata; avatars masked. No subscription or notification changes.

| Case | Result |
|---|---|
| Two-row, subscribed, count under compact bell | [Pass](2151-two-sub.png) |
| Two-row, unsubscribed, count under Subscribe | [Pass](2151-two-unsub.png) |
| Single-row, unsubscribed, count suffix, both compact spacing switches on | [Pass](2151-single-unsub.png) |
| Single-row, subscribed with membership Join control | [Regression: overlaps Join](2151-single-sub-regression.png) |

Native notification sheet opened and dismissed without changing settings. The regression was addressed by candidate 42fe8970, which constrains control placement using visible native sibling boundaries. Rebuild and live retest pending; these screenshots do not certify the fix.
