package org.jyutping.jyutping.utilities

/**
 * 上屏内容历史栈（撤销栈）。
 *
 * 只服务一件事：让「删除」变成可回溯的操作。
 *
 * 记录两类内容，按发生顺序入栈：
 * 1. [Record.isDeletion] = false —— 每一次上屏提交的文字（经 commitText 写进输入框的内容）；
 * 2. [Record.isDeletion] = true —— 一段**连续删除**中被删掉的文字，合并成一条记录。
 *
 * 记录粒度：**一次删除动作 = 一段 = 一条记录**。
 * - 同一段删除里的逐字删除（左滑连删、长按连删、上滑清屏）合成一条，
 *   右滑撤销一次就能把这一段完整写回去；
 * - 段落之间一定隔着一次上屏提交（或一次手势结束），绝不跨段合并，
 *   所以「删第一段 → 上屏第二段 → 删第二段」时，右滑一次只恢复第二段，
 *   不会把第一段一起拉回来。
 *
 * 段落切分不依赖任何「停顿多久算一段」的时间常数：
 * 切分点是**事件边界** —— 上屏提交、手势结束、输入框切换、撤销动作本身。
 * 这样无论用户删得快还是慢，语义都一致。
 */
class InputHistoryStack {

        /**
         * 一条历史记录。
         *
         * @param text 文字内容。提交记录为提交的原文；删除记录为这一整段被删掉的文字（按原文顺序）。
         * @param isDeletion true 表示这是「被删掉的文字」，撤销时应当重新写回输入框。
         */
        data class Record(val text: String, val isDeletion: Boolean)

        private val records: ArrayDeque<Record> = ArrayDeque()

        /**
         * 当前是否有一段「还没收口」的删除。
         *
         * 收口（[sealDeletionSegment]）之后，下一次删除一定新开一段。
         */
        private var isSegmentOpen: Boolean = false

        val isEmpty: Boolean get() = records.isEmpty()
        val size: Int get() = records.size

        /** 当前可恢复的删除段数，即「还能撤销几步」。 */
        val deletionCount: Int get() = records.count { it.isDeletion }

        /**
         * 记录一次上屏提交。
         *
         * 提交是天然的段落边界：先把未收口的删除段收口，再记录提交本身。
         * 空提交（例如用 commitText("") 删除选区）不入栈，避免产生无意义的记录。
         */
        fun recordCommit(text: CharSequence) {
                sealDeletionSegment()
                val content: String = text.toString()
                if (content.isEmpty()) return
                records.addLast(Record(text = content.take(MAX_RECORD_LENGTH), isDeletion = false))
                trim()
        }

        /**
         * 记录一次删除。
         *
         * 同一段删除里的多次调用会合并到同一条记录的**开头**：
         * 退格总是从后往前删，先删的字符在原文中靠右，
         * 因此新删的字符要拼在已有内容之前，拼出来的才是原文顺序。
         *
         * @param text 这一次被删掉的文字，调用方需保证自身顺序与原文一致。
         */
        fun recordDeletion(text: String) {
                if (text.isEmpty()) return
                val last: Record? = records.lastOrNull()
                if (isSegmentOpen && last != null && last.isDeletion) {
                        val merged: String = (text + last.text).takeLast(MAX_RECORD_LENGTH)
                        records.removeLast()
                        records.addLast(Record(text = merged, isDeletion = true))
                        return
                }
                isSegmentOpen = true
                records.addLast(Record(text = text.take(MAX_RECORD_LENGTH), isDeletion = true))
                trim()
        }

        /**
         * 收口当前删除段。
         *
         * 手势结束、上屏提交、切换输入框、执行撤销时都要调用，
         * 保证「下一段删除」一定是新的一条记录。
         */
        fun sealDeletionSegment() {
                isSegmentOpen = false
        }

        /**
         * 弹出栈顶的删除段，供单步撤销使用。
         *
         * 只取栈顶那一条，不做任何合并、不做批量。
         * 途中遇到的提交记录会被丢弃：它们只是「上屏过什么」的痕迹，
         * 没有可恢复的内容，留着反而会挡住撤销。
         */
        fun undoLastDeletion(): Record? {
                sealDeletionSegment()
                while (true) {
                        val record: Record = records.removeLastOrNull() ?: return null
                        if (record.isDeletion) return record
                }
        }

        fun clear() {
                records.clear()
                isSegmentOpen = false
        }

        private fun trim() {
                while (records.size > MAX_RECORDS) {
                        records.removeFirst()
                }
        }

        private companion object {
                /** 最多保留多少条记录，避免长时间输入把内存吃光。 */
                const val MAX_RECORDS: Int = 400

                /** 单条记录最多缓存多少字符（UTF-16 码元）。超出部分丢弃最靠前的部分。 */
                const val MAX_RECORD_LENGTH: Int = 2000
        }

        /**
         * 最近一次上屏文字的结尾若干字符。
         *
         * 专供「读不到输入框内容」时的兜底：少数网页/自定义输入框的
         * getTextBeforeCursor 会返回 null，此时只能按我们自己上屏过的内容推断
         * 即将被删掉的是什么字，否则删了之后永远撤不回来。
         */
        fun lastCommittedTail(length: Int = 1): String? {
                for (index in records.indices.reversed()) {
                        val record: Record = records[index]
                        if (record.isDeletion.not()) {
                                return record.text.takeLast(length)
                        }
                }
                return null
        }
}
