package com.kingzcheung.xime.webdav

import android.content.Context
import com.kingzcheung.xime.settings.EnglishWordMemory
import com.kingzcheung.xime.settings.PortableUserDb
import com.kingzcheung.xime.settings.SchemaManager
import com.kingzcheung.xime.speech.OnlineSpeechApi
import com.kingzcheung.xime.speech.PersonalHotwords
import java.net.URI
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encrypted, ETag-optimistic-locked two-way dictionary sync:
 *  - `renyi-pinyin-v1.bin` (`RYW1`): Chinese personal userdb (`cyime`, 2-6 Han chars + frequency)
 *  - `renyi-english-v1.bin` (`RYE1`): Learned English words (`cyime_en_memory.txt`, hot-reloaded by C++)
 *  - `renyi-hotwords-v1.bin` (`RYH1`): Volcengine personal hotwords (also auto-fed from learned English words)
 */
internal object WordSync {
    private const val FILE = "renyi-pinyin-v1.bin"
    private const val FILE_ENGLISH = "renyi-english-v1.bin"
    private const val FILE_HOTWORDS = "renyi-hotwords-v1.bin"
    private const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_WORDS = 50000
    private const val MAX_LIST_WORDS = 5000
    private const val HEADER = "# Rime user dictionary\n#@/db_name\tcyime\n#@/db_type\tuserdb\n#@/tick\t0\n"
    internal const val HEADER_ENGLISH = "# EasyInput English memory v1\n"
    internal const val HEADER_HOTWORDS = "# EasyInput Volcengine hotwords v1\n"
    private val spelling = Regex("[a-z]{1,8}( [a-z]{1,8}){1,5}")
    private val magic = "RYW1".toByteArray()
    internal val MAGIC_ENGLISH = "RYE1".toByteArray()
    internal val MAGIC_HOTWORDS = "RYH1".toByteArray()

