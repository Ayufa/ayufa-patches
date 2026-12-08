package app.ayufa.patches.twitch.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal const val TWITCH_AD_PROXY_CLASS =
    "Lapp/ayufa/extension/twitch/TwitchAdProxy;"

internal const val TWITCH_SETTINGS_CLASS =
    "Lapp/ayufa/extension/twitch/TwitchSettings;"

internal const val TWITCH_SETTINGS_ENTRY_CLASS =
    "Lapp/ayufa/extension/twitch/TwitchSettingsEntry;"

internal const val TWITCH_AUTO_CLAIM_CLASS =
    "Lapp/ayufa/extension/twitch/TwitchAutoClaim;"

internal const val TWITCH_STARTUP_TAB_CLASS =
    "Lapp/ayufa/extension/twitch/TwitchStartupTab;"

/** Makes a method return immediately without doing any work. */
internal fun MutableMethod.returnVoidImmediately() {
    addInstructions(0, "return-void")
}

/** Makes an instance method return `null` immediately without touching local registers. */
internal fun MutableMethod.returnNullImmediately() {
    addInstructions(
        0,
        """
            const/4 p0, 0x0
            return-object p0
        """
    )
}

/** Makes an instance method return `""` immediately without touching local registers. */
internal fun MutableMethod.returnEmptyStringImmediately() {
    addInstructions(
        0,
        """
            const-string p0, ""
            return-object p0
        """
    )
}

/** Makes an instance method return `Collections.emptyList()` immediately without touching local registers. */
internal fun MutableMethod.returnEmptyListImmediately() {
    addInstructions(
        0,
        """
            invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;
            move-result-object p0
            return-object p0
        """
    )
}

private fun MutableMethod.findOnCreateAnchorIndex(): Int {
    val methodInstructions = implementation?.instructions
        ?: throw PatchException("onCreate has no implementation: $this")
    var targetIndex = methodInstructions.indexOfFirst { instruction ->
        instruction.opcode == Opcode.INVOKE_SUPER &&
            ((instruction as? ReferenceInstruction)?.reference as? MethodReference)
                ?.name == "onCreate"
    }
    if (targetIndex < 0) {
        targetIndex = methodInstructions.indexOfFirst { instruction ->
            (instruction.opcode == Opcode.INVOKE_VIRTUAL ||
                instruction.opcode == Opcode.INVOKE_DIRECT) &&
                ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                    ref.definingClass == definingClass &&
                        ref.parameterTypes == listOf("Landroid/os/Bundle;") &&
                        ref.returnType == "V"
                } == true
        }
    }
    if (targetIndex < 0) {
        throw PatchException("No super.onCreate() call found in $this")
    }
    return targetIndex
}

/**
 * Makes an activity finish itself right after its `super.onCreate()` call
 * (including Hilt-synthesized `onCreate` wrapper calls on the same class).
 */
internal fun MutableMethod.finishImmediatelyAfterSuperOnCreate() {
    val targetIndex = findOnCreateAnchorIndex()
    addInstructions(
        targetIndex + 1,
        """
            invoke-virtual { p0 }, Landroid/app/Activity;->finish()V
            return-void
        """
    )
}

private fun settingsGate(helper: String, label: String): String =
    """
        invoke-static {}, $TWITCH_SETTINGS_CLASS->$helper()Z
        move-result v0
        if-eqz v0, :$label
    """

/** Returns void immediately when [helper] on `TwitchSettings` returns true (requires `local >= 1`). */
internal fun MutableMethod.returnVoidIfEnabled(helper: String, label: String) {
    addInstructions(
        0,
        settingsGate(helper, label) +
            """
                return-void
                :$label
                nop
            """
    )
}

/**
 * Like [returnVoidIfEnabled], but also bumps a diagnostic counter on
 * `TwitchSettings` (a `()V` method named [counter]) when the gate blocks,
 * so the settings status can prove the gate actually fired.
 */
internal fun MutableMethod.returnVoidIfEnabledCounting(
    helper: String,
    counter: String,
    label: String
) {
    addInstructions(
        0,
        settingsGate(helper, label) +
            """
                invoke-static {}, $TWITCH_SETTINGS_CLASS->$counter()V
                return-void
                :$label
                nop
            """
    )
}

/**
 * Finishes the activity right after `super.onCreate()` (or Hilt wrapper) when
 * [helper] on `TwitchSettings` returns true (requires `local >= 1`).
 */
internal fun MutableMethod.finishIfEnabledAfterSuperOnCreate(
    helper: String,
    label: String
) {
    val targetIndex = findOnCreateAnchorIndex()
    addInstructions(
        targetIndex + 1,
        settingsGate(helper, label) +
            """
                invoke-virtual { p0 }, Landroid/app/Activity;->finish()V
                return-void
                :$label
                nop
            """
    )
}

/**
 * Rewrites every `return-object` site inside this method by inserting the
 * instructions produced by [helperCall] immediately before it (iterating in
 * descending order so earlier indices remain valid).
 */
internal fun MutableMethod.rewriteAllReturnObjects(helperCall: (String) -> String) {
    val methodInstructions = implementation?.instructions
        ?: throw PatchException("Method has no implementation: $this")
    val returnIndices = methodInstructions.mapIndexedNotNull { index, instruction ->
        if (instruction.opcode == Opcode.RETURN_OBJECT) index else null
    }
    if (returnIndices.isEmpty()) {
        throw PatchException("No return-object found in $this")
    }
    returnIndices.sortedDescending().forEach { index ->
        val reg = "v${(methodInstructions[index] as OneRegisterInstruction).registerA}"
        addInstructions(index, helperCall(reg))
    }
}

/**
 * Rewrites every `Uri.Builder.build()` result inside this method by inserting
 * [helperCall] immediately after its `move-result-object` (in descending order).
 */
internal fun MutableMethod.rewriteUriBuilderBuildCalls(helperCall: (String) -> String) {
    val methodInstructions = implementation?.instructions
        ?: throw PatchException("Method has no implementation: $this")
    val callIndices = methodInstructions.mapIndexedNotNull { index, instruction ->
        if (instruction.opcode == Opcode.INVOKE_VIRTUAL &&
            ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                ref.definingClass == "Landroid/net/Uri\$Builder;" &&
                    ref.name == "build" &&
                    ref.returnType == "Landroid/net/Uri;"
            } == true
        ) {
            index
        } else {
            null
        }
    }
    if (callIndices.isEmpty()) {
        throw PatchException("No Uri.Builder.build() calls found in $this")
    }
    callIndices.sortedDescending().forEach { index ->
        val moveResult = methodInstructions.getOrNull(index + 1)
            ?: throw PatchException("Missing instruction after Uri.Builder.build() at $index in $this")
        if (moveResult.opcode != Opcode.MOVE_RESULT_OBJECT) {
            throw PatchException("Uri.Builder.build() at $index is not followed by move-result-object in $this")
        }
        val reg = "v${(moveResult as OneRegisterInstruction).registerA}"
        addInstructions(index + 2, helperCall(reg))
    }
}
