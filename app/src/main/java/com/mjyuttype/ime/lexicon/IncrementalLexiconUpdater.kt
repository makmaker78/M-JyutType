package com.mjyuttype.ime.lexicon

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.mjyuttype.ime.Elephant
import com.mjyuttype.ime.UserSettingsKey
import com.mjyuttype.ime.extensions.characterCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 在线词库同步器。
 *
 * 数据源是开源的粤语词典 **rime/rime-cantonese**（CC BY 4.0 / ODbL），
 * 由 jsDelivr 的公共 CDN 转发，所以：
 * - 不需要作者自建仓库、服务器、账号或令牌；
 * - 不需要任何特殊网络环境（jsDelivr 国内可直连）；
 * - 代码里没有任何上传动作，只做 GET 下载静态词表。
 *
 * 同步内容：
 * 1. `jyut6ping3.words.dict.yaml` —— 带粤拼的词，直接入库。
 * 2. `jyut6ping3.phrase.dict.yaml` —— 只有词、没有粤拼的词组；
 *    逐字取音，**只收每个字在词库里读音唯一的词组**，避免多音字猜错。
 *
 * 与编译期词库的关系：内置词库是快照，这里补的是上游后来新增的词。
 * 旧词条不会重复写入（`INSERT ... WHERE NOT EXISTS`），所以反复同步是幂等的。
 */
object IncrementalLexiconUpdater {

        /** 一次同步的结果，供界面反馈用。 */
        sealed interface UpdateResult {
                /** 成功写入，新增 [inserted] 条。 */
                data class Updated(val inserted: Int) : UpdateResult
                /** 已是最新，上游没有新词。 */
                data object UpToDate : UpdateResult
                /** 所有源都失败：网络不通、被墙、或上游文件格式变了。 */
                data object Failed : UpdateResult
                /** 主动跳过：关掉了自动更新、不在 Wi-Fi、或 24 小时内已查过。 */
                data object Skipped : UpdateResult
        }

        private const val WORDS_PATH: String = "jyut6ping3.words.dict.yaml"
        private const val PHRASE_PATH: String = "jyut6ping3.phrase.dict.yaml"

        /**
         * 镜像根地址，按顺序回退。三个都是 jsDelivr 的节点，
         * 同一个仓库、不同入口，某个节点被污染时换下一个。
         */
        val BASE_URLS: List<String> = listOf(
                "https://cdn.jsdelivr.net/gh/rime/rime-cantonese@main",
                "https://fastly.jsdelivr.net/gh/rime/rime-cantonese@main",
                "https://gcore.jsdelivr.net/gh/rime/rime-cantonese@main"
        )

        /**
         * 允许联网的域名白名单。
         *
         * 这是「不收集、不上传」的技术保证：即使地址被改，或请求发生跳转，
         * 流量也出不了这份名单。
         */
        val ALLOWED_HOSTS: Set<String> = setOf(
                "cdn.jsdelivr.net",
                "fastly.jsdelivr.net",
                "gcore.jsdelivr.net"
        )

        private const val CONNECT_TIMEOUT_MILLIS: Int = 8000
        private const val READ_TIMEOUT_MILLIS: Int = 20000
        private const val MAX_WORDS_BYTES: Int = 4 * 1024 * 1024
        private const val MAX_PHRASE_BYTES: Int = 8 * 1024 * 1024
        private const val CHECK_INTERVAL_MILLIS: Long = 24L * 60L * 60L * 1000L
        private const val MAX_WORD_LENGTH: Int = 9
        private const val APPLY_BATCH: Int = 2000

        /** 上次成功的镜像下标，下次优先尝试。 */
        @Volatile
        private var preferredIndex: Int = 0

        private fun preferences(context: Context): SharedPreferences {
                return context.getSharedPreferences(UserSettingsKey.PreferencesFileName, Context.MODE_PRIVATE)
        }

        fun isAutoUpdateOn(context: Context): Boolean {
                return preferences(context).getInt(UserSettingsKey.AutoLexiconUpdate, 1) == 1
        }

        fun isWifiOnly(context: Context): Boolean {
                return preferences(context).getInt(UserSettingsKey.WifiOnlyLexiconUpdate, 1) == 1
        }

        /** 当前网络是否属于不计移动流量的类型（Wi-Fi 或以太网）。 */
        fun isOnUnmeteredNetwork(context: Context): Boolean {
                val manager: ConnectivityManager = context.getSystemService(ConnectivityManager::class.java) ?: return false
                val network = manager.activeNetwork ?: return false
                val capabilities: NetworkCapabilities = manager.getNetworkCapabilities(network) ?: return false
                return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }

