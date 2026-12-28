package com.kingzcheung.xime.webdav

import android.app.Activity
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.TextView
import android.widget.Toast
import com.kingzcheung.xime.BuildConfig

/**
 * Explicit URI permission from Termux DocumentsProvider for one-tap personal cloud sync pairing.
 * Expected 5 lines in `RenyiSyncSetup.txt`: url, user, password, folder, syncPhrase.
 * Credentials are never placed in Intent extras or logs.
 */
class RenyiSyncSetup : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        if (uri == null || uri.scheme != "content" || uri.authority != "com.termux.documents" ||
            runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() != "/data/data/com.termux/files/home/RenyiSyncSetup.txt") {
            finish()
            return
        }
        val message = TextView(this).apply {
            text = "正在验证云端词库并执行首次双向同步…"
            setPadding(48, 48, 48, 48)
        }
        setContentView(message)
        val app = applicationContext
        Thread {
            val result = runCatching {
                val lines = app.contentResolver.openInputStream(uri)!!.bufferedReader().use { reader ->
                    val chars = CharArray(1024)
                    val size = reader.read(chars)
                    require(size in 20..1000 && reader.read() == -1)
                    String(chars, 0, size).lines().map { it.trim() }.filter { it.isNotEmpty() }
                }
                require(lines.size == 5) { "配置格式不正确" }
                val config = WebDav.Config(
                    url = lines[0],
                    user = lines[1],
                    password = lines[2],
                    folder = lines[3],
                )
                val phrase = lines[4].toCharArray()
                require(WordSync.isAllowedSyncUrl(config.url) && phrase.size in 12..256)
                val problem = WebDavClient(config).test()
                if (problem != null) {
                    phrase.fill('0')
                    "连不上同步服务器：$problem"
                } else {
                    WebDav.save(app, config)
                    val summary = WordSync.sync(app, config, phrase)
                    if (summary.startsWith("同步完成")) {
                        runCatching {
                            app.contentResolver.openOutputStream(uri, "wt")?.use {
                                it.write(("synced-" + BuildConfig.VERSION_NAME).toByteArray())
                            }
                        }
                    }
                    summary
                }
            }.getOrElse { "未完成云端词库配置，请检查网络或配置" }
            runOnUiThread {
                Toast.makeText(app, result, Toast.LENGTH_LONG).show()
                finish()
            }
        }.start()
    }
}
