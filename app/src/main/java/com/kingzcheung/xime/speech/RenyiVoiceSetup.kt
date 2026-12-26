package com.kingzcheung.xime.speech

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.widget.TextView
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import com.kingzcheung.xime.BuildConfig
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object RenyiVoiceIndicator {
    val label = mutableStateOf("准备中")
}

internal object RenyiVoiceVault {
    const val URL = "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_async"
    private const val ALIAS = "renyi.asr.1"
    private fun storage(c: Context) = AtomicFile(File(c.noBackupFilesDir, "renyi.speech"))
    fun accepts(c: OnlineSpeechApi.Config) = c.baseUrl == URL &&
        c.model == VolcengineSpeechApi.DEFAULT_STREAM_RESOURCE && c.appId.isEmpty() &&
        c.apiKey.isEmpty() && c.bodyTemplate.isEmpty() && c.textPath.isEmpty()
    fun exists(context: Context) = runCatching { storage(context).baseFile.isFile }.getOrDefault(false)

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return gen.generateKey()
    }

    @Synchronized fun write(context: Context, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        cipher.updateAAD(URL.toByteArray())
        check(cipher.iv.size == 12)
        val bytes = cipher.iv + cipher.doFinal(value.toByteArray())
        val file = storage(context)
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    @Synchronized fun read(context: Context): String? = runCatching {
        val bytes = storage(context).readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(URL.toByteArray())
        cipher.doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8)
    }.getOrNull()
}

/** Explicit URI permission from the phone's Termux documents provider. No credentials in intents. */
class RenyiVoiceSetup : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        if (uri == null || uri.scheme != "content" || uri.authority != "com.termux.documents" ||
            runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() != "/data/data/com.termux/files/home/RenyiVoiceSetup.txt") {
            finish()
            return
        }
        val message = TextView(this).apply {
            text = "正在验证火山双向流式语音…"
            setPadding(48, 48, 48, 48)
        }
        setContentView(message)
        val app = applicationContext
        Thread {
            val ok = runCatching {
                val payload = app.contentResolver.openInputStream(uri)!!.bufferedReader().use { reader ->
                    val chars = CharArray(512)
                    val size = reader.read(chars)
                    require(size in 10..500 && reader.read() == -1)
                    String(chars, 0, size)
                }
                OnlineSpeechApi.provision(app, payload)
            }.getOrDefault(false)
            if (ok) runCatching {
                app.contentResolver.openOutputStream(uri, "wt")?.use {
                    it.write(("configured-" + BuildConfig.VERSION_NAME).toByteArray())
                }
            }
            runOnUiThread {
                val result = if (ok) "火山实时语音已验证，已优先使用在线语音" else "未完成火山配置，已保留原识别设置"
                Toast.makeText(app, result, Toast.LENGTH_LONG).show()
                finish()
            }
        }.start()
    }
}
