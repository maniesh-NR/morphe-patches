/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.patches.youtube.interaction.pictureinpicture

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.addMethod
import app.morphe.patcher.util.addPatchInterface
import app.morphe.patches.shared.misc.settings.preference.SwitchPreference
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.fix.pipchatbar.PipModeChangedFingerprint
import app.morphe.patches.youtube.misc.settings.PreferenceScreen
import app.morphe.patches.youtube.misc.settings.settingsPatch
import app.morphe.patches.youtube.shared.Constants.COMPATIBILITY_YOUTUBE
import com.android.tools.smali.dexlib2.iface.Method

private const val EXTENSION_CLASS = "Lapp/morphe/extension/youtube/patches/PipStashPatch;"
private const val OUTPUT = $$"Lapp/morphe/extension/youtube/patches/PipStashPatch$VideoOutput;"
private const val UI_STATE = "Landroid/app/PictureInPictureUiState;"

@Suppress("unused")
val pipStashPatch = patch(
    name = "Audio only when PiP is stashed",
    description = "Adds an option to suspend video output while the picture-in-picture window " +
            "is stashed at either edge of the screen. Requires Android 12 or later.",
    default = false
) {
    dependsOn(sharedExtensionPatch, settingsPatch)
    compatibleWith(COMPATIBILITY_YOUTUBE)

    execute {
        PreferenceScreen.PLAYER_BACKGROUND.addPreferences(
            SwitchPreference("morphe_pip_stash_audio", summary = true)
        )

        // Keep YouTube's player and the system PiP handle. The headphones action closes PiP.
        PipVideoSurfaceFingerprint.let {
            it.classDef.addPatchInterface(OUTPUT, "patch_setVideoSurface", it.method)
            it.method.addInstructions(
                0,
                """
                    invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->onSetSurface(${OUTPUT}Landroid/view/Surface;)Landroid/view/Surface;
                    move-result-object p1
                """
            )
        }

        // Leaving PiP (including expansion) is not guaranteed to send an unstash event.
        PipModeChangedFingerprint.method.addInstruction(
            0,
            "invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->onPipModeChanged(Landroid/app/Activity;Z)V"
        )

        val activity = PipModeChangedFingerprint.classDef
        val callbackName = "onPictureInPictureUiStateChanged"
        val hook = "invoke-static/range { p0 .. p1 }, $EXTENSION_CLASS->onPipUiStateChanged(Landroid/app/Activity;$UI_STATE)V"
        // AndroidX can implement this callback as a final method on a superclass.
        // Hook the nearest declaration instead of overriding it on MainActivity.
        fun Method.isUiStateCallback() = name == callbackName && returnType == "V" &&
                parameterTypes.singleOrNull()?.toString() == UI_STATE

        val declaringClass = generateSequence(classDefByOrNull(activity.type)) { current ->
            current.superclass?.let { classDefByOrNull(it) }
        }.firstOrNull { current -> current.methods.any { it.isUiStateCallback() } }
        if (declaringClass != null) {
            mutableClassDefBy(declaringClass).methods.single { it.isUiStateCallback() }.addInstruction(0, hook)
        } else {
            // Only Android 12+ invokes this framework callback.
            activity.addMethod(
                name = callbackName,
                parameters = listOf(UI_STATE),
                smali = """
                    invoke-super { p0, p1 }, ${activity.superclass}->$callbackName($UI_STATE)V
                    $hook
                    return-void
                """
            )
        }
    }
}
