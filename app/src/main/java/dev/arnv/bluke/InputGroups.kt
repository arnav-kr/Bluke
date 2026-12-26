package dev.arnv.bluke

internal enum class ObservedInput { Keyboard, Pointer, Controller, Media }

internal data class InputPart(val id: Int, val name: String, val vendor: Int, val product: Int,
    val keyboard: Boolean, val mouse: Boolean, val pad: Boolean)
// Keep a composite device's other capabilities. A volume knob alone never creates a keyboard.
internal fun InputPart.observed(kinds: Set<ObservedInput>): InputPart {
    if (kinds.isEmpty()) return this
    val typed = ObservedInput.Keyboard in kinds
    val moved = ObservedInput.Pointer in kinds
    val played = ObservedInput.Controller in kinds
    return copy(keyboard = keyboard || typed, mouse = mouse || moved,
        pad = played || pad && !typed && !moved)
}

// Capture changes Android's source bits on the same input device. Preserve other
// source classes (keyboard, joystick, etc.) so a real capability change still stops input.
internal fun captureStableSources(sources: Int): Int {
    val mouse = android.view.InputDevice.SOURCE_MOUSE
    val relative = android.view.InputDevice.SOURCE_MOUSE_RELATIVE
    if (sources and relative != relative) return sources
    val remaining = sources and relative.inv()
    return remaining or mouse
}

internal data class InputGroup(val owner: Int, val title: String, val mouse: Boolean, val keyboard: Boolean, val pad: Boolean)

internal data class InputEvidence(val pointer: Boolean, val alphabetic: Boolean, val letters: Int,
    val padSource: Boolean, val stickPair: Boolean, val gameButtons: Int) {
    // Android's source flags include auxiliary shortcuts on many receivers.
    val keyboard get() = alphabetic && (letters >= 3 || letters < 0 || !pointer && !padSource)
    val pad get() = padSource && (stickPair && (!pointer || gameButtons >= 2) ||
        gameButtons >= 2 && !pointer && !keyboard)
}

private val virtualName = Regex("""(?:^|[^a-z0-9])(?:uinput|u-input|virtual (?:keyboard|mouse|gamepad))(?:\d*($|[^a-z0-9]))""", RegexOption.IGNORE_CASE)
internal fun syntheticInput(name: String) = virtualName.containsMatchIn(name)
private val suffix = Regex("""[\s:_-]+(consumer controls?|system control|control|media keys|input|keyboard|mouse|extra buttons)$""", RegexOption.IGNORE_CASE)
private val inputSuffix = Regex("""[\s:_-]+input$""", RegexOption.IGNORE_CASE)
private fun InputPart.family() = name.trim().replace(suffix, "").replace(suffix, "").lowercase()
private fun String.removeSuffixRole() = replace(suffix, "").trim().lowercase()
private fun InputPart.role() = suffix.find(name.trim())?.groupValues?.get(1)?.lowercase()

internal fun groupInputs(parts: List<InputPart>): Map<Int, InputGroup> = buildMap {
    val real = parts.filterNot { syntheticInput(it.name) }
    real.filter { it.keyboard || it.mouse || it.pad }.forEach {
        put(it.id, InputGroup(it.id, it.name, it.mouse, it.keyboard, it.pad))
    }
    // Never merge solely on VID/PID. Two identical devices or a shared receiver may have the same IDs.
    val families = real.filter { it.vendor != 0 && it.product != 0 }.groupBy {
        Triple(it.vendor, it.product, it.family())
    }
    for ((key, members) in families) {
        if (members.size < 2 || key.third.isBlank()) continue
        // Some mice advertise a keyboard for macros and put the actual pointer on
        // the consumer-control interface. Keep the keyboard usable under one owner.
        val pointer = members.singleOrNull { it.mouse && !it.pad }
        val bank = members.singleOrNull { it.keyboard && !it.mouse && !it.pad }
        if (members.size == 2 && pointer != null && bank != null &&
            bank.role() == "mouse" && (pointer.name.trim().equals(bank.name.trim(), true) ||
                pointer.name.trim().removeSuffixRole() == bank.name.trim().lowercase())) {
            val group = InputGroup(pointer.id, bank.name.trim(), true, true, false)
            members.forEach { put(it.id, group) }
            continue
        }
        val primary = members.singleOrNull {
            (it.keyboard || it.mouse || it.pad) && it.role() in listOf(null, "keyboard", "input", "mouse")
        } ?: continue
        val children = members.filter { it != primary }
        if (children.any { it.role() in listOf(null, "keyboard", "mouse", "input") || it.keyboard && !primary.keyboard } ||
            children.distinctBy { it.role() }.size != children.size) continue
        val group = InputGroup(primary.id, primary.name.trim().replace(inputSuffix, ""),
            members.any { it.mouse }, primary.keyboard, primary.pad)
        members.forEach { put(it.id, group) }
    }
}

// A split keyboard's volume control cannot by itself verify the typing interface.
internal fun Map<Int, InputGroup>.checkedOwners(observed: Map<Int, Set<ObservedInput>>): Set<Int> =
    observed.mapNotNullTo(mutableSetOf()) { (part, kinds) ->
        val group = this[part] ?: return@mapNotNullTo null
        group.owner.takeIf {
            when {
                group.pad -> ObservedInput.Controller in kinds
                else -> (group.mouse && ObservedInput.Pointer in kinds) ||
                    (group.keyboard && ObservedInput.Keyboard in kinds)
            }
        }
    }
