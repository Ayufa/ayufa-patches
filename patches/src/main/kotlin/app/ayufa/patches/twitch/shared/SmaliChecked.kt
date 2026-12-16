package app.ayufa.patches.twitch.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.Method

/**
 * Counts executable Smali instruction lines (ignoring blank lines, comments, labels, and directives).
 */
internal fun expectedInstructionCount(smali: String): Int =
    smali.lineSequence()
        .map { it.substringBefore('#').trim() }
        .count { it.isNotEmpty() && !it.startsWith(":") && !it.startsWith(".") }

/**
 * Wraps Morphe's [addInstructions] and verifies that every Smali instruction line actually compiled
 * into dexlib2 instructions (preventing silent drops when registers exceed 4-bit v15 limits).
 */
internal fun MutableMethod.addCheckedInstructions(index: Int, smali: String) {
    val expected = expectedInstructionCount(smali)
    val before = implementation?.instructions?.size
        ?: throw PatchException("Twitch: $definingClass->$name has no method implementation")
    addInstructions(index, smali)
    val added = implementation!!.instructions.size - before
    if (added != expected) {
        throw PatchException(
            "Twitch: ${expected - added} of $expected Smali instructions failed to compile in $definingClass->$name: " +
                smali.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; "),
        )
    }
}

/**
 * Wraps Morphe's [addInstructionsWithLabels] and verifies that every Smali instruction line compiled.
 */
internal fun MutableMethod.addCheckedInstructionsWithLabels(
    index: Int,
    smali: String,
    vararg labels: ExternalLabel,
) {
    val expected = expectedInstructionCount(smali)
    val before = implementation?.instructions?.size
        ?: throw PatchException("Twitch: $definingClass->$name has no method implementation")
    addInstructionsWithLabels(index, smali, *labels)
    val added = implementation!!.instructions.size - before
    if (added != expected) {
        throw PatchException(
            "Twitch: ${expected - added} of $expected labeled Smali instructions failed to compile in $definingClass->$name: " +
                smali.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; "),
        )
    }
}

internal fun Method.isStaticMethod(): Boolean = AccessFlags.STATIC.isSet(accessFlags)

private fun registerWidthOf(type: CharSequence): Int =
    if (type.toString() == "J" || type.toString() == "D") 2 else 1

internal fun Method.totalParameterRegisters(): Int =
    (if (isStaticMethod()) 0 else 1) + parameterTypes.sumOf { registerWidthOf(it) }

internal fun Method.localsCount(): Int =
    implementation!!.registerCount - totalParameterRegisters()

internal fun Method.thisRegister(): Int {
    if (isStaticMethod()) {
        throw PatchException("Twitch: expected instance method, but $definingClass->$name is static")
    }
    return localsCount()
}

/**
 * Returns the `vN` register number for declared signature parameter [index] (0-based, excluding `this`).
 */
internal fun Method.argumentRegister(index: Int): Int {
    if (index !in parameterTypes.indices) {
        throw PatchException("Twitch: $definingClass->$name has no argument $index")
    }
    return localsCount() +
        (if (isStaticMethod()) 0 else 1) +
        parameterTypes.take(index).sumOf { registerWidthOf(it) }
}

/**
 * Formats register [reg] as `vN` for local registers and `pK` for parameter registers,
 * which Morphe Patcher's Smali compiler always accepts even in methods with > 32 registers.
 */
internal fun Method.registerName(reg: Int): String {
    val locals = localsCount()
    return if (reg >= locals) "p${reg - locals}" else "v$reg"
}

internal fun Method.thisParam(): String = registerName(thisRegister())

internal fun Method.argumentParam(index: Int): String = registerName(argumentRegister(index))
