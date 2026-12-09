package com.mjyuttype.ime.models

enum class LexiconType {

        Cantonese,

        /** Plain text. Examples: Face ID, SwiftUI, Café */
        Text,

        /** Note that `Lexicon.text.count == 1` not always true for this type. */
        Emoji,

        /** Note that `Lexicon.text.count == 1` not always true for this type. */
        Symbol,

        /** External physics keyboard composed text. Mainly for PunctuationKey. */
        Composed,

        /**
         * 聯想候選：候選池為空時，按游標前的文字給出的短語補全。
         *
         * 不是粵語詞條（[isCantonese] 為 false），所以不進讀音欄、不併進
         * `selectedLexicons`；上屏時走獨立分支：丟掉當前拼不出的緩衝，直接提交。
         */
        Association;

        val isCantonese: Boolean
                get() = (this == Cantonese)

        val isNotCantonese: Boolean
                get() = (this != Cantonese)
}
