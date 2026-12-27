package app.morphe.extension.youtube.patches;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.morphe.extension.youtube.patches.MoveChapterTitlePatch.LandscapePosition;
import app.morphe.extension.youtube.patches.MoveChapterTitlePatch.Placement;

public class MoveChapterTitlePatchTest {
    @Test
    public void disabledKeepsOriginalPositionInBothOrientations() {
        for (LandscapePosition position : LandscapePosition.values()) {
            assertEquals(Placement.ORIGINAL, MoveChapterTitlePatch.placement(false, false, position, false));
            assertEquals(Placement.ORIGINAL, MoveChapterTitlePatch.placement(false, true, position, false));
        }
    }

    @Test
    public void portraitAlwaysMovesAboveTimeWhenEnabled() {
        for (LandscapePosition position : LandscapePosition.values()) {
            assertEquals(Placement.ABOVE, MoveChapterTitlePatch.placement(true, false, position, false));
        }
    }

    @Test
    public void landscapeRespectsSelectedPosition() {
        assertEquals(Placement.ORIGINAL, MoveChapterTitlePatch.placement(true, true, LandscapePosition.PORTRAIT_ONLY, false));
        assertEquals(Placement.ABOVE, MoveChapterTitlePatch.placement(true, true, LandscapePosition.ABOVE_TIME, false));
        assertEquals(Placement.ACTIONS, MoveChapterTitlePatch.placement(true, true, LandscapePosition.BESIDE_ACTIONS, false));
    }

    @Test
    public void swapOnlyAppliesToEnabledLandscapeQuickActions() {
        assertEquals(Placement.SWAP, MoveChapterTitlePatch.placement(true, true,
                LandscapePosition.BESIDE_ACTIONS, true));
        assertEquals(Placement.ABOVE, MoveChapterTitlePatch.placement(true, false,
                LandscapePosition.BESIDE_ACTIONS, true));
        assertEquals(Placement.ORIGINAL, MoveChapterTitlePatch.placement(false, true,
                LandscapePosition.BESIDE_ACTIONS, true));
        assertEquals(Placement.ORIGINAL, MoveChapterTitlePatch.placement(true, true,
                LandscapePosition.PORTRAIT_ONLY, true));
        assertEquals(Placement.ABOVE, MoveChapterTitlePatch.placement(true, true,
                LandscapePosition.ABOVE_TIME, true));
    }

    @Test
    public void swapProtectsTimestampWithoutAddingSpaceWhenAlreadySeparated() {
        assertEquals(8, MoveChapterTitlePatch.timestampInset(87, 79));
        assertEquals(0, MoveChapterTitlePatch.timestampInset(87, 87));
        assertEquals(0, MoveChapterTitlePatch.timestampInset(87, 95));
    }

    @Test
    public void actionSlotFitsRowAndFallsBackOnNarrowScreens() {
        assertEquals(0, MoveChapterTitlePatch.actionSlotWidth(287, 96, 256));
        assertEquals(96, MoveChapterTitlePatch.actionSlotWidth(288, 96, 256));
        assertEquals(200, MoveChapterTitlePatch.actionSlotWidth(600, 96, 256));
        assertEquals(256, MoveChapterTitlePatch.actionSlotWidth(1200, 96, 256));
    }

    @Test
    public void modernLayoutAlignsWithTimestampLeftMargin() {
        MoveChapterTitlePatch.LayoutConfig config = MoveChapterTitlePatch.computeLayoutConfig(
                true, 48, 40, 24, 32, 16, 4
        );

        assertEquals(48, config.horizontalMargin);
        assertEquals(16, config.bottomMargin);
        assertEquals(0, config.chapterBottomPadding);
        assertFalse(config.clearLeadingDrawable);
    }

    @Test
    public void modernLayoutFallsBackToMarginStartThenDefault() {
        MoveChapterTitlePatch.LayoutConfig fromStart = MoveChapterTitlePatch.computeLayoutConfig(
                true, 0, 44, 24, 32, 16, 4
        );
        assertEquals(44, fromStart.horizontalMargin);

        MoveChapterTitlePatch.LayoutConfig fromDefault = MoveChapterTitlePatch.computeLayoutConfig(
                true, 0, 0, 24, 32, 16, 4
        );
        assertEquals(32, fromDefault.horizontalMargin);
        assertEquals(16, fromDefault.bottomMargin);
        assertFalse(fromDefault.clearLeadingDrawable);
    }

    @Test
    public void classicLayoutUsesTimestampPaddingAndClearsLeadingDot() {
        MoveChapterTitlePatch.LayoutConfig config = MoveChapterTitlePatch.computeLayoutConfig(
                false, 0, 0, 42, 32, 16, 4
        );

        assertEquals(42, config.horizontalMargin);
        assertEquals(0, config.bottomMargin);
        assertEquals(4, config.chapterBottomPadding);
        assertTrue(config.clearLeadingDrawable);
    }

    @Test
    public void classicLayoutFallsBackToDefaultMarginWhenPaddingUnset() {
        MoveChapterTitlePatch.LayoutConfig config = MoveChapterTitlePatch.computeLayoutConfig(
                false, 0, 0, 0, 32, 16, 4
        );

        assertEquals(32, config.horizontalMargin);
        assertEquals(0, config.bottomMargin);
        assertEquals(4, config.chapterBottomPadding);
        assertTrue(config.clearLeadingDrawable);
    }
}
