package org.jyutping.jyutping.lexicon

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jyutping.jyutping.UserSettingsKey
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
 * 3. 先拉 `.sha256`（几十字节），与本地已应用哈希一致则直接结束。
 * 4. 不一致才下载词包，校验 SHA-256 后再解析写入。
 *
 * 任何网络异常、超时、哈希不符、格式错误都会被静默吞掉，
 * 不弹提示、不写入、不影响输入法原有功能。
 */
object IncrementalLexiconUpdater {

        /**
         * 词包托管根地址，末尾不要带斜杠。
         * 换成你自己的静态托管地址即可，例如：
         * - GitHub Pages: https://<user>.github.io/jyutping-lexicon
         * - Cloudflare Pages: https://<project>.pages.dev
         * - 任意对象存储的公开目录
         */
        const val BASE_URL: String = "https://example.com/jyutping-lexicon"

        private const val PACK_FILENAME: String = "lexicon_pack.txt"
        private const val HASH_FILENAME: String = "lexicon_pack.txt.sha256"
        private const val CONNECT_TIMEOUT_MILLIS: Int = 8000
        private const val READ_TIMEOUT_MILLIS: Int = 15000
        private const val MAX_PACK_BYTES: Int = 4 * 1024 * 1024
        private const val MAX_HASH_BYTES: Int = 512
        private const val CHECK_INTERVAL_MILLIS: Long = 24L * 60L * 60L * 1000L
        private const val SHA256_HEX_LENGTH: Int = 64

        private fun preferences(context: Context) = context.getSharedPreferences(UserSettingsKey.PreferencesFileName, Context.MODE_PRIVATE)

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
         * @return 实际新增的词条数；未更新或失败返回 0。
         */
        suspend fun run(context: Context, force: Boolean = false): Int = withContext(Dispatchers.IO) {
                try {
                        val prefs = preferences(context)
                        if (force.not() && isAutoUpdateOn(context).not()) return@withContext 0
                        if (isWifiOnly(context) && isOnUnmeteredNetwork(context).not()) return@withContext 0
                        val now: Long = System.currentTimeMillis()
                        val lastCheck: Long = prefs.getLong(UserSettingsKey.LexiconPackLastCheck, 0L)
                        if (force.not() && (now - lastCheck) < CHECK_INTERVAL_MILLIS) return@withContext 0
                        prefs.edit().putLong(UserSettingsKey.LexiconPackLastCheck, now).apply()

                        val hashText: String = download(url = "$BASE_URL/$HASH_FILENAME", maxBytes = MAX_HASH_BYTES)
                                ?.toString(Charsets.UTF_8)
                                ?.trim()
                                ?: return@withContext 0
                        val expected: String = hashText.substringBefore(' ').lowercase()
                        if (expected.length != SHA256_HEX_LENGTH) return@withContext 0
                        if (expected.any { !(it in '0'..'9' || it in 'a'..'f') }) return@withContext 0
                        val applied: String? = prefs.getString(UserSettingsKey.LexiconPackAppliedHash, null)
                        if (force.not() && expected == applied) return@withContext 0

                        val packBytes: ByteArray = download(url = "$BASE_URL/$PACK_FILENAME", maxBytes = MAX_PACK_BYTES)
                                ?: return@withContext 0
                        if (sha256(packBytes) != expected) return@withContext 0

                        val entries: List<IncrementalLexiconStore.Entry> = IncrementalLexiconStore.parse(packBytes.toString(Charsets.UTF_8))
                        if (entries.isEmpty()) return@withContext 0

                        val inserted: Int = IncrementalLexiconStore.apply(entries)
                        IncrementalLexiconStore.saveCache(context, entries)
                        prefs.edit().putString(UserSettingsKey.LexiconPackAppliedHash, expected).apply()
                        inserted
                } catch (_: Throwable) {
                        0
                }
        }

        /** 只允许 HTTPS，避免明文被中间人替换。失败一律返回 null。 */
        private fun download(url: String, maxBytes: Int): ByteArray? {
                if (url.startsWith("https://").not()) return null
                var connection: HttpURLConnection? = null
                return try {
                        connection = (URL(url).openConnection() as HttpURLConnection).apply {
                                connectTimeout = CONNECT_TIMEOUT_MILLIS
                                readTimeout = READ_TIMEOUT_MILLIS
                                instanceFollowRedirects = true
                                requestMethod = "GET"
                                setRequestProperty("User-Agent", "JyutpingLexicon/1.0")
                        }
                        if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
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
