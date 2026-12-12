package com.mjyuttype.ime.models

import com.mjyuttype.ime.utilities.JyutpingSyllableTool

/**
 * 左側讀音篩選欄的排序。
 *
 * ## 為什麼不再另算一套
 *
 * 候選的先後已經是引擎綜合算出來的結果：音區鍵盤依次加權「長匹配、詞組優先級、
 * 用戶歷史詞頻、點擊落點、聲調匹配」（見 `SoundGrid.scoreOf`），九鍵與 26 鍵也各有
 * 自己的相關度順序。讀音欄若改用另一套尺（舊版用「該讀音在詞庫裡最常用字的編號」），
 * 就會出現「右邊第一條是 gam，左邊第一條卻寫 gaa」的錯位——使用者看不出這個順序
 * 從何而來，也點不到他正想選的那個讀音。
 *
 * 所以這裡只做一件事：**照抄候選的先後**。取每條候選的第一個音節（去聲調）併成一列，
 * 同一個讀音只留第一次出現的位置。這樣：
 *
 * - 左欄第一項，就是右欄第一條候選的讀音；
 * - 點在格子偏左／偏右改變了候選順序，讀音欄也跟著改，兩邊永遠同步；
 * - 讀音集合仍等於「當前候選池真的有的讀音」，不會出現點進去沒字的空條目。
 *
 * 只取**第一個音節**：多字詞的首音節對應「正在輸入的第一個字」，後面的音節屬於
 * 後面的字，選定第一個字之前提前列出會讓人以為整串都能一次選完。
 */
object CandidateSyllableOrder {

        /**
         * @param source 當前候選池，**必須是已排序、且即將顯示的那一份**。
         * @return 去聲調的讀音列表，順序與候選一致，無重複。
         */
        fun of(source: List<Candidate>): List<String> {
                if (source.isEmpty()) return emptyList()
                val syllables: LinkedHashSet<String> = LinkedHashSet(source.size)
                for (candidate in source) {
                        if (!candidate.isCantonese) continue
                        if (candidate.text.isBlank()) continue
                        val syllable: String =
                                JyutpingSyllableTool.firstWithoutTone(candidate.lexicon.romanization)
                        if (syllable.isEmpty()) continue
                        syllables.add(syllable)
                }
                return syllables.toList()
        }
}
