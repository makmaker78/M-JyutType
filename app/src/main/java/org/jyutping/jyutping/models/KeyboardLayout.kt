package org.jyutping.jyutping.models

/** Cantonese Keyboard Layout */
enum class KeyboardLayout(val identifier: Int) {
        /** 26 鍵全鍵盤 */
        Qwerty(1),

        /** 26 鍵三拼 */
        TripleStroke(2),

        /** 九宮格（9 鍵） */
        NineKey(3),

        /** 九宮格反查（左上角沿用原版 R / VXQ 反查選擇鍵） */
        NineKeyReverse(4);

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

        companion object {
                fun layoutOf(value: Int): KeyboardLayout = entries.find { it.identifier == value } ?: Qwerty
        }
}