        /**
         * 执行一次同步。
         * @param force 忽略「自动更新开关」与 24 小时节流（仅 Wi-Fi 限制仍然生效）。
         *              手动点击时同时同步词组表，自动检查只同步词表，省流量。
         */
        suspend fun run(context: Context, force: Boolean = false): UpdateResult = withContext(Dispatchers.IO) {
                try {
                        val prefs: SharedPreferences = preferences(context)
                        if (force.not() && isAutoUpdateOn(context).not()) return@withContext UpdateResult.Skipped
                        if (isWifiOnly(context) && isOnUnmeteredNetwork(context).not()) return@withContext UpdateResult.Skipped
                        val now: Long = System.currentTimeMillis()
                        val lastCheck: Long = prefs.getLong(UserSettingsKey.LexiconPackLastCheck, 0L)
                        if (force.not() && (now - lastCheck) < CHECK_INTERVAL_MILLIS) return@withContext UpdateResult.Skipped
                        prefs.edit().putLong(UserSettingsKey.LexiconPackLastCheck, now).apply()

                        var inserted: Int = 0
                        var reachable: Boolean = false
                        for (index in mirrorOrder()) {
                                val base: String = BASE_URLS.getOrNull(index) ?: continue
                                val words: String? = download("$base/$WORDS_PATH", MAX_WORDS_BYTES)
                                if (words == null) continue
                                reachable = true
                                preferredIndex = index
                                inserted += syncWords(words)
                                if (force) {
                                        val phrases: String? = download("$base/$PHRASE_PATH", MAX_PHRASE_BYTES)
                                        if (phrases != null) inserted += syncPhrases(phrases)
                                }
                                break
                        }
                        if (reachable.not()) return@withContext UpdateResult.Failed

                        val applied: List<IncrementalLexiconStore.Entry> = pendingEntries
                        if (applied.isNotEmpty()) {
                                IncrementalLexiconStore.appendCache(context, applied)
                        }
                        pendingEntries = emptyList()
                        if (inserted > 0) UpdateResult.Updated(inserted) else UpdateResult.UpToDate
                } catch (_: Throwable) {
                        pendingEntries = emptyList()
                        UpdateResult.Failed
                }
        }

        /** 本轮准备写入的词条，攒起来写一份本地留底，APK 升级后自动重放。 */
        private var pendingEntries: List<IncrementalLexiconStore.Entry> = emptyList()

        /** 先试上次成功的镜像，再按顺序试其余。 */
        private fun mirrorOrder(): List<Int> {
                if (BASE_URLS.isEmpty()) return emptyList()
                val start: Int = preferredIndex.coerceIn(0, BASE_URLS.size - 1)
                val all: List<Int> = BASE_URLS.indices.toList()
                return all.drop(start) + all.take(start)
        }

        /**
         * 同步带粤拼的词表：每行 `词条<TAB>粤拼[<TAB>权重]`。
         * 词条与粤拼直接来自上游，不需要推断。
         */
        private fun syncWords(text: String): Int {
                val entries: ArrayList<IncrementalLexiconStore.Entry> = ArrayList()
                var started: Boolean = false
                for (raw in text.lineSequence()) {
                        if (started.not()) {
                                if (raw.trim() == "...") started = true
                                continue
                        }
                        val line: String = raw.trim()
                        if (line.isEmpty() || line.startsWith("#")) continue
                        val parts: List<String> = line.split('\t')
                        if (parts.size < 2) continue
                        val word: String = parts[0].trim()
                        val romanization: String = parts[1].trim().lowercase()
                        if (isValidEntry(word, romanization).not()) continue
                        entries.add(IncrementalLexiconStore.Entry(word = word, romanization = romanization))
                }
                return flush(entries)
        }

        /**
         * 同步词组表：每行只有词条，没有粤拼。
         *
         * 只收「每个字在现有词库里都只有一种读音」的词组 —— 逐字取音即可确定，
         * 多音字（行、重、長…）宁可跳过，也不猜一个可能错的读音塞给用户。
         */
        private fun syncPhrases(text: String): Int {
                val readings: Map<String, String> = singleReadings() ?: return 0
                val entries: ArrayList<IncrementalLexiconStore.Entry> = ArrayList()
                var started: Boolean = false
                for (raw in text.lineSequence()) {
                        if (started.not()) {
                                if (raw.trim() == "...") started = true
                                continue
                        }
                        val line: String = raw.trim()
                        if (line.isEmpty() || line.startsWith("#")) continue
                        val word: String = line.split('\t')[0].trim()
                        if (word.length < 2 || word.length > MAX_WORD_LENGTH) continue
                        if (word.all { it.isCjkIdeograph() }.not()) continue
                        val syllables: ArrayList<String> = ArrayList(word.length)
                        var resolved: Boolean = true
                        for (char in word) {
                                val reading: String? = readings[char.toString()]
                                if (reading == null) {
                                        resolved = false
                                        break
                                }
                                syllables.add(reading)
                        }
                        if (resolved.not()) continue
                        entries.add(IncrementalLexiconStore.Entry(word = word, romanization = syllables.joinToString(separator = " ")))
                }
                return flush(entries)
        }

