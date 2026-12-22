/*
 * Copyright 2026 Morphe.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import org.junit.Test;

import static app.morphe.extension.youtube.patches.MiniplayerFooterWidth.resolve;
import static org.junit.Assert.assertEquals;

public class MiniplayerFooterWidthTest {
    @Test
    public void convertsStartingWidthButKeepsGesturePixels() {
        assertEquals(700, resolve(1080, 1040, 2.5f, 280, 0));
        assertEquals(612, resolve(1080, 1040, 2.5f, 300, 612));
        assertEquals(750, resolve(1080, 1040, 2.5f, 300, 0));
    }

    @Test
    public void enforcesMinimumForSettingsAndPinches() {
        assertEquals(425, resolve(1080, 1040, 2.5f, Integer.MIN_VALUE, 0));
        assertEquals(425, resolve(1080, 1040, 2.5f, 280, 1));
    }

    @Test
    public void roundsWindowLimitDownWithoutSubtractingMarginsTwice() {
        assertEquals(790, resolve(824, 792, 2f, Integer.MAX_VALUE, 0));
        assertEquals(790, resolve(824, 792, 2f, 280, 824));
        assertEquals(345, resolve(360, 360, 1f, 400, 0));
        assertEquals(344, resolve(360, 344, 1f, 400, 0));
    }

    @Test
    public void fitsNarrowOrUnmeasuredWindows() {
        assertEquals(170, resolve(180, 180, 1f, 280, 0));
        assertEquals(164, resolve(180, 164, 1f, 280, 0));
        assertEquals(0, resolve(0, -16, 1f, 280, 0));
    }

    @Test
    public void reappliesRequestedWidthWhenWindowGrows() {
        assertEquals(224, resolve(240, 224, 1f, 280, 0));
        assertEquals(280, resolve(640, 624, 1f, 280, 0));
        assertEquals(224, resolve(240, 224, 1f, 280, 314));
        assertEquals(314, resolve(640, 624, 1f, 280, 314));
    }
}
