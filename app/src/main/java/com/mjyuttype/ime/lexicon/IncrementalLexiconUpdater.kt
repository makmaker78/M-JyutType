package com.mjyuttype.ime.lexicon

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.mjyuttype.ime.UserSettingsKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 在线增量词库更新器。
 *
 * 流程：
 * 1. 读设置，判断是否开启自动更新、是否限制仅 Wi-Fi。
 * 2. 24 小时节流，避免每次启动都联网。
 * 3. 依次尝试 [BASE_URLS] 里的镜像：先拉 `.sha256`（几十字节），
 *    与本地已应用哈希一致就结束；不一致才在同一镜像上下载词包。
 * 4. 校验 SHA-256 后解析写入；某个镜像失败就换下一个。
 *
 * 词包放在公开 GitHub 仓库，由 jsDelivr / statically 等免费 CDN 转发，
 * 国内无需任何特殊网络环境。以后若换腾讯云 COS，只改 [BASE_URLS] 与
 * [ALLOWED_HOSTS] 两处。
 *
 * 隐私约定：
 * - 只允许访问 [ALLOWED_HOSTS] 里的域名，且必须是 HTTPS。
 * - 只下载静态词表，不上传任何内容，请求里没有设备标识，也没有用户输入。
 * - 任何异常、超时、哈希不符、格式错误都静默吞掉，不影响输入法原有功能。
 */
object IncrementalLexiconUpdater {

        /** 一次更新检查的结果，供界面反馈用。 */
        sealed interface UpdateResult {
                /** 成功写入，新增 [inserted] 条（0 表示包内词条本地已全有）。 */
                data class Updated(val inserted: Int) : UpdateResult
                /** 本地已是最新，无需下载。 */
                data object UpToDate : UpdateResult
                /** 所有镜像都失败：网络不通、地址没配好或文件缺失。 */
                data object Failed : UpdateResult
                /** 主动跳过：关掉了自动更新、不在 Wi-Fi、或 24 小时内已查过。 */
                data object Skipped : UpdateResult
        }

        /**
         * 词包托管根地址，**按顺序回退**，末尾不要带斜杠。
         *
         * 全部是免费公共 CDN，读的是同一个公开仓库：
         * `github.com/makmaker78/m-jyuttype-lexicon`（目录 `lexicon`）。
         * 前三个是 jsDelivr 的不同节点，国内被污染时换节点可绕。
         *
         * 以后若换成自建对象存储（如腾讯云 COS），把它插到列表最前面，
         * 并把域名加进 [ALLOWED_HOSTS]。
         */
        val BASE_URLS: List<String> = listOf(
                "https://cdn.jsdelivr.net/gh/makmaker78/m-jyuttype-lexicon@main/lexicon",
                "https://fastly.jsdelivr.net/gh/makmaker78/m-jyuttype-lexicon@main/lexicon",
                "https://gcore.jsdelivr.net/gh/makmaker78/m-jyuttype-lexicon@main/lexicon",
                "https://cdn.statically.io/gh/makmaker78/m-jyuttype-lexicon/main/lexicon",
                "https://gh-proxy.com/https://raw.githubusercontent.com/makmaker78/m-jyuttype-lexicon/main/lexicon"
        )

        /**
         * 允许联网的域名白名单。
         *
         * 这是「不收集、不上传」的技术保证：即使上面的地址被改成别处，
         * 或者请求发生跳转，流量也出不了这份名单。
         */
        val ALLOWED_HOSTS: Set<String> = setOf(
                "cdn.jsdelivr.net",
                "fastly.jsdelivr.net",
                "gcore.jsdelivr.net",
                "cdn.statically.io",
                "gh-proxy.com",
                // Gitee 备用源（需要国内直连时启用）
                "gitee.com",
                "raw.giteeusercontent.com"
        )

        private const val PACK_FILENAME: String = "lexicon_pack.txt"
        private const val HASH_FILENAME: String = "lexicon_pack.txt.sha256"
        private const val CONNECT_TIMEOUT_MILLIS: Int = 8000
        private const val READ_TIMEOUT_MILLIS: Int = 15000
        private const val MAX_PACK_BYTES: Int = 4 * 1024 * 1024
        private const val MAX_HASH_BYTES: Int = 512
        private const val CHECK_INTERVAL_MILLIS: Long = 24L * 60L * 60L * 1000L
        private const val SHA256_HEX_LENGTH: Int = 64

