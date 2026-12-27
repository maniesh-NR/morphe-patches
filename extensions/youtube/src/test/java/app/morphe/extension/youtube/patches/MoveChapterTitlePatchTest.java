package app.morphe.extension.youtube.patches;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MoveChapterTitlePatchTest {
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
