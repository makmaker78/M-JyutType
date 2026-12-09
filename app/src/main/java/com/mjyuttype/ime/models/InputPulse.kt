package com.mjyuttype.ime.models

import com.mjyuttype.ime.presets.PresetString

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

        /**
         * 音區九鍵（第 5 套）的一格。
         *
         * 與 [Combined] 的差別：一格代表一組**音素字串**（b / ng / gw / aa / oe / yu），
         * 不是 T9 的固定字母鍵。所有音素一律保留在候選池，`biasX`/`biasY` 是這次點擊
         * 相對鍵面中心的歸一化落點（-1..1），只做柔和排序加分、不做強制判定。
         */
        data class Grid(
                val cellIndex: Int,
                val tokens: List<String>,
                val biasX: Float,
                val biasY: Float
        ) : InputPulse

        /** Whether this pulse identifies a reverse-lookup trigger (`r`, `v`, `x`, or `q`), regardless of keyboard case. Keypad combos always return `false`. */
        val isReverseLookupTrigger: Boolean
                get() = when (this) {
                        is Basic -> event.key.isReverseLookupTrigger
                        is Combined -> false
                        is Ambiguous -> false
                        is Grid -> false
                }

        /** Whether this pulse is a basic apostrophe event. */
        val isApostrophe: Boolean
                get() = when (this) {
                        is Basic -> event.key.isApostrophe
                        is Combined -> false
                        is Ambiguous -> false
                        is Grid -> false
                }

        /** Display text of this pulse. Combos use their first letter. */
        val text: String
                get() = when (this) {
                        is Basic -> if (event.isCapitalized) event.key.text.uppercase() else event.key.text
                        is Combined -> combo.letters.first()
                        is Ambiguous -> sequences.firstOrNull()?.firstOrNull()?.letters?.first() ?: PresetString.EMPTY
                        is Grid -> tokens.firstOrNull() ?: PresetString.EMPTY
                }

        /** 该脉冲消耗的按键输入单位数，用于候选上屏后回退缓冲区。 */
        val inputUnits: Int
                get() = when (this) {
                        is Basic -> 1
                        is Combined -> 1
                        is Ambiguous -> sequences.firstOrNull()?.size ?: 1
                        is Grid -> 1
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
                        // 音區九鍵不是 T9 編碼，展開成 KeypadCombo 沒有意義；
                        // 它走 SoundNineKey 自己的查詢鏈路。
                        is InputPulse.Grid -> emptyList()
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
