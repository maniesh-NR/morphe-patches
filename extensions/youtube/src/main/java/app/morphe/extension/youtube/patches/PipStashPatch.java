/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.app.Activity;
import android.app.PictureInPictureUiState;
import android.os.Build;
import android.os.Looper;
import android.view.Surface;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.youtube.settings.Settings;

@SuppressWarnings("unused")
public final class PipStashPatch {
    public interface VideoOutput {
        void patch_setVideoSurface(@Nullable Surface surface);
    }

    public interface VideoTrackControl {
        /** Returns true only if this operation actually changed the disabled-track set. */
        boolean patch_setVideoTrackDisabled(boolean disabled);
    }

    public interface CustomTrackControl {
        boolean patch_setCustomVideoSuppressed(boolean suppressed);
    }

    // The custom selector runs on the playback thread, not the activity thread.
    // Scope the flag to the particular selector and never retain a released player.
    private static final SelectorState customSelectors = new SelectorState();

    public static boolean setCustomVideoSuppressed(Object selector, boolean suppressed) {
        return customSelectors.set(selector, suppressed);
    }

    public static boolean isCustomVideoSuppressed(Object selector) {
        return customSelectors.isSuppressed(selector);
    }

    public static void filterCustomVideoSelections(Object selector, int[] types,
                                                   Object[] configs, Object[] selections) {
        if (!customSelectors.isSuppressed(selector)) return;
        int count = clearVideoSelections(types, configs, selections);
        if (count > 0) Logger.printDebug(() -> "PiP custom video selections suppressed: " + count);
    }

    static int clearVideoSelections(int[] types, Object[] configs, Object[] selections) {
        if (types.length != configs.length || types.length != selections.length) return 0;
        int count = 0;
        for (int i = 0; i < types.length; i++) {
            if (types[i] != 2) continue; // Media3 C.TRACK_TYPE_VIDEO.
            if (selections[i] != null) count++;
            configs[i] = null;
            selections[i] = null;
        }
        return count;
    }

    static final class SelectorState {
        private WeakReference<Object> owner = new WeakReference<>(null);

        synchronized boolean set(Object selector, boolean suppressed) {
            if (selector == null) return false;
            if (suppressed) {
                if (owner.get() == selector) return false;
                owner = new WeakReference<>(selector);
                return true;
            }
            if (owner.get() != selector) return false;
            owner.clear();
            return true;
        }

        synchronized boolean isSuppressed(Object selector) {
            return selector != null && owner.get() == selector;
        }
    }

    private static final TrackState<VideoOutput> tracks = new TrackState<>((player, disabled) -> {
        if (!(player instanceof VideoTrackControl control)) return false;
        try {
            boolean changed = control.patch_setVideoTrackDisabled(disabled);
            Logger.printDebug(() -> "PiP video track " + (disabled ? "disable" : "restore")
                    + (changed ? " changed" : " unchanged"));
            return changed;
        } catch (Exception ex) {
            Logger.printException(() -> "PiP video track change failure", ex);
            return false;
        }
    });

    private static final OutputState<VideoOutput, Surface> output =
            new OutputState<>((player, surface) -> {
                player.patch_setVideoSurface(surface);
                Logger.printDebug(() -> surface == null ? "Stashed PiP: detached video" : "Unstashed PiP: restored video");
            }, Surface::isValid);
    private static WeakReference<Activity> owner = new WeakReference<>(null);

    private PipStashPatch() {
    }

