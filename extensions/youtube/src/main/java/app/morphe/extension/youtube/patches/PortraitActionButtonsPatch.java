/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.view.ViewGroup;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.patches.components.ContextInterface;
import app.morphe.extension.youtube.settings.Settings;

/** The watch page action bar. Fullscreen quick actions and Shorts have separate templates. */
@SuppressWarnings("unused")
public final class PortraitActionButtonsPatch {
    private static final boolean ENABLED = isPatchIncluded() && Settings.CUSTOMIZE_PORTRAIT_BUTTONS.get()
            && !Settings.HIDE_ACTION_BAR.get();
    static final boolean SHOW_SUBSCRIBERS = ENABLED && Settings.SHOW_ACTION_BAR_SUBSCRIBERS.get()
            && !Settings.HIDE_CHANNEL_PROFILE_BUTTON.get() && !Settings.HIDE_CHANNEL_PROFILE_SUBSCRIBE_BUTTON.get()
            && !Settings.HIDE_CHANNEL_BAR.get();
    static final boolean COMPACT = ENABLED && Settings.COMPACT_ACTION_BUTTON_SPACING.get();
    static final boolean ICONS_ONLY = ENABLED && Settings.HIDE_ACTION_BUTTON_LABELS.get();

    static final ButtonShape SHAPE = ICONS_ONLY ? Settings.PORTRAIT_BUTTON_SHAPE.get() : ButtonShape.ORIGINAL;

    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false; // Modified during patching.
    }

    /** Injection point. */
    public static CharSequence onLithoTextLoaded(ContextInterface context, CharSequence text) {
        if ((!ICONS_ONLY && !SHOW_SUBSCRIBERS) || context == null || text == null || text.length() == 0) {
            return text;
        }
        try {
            String identifier = context.patch_getIdentifier();
            if (identifier == null) return text;
            if (SHOW_SUBSCRIBERS && identifier.startsWith("compact_channel_bar.e")) {
                return ChannelSubscriberCount.markName(text);
            }
            if (ICONS_ONLY && Utils.startsWithAny(identifier, "video_action_bar.e", "compactify_video_action_bar.e")) {
                // Download and Clip are templates, not ButtonViewModels. Some layouts also put
                // the label outside the button, where clearing the title alone has no effect.
                StringBuilder path = context.patch_getPathBuilder();
                if (path != null && !Utils.containsAny(path, "compact_channel_bar", "like_button.e",
                        "like_dislike_button.e", "menu_item.e", "menu_sheet.e")
                        && Utils.containsAny(path, "download_button.e", "clip_button.e", "add_to_playlist_button.e",
                        "video_action_button.e", "overflow_menu_button.e")
                        && text.codePoints().noneMatch(Character::isDigit)) {
                    return "";
                }
            }
        } catch (Exception ex) {
            Logger.printException(() -> "onLithoTextLoaded failure", ex);
        }
        return text;
    }

    /** Injection point. */
    public static void onLayout(ViewGroup host) {
        if (!COMPACT && !SHOW_SUBSCRIBERS && !ICONS_ONLY) return;
        try {
            if (SHOW_SUBSCRIBERS) ChannelSubscriberCount.onLayout(host);
            if (COMPACT || ICONS_ONLY) ActionButtonSpacing.onLayout(host, COMPACT, ICONS_ONLY);
        } catch (Exception ex) {
            Logger.printException(() -> "Portrait action button layout failure", ex);
        }
    }
}
