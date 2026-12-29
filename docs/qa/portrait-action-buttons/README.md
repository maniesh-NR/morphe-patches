# Portrait action buttons — signed-in Revyl QA (2026-12-29)

Actual patched YouTube 21.35.448, Pixel 7, Android 14, portrait. The account owner authorized and signed into the emulator. No subscriptions or notification preferences were changed. Images are cropped to the action area and creator names/avatars are masked; no account, video or recommendations are included. Count values are public channel metadata.

## Final code revision: `cb2d94b`

[Passing Android CI](https://github.com/maniesh-NR/morphe-patches/actions/runs/52415251247) · [Patch bundle](https://github.com/maniesh-NR/morphe-patches/actions/runs/52415251247/artifacts/18098904162).

| Configuration | Subscribed | Unsubscribed |
| --- | --- | --- |
| Single row; normal gaps; suffix off; compact bell on; labels visible; original Subscribe shape; rounded rectangle rating | ![Subscribed, normal](cb2-single-sub-normal.png) | ![Unsubscribed, normal](cb2-single-unsub-normal.png) |
| Single row; reduced single-row and action gaps; suffix on; compact bell on; icon-only rounded squares; rectangle rating; rounded rectangle subscription control | ![Subscribed, compact](cb2-single-sub-compact.png) | ![Unsubscribed, compact](cb2-single-unsub-compact.png) |
| Two rows; count below; suffix on; reduced action gaps; compact bell on; same compact shapes | ![Subscribed, two rows](cb2-two-sub-under.png) | ![Unsubscribed, two rows](cb2-two-unsub-under.png) |

Observed: counts appear under the correct native subscription control in both layouts; the single-row controls are raised with the count below. The compact single-row case reduces avatar/control and action gaps, subject to the count width. The bell is visibly larger, with a shallow chevron underneath and within the native button. Tapping the bell opens the native Notifications sheet; dismissed without modifying settings. The wider rating container retains separate like/dislike targets and its count. The chevron is quite shallow in the smallest rendered button.

## Earlier live coverage: `0a6286d`

These screenshots show all count positions on two-row layouts before the subsequent single-row selector and compact bell artwork fixes. These are not screenshots of the final code revision.

| Count position / configuration | Subscribed | Unsubscribed |
| --- | --- | --- |
| Under Subscribe/bell; suffix on, normal gaps | ![Under bell](two-subscribed-under.png) | ![Under Subscribe](two-unsub-under.png) |
| Beside channel name; suffix on; original action labels | ![Beside channel name](two-sub-name.png) | ![Beside channel name](two-unsub-name.png) |
| Beside control; suffix off, icon-only circle actions, compact action gaps, compact bell off | ![Beside bell](two-sub-beside-control.png) | ![Beside Subscribe](two-unsub-beside-control.png) |

## Regression evidence before final fixes: `e0a833d`

| Case | Subscribed | Unsubscribed |
| --- | --- | --- |
| Single row — count absent (failed on this revision) | ![Prior single-row failure](e0-single-sub-compact.png) | ![Prior single-row failure](e0-single-unsub-compact.png) |
| Two rows — count centered; bell artwork too small (before refinement) | ![Earlier small artwork](e0-two-sub-under.png) | ![Earlier Subscribe](e0-two-unsub-under.png) |

## Scope

Earlier signed-out Revyl testing covered all four action-button shapes with normal and reduced spacing. The final signed-in matrix above covers representative combined settings, not every Cartesian permutation. Exact-head independent compact bell off, hidden count, alternate positions, all shape combinations, RTL, RenderNext, other supported Android/YouTube versions and all touch targets are not established by these six screenshots.
