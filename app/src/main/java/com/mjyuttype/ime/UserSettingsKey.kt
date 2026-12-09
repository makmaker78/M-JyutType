package com.mjyuttype.ime

@Suppress("ConstPropertyName")
object UserSettingsKey {
        const val InputMemoryDatabaseFileName: String = "memory.sqlite3"
        const val PreviousMemoryMigration: String = "input_memory_migration2026"
        const val MemoryMigration2608: String = "input_memory_migration2608"
        const val PreferencesFileName: String = "com.mjyuttype.ime.settings"
        const val LegacyCharacterStandard: String = "character_standard"
        const val TraditionalCharacterStandard: String = "traditional_character_standard"
        const val CharacterScriptVariant: String = "character_script_variant"
        const val AudioFeedback: String = "audio_feedback"
        const val HapticFeedback: String = "haptic_feedback"
        const val KeyboardLayout: String = "keyboard_layout"
        const val NumericLayout: String = "numeric_layout"
        const val StrokeLayout: String = "stroke_layout"
        const val NumberRow: String = "number_row"
        const val KeyCase: String = "key_case"
        const val KeyTextPreview: String = "key_preview"
        const val HighContrast: String = "high_contrast"
        const val GlobeKey: String = "globe_key"
        const val LeftKey: String = "left_key"
        const val RightKey: String = "right_key"
        const val KeyHeightOffset: String = "key_height_offset"
        const val ExtraBottomPadding: String = "bottom_padding"
        const val InputKeyStyle: String = "input_key_style"
        const val PreferredInputMethodMode: String = "preferred_input_method_mode"
        const val LatestInputMethodMode: String = "latest_input_method_mode"
        const val CommentStyle: String = "comment_style"
        const val CangjieVariant: String = "cangjie_variant"
        const val Emoji: String = "emoji"
        const val EnglishSuggestions = "english_suggestions"
        const val NineKeyDefaultMigration: String = "nine_key_default_migration_v2"
        const val InputMemory: String = "input_memory"
        const val EmojiFrequent: String = "emoji_frequent"
        const val AutoLexiconUpdate: String = "auto_lexicon_update"
        const val WifiOnlyLexiconUpdate: String = "wifi_only_lexicon_update"
        const val LexiconPackAppliedHash: String = "lexicon_pack_applied_hash"
        const val LexiconPackLastCheck: String = "lexicon_pack_last_check"

        /** 退格键左右滑动的灵敏度。1=灵敏 2=标准 3=迟钝，决定滑动阈值的整体缩放。 */
        const val BackspaceSwipeSensitivity: String = "backspace_swipe_sensitivity"

        /**
         * 聲調快捷輸入開關。
         *
         * 開啟後：九宮格已輸入音節（緩衝區非空）時，AA/ABC/DEF/GHI/JKL/MNO 這六個鍵
         * 直接為當前音節綁定聲調 1-6；緩衝區為空時這六個鍵照常輸出字母。
         * 關閉後：六個鍵完全恢復原本的字母輸入邏輯。
         */
        const val ToneShortcutEnabled: String = "tone_shortcut_enabled"

        /**
         * 「嚴格聲調校驗（學習專用）」。
         *
         * 只作用於第 5 套音區九鍵，默認關閉：關閉時聲調只把相符的字排到前面、
         * 其餘字照樣保留；開啟後才剔除聲調不符的讀音，供練習正音使用。
         * 不影響原有四套方案的聲調快捷行為。
         */
        const val StrictToneCheck: String = "sound_nine_key_strict_tone_check"

        /** 候選欄功能條是否顯示「簡/繁」切換鍵。關閉後仍可在設置頁切換字形。 */
        const val ScriptSwitchKeyVisible: String = "script_switch_key_visible"

        /** 默認字形是否為簡體（true 簡體 / false 繁體）。首次安裝與切換後都以此為準。 */
        const val DefaultSimplifiedPreferred: String = "default_simplified_preferred"

        /** 退格鍵上滑：輸入框已空時再上滑一次是否清空全部撤銷歷史。 */
        const val ClearHistoryOnSecondSwipe: String = "clear_history_second_swipe"

        /** 清空撤銷歷史時是否給一條輕提示（Toast）。 */
        const val ShowUndoStackClearedNotice: String = "show_undo_stack_cleared_notice"

        /**
         * App 自身界面文字是否用繁體。
         *
         * 只影响设置页、关于页、按钮等「软件外壳」文字，与候选字形、上屏汉字、
         * 粤拼读音匹配完全无关 —— 打出来的字仍由候选栏那颗【简/繁】键控制。
         */
        const val InterfaceTraditional: String = "interface_traditional"
}
