package org.jyutping.jyutping.models

import org.jyutping.jyutping.presets.PresetString

/** A single input carrying a definite key or a keypad letter group. */
sealed interface InputPulse {

        /** A definite virtual key and its keyboard case. */
        data class Basic(val event: BasicInputEvent) : InputPulse

        /** A nine-key keypad letter group without keyboard-case information. */
        data class Combined(val combo: KeypadCombo) : InputPulse

        /**
         * 一个九宫格按键对应多组候选字母序列，由粤拼引擎按上下文判定取哪一组。
         * 例如左上角键可产出 aa / oe / eo 三种序列。
         */
        data class Ambiguous(val sequences: List<List<KeypadCombo>>) : InputPulse

        /** Whether this pulse identifies a reverse-lookup trigger (`r`, `v`, `x`, or `q`), regardless of keyboard case. Keypad combos always return `false`. */
        val isReverseLookupTrigger: Boolean
                get() = when (this) {
                        is Basic -> event.key.isReverseLookupTrigger
                        is Combined -> false
                        is Ambiguous -> false
                }

        /** Whether this pulse is a basic apostrophe event. */
        val isApostrophe: Boolean
                get() = when (this) {
                        is Basic -> event.key.isApostrophe
                        is Combined -> false
                        is Ambiguous -> false
                }

        /** Display text of this pulse. Combos use their first letter. */
        val text: String
                get() = when (this) {
                        is Basic -> if (event.isCapitalized) event.key.text.uppercase() else event.key.text
                        is Combined -> combo.letters.first()
                        is Ambiguous -> sequences.firstOrNull()?.firstOrNull()?.letters?.first() ?: PresetString.EMPTY
                }

        /** 该脉冲消耗的按键输入单位数，用于候选上屏后回退缓冲区。 */
        val inputUnits: Int
                get() = when (this) {
                        is Basic -> 1
                        is Combined -> 1
                        is Ambiguous -> sequences.firstOrNull()?.size ?: 1
                }
}

/** Only the basic events, in list order. */
val List<InputPulse>.basicEvents: List<BasicInputEvent>
        get() = mapNotNull { (it as? InputPulse.Basic)?.event }

/** Only the combined keypad letter groups, in list order. */
val List<InputPulse>.keypadCombos: List<KeypadCombo>
        get() = mapNotNull { (it as? InputPulse.Combined)?.combo }

/** 展开九宫格输入序列：普通键取自身，歧义键展开为它代表的多组序列。 */
val List<InputPulse>.keypadComboExpansions: List<List<KeypadCombo>>
        get() = fold(listOf(emptyList<KeypadCombo>())) { prefixList, pulse ->
                val options: List<List<KeypadCombo>> = when (pulse) {
                        is InputPulse.Combined -> listOf(listOf(pulse.combo))
                        is InputPulse.Ambiguous -> pulse.sequences
                        is InputPulse.Basic -> emptyList()
                }
                if (options.isEmpty()) emptyList() else prefixList.flatMap { prefix -> options.map { prefix + it } }
        }

/** 按输入单位（而非脉冲个数）回退缓冲区；普通键行为与 `drop(count)` 完全一致。 */
fun List<InputPulse>.dropInputUnits(count: Int): List<InputPulse> {
        var remaining = count
        for ((index, pulse) in withIndex()) {
                if (remaining <= 0) return drop(index)
                remaining -= pulse.inputUnits
        }
        return emptyList()
}
