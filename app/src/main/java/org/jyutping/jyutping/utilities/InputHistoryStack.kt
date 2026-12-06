package org.jyutping.jyutping.utilities

/**
 * 上屏内容历史栈。
 *
 * 只服务一件事：让「删除」变成可回溯的操作。
 *
 * 记录两类内容，按发生顺序入栈：
 * 1. [Record.isDeletion] = false —— 每一次上屏提交的文字（经 commitText 写进输入框的内容）；
 * 2. [Record.isDeletion] = true —— 每一次真正从输入框里删掉的文字（退格、滑动连删）。
 *
 * 为什么不用原来的「只记长度」方案：
 * 旧的 committedLengthStack 只保存 UTF-16 长度，删除靠 deleteSurroundingText 实现。
 * 这种方案能「撤回上一条」，但无法把删掉的文字还回来——文字内容已经丢了。
 * 要支持「恢复上一条 / 恢复全部」，必须把文字本身缓存下来。
 *
 * 记录粒度：**一次删除动作 = 一条独立记录，绝不做时间窗口合并**。
 * 撤销必须严格「一次只还回上一步删掉的那一段」。如果连删的几个字被并成一条，
 * 一次撤销就会把它们一股脑写回去，等于批量恢复，不符合预期。
 * 所以这里只按操作步骤逐条压栈，撤销时只弹最上面那一条。
 */
class InputHistoryStack {

        /**
         * 一条历史记录。
         *
         * @param text 文字内容。提交记录为提交的原文；删除记录为被删掉的那一段。
         * @param isDeletion true 表示这是「被删掉的文字」，撤销时应当重新写回输入框。
         */
        data class Record(val text: String, val isDeletion: Boolean)

        private val records: ArrayDeque<Record> = ArrayDeque()

        val isEmpty: Boolean get() = records.isEmpty()
        val size: Int get() = records.size

        /** 当前可恢复的删除记录条数，即「还能撤销几步」。 */
        val deletionCount: Int get() = records.count { it.isDeletion }

        /**
         * 记录一次上屏提交。
         *
         * 空提交（例如用 commitText("") 删除选区）不入栈，避免产生无意义的记录。
         */
        fun recordCommit(text: CharSequence) {
                val content: String = text.toString()
                if (content.isEmpty()) return
                records.addLast(Record(text = content.take(MAX_RECORD_LENGTH), isDeletion = false))
                trim()
        }

        /**
         * 记录一次删除。一次调用 = 一条独立记录，不与其他记录合并。
         *
         * @param text 被删掉的文字，调用方需保证顺序与原文一致。
         */
        fun recordDeletion(text: String) {
                if (text.isEmpty()) return
                records.addLast(Record(text = text.take(MAX_RECORD_LENGTH), isDeletion = true))
                trim()
        }

        /**
         * 弹出最近一条**删除**记录，供单步撤销使用。
         *
         * 只取栈顶那一条，不做任何合并、不做批量。
         * 途中遇到的提交记录会被丢弃：它们只是「上屏过什么」的痕迹，
         * 没有可恢复的内容，留着反而会挡住撤销。
         */
        fun undoLastDeletion(): Record? {
                while (true) {
                        val record: Record = records.removeLastOrNull() ?: return null
                        if (record.isDeletion) return record
                }
        }

        /**
         * 取出全部删除记录并清空栈，供「恢复全部」使用。
         *
         * 返回顺序为「新 → 旧」。调用方按此顺序依次 commitText 插回光标处，
         * 得到的文字顺序与原输入顺序一致（因为在同一光标位置反复插入时，
         * 后插入的会排在先插入的右边）。
         */
        fun drainDeletions(): List<String> {
                val collected: MutableList<String> = mutableListOf()
                while (true) {
                        val record: Record = records.removeLastOrNull() ?: break
                        if (record.isDeletion) {
                                collected.add(record.text)
                        }
                }
                return collected
        }

        fun clear() {
                records.clear()
        }

        private fun trim() {
                while (records.size > MAX_RECORDS) {
                        records.removeFirst()
                }
        }

        private companion object {
                /** 最多保留多少条记录，避免长时间输入把内存吃光。 */
                const val MAX_RECORDS: Int = 400

                /** 单条记录最多缓存多少字符（UTF-16 码元）。超出部分丢弃，不做无限缓存。 */
                const val MAX_RECORD_LENGTH: Int = 1000
        }
}