    private static boolean enabled() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Settings.PIP_STASH_AUDIO.get();
    }

    /** Only the main player can be controlled from the activity's UI thread. */
    @Nullable
    public static Surface onSetSurface(VideoOutput player, @Nullable Surface surface) {
        try {
            if (!enabled() || Looper.myLooper() != Looper.getMainLooper()) return surface;
            Activity activity = owner.get();
            if (output.stashed && (activity == null || activity.isDestroyed() || activity.isFinishing())) {
                output.clear();
                owner.clear();
                tracks.restore();
            }
            // New players or surfaces may arrive while PiP is stashed. Track selection
            // belongs to the player, not the surface; a null surface must not forget it.
            if (output.stashed && !output.switching && surface != null) tracks.suppress(player);
            return output.onSurface(player, surface);
        } catch (Exception ex) {
            Logger.printException(() -> "onSetSurface failure", ex);
            return surface;
        }
    }

    @RequiresApi(31)
    public static void onPipUiStateChanged(Activity activity, PictureInPictureUiState state) {
        try {
            // The AndroidX callback may be shared by other activities.
            if (!enabled() || owner.get() != activity) return;
            if (state.isStashed() && (!activity.isInPictureInPictureMode() || activity.isFinishing())) return;
            setStashed(state.isStashed());
        } catch (Exception ex) {
            Logger.printException(() -> "onPipUiStateChanged failure", ex);
        }
    }

    public static void onPipModeChanged(Activity activity, boolean entering) {
        try {
            if (!enabled()) return;
            if (entering) {
                if (owner.get() != activity) {
                    setStashed(false);
                    owner = new WeakReference<>(activity);
                }
            } else if (owner.get() == activity) {
                owner.clear();
                if (activity.isFinishing() || activity.isDestroyed()) {
                    output.clear();
                    tracks.restore();
                } else {
                    setStashed(false);
                }
            }
        } catch (Exception ex) {
            Logger.printException(() -> "onPipModeChanged failure", ex);
        }
    }

    private static void setStashed(boolean stashed) {
        if (stashed) {
            // Keep the existing surface fallback for players that do not support
            // changing track parameters. Neither operation seeks or forces play.
            output.setStashed(true);
            tracks.suppress(output.player.get());
        } else {
            try {
                output.setStashed(false);
            } finally {
                // Restore even if the surface was destroyed or replaced.
                tracks.restore();
            }
        }
    }

    /**
     * Injection point used by the generated Media3 bridge. The caller copies the
     * current parameters so audio, preferences and all other disabled types remain.
     * Null means no change is necessary; never mutate the player's immutable set.
     */
    @Nullable
    public static Set<Integer> withVideoTrackDisabled(Set<Integer> disabledTypes, boolean disabled) {
        final int videoTrackType = 2; // Media3 C.TRACK_TYPE_VIDEO.
        if (disabledTypes.contains(videoTrackType) == disabled) return null;
        Set<Integer> updated = new HashSet<>(disabledTypes);
        if (disabled) updated.add(videoTrackType);
        else updated.remove(videoTrackType);
        return updated;
    }

    /** Remembers only a video-disable change owned by this feature. */
    static final class TrackState<P> {
        private final BiPredicate<P, Boolean> change;
        private WeakReference<P> owned = new WeakReference<>(null);
        private WeakReference<P> attempted = new WeakReference<>(null);
        private boolean switching;

        TrackState(BiPredicate<P, Boolean> change) {
            this.change = change;
        }

        void suppress(@Nullable P player) {
            if (player == null || switching || attempted.get() == player) return;
            switching = true;
            try {
                restoreInternal();
                attempted = new WeakReference<>(player);
                if (change.test(player, true)) owned = new WeakReference<>(player);
            } finally {
                switching = false;
            }
        }

        private void restoreInternal() {
            P player = owned.get();
            owned.clear();
            attempted.clear();
            if (player != null) change.test(player, false);
        }

        void restore() {
            if (switching) return;
            switching = true;
            try {
                restoreInternal();
            } finally {
                switching = false;
            }
        }
    }

    /**
     * The player owns playback and the app owns the surface. Only change their connection.
     * Never release a surface, seek, or force play when the user has paused.
     */
    static final class OutputState<P, S> {
        private final BiConsumer<P, S> setSurface;
        private final Predicate<S> isValid;
        private WeakReference<P> player = new WeakReference<>(null);
        private WeakReference<S> surface = new WeakReference<>(null);
        private boolean stashed;
        private boolean switching;

        OutputState(BiConsumer<P, S> setSurface, Predicate<S> isValid) {
            this.setSurface = setSurface;
            this.isValid = isValid;
        }

        @Nullable
        S onSurface(P source, @Nullable S requested) {
            // Our own setVideoSurface(null) passes through the same hook.
            if (switching && source == player.get()) return requested;
            if (requested != null) {
                player = new WeakReference<>(source);
                surface = new WeakReference<>(requested);
            } else if (source == player.get()) {
                player.clear();
                surface.clear();
            }
            return stashed ? null : requested;
        }

        void setStashed(boolean value) {
            if (stashed == value) return;
            stashed = value;
            P target = player.get();
            S requested = surface.get();
            if (target == null || requested == null || !isValid.test(requested)) return;
            switching = true;
            try {
                setSurface.accept(target, value ? null : requested);
            } finally {
                switching = false;
            }
        }

        void clear() {
            player.clear();
            surface.clear();
            stashed = false;
        }
    }
}