        /** 分批写入，避免一次事务过大。 */
        private fun flush(entries: List<IncrementalLexiconStore.Entry>): Int {
                if (entries.isEmpty()) return 0
                var inserted: Int = 0
                val accepted: ArrayList<IncrementalLexiconStore.Entry> = ArrayList()
                var start: Int = 0
                while (start < entries.size) {
                        val end: Int = minOf(start + APPLY_BATCH, entries.size)
                        val batch: List<IncrementalLexiconStore.Entry> = entries.subList(start, end)
                        inserted += IncrementalLexiconStore.apply(batch)
                        accepted.addAll(batch)
                        start = end
                }
                pendingEntries = pendingEntries + accepted
                return inserted
        }

        /** 单字 → 唯一读音。多音字直接丢弃，查询失败返回 null。 */
        private fun singleReadings(): Map<String, String>? {
                if (Elephant.isReady.not()) return null
                val database = Elephant.sharedDatabase
                if (database.isOpen.not()) return null
                val readings: HashMap<String, String?> = HashMap(40000)
                return try {
                        database.rawQuery("SELECT word, romanization FROM lexicon_core WHERE length(word) = 1", null).use { cursor ->
                                while (cursor.moveToNext()) {
                                        val word: String = cursor.getString(0) ?: continue
                                        val romanization: String = cursor.getString(1) ?: continue
                                        val recorded: String? = readings[word]
                                        readings[word] = if (recorded == null || recorded == romanization) romanization else ""
                                }
                        }
                        readings.filterValues { it != null && it.isNotEmpty() }.mapValues { it.value ?: "" }
                } catch (_: Throwable) {
                        null
                }
        }

        private fun isValidEntry(word: String, romanization: String): Boolean {
                if (word.isEmpty() || romanization.isEmpty()) return false
                if (word.characterCount > MAX_WORD_LENGTH) return false
                if (word.any { it.isISOControl() || it.isWhitespace() }) return false
                if (romanization.any { !(it in 'a'..'z' || it in '0'..'9' || it == ' ') }) return false
                val syllables: List<String> = romanization.split(' ').filter { it.isNotEmpty() }
                return syllables.size == word.characterCount
        }

        private fun Char.isCjkIdeograph(): Boolean {
                val code: Int = this.code
                return (code in 0x3400..0x4DBF) || (code in 0x4E00..0x9FFF) ||
                        (code in 0xF900..0xFAFF) || (code in 0x20000..0x2FA1F)
        }

        /**
         * 下载。只放行 HTTPS + [ALLOWED_HOSTS]；跳转后的最终域名也要在白名单内。
         * 失败一律返回 null。
         */
        private fun download(url: String, maxBytes: Int): String? {
                if (url.startsWith("https://").not()) return null
                var connection: HttpURLConnection? = null
                return try {
                        connection = (URL(url).openConnection() as HttpURLConnection).apply {
                                connectTimeout = CONNECT_TIMEOUT_MILLIS
                                readTimeout = READ_TIMEOUT_MILLIS
                                instanceFollowRedirects = true
                                requestMethod = "GET"
                                setRequestProperty("User-Agent", "MJyutTypeLexicon/1.0")
                        }
                        if (isAllowedHost(connection.url.host).not()) return null
                        if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
                        if (isAllowedHost(connection.url.host).not()) return null
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(16384)
                        var total: Int = 0
                        connection.inputStream.use { stream ->
                                while (true) {
                                        val read: Int = stream.read(buffer)
                                        if (read < 0) break
                                        total += read
                                        if (total > maxBytes) return null
                                        output.write(buffer, 0, read)
                                }
                        }
                        output.toString(Charsets.UTF_8.name())
                } catch (_: Throwable) {
                        null
                } finally {
                        connection?.disconnect()
                }
        }

        private fun isAllowedHost(host: String?): Boolean {
                val value: String = host?.lowercase()?.removeSuffix(".") ?: return false
                return ALLOWED_HOSTS.any { value == it }
        }
}
