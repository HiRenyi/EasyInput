package com.kingzcheung.xime.webdav

import com.kingzcheung.xime.settings.PortableUserDb
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class WordSyncTest {
    private val phrase = UUID.randomUUID().toString().toCharArray()
    private val time = "shi jian \t时间"
    private val weather = "tian qi \t天气"
    private var cloud: ByteArray? = null
    private var version = 0
    private fun read(): DavResponse = cloud?.let { DavResponse(200, it, "\"$version\"") }
        ?: DavResponse(404, byteArrayOf(), null)
    private fun put(data: ByteArray, headers: Map<String, String>): DavResponse {
        assertEquals(if (cloud == null) mapOf("If-None-Match" to "*") else mapOf("If-Match" to "\"$version\""), headers)
        cloud = data
        version++
        return DavResponse(201, byteArrayOf(), null)
    }
    private fun sync(local: Map<String, Int>) = WordSync.reconcile(local, phrase, ::read, ::put)

    @Test fun bothPhonesConvergeWithoutCountingTheSamePickAgain() {
        assertEquals(1, sync(mapOf(time to 1)).uploaded)
        assertFalse(cloud!!.decodeToString().contains("时间"))
        val second = sync(mapOf(weather to 9))
        assertEquals(mapOf(time to 1), second.incoming)
        val first = sync(mapOf(time to 3))
        assertEquals(mapOf(weather to 9), first.incoming)
        val again = sync(mapOf(time to 3, weather to 9))
        assertEquals(0, again.uploaded)
        assertTrue(again.incoming.isEmpty())
        assertEquals(3, version)
    }

    @Test fun retryAfterOtherPhoneWritesAndRejectUnconditionalUpdate() {
        var tries = 0
        val merged = WordSync.reconcile(mapOf(time to 1), phrase, ::read) { data, headers ->
            if (++tries == 1) {
                sync(mapOf(weather to 1))
                DavResponse(412, byteArrayOf(), null)
            } else put(data, headers)
        }
        assertEquals(2, tries)
        assertEquals(mapOf(weather to 1), merged.incoming)
        assertThrows(DavException::class.java) {
            WordSync.reconcile(mapOf(time to 3), phrase, { DavResponse(200, cloud!!, null) }, ::put)
        }
        assertEquals(2, version)
    }

    @Test fun wrongPhraseOrCorruptEnvelopeNeverWrites() {
        sync(mapOf(time to 1))
        assertThrows(java.security.GeneralSecurityException::class.java) {
            WordSync.reconcile(mapOf(weather to 2), UUID.randomUUID().toString().toCharArray(), ::read, ::put)
        }
        cloud!![33] = (cloud!![33].toInt() xor 1).toByte()
        assertThrows(java.security.GeneralSecurityException::class.java) { sync(mapOf(weather to 2)) }
        assertEquals(1, version)
    }

    @Test fun narrowSnapshotAndLocalForget() {
        val empty = WordSync.snapshot(emptyMap())
        val db = empty.copy(snapshot = empty.snapshot +
            "$time\tc=1 d=0.3 t=14\n$weather\tc=-4\n" +
            "a \t啊\tc=1\na b \tA1\tc=1\na b c d e f g \t一二三四五六七\tc=2\n")
        val forgotten = hashSetOf<String>()
        val entries = WordSync.words(db, forgotten)
        assertEquals(setOf(weather), forgotten)
        assertEquals(mapOf(time to 1), entries)
        val records = listOf(WordSync.snapshot(entries))
        assertEquals(records, PortableUserDb.validate(records))
    }
}