        /** 上次成功的镜像下标，下次优先尝试，省掉一次无效重试。 */
        @Volatile
        private var preferredIndex: Int = 0

        /** 单个镜像上的结果。 */
        private sealed interface MirrorResult {
                data object Unavailable : MirrorResult
                data object UpToDate : MirrorResult
                data class Applied(val inserted: Int) : MirrorResult
        }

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
         * 执行一次更新检查。
         * @param force 忽略“自动更新开关”和 24 小时节流（仅 Wi-Fi 限制仍然生效）。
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

                        val applied: String? = prefs.getString(UserSettingsKey.LexiconPackAppliedHash, null)
                        for (index in mirrorOrder()) {
                                val base: String = BASE_URLS.getOrNull(index) ?: continue
                                when (val result: MirrorResult = tryMirror(context, prefs, base = base, applied = applied, force = force)) {
                                        MirrorResult.Unavailable -> continue
                                        MirrorResult.UpToDate -> {
                                                preferredIndex = index
                                                return@withContext UpdateResult.UpToDate
                                        }
                                        is MirrorResult.Applied -> {
                                                preferredIndex = index
                                                return@withContext UpdateResult.Updated(result.inserted)
                                        }
                                }
                        }
                        UpdateResult.Failed
                } catch (_: Throwable) {
                        UpdateResult.Failed
                }
        }

        /** 先试上次成功的镜像，再按顺序试其余。 */
        private fun mirrorOrder(): List<Int> {
                if (BASE_URLS.isEmpty()) return emptyList()
                val start: Int = preferredIndex.coerceIn(0, BASE_URLS.size - 1)
                val all: List<Int> = BASE_URLS.indices.toList()
                return all.drop(start) + all.take(start)
        }

        /** 在单个镜像上跑一次完整流程。 */
        private fun tryMirror(context: Context, prefs: SharedPreferences, base: String, applied: String?, force: Boolean): MirrorResult {
                val hashBytes: ByteArray = download(url = "$base/$HASH_FILENAME", maxBytes = MAX_HASH_BYTES) ?: return MirrorResult.Unavailable
                val expected: String = hashBytes.toString(Charsets.UTF_8).trim().substringBefore(' ').lowercase()
                if (expected.length != SHA256_HEX_LENGTH) return MirrorResult.Unavailable
                if (expected.any { !(it in '0'..'9' || it in 'a'..'f') }) return MirrorResult.Unavailable
                if (force.not() && expected == applied) return MirrorResult.UpToDate

                val packBytes: ByteArray = download(url = "$base/$PACK_FILENAME", maxBytes = MAX_PACK_BYTES) ?: return MirrorResult.Unavailable
                if (sha256(packBytes) != expected) return MirrorResult.Unavailable

                val entries: List<IncrementalLexiconStore.Entry> = IncrementalLexiconStore.parse(packBytes.toString(Charsets.UTF_8))
                if (entries.isEmpty()) return MirrorResult.Unavailable

                val inserted: Int = IncrementalLexiconStore.apply(entries)
                IncrementalLexiconStore.saveCache(context, entries)
                prefs.edit().putString(UserSettingsKey.LexiconPackAppliedHash, expected).apply()
                return MirrorResult.Applied(inserted)
        }

        /**
         * 下载。只放行 HTTPS + [ALLOWED_HOSTS]；跳转后的最终域名也要在白名单内。
         * 失败一律返回 null。
         */
        private fun download(url: String, maxBytes: Int): ByteArray? {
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
                        // 跟随跳转后，连接对象上挂的是最终地址，这里再校验一次。
                        if (isAllowedHost(connection.url.host).not()) return null
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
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
                        output.toByteArray()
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

        private fun sha256(bytes: ByteArray): String {
                val digest: ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
                val builder = StringBuilder(SHA256_HEX_LENGTH)
                for (byte in digest) {
                        val value: Int = byte.toInt() and 0xFF
                        builder.append(HEX_DIGITS[value ushr 4])
                        builder.append(HEX_DIGITS[value and 0x0F])
                }
                return builder.toString()
        }

        private val HEX_DIGITS: CharArray = "0123456789abcdef".toCharArray()
}
