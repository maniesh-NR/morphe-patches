/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.comments;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.Base64;
import java.util.regex.Pattern;

import app.morphe.extension.shared.innertube.utils.ProtoFields;

record CommentTarget(String id, boolean post, boolean shortcut) {
    private static final String POST_PREFIX = "post-comments-";
    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern POST_ID = Pattern.compile("[A-Za-z0-9_-]+");

    @Nullable
    static CommentTarget resolve(String panel, String video, @Nullable String card,
                                 boolean videosEnabled, boolean shortcutsEnabled) {
        if (panel.startsWith(POST_PREFIX)) {
            String id = panel.substring(POST_PREFIX.length());
            return shortcutsEnabled && POST_ID.matcher(id).matches() ? new CommentTarget(id, true, true) : null;
        }
        if (!panel.equals("comment-item-section") && !panel.equals("engagement-panel-comments-section")) {
            return null; // Replies, Shorts and unrelated panels.
        }
        if (card != null) {
            return shortcutsEnabled ? new CommentTarget(card, false, true) : null;
        }
        return videosEnabled && VIDEO_ID.matcher(video).matches() ? new CommentTarget(video, false, false) : null;
    }

    /** The show-panel command built by FeedCardLayoutPatch.commentsPanelCommand, read at tap time. */
    @Nullable
    static String cardVideo(byte[] command) throws IOException {
        byte[] show = ProtoFields.readBytes(command, 138681778);
        if (show == null || !"comment-item-section".equals(ProtoFields.readString(show, 1))) return null;
        byte[] identifier = ProtoFields.readBytes(show, 10);
        if (identifier == null || ProtoFields.readVarint(identifier, 1, 0) != 4) return null;
        // Panel renderer, content, section list, continuation, continuation data.
        byte[] field = show;
        for (int number : new int[] { 2, 138681066, 3, 49399797, 2, 60487319 }) {
            field = ProtoFields.readBytes(field, number);
            if (field == null) return null;
        }
        String token = ProtoFields.readString(field, 1);
        if (token == null) return null;
        byte[] video = ProtoFields.readBytes(Base64.getUrlDecoder().decode(token.replace("%3D", "=")), 2);
        String id = video == null ? null : ProtoFields.readString(video, 2);
        return id != null && VIDEO_ID.matcher(id).matches() ? id : null;
    }
}
