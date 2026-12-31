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
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.youtube.settings.Settings;

@SuppressWarnings("unused")
public final class PipStashPatch {
    public interface VideoOutput {
        void patch_setVideoSurface(@Nullable Surface surface);
    }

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
            }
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
            output.setStashed(state.isStashed());
        } catch (Exception ex) {
            Logger.printException(() -> "onPipUiStateChanged failure", ex);
        }
    }

    public static void onPipModeChanged(Activity activity, boolean entering) {
        try {
            if (!enabled()) return;
            if (entering) {
                if (owner.get() != activity) {
                    output.setStashed(false);
                    owner = new WeakReference<>(activity);
                }
            } else if (owner.get() == activity) {
                owner.clear();
                if (activity.isFinishing() || activity.isDestroyed()) {
                    output.clear();
                } else {
                    output.setStashed(false);
                }
            }
        } catch (Exception ex) {
            Logger.printException(() -> "onPipModeChanged failure", ex);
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
