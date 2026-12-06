package org.jyutping.jyutping.presets

@Suppress("ConstPropertyName")
object PresetConstant {
        /**
         * 工具栏 / 候选栏高度（dp）。
         *
         * 原版 56f，候选字偏小、挤在一起不好点。加高到 72f：
         * 候选栏与工具栏共用这个高度，所有键盘的总高度会同步增加 16dp，
         * 不会遮挡按键（按键区高度不变，只是整体键盘变高）。
         */
        const val ToolBarHeight: Float = 56f
        const val keyCornerRadius: Float = 8f
        const val largeKeyCornerRadius: Float = 10f
        const val ultraKeyCornerRadius: Float = 12f
        const val SpaceKeyLongPressHint: String = "← →"
        const val FrequentEmojiCount: Int = 30
}
