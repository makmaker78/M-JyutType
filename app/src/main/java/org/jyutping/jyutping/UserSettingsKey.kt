package org.jyutping.jyutping

@Suppress("ConstPropertyName")
object UserSettingsKey {
        const val InputMemoryDatabaseFileName: String = "memory.sqlite3"
        const val PreviousMemoryMigration: String = "input_memory_migration2026"
        const val MemoryMigration2608: String = "input_memory_migration2608"
        const val PreferencesFileName: String = "org.jyutping.jyutping.settings"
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

        /** 声调快捷输入总开关。关闭后长按弹窗与声调栏都不生效。 */
        const val ToneShortcutEnabled: String = "tone_shortcut_enabled"

        /** 声调快捷输入方式。1=长按字母键弹声调面板 2=九宫格上方横向声调栏。 */
        const val ToneShortcutMode: String = "tone_shortcut_mode"

        /** 聲調欄浮動位置（相對鍵盤區域左上角，單位 dp）。負值代表用默認位置。 */
        const val ToneBarOffsetX: String = "tone_bar_offset_x"

        const val ToneBarOffsetY: String = "tone_bar_offset_y"
}
