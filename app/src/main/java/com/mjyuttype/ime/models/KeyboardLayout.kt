package com.mjyuttype.ime.models

/** Cantonese Keyboard Layout */
enum class KeyboardLayout(val identifier: Int) {
        /** 26 鍵全鍵盤 */
        Qwerty(1),

        /** 26 鍵三拼 */
        TripleStroke(2),

        /** 九宮格（9 鍵） */
        NineKey(3),

        /** 九宮格反查（左上角沿用原版 R / VXQ 反查選擇鍵） */
        NineKeyReverse(4),

        /** 音區九鍵（第 5 套，實驗性）：按聲母／元音／韻尾分組的九宮格 */
        SoundNineKey(5),

        /** 音區十六鍵（第 6 套）：同一套音區理念的 4×4 大按鍵版本，無聲調交互 */
        SoundSixteenKey(6),

        /** 音區十二鍵（第 7 套，實驗性）：3 行 4 列，格內音素單行展示，無聲調交互 */
        SoundTwelveKey(7);

        /** 26 鍵全鍵盤 */
        val isQwerty: Boolean
                get() = (this == Qwerty)

        /** 26 鍵三拼 */
        val isTripleStroke: Boolean
                get() = (this == TripleStroke)

        /** 九宮格（9 鍵），含反查變體 */
        val isNineKey: Boolean
                get() = (this == NineKey) || (this == NineKeyReverse)

        /** 九宮格反查 */
        val isNineKeyReverse: Boolean
                get() = (this == NineKeyReverse)

        /**
         * 音區九鍵（第 5 套）。
         *
         * 刻意**不併入** [isNineKey]：原版九鍵的 R/V/X/Q 反查分支、聲調快捷鍵位等
         * 都以 `isNineKey` 為準，若把新方案算進去會改變舊四套的行為。
         * 新方案一律用這個獨立的判斷走自己的分支。
         */
        val isSoundNineKey: Boolean
                get() = (this == SoundNineKey)

        /** 音區十六鍵（第 6 套）。與 [isSoundNineKey] 一樣刻意不併入 [isNineKey]。 */
        val isSoundSixteenKey: Boolean
                get() = (this == SoundSixteenKey)

        /** 音區十二鍵（第 7 套）。與前兩套一樣刻意不併入 [isNineKey]。 */
        val isSoundTwelveKey: Boolean
                get() = (this == SoundTwelveKey)

        /**
         * 「音區」系列（九鍵 + 十六鍵 + 十二鍵）。
         *
         * 三套共用同一個 [SoundGrid] 引擎與同一套大按鍵排版，凡是不需要區分格數的地方
         * （候選生成、上屏回退、讀音補字、側欄）都用這個判斷，避免日後新增方案時漏改。
         * 原版九鍵 [isNineKey] 仍然只涵蓋 NineKey / NineKeyReverse，不受影響。
         */
        val isSoundGrid: Boolean
                get() = isSoundNineKey || isSoundSixteenKey || isSoundTwelveKey

        /** 無聲調交互的音區方案（十六鍵、十二鍵）。 */
        val isToneFreeSoundGrid: Boolean
                get() = isSoundSixteenKey || isSoundTwelveKey

        companion object {
                fun layoutOf(value: Int): KeyboardLayout = entries.find { it.identifier == value } ?: Qwerty
        }
}
