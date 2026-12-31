/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class PipStashPatchTest {
    private final List<String> writes = new ArrayList<>();
    private final PipStashPatch.OutputState<String, String> output =
            new PipStashPatch.OutputState<>(this::setSurface, surface -> !surface.equals("released"));

    private void setSurface(String player, String surface) {
        // The injected bridge calls the original setter, which runs the hook again.
        writes.add(player + "=" + output.onSurface(player, surface));
    }

    @Test
    public void repeatedEventsDoNotToggleOrForgetTheSurface() {
        assertSame("video", output.onSurface("player", "video"));
        output.setStashed(false);
        output.setStashed(true);
        output.setStashed(true);
        output.setStashed(false);
        output.setStashed(false);
        assertEquals(List.of("player=null", "player=video"), writes);
    }

    @Test
    public void playerAndSurfaceCanChangeWhileStashed() {
        output.onSurface("old", "first");
        output.setStashed(true);
        assertNull(output.onSurface("new", "second"));
        assertNull(output.onSurface("old", null));
        assertNull(output.onSurface("new", "third"));
        output.setStashed(false);
        assertEquals(List.of("old=null", "new=third"), writes);
    }

    @Test
    public void stashBeforeTheFirstSurfaceAndRepeat() {
        output.setStashed(true);
        assertNull(output.onSurface("player", "video"));
        output.setStashed(false);
        output.setStashed(true);
        output.setStashed(false);
        assertEquals(List.of("player=video", "player=null", "player=video"), writes);
    }

    @Test
    public void neverRestoreClearedInvalidOrDismissedOutput() {
        output.onSurface("player", "video");
        output.setStashed(true);
        output.onSurface("player", null);
        output.setStashed(false);
        output.onSurface("player", "released");
        output.setStashed(true);
        output.setStashed(false);
        output.onSurface("player", "replacement");
        output.setStashed(true);
        output.clear();
        output.setStashed(false);
        assertEquals(List.of("player=null", "player=null"), writes);
        assertSame("next", output.onSurface("player", "next"));
    }
}
