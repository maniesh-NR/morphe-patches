/*
 * Copyright 2026 Morphe.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

final class MiniplayerFooterWidth {
    static final int MIN_DP = 170;
    static final int MAX_DP = 1000;

    // Keep the slider range independent of the current window, including in split screen.
    static int sliderWidth(String text) {
        try {
            return Math.max(MIN_DP, Math.min(MAX_DP, Integer.parseInt(text)));
        } catch (NumberFormatException ignored) {
            return 280;
        }
    }

    private MiniplayerFooterWidth() {}

    static int resolve(int windowPx, int availablePx, float density, int startingDp, int resizedPx) {
        if (windowPx <= 0 || availablePx <= 0) return 0;

        // Match Modern's 15 dp allowance and round the maximum down to a 5 dp step.
        // The bar already has its own margins, so apply those as a separate cap.
        int windowDp = (int) (windowPx / density);
        int maxDp = Math.max(MIN_DP, (windowDp - 15) / 5 * 5);
        int maxPx = Math.min(availablePx, Math.round(maxDp * density));
        int requestedPx = resizedPx > 0 ? resizedPx : Math.round(startingDp * density);
        return Math.min(maxPx, Math.max(Math.round(MIN_DP * density), requestedPx));
    }
}
