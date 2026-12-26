package com.kingzcheung.xime.webdav

import android.content.Context
import com.kingzcheung.xime.settings.PortableUserDb
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** One encrypted, versioned file. Local databases are closed only during export or merge, never during I/O. */
internal object WordSync {
    private const val FILE = "renyi-pinyin-v1.bin"
    private const val MAX_BYTES = 4 * 1024 * 1024
    private const val MAX_WORDS = 50000
    private const val HEADER = "# Rime user dictionary\n#@/db_name\tcyime\n#@/db_type\tuserdb\n#@/tick\t0\n"
    private val spelling = Regex("[a-z]{1,8}( [a-z]{1,8}){1,5}")
    private val magic = "RYW1".toByteArray()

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

    private fun cipher(mode: Int, phrase: CharArray, salt: ByteArray, nonce: ByteArray): Cipher {
        require(phrase.size in 12..256)
        val spec = PBEKeySpec(phrase, salt, 600000, 256)
        val material = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
            finally { spec.clearPassword() }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(material, "AES"), GCMParameterSpec(128, nonce))
                updateAAD(magic)
            }
        } finally { material.fill(0) }
    }

    private fun seal(entries: Map<String, Int>, phrase: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val nonce = ByteArray(12).also(random::nextBytes)
        val data = snapshot(entries).snapshot.toByteArray()
        require(data.size <= MAX_BYTES - 48)
        return magic + salt + nonce + cipher(Cipher.ENCRYPT_MODE, phrase, salt, nonce).doFinal(data)
    }

    private fun open(data: ByteArray, phrase: CharArray): Map<String, Int> {
        require(data.size in 48..MAX_BYTES && data.copyOfRange(0, 4).contentEquals(magic))
        val decoded = cipher(Cipher.DECRYPT_MODE, phrase, data.copyOfRange(4, 20), data.copyOfRange(20, 32))
            .doFinal(data, 32, data.size - 32).decodeToString(throwOnInvalidSequence = true)
        val entries = words(PortableUserDb("cyime", decoded))
        require(snapshot(entries).snapshot == decoded)
        return entries
    }

    data class Change(val total: Int, val uploaded: Int, val incoming: Map<String, Int>)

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

    @Synchronized fun sync(context: Context, config: WebDav.Config, phrase: CharArray): String {
        try {
            require(config.url.startsWith("https://") && config == WebDav.config(context))
            val client = WebDavClient(config, WebDavClient.sharedClient.newBuilder().followRedirects(false).build())
            val url = config.resolve(FILE)
            val db = PortableUserDb.export(context).firstOrNull { it.name == "cyime" }
                ?: return "请先启用中文拼音并上屏一个词，再同步"
            val forgotten = hashSetOf<String>()
            val change = reconcile(words(db, forgotten), phrase, {
                client.request("GET", url, maxBytes = MAX_BYTES)
            }) { body, headers ->
                client.ensureFolder("")
                client.request("PUT", url, body, headers = headers, maxBytes = 65536)
            }
            val incoming = change.incoming.filterKeys { it !in forgotten }
            if (incoming.isNotEmpty()) PortableUserDb.merge(context, listOf(snapshot(incoming)))
            return "已合并，云端共 ${change.total} 条，上传更新 ${change.uploaded} 条，本机收到 ${incoming.size} 条"
        } catch (_: java.security.GeneralSecurityException) {
            return "口令不匹配或文件损坏，未导入词库"
        } catch (_: Exception) {
            return "同步未完成，请检查 HTTPS、服务器权限、强 ETag 和词库大小后重试"
        } finally { phrase.fill('0') }
    }
}
