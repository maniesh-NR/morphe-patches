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
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.addMethod
import app.morphe.patcher.util.addPatchInterface
import app.morphe.patches.shared.misc.settings.preference.SwitchPreference
import app.morphe.patches.youtube.misc.extension.sharedExtensionPatch
import app.morphe.patches.youtube.misc.fix.pipchatbar.PipModeChangedFingerprint
import app.morphe.patches.youtube.misc.settings.PreferenceScreen
import app.morphe.patches.youtube.misc.settings.settingsPatch
import app.morphe.patches.youtube.shared.Constants.COMPATIBILITY_YOUTUBE
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS = "Lapp/morphe/extension/youtube/patches/PipStashPatch;"
private const val OUTPUT = $$"Lapp/morphe/extension/youtube/patches/PipStashPatch$VideoOutput;"
private const val TRACK_CONTROL = $$"Lapp/morphe/extension/youtube/patches/PipStashPatch$VideoTrackControl;"
private const val UI_STATE = "Landroid/app/PictureInPictureUiState;"

@Suppress("unused")
val pipStashPatch = patch(
    name = "Audio only when PiP is stashed",
    description = "Adds an option to suspend video track selection and output while the picture-in-picture window " +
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
            it.classDef.addTrackControl()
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

/**
 * Resolve Media3's track-selection API from the player's own scrubbing-mode
 * implementation. It already copies the parameter builder and changes disabled
 * track types through the selector, so no obfuscated name or renderer index is
 * hard-coded. This structure was inspected in 20.26.46, 21.28.208 and 21.49.128.
 */
private fun MutableClass.addTrackControl() {
    val scrub = methods.singleOrNull {
        it.name == "setScrubbingModeEnabled" &&
                it.parameterTypes.map(CharSequence::toString) == listOf("Z") &&
                it.returnType == "V"
    } ?: throw PatchException("Media3 scrubbing-mode anchor is missing")
    val instructions = scrub.implementation?.instructions?.toList()
        ?: throw PatchException("Media3 scrubbing-mode anchor has no implementation")
    val refs = instructions.filterIsInstance<ReferenceInstruction>().map { it.reference }
    val calls = refs.filterIsInstance<MethodReference>().distinct()
    val fields = refs.filterIsInstance<FieldReference>().distinct()

    fun <T> List<T>.one(label: String): T = singleOrNull()
        ?: throw PatchException("Could not uniquely resolve Media3 $label")
    fun MethodReference.parameters() = parameterTypes.map(CharSequence::toString)

    // TrackSelector is the player's field whose type owns a no-argument object
    // getter, a boolean capability check and a setter for that getter's type.
    val selector = fields.filter { field ->
        field.definingClass == type && calls.any { get ->
            get.definingClass == field.type && get.parameters().isEmpty() &&
                    get.returnType.startsWith("L") && calls.any { set ->
                set.definingClass == field.type && set.parameters() == listOf(get.returnType) &&
                        set.returnType == "V"
            }
        }
    }.one("track selector field")
    val getParameters = calls.filter { get ->
        get.definingClass == selector.type && get.parameters().isEmpty() &&
                get.returnType.startsWith("L") && calls.any { set ->
            set.definingClass == selector.type && set.parameters() == listOf(get.returnType) &&
                    set.returnType == "V"
        }
    }.one("track parameters getter")
    val parametersType = getParameters.returnType
    val setParameters = calls.filter {
        it.definingClass == selector.type && it.parameters() == listOf(parametersType) &&
                it.returnType == "V"
    }.one("track parameters setter")
    val supported = calls.filter {
        it.definingClass == selector.type && it.parameters().isEmpty() && it.returnType == "Z"
    }.one("track parameters support check")
    val buildUpon = calls.filter {
        it.definingClass == parametersType && it.parameters().isEmpty() &&
                it.returnType.startsWith("L") && it.returnType != parametersType
    }.one("track parameters builder")
    val builderType = buildUpon.returnType
    val setDisabled = calls.filter {
        it.definingClass == builderType && it.parameters() == listOf("Ljava/util/Set;") &&
                it.returnType == "V"
    }.one("disabled track types setter")
    val build = calls.filter {
        it.definingClass == builderType && it.parameters().isEmpty() && it.returnType == parametersType
    }.one("track parameters build")
    val disabledTypes = fields.filter {
        it.definingClass == parametersType && it.type.startsWith("L")
    }.one("disabled track types field")

    // Use the same application-thread assertion as the original player method.
    val verifyThread = calls.firstOrNull()?.takeIf {
        it.definingClass == type && it.parameters().isEmpty() && it.returnType == "V"
    } ?: throw PatchException("Could not resolve Media3 application-thread assertion")

    addPatchInterface(
        TRACK_CONTROL,
        "patch_setVideoTrackDisabled",
        """
            invoke-virtual { p0 }, $verifyThread
            iget-object v0, p0, $selector
            if-eqz v0, :unchanged
            invoke-virtual { v0 }, $supported
            move-result v1
            if-eqz v1, :unchanged

            invoke-virtual { v0 }, $getParameters
            move-result-object v1
            iget-object v2, v1, $disabledTypes
            check-cast v2, Ljava/util/Set;
            invoke-static { v2, p1 }, $EXTENSION_CLASS->withVideoTrackDisabled(Ljava/util/Set;Z)Ljava/util/Set;
            move-result-object v2
            if-eqz v2, :unchanged

            invoke-virtual { v1 }, $buildUpon
            move-result-object v1
            invoke-virtual { v1, v2 }, $setDisabled
            invoke-virtual { v1 }, $build
            move-result-object v1
            invoke-virtual { v0, v1 }, $setParameters
            const/4 v0, 0x1
            return v0

            :unchanged
            const/4 v0, 0x0
            return v0
        """
    )
}
