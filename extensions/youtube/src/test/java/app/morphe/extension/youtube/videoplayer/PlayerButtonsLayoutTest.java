/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.videoplayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import static app.morphe.extension.youtube.videoplayer.PlayerButton.*;
import static app.morphe.extension.youtube.videoplayer.PlayerButtonsLayout.Edge.*;

import org.junit.Test;

import java.util.EnumSet;

public class PlayerButtonsLayoutTest {
    @Test
    public void defaultsLeaveNativeButtonsAlone() {
        PlayerButtonsLayout layout = PlayerButtonsLayout.parse("");
        for (PlayerButton button : PlayerButton.values()) {
            assertEquals(button.topByDefault ? TOP : BOTTOM, layout.edgeOf(button));
            if (button.isNative()) assertFalse(layout.needsPlacement(button));
        }
        assertTrue(layout.serialize().endsWith("||"));
    }

    @Test
    public void oldLayoutKeepsCrossRowMovesAndTheNativeTrailingGroup() {
        PlayerButtonsLayout layout = PlayerButtonsLayout.parse(
                "LOOP_VIDEO,DEARROW_VOTE,VIDEO_QUALITY|RELOAD_VIDEO,PLAYBACK_SPEED");
        assertEquals(TOP, layout.edgeOf(VIDEO_QUALITY));
        assertEquals(BOTTOM, layout.edgeOf(RELOAD_VIDEO));
        assertTrue(layout.indexOf(LOOP_VIDEO) < layout.indexOf(DEARROW_VOTE));
        assertTrue(layout.indexOf(VIDEO_QUALITY) < layout.indexOf(NATIVE_AUTOPLAY));
        assertTrue(layout.indexOf(RELOAD_VIDEO) < layout.indexOf(PLAYBACK_SPEED));
        assertFalse(layout.needsPlacement(NATIVE_AUTOPLAY));
    }

    @Test
    public void columnsAndRowsHaveIndependentOrderAfterRestart() {
        PlayerButtonsLayout layout = PlayerButtonsLayout.parse("");
        layout.move(SETTINGS, LEFT, null);
        layout.move(LOOP_VIDEO, LEFT, SETTINGS);
        layout.move(CAPTIONS, RIGHT, null);
        layout.move(PLAYBACK_SPEED, RIGHT, CAPTIONS);
        layout.move(CAPTIONS, RIGHT, PLAYBACK_SPEED);
        layout.move(PICTURE_IN_PICTURE, TOP, DEARROW_VOTE);
        layout.move(VIDEO_QUALITY, BOTTOM, AUTOPLAY);
        PlayerButtonsLayout saved = PlayerButtonsLayout.parse(layout.serialize());

        assertEquals(LEFT, saved.edgeOf(SETTINGS));
        assertEquals(RIGHT, saved.edgeOf(CAPTIONS));
        assertEquals(0, saved.indexOf(LOOP_VIDEO));
        assertEquals(1, saved.indexOf(SETTINGS));
        assertEquals(0, saved.indexOf(CAPTIONS));
        assertEquals(1, saved.indexOf(PLAYBACK_SPEED));
        assertEquals(0, saved.indexOf(PICTURE_IN_PICTURE));
        assertEquals(0, saved.indexOf(VIDEO_QUALITY));
        assertFalse(saved.needsPlacement(CAST));
        assertTrue(saved.needsPlacement(SETTINGS));
        assertEquals(layout.serialize(), saved.serialize());
    }

    @Test
    public void reorderNativeButtonsAndReturnThemToTheirOriginalSlots() {
        PlayerButtonsLayout layout = PlayerButtonsLayout.parse("");
        String original = layout.serialize();
        layout.move(SETTINGS, TOP, CAPTIONS);
        assertTrue(layout.needsPlacement(SETTINGS));
        assertTrue(layout.needsPlacement(CAST));
        assertFalse(layout.needsPlacement(CAPTIONS));
        layout.move(SETTINGS, RIGHT, null);
        layout.move(SETTINGS, TOP, null);
        assertEquals(original, layout.serialize());
    }

    @Test
    public void nativePlacementIsPartitionedByInflationStage() {
        PlayerButtonsLayout layout = PlayerButtonsLayout.parse("");
        assertTrue(layout.nativeButtonsNeedingPlacement(false).isEmpty());
        assertTrue(layout.nativeButtonsNeedingPlacement(true).isEmpty());

        layout.move(SETTINGS, LEFT, null);
        layout.move(CAST, BOTTOM, null);
        layout.move(NATIVE_AUTOPLAY, RIGHT, null);
        assertEquals(java.util.List.of(NATIVE_AUTOPLAY, SETTINGS), layout.nativeButtonsNeedingPlacement(false));
        assertEquals(java.util.List.of(CAST), layout.nativeButtonsNeedingPlacement(true));
        assertFalse(layout.nativeButtonsNeedingPlacement(false).contains(CAPTIONS));
    }

    @Test
    public void unknownAndDuplicateEntriesDoNotLoseOrDuplicateButtons() {
        PlayerButtonsLayout layout = PlayerButtonsLayout.parse(
                "MISSING,VIDEO_DELAY|VIDEO_DELAY,LOOP_VIDEO|LOOP_VIDEO,RELOAD_VIDEO|RELOAD_VIDEO,SETTINGS");
        assertEquals(TOP, layout.edgeOf(VIDEO_DELAY));
        assertEquals(BOTTOM, layout.edgeOf(LOOP_VIDEO));
        assertEquals(LEFT, layout.edgeOf(RELOAD_VIDEO));
        assertEquals(RIGHT, layout.edgeOf(SETTINGS));
        EnumSet<PlayerButton> found = EnumSet.noneOf(PlayerButton.class);
        for (String name : layout.serialize().split("[,|]")) {
            assertTrue(found.add(PlayerButton.valueOf(name)));
        }
        assertEquals(EnumSet.allOf(PlayerButton.class), found);
    }

    @Test
    public void everyButtonCanVisitEveryEdgeIncludingEmptyRows() {
        PlayerButtonsLayout layout = PlayerButtonsLayout.parse("");
        for (var edge : PlayerButtonsLayout.Edge.values()) {
            for (PlayerButton button : PlayerButton.values()) layout.move(button, edge, null);
            layout = PlayerButtonsLayout.parse(layout.serialize());
            for (PlayerButton button : PlayerButton.values()) {
                assertEquals(edge, layout.edgeOf(button));
                assertEquals(button.ordinal(), layout.indexOf(button));
            }
        }
    }
    @Test
    public void sideColumnFitsBetweenRowsAndScrollsWhenCrowded() {
        assertEquals(96, PlayerButtonsLayout.columnHeight(2, 48, 50, 200));
        assertEquals(150, PlayerButtonsLayout.columnHeight(10, 48, 50, 200));
        assertEquals(0, PlayerButtonsLayout.columnHeight(10, 48, 200, 50));
        assertEquals(0, PlayerButtonsLayout.columnHeight(0, 48, 50, 200));
    }
}
