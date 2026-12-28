/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.AddToPlaylistButtonViewModel;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.ButtonViewModel;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.ButtonViewModelHolder;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.ToggleButtonViewModel;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.ToggleButtonViewModelHolder;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.VideoActionBarItem;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.VideoActionBarItemContent;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.VideoActionBarOverflow;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.VideoActionBarSize;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.VideoActionBarViewModel;

public class PortraitButtonLayoutTest {
    private static VideoActionBarItem item(VideoActionBarItemContent.Builder content) {
        return VideoActionBarItem.newBuilder().setContent(content).build();
    }

    @Test
    public void spacingAndLabelsAreIndependent() {
        var report = ButtonViewModel.newBuilder().setIconName("flag").setTitle("Report")
                .setTargetId("report").setAccessibilityText("Report this video").build();
        var row = VideoActionBarViewModel.newBuilder()
                .setSize(VideoActionBarSize.newBuilder().setButtonSpacing(8).setMaxVisibleButtons(5))
                .addActions(item(VideoActionBarItemContent.newBuilder().setButton(report))).build();
        assertSame(row, PortraitButtonLayout.customize(row, false, false));

        var compact = PortraitButtonLayout.customize(row, true, false);
        assertEquals(2, compact.getSize().getButtonSpacing());
        assertEquals(5, compact.getSize().getMaxVisibleButtons());
        assertEquals(report, compact.getActions(0).getContent().getButton());

        var icons = PortraitButtonLayout.customize(row, false, true);
        assertEquals(row.getSize(), icons.getSize());
        assertEquals(report.toBuilder().clearTitle().build(), icons.getActions(0).getContent().getButton());
        assertSame(icons, PortraitButtonLayout.customize(icons, false, true));
    }

    @Test
    public void bothSaveStatesKeepTheirAccessibleNamesAndMenuItemsKeepTitles() {
        var save = ButtonViewModel.newBuilder().setIconName("bookmark").setTitle("Save").build();
        var saved = save.toBuilder().setTitle("Saved").build();
        var toggle = ToggleButtonViewModel.newBuilder()
                .setDefaultButtonViewModel(ButtonViewModelHolder.newBuilder().setButtonViewModel(save))
                .setToggledButtonViewModel(ButtonViewModelHolder.newBuilder().setButtonViewModel(saved));
        var content = VideoActionBarItemContent.newBuilder().setSaveButton(AddToPlaylistButtonViewModel.newBuilder()
                .setToggleButtonViewModel(ToggleButtonViewModelHolder.newBuilder().setToggleButtonViewModel(toggle)));
        var overflow = VideoActionBarOverflow.newBuilder().addMenuItems(content).addShownItems(content).build();
        var row = VideoActionBarViewModel.newBuilder().addActions(item(content))
                .addActions(item(VideoActionBarItemContent.newBuilder().setOverflow(overflow))).build();
        var icons = PortraitButtonLayout.customize(row, true, true);
        var result = icons.getActions(0).getContent().getSaveButton().getToggleButtonViewModel().getToggleButtonViewModel();
        var normal = result.getDefaultButtonViewModel().getButtonViewModel();
        var selected = result.getToggledButtonViewModel().getButtonViewModel();
        assertEquals("", normal.getTitle());
        assertEquals("Save", normal.getAccessibilityText());
        assertEquals("", selected.getTitle());
        assertEquals("Saved", selected.getAccessibilityText());
        assertEquals(overflow, icons.getActions(1).getContent().getOverflow());
    }

    @Test
    public void ratingsCountersAndTextOnlyActionsAreUnchanged() {
        var row = VideoActionBarViewModel.newBuilder();
        for (var button : new ButtonViewModel[]{
                ButtonViewModel.newBuilder().setTitle("Like").setTargetId("id.video.like.button").setIconName("like").build(),
                ButtonViewModel.newBuilder().setTitle("１２３").setIconName("comments").build(),
                ButtonViewModel.newBuilder().setTitle("No icon").build()}) {
            row.addActions(item(VideoActionBarItemContent.newBuilder().setButton(button)));
        }
        var original = row.build();
        assertSame(original, PortraitButtonLayout.customize(original, false, true));
        var compact = PortraitButtonLayout.customize(original, true, true);
        assertEquals(2, compact.getSize().getButtonSpacing());
        assertEquals(original.getActionsList(), compact.getActionsList());
        assertSame(compact, PortraitButtonLayout.customize(compact, true, true));
    }

    @Test
    public void spacingIncludesFirstGapAndNeverExpandsSmallGaps() {
        assertEquals(-6, ActionButtonGeometry.offset(0, 96, 104, false, 2, 32));
        assertEquals(-12, ActionButtonGeometry.offset(-6, 144, 152, false, 2, 32));
        assertEquals(-12, ActionButtonGeometry.offset(-12, 192, 193, false, 2, 32));
        assertEquals(6, ActionButtonGeometry.offset(0, 104, 96, true, 2, 32));
        assertEquals(12, ActionButtonGeometry.offset(6, 64, 56, true, 2, 32));
        assertEquals(0, ActionButtonGeometry.offset(-6, 72, 71, false, 2, 32));
        assertEquals(0, ActionButtonGeometry.offset(-6, 72, 120, false, 2, 32));
    }

    @Test
    public void onlyActionNodesHaveAnIndex() {
        String key = "Key_VideoActionButtonWithVmInputController,";
        assertEquals(1, ActionButtonGeometry.indexOf(key + "1,0,1,0,video_action_bar_cell"));
        assertEquals(12, ActionButtonGeometry.indexOf(key + "12"));
        assertEquals(-1, ActionButtonGeometry.indexOf(key + ",1"));
        assertEquals(-1, ActionButtonGeometry.indexOf("quick_actions,1"));
        assertEquals(-1, ActionButtonGeometry.indexOf(null));
    }
}
