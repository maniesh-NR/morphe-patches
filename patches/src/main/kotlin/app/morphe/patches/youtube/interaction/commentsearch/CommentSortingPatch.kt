/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.youtube.interaction.commentsearch

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patches.all.misc.resources.addResourcesPatch
import app.morphe.patches.shared.misc.settings.preference.SwitchPreference
import app.morphe.patches.youtube.misc.commandrouter.AccountScopedCommandRouterExecuteCommandFingerprint
import app.morphe.patches.youtube.misc.commandrouter.CommandRouterExecuteCommandFingerprint
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.settings.PreferenceScreen
import app.morphe.patches.youtube.misc.settings.settingsPatch
import app.morphe.patches.youtube.shared.Constants.COMPATIBILITY_YOUTUBE
import app.morphe.patches.youtube.video.information.videoInformationPatch

private const val EXTENSION_CLASS = "Lapp/morphe/extension/youtube/comments/CommentSortingPatch;"

@Suppress("unused")
val commentSortingPatch = patch(
    name = "Comment sorting",
    description = "Adds Popular and Oldest to video comments and sort buttons to post and feed card comments."
) {
    dependsOn(
        sharedExtensionPatch,
        settingsPatch,
        addResourcesPatch,
        commentPanelHeaderHookPatch,
        videoInformationPatch,
    )

    compatibleWith(COMPATIBILITY_YOUTUBE)

    execute {
        PreferenceScreen.COMMENTS.addPreferences(
            SwitchPreference("morphe_comment_sort", summary = true),
            SwitchPreference("morphe_comment_sort_posts_and_feed", summary = true),
        )
        hookCommentPanelHeader(EXTENSION_CLASS)

        // The video of a feed card can differ from the video playing in the miniplayer.
        arrayOf(
            CommandRouterExecuteCommandFingerprint,
            AccountScopedCommandRouterExecuteCommandFingerprint
        ).forEach {
            it.method.addInstruction(
                0,
                "invoke-static { p1 }, $EXTENSION_CLASS->onCommand(Lcom/google/protobuf/MessageLite;)V"
            )
        }
    }
}