    /**
     * Public servers must use HTTPS; private RFC1918 / WireGuard / loopback addresses may also use HTTP
     * (all sync payloads are independently encrypted end-to-end with AES-256-GCM + PBKDF2-600k).
     */
    fun isAllowedSyncUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.startsWith("https://", ignoreCase = true)) return true
        if (!trimmed.startsWith("http://", ignoreCase = true)) return false
        val host = runCatching { URI(trimmed).host?.lowercase() }.getOrNull() ?: return false
        if (host == "localhost" || host == "127.0.0.1") return true
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return octets[0] == 10 ||
            (octets[0] == 192 && octets[1] == 168) ||
            (octets[0] == 172 && octets[1] in 16..31)
    }

    // A key contains only the normalized pinyin and the Han word. Never carry context, profile or raw history.
    fun words(db: PortableUserDb, forgotten: MutableSet<String>? = null): Map<String, Int> {
        require(db.name == "cyime")
        val result = sortedMapOf<String, Int>()
        for (line in db.snapshot.lineSequence()) {
            if (line.isBlank() || line.startsWith('#')) continue
            val fields = line.split('\t', limit = 4)
            if (fields.size != 3) continue
            val code = fields[0].trimEnd()
            val word = fields[1]
            if (word.length !in 2..6 || !word.all { it in '一'..'鿿' } ||
                !spelling.matches(code) || code.count { it == ' ' } + 1 != word.length) continue
            val count = fields[2].substringBefore(' ').removePrefix("c=").toIntOrNull() ?: continue
            val key = "$code \t$word"
            if (count < 0) forgotten?.add(key)
            if (count !in 1..10000000) continue
            result[key] = maxOf(result[key] ?: 0, count)
            require(result.size <= MAX_WORDS)
        }
        return result
    }

    fun snapshot(entries: Map<String, Int>): PortableUserDb {
        require(entries.size <= MAX_WORDS)
        return PortableUserDb("cyime", buildString {
            append(HEADER)
            for ((key, count) in entries.toSortedMap()) append(key).append("\tc=").append(count).append('\n')
        })
    }

    private fun cipher(mode: Int, phrase: CharArray, salt: ByteArray, nonce: ByteArray, aad: ByteArray): Cipher {
        require(phrase.size in 12..256)
        val spec = PBEKeySpec(phrase, salt, 600000, 256)
        val material = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
            finally { spec.clearPassword() }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(material, "AES"), GCMParameterSpec(128, nonce))
                updateAAD(aad)
            }
        } finally { material.fill(0) }
    }

    private fun sealBytes(aad: ByteArray, data: ByteArray, phrase: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val nonce = ByteArray(12).also(random::nextBytes)
        require(data.size <= MAX_BYTES - 48)
        return aad + salt + nonce + cipher(Cipher.ENCRYPT_MODE, phrase, salt, nonce, aad).doFinal(data)
    }

    private fun openBytes(aad: ByteArray, data: ByteArray, phrase: CharArray): String {
        require(data.size in 48..MAX_BYTES && data.copyOfRange(0, 4).contentEquals(aad))
        return cipher(Cipher.DECRYPT_MODE, phrase, data.copyOfRange(4, 20), data.copyOfRange(20, 32), aad)
            .doFinal(data, 32, data.size - 32).decodeToString(throwOnInvalidSequence = true)
    }

    private fun seal(entries: Map<String, Int>, phrase: CharArray): ByteArray =
        sealBytes(magic, snapshot(entries).snapshot.toByteArray(), phrase)

    private fun open(data: ByteArray, phrase: CharArray): Map<String, Int> {
        val decoded = openBytes(magic, data, phrase)
        val entries = words(PortableUserDb("cyime", decoded))
        require(snapshot(entries).snapshot == decoded)
        return entries
    }

    internal fun canonicalWordList(header: String, words: Iterable<String>): String {
        val byLower = LinkedHashMap<String, String>()
        for (raw in words) {
            val w = raw.trim()
            if (w.isEmpty() || w.length > 40 || '\n' in w || '\t' in w) continue
            val lk = w.lowercase()
            val prev = byLower[lk]
            if (prev == null) byLower[lk] = w
            else if (prev == lk && w != lk) byLower[lk] = w
        }
        val ordered = byLower.values.sortedWith(compareBy<String>({ it.lowercase() }, { it })).take(MAX_LIST_WORDS)
        return buildString {
            append(header)
            for (w in ordered) append(w).append('\n')
        }
    }

    internal fun parseWordList(text: String): List<String> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith('#') }
        .toList()

    data class Change(val total: Int, val uploaded: Int, val incoming: Map<String, Int>)
    data class WordListChange(val total: Int, val uploaded: Int, val incoming: List<String>)

    /** Retry on a concurrent write. No unconditional replacement, even on the first upload. */
    fun reconcile(local: Map<String, Int>, phrase: CharArray, read: () -> DavResponse,
        put: (ByteArray, Map<String, String>) -> DavResponse): Change {
        repeat(3) {
            val response = read()
            val remote = when (response.status) {
                404 -> emptyMap()
                200 -> open(response.body, phrase)
                else -> throw DavException("读取失败，请检查 WebDAV 权限")
            }
            val additions = local.filter { (key, n) -> n > (remote[key] ?: 0) }
            val incoming = remote.filter { (key, n) -> n > (local[key] ?: 0) }
            val merged = remote + additions
            if (additions.isNotEmpty()) {
                val headers = if (response.status == 404) mapOf("If-None-Match" to "*") else {
                    val tag = response.etag?.takeIf { it.startsWith('"') && it.endsWith('"') && it.length > 2 }
                        ?: throw DavException("服务器未提供强 ETag，已停止写入")
                    mapOf("If-Match" to tag)
                }
                val uploaded = put(seal(merged, phrase), headers)
                if (uploaded.status == 412) return@repeat
                if (uploaded.status !in listOf(200, 201, 204)) throw DavException("写入失败，请检查 WebDAV 权限")
            }
            return Change(merged.size, additions.size, incoming)
        }
        throw DavException("另一台设备正在同步，请稍后重试")
    }

    /** Two-way encrypted merge for English words or Volcengine hotwords with strong ETag locking. */
    fun reconcileWordList(
        local: List<String>,
        header: String,
        aad: ByteArray,
        phrase: CharArray,
        read: () -> DavResponse,
        put: (ByteArray, Map<String, String>) -> DavResponse,
    ): WordListChange {
        repeat(3) {
            val response = read()
            val remote = when (response.status) {
                404 -> emptyList()
                200 -> parseWordList(openBytes(aad, response.body, phrase))
                else -> throw DavException("读取失败，请检查 WebDAV 权限")
            }
            val localMap = LinkedHashMap<String, String>()
            for (w in local) {
                val t = w.trim()
                if (t.isNotEmpty() && t.length <= 40) localMap[t.lowercase()] = t
            }
            val remoteMap = LinkedHashMap<String, String>()
            for (w in remote) {
                val t = w.trim()
                if (t.isNotEmpty() && t.length <= 40) remoteMap[t.lowercase()] = t
            }
            val incoming = mutableListOf<String>()
            for ((lk, rw) in remoteMap) {
                val lw = localMap[lk]
                if (lw == null || (lw == lk && rw != lk)) incoming += rw
            }
            var uploadedCount = 0
            for ((lk, lw) in localMap) {
                val rw = remoteMap[lk]
                if (rw == null || (rw == lk && lw != lk)) uploadedCount++
            }
            val mergedText = canonicalWordList(header, remote + local)
            val total = parseWordList(mergedText).size
            if (uploadedCount > 0) {
                val headers = if (response.status == 404) mapOf("If-None-Match" to "*") else {
                    val tag = response.etag?.takeIf { it.startsWith('"') && it.endsWith('"') && it.length > 2 }
                        ?: throw DavException("服务器未提供强 ETag，已停止写入")
                    mapOf("If-Match" to tag)
                }
                val uploaded = put(sealBytes(aad, mergedText.toByteArray(), phrase), headers)
                if (uploaded.status == 412) return@repeat
                if (uploaded.status !in listOf(200, 201, 204)) throw DavException("写入失败，请检查 WebDAV 权限")
            }
            return WordListChange(total, uploadedCount, incoming)
        }
        throw DavException("另一台设备正在同步，请稍后重试")
    }

    @Synchronized fun sync(context: Context, config: WebDav.Config, phrase: CharArray): String {
        try {
            require(isAllowedSyncUrl(config.url) && config == WebDav.config(context))
            val client = WebDavClient(config, WebDavClient.sharedClient.newBuilder().followRedirects(false).build())

            // 1. Chinese personal pinyin dictionary (cyime userdb)
            val zhUrl = config.resolve(FILE)
            val db = PortableUserDb.export(context).firstOrNull { it.name == "cyime" }
            val forgotten = hashSetOf<String>()
            val localZh = db?.let { words(it, forgotten) } ?: emptyMap()
            val zhChange = reconcile(localZh, phrase, {
                client.request("GET", zhUrl, maxBytes = MAX_BYTES)
            }) { body, headers ->
                client.ensureFolder("")
                client.request("PUT", zhUrl, body, headers = headers, maxBytes = 65536)
            }
            val zhIncoming = zhChange.incoming.filterKeys { it !in forgotten }
            if (zhIncoming.isNotEmpty()) PortableUserDb.merge(context, listOf(snapshot(zhIncoming)))
            // 同步后立即刷新个人词库本地纠错缓存（供 14 键/合并键/26 键双拼漏键纠错使用，不占用 Rime LevelDB 锁）。
            val allZh = HashMap<String, Int>(localZh.size + zhIncoming.size)
            allZh.putAll(localZh)
            for ((k, v) in zhIncoming) allZh[k] = maxOf(allZh[k] ?: 0, v)
            com.kingzcheung.xime.service.PersonalDictCorrector.saveFromWordSync(context, allZh)

            // 2. Learned English words (cyime_en_memory.txt)
            val rimeDir = SchemaManager.getRimeDir(context)
            val localEn = EnglishWordMemory.readAll(rimeDir)
            val enUrl = config.resolve(FILE_ENGLISH)
            val enChange = reconcileWordList(localEn, HEADER_ENGLISH, MAGIC_ENGLISH, phrase, {
                client.request("GET", enUrl, maxBytes = MAX_BYTES)
            }) { body, headers ->
                client.ensureFolder("")
                client.request("PUT", enUrl, body, headers = headers, maxBytes = 65536)
            }
            val enMerged = if (enChange.incoming.isNotEmpty()) {
                EnglishWordMemory.mergeWords(rimeDir, enChange.incoming)
            } else 0

            // Auto-feed all learned/synced English words into Volcengine personal hotwords before syncing hotwords.
            val allEnAfter = EnglishWordMemory.readAll(rimeDir)
            if (allEnAfter.isNotEmpty()) {
                OnlineSpeechApi.mergePersonalHotwords(context, allEnAfter)
            }

            // 3. Volcengine personal hotwords
            val localHw = PersonalHotwords.words(OnlineSpeechApi.personalHotwords(context))
            val hwUrl = config.resolve(FILE_HOTWORDS)
            val hwChange = reconcileWordList(localHw, HEADER_HOTWORDS, MAGIC_HOTWORDS, phrase, {
                client.request("GET", hwUrl, maxBytes = MAX_BYTES)
            }) { body, headers ->
                client.ensureFolder("")
                client.request("PUT", hwUrl, body, headers = headers, maxBytes = 65536)
            }
            val hwMerged = if (hwChange.incoming.isNotEmpty()) {
                OnlineSpeechApi.mergePersonalHotwords(context, hwChange.incoming)
            } else 0

            // Persist passphrase encrypted in AndroidKeyStore on first successful sync for one-tap reuse.
            WebDav.saveSyncPhrase(context, String(phrase))

            return "同步完成：中文 ${zhChange.total} 条（收 ${zhIncoming.size} / 传 ${zhChange.uploaded}），" +
                "英文 ${enChange.total} 条（收 $enMerged），热词 ${hwChange.total} 条（收 $hwMerged）"
        } catch (_: java.security.GeneralSecurityException) {
            return "口令不匹配或文件损坏，未导入词库"
        } catch (e: DavException) {
            return e.message ?: "同步失败，请检查 WebDAV 连接与权限"
        } catch (_: Exception) {
            return "同步未完成，请检查服务器地址（公网需 HTTPS，内网/WG 支持 HTTP）、权限和强 ETag"
        } finally { phrase.fill('0') }
    }
}
