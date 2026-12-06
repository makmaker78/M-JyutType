package org.jyutping.jyutping.utilities

/**
 * 粵拼讀音工具。
 *
 * 候選標注的讀音帶聲調數字（例如 `ng4`、`ni1`、`hou2`）。
 * 讀音篩選欄只按**不含聲調的純讀音**分組與匹配，點一個讀音即顯示該讀音下
 * 全部聲調的字詞（點 `ng` → `ng1/ng4/ng5/ng6` 全部命中），對標搜狗、微信輸入法。
 */
object JyutpingSyllableTool {
        /**
         * 去掉讀音末尾的聲調數字：`ng4` → `ng`、`ni1` → `ni`。
         * 粵拼韻母本身不含數字，因此直接剝離末尾所有數字是安全的。
         */
        fun withoutTone(syllable: String): String = syllable.dropLastWhile { it.isDigit() }

        /**
         * 取候選標注中的**第一個音節**並去聲調，例如 `gei2 nin4` → `gei`。
         *
         * 讀音篩選只圍繞「當前正在輸入的那個字」：雙字/多字詞候選的首個音節
         * 對應第一個字，後續音節屬於後面的字，不能在選定第一個字之前提前列出。
         * 選定第一個字後，引擎用剩餘編碼重新生成候選，首音節自然變成下一個字。
         */
        fun firstWithoutTone(romanization: String): String =
                withoutTone(romanization.substringBefore(' ').trim())

        /**
         * 取讀音末尾的聲調數字：`ng4` → `4`、`ni1` → `1`。
         *
         * 粵拼有第 6 聲（低音調），實際使用的是 1-6；沒有聲調標記時回傳 null。
         * 只認末尾的單個數字，避免把讀音裡其他位置的數字誤當聲調。
         */
        fun toneOf(syllable: String): Int? {
                val trimmed: String = syllable.trim()
                if (trimmed.isEmpty()) return null
                val last: Char = trimmed.last()
                if (!last.isDigit()) return null
                val digit: Int = last - '0'
                return if (digit in 1..6) digit else null
        }

        /**
         * 取候選標注中**第一個音節**的聲調數字，例如 `gei2 nin4` → `2`。
         *
         * 聲調快捷輸入綁定的是「當前正在輸入的那個字」，與讀音篩選取首音節的
         * 範圍一致：雙字/多字詞候選的首個音節對應第一個字。
         */
        fun firstTone(romanization: String): Int? = toneOf(romanization.substringBefore(' ').trim())
}
