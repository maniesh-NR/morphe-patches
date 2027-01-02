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
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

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

    @Test
    public void onlyVideoTrackTypeChangesAndOriginalSetIsImmutable() {
        Set<Integer> original = Set.of(1, 3);
        Set<Integer> disabled = PipStashPatch.withVideoTrackDisabled(original, true);
        assertEquals(Set.of(1, 2, 3), disabled);
        assertEquals(Set.of(1, 3), original);
        assertNull(PipStashPatch.withVideoTrackDisabled(disabled, true));
        assertEquals(original, PipStashPatch.withVideoTrackDisabled(disabled, false));
        assertNull(PipStashPatch.withVideoTrackDisabled(original, false));
    }

    @Test
    public void trackRestoreOnlyChangesOwnedVideoDisable() {
        Map<String, Set<Integer>> types = new HashMap<>();
        types.put("first", Set.of(3));
        types.put("second", Set.of(2, 3)); // The host had already disabled video.
        var track = new PipStashPatch.TrackState<String>((player, disabled) -> {
            Set<Integer> next = PipStashPatch.withVideoTrackDisabled(types.get(player), disabled);
            if (next == null) return false;
            types.put(player, next);
            return true;
        });
        track.suppress("first");
        track.suppress("first");
        assertEquals(Set.of(2, 3), types.get("first"));
        track.suppress("second");
        assertEquals(Set.of(3), types.get("first"));
        track.restore();
        track.restore();
        assertEquals(Set.of(2, 3), types.get("second"));
    }

    @Test
    public void restorePreservesOtherTrackChangesAndHandlesMissingSurface() {
        Map<String, Set<Integer>> types = new HashMap<>();
        types.put("player", Set.of());
        var track = new PipStashPatch.TrackState<String>((player, disabled) -> {
            Set<Integer> next = PipStashPatch.withVideoTrackDisabled(types.get(player), disabled);
            if (next == null) return false;
            types.put(player, next);
            return true;
        });
        track.suppress(null);
        track.suppress("player");
        types.put("player", Set.of(2, 3)); // The app changed another type.
        track.restore();
        assertEquals(Set.of(3), types.get("player"));
        track.suppress("player");
        track.restore();
        assertEquals(Set.of(3), types.get("player"));
    }

    @Test
    public void unsupportedTrackControlLeavesPlayerUnchanged() {
        List<Boolean> changes = new ArrayList<>();
        var track = new PipStashPatch.TrackState<String>((player, disabled) -> {
            changes.add(disabled);
            return false;
        });
        track.suppress("player");
        track.suppress("player");
        track.restore();
        assertEquals(List.of(true), changes);
    }
    @Test
    public void customSelectorFlagIsScopedByIdentityAndRestored() {
        var state = new PipStashPatch.SelectorState();
        Object first = new String("selector");
        Object other = new String("selector");
        assertEquals(false, state.set(first, false));
        assertEquals(true, state.set(first, true));
        assertEquals(true, state.isSuppressed(first));
        assertEquals(false, state.isSuppressed(other));
        assertEquals(false, state.set(first, true));
        assertEquals(false, state.set(other, false));
        assertEquals(true, state.set(first, false));
        assertEquals(false, state.isSuppressed(first));
        assertEquals(true, state.set(other, true));
        assertEquals(false, state.isSuppressed(first));
        assertEquals(true, state.isSuppressed(other));
    }
    @Test
    public void customSelectionFiltersOnlyVideoRendererEntries() {
        int[] types = {1, 2, 3, 2, 6};
        Object[] configs = {"a", "v1", "t", "v2", "m"};
        Object[] selections = configs.clone();
        assertEquals(0, PipStashPatch.clearVideoSelections(new int[]{2}, configs, selections));
        assertSame("v1", selections[1]);
        assertEquals(2, PipStashPatch.clearVideoSelections(types, configs, selections));
        assertSame("a", selections[0]);
        assertSame("t", configs[2]);
        assertSame("m", selections[4]);
        assertNull(configs[1]);
        assertNull(configs[3]);
        assertNull(selections[1]);
        assertNull(selections[3]);
        assertEquals(0, PipStashPatch.clearVideoSelections(types, configs, selections));
    }
}
