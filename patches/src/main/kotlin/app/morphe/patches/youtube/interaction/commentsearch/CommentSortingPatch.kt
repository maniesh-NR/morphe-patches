/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.youtube.interaction.commentsearch

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patches.all.misc.resources.addResourcesPatch
import app.morphe.patches.shared.misc.settings.preference.SwitchPreference
import app.morphe.patches.youtube.interaction.ask.RegisterEngagementPanelFingerprint
import app.morphe.patches.youtube.interaction.ask.LithoButtonCommandFingerprint
import app.morphe.patches.youtube.misc.engagement.engagementPanelHookPatch
import app.morphe.patches.youtube.misc.engagement.panelControllerMethodRef
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.settings.PreferenceScreen
import app.morphe.patches.youtube.misc.settings.settingsPatch
import app.morphe.patches.youtube.shared.Constants.COMPATIBILITY_YOUTUBE
import app.morphe.patches.youtube.video.information.videoInformationPatch
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction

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
        engagementPanelHookPatch,
        videoInformationPatch,
    )

    compatibleWith(COMPATIBILITY_YOUTUBE)

    execute {
        PreferenceScreen.COMMENTS.addPreferences(
            SwitchPreference("morphe_comment_sort", summary = true),
            SwitchPreference("morphe_comment_sort_posts_and_feed", summary = true),
        )
        hookCommentPanelHeader(EXTENSION_CLASS)

        // Capture the button's command before dispatch converts it to a show-panel command.
        LithoButtonCommandFingerprint.methodOrNull?.let { method ->
            val index = LithoButtonCommandFingerprint.instructionMatches.last().index
            val command = method.getInstruction<FiveRegisterInstruction>(index).registerD
            method.addInstruction(
                index,
                "invoke-static { v$command }, $EXTENSION_CLASS->onButtonCommand(Lcom/google/protobuf/MessageLite;)V"
            )
        }

        // Registering the new renderer may consume the continuation before the show command.
        // Older clients do not expose this registration signature; retain the command hook.
        RegisterEngagementPanelFingerprint.methodOrNull?.addInstruction(
            0,
            "invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->onPanelRegistered(Ljava/lang/Object;Lcom/google/protobuf/MessageLite;)V"
        )

        // Commands may bypass the router. Read the actual show command at the panel controller.
        // The controller has many registers on newer clients, so use invoke-static/range.
        panelControllerMethodRef.get()!!.addInstruction(
            0,
            "invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->onPanelCommand(Ljava/lang/Object;Lcom/google/protobuf/MessageLite;)V"
        )
    }
}
