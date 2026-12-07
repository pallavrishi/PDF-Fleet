package com.example.stage6

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only per-document chat history store saved as UTF-8 JSON inside app-private filesDir.
 * No cloud database or account is used.
 */
class AiChatHistoryStore(private val appContext: Context) {

    companion object {
        private val ioLock = Any()
    }

    private val historyDir: File
        get() = File(appContext.filesDir, "ai_chat_history").apply { mkdirs() }

    private fun fileForDocKey(docKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(docKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
        return File(historyDir, "chat_$digest.json")
    }

    suspend fun loadMessages(docKey: String): List<AiChatMessage> = withContext(Dispatchers.IO) {
        synchronized(ioLock) {
            val file = fileForDocKey(docKey)
            if (!file.exists()) return@withContext emptyList()
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                val arr = root.optJSONArray("messages") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val refsArr = obj.optJSONArray("pageReferences")
                        val refs = buildList {
                            if (refsArr != null) {
                                for (j in 0 until refsArr.length()) {
                                    val p = refsArr.optInt(j, -1)
                                    if (p > 0) add(p)
                                }
                            }
                        }
                        add(
                            AiChatMessage(
                                id = obj.optString("id", "msg_$i"),
                                isUser = obj.optBoolean("isUser", false),
                                text = obj.optString("text", ""),
                                timestampMs = obj.optLong("timestampMs", 0L),
                                pageReferences = refs,
                                isError = obj.optBoolean("isError", false),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun saveMessages(
        docKey: String,
        displayName: String,
        messages: List<AiChatMessage>,
    ): Boolean = withContext(Dispatchers.IO) {
        synchronized(ioLock) {
            runCatching {
                val target = fileForDocKey(docKey)
                if (messages.isEmpty()) {
                    if (target.exists()) target.delete()
                    return@runCatching true
                }
                val arr = JSONArray()
                messages.filterNot { it.isError }.takeLast(80).forEach { msg ->
                    val refsArr = JSONArray()
                    msg.pageReferences.forEach { refsArr.put(it) }
                    arr.put(
                        JSONObject().apply {
                            put("id", msg.id)
                            put("isUser", msg.isUser)
                            put("text", msg.text)
                            put("timestampMs", msg.timestampMs)
                            put("pageReferences", refsArr)
                            put("isError", false)
                        },
                    )
                }
                val root = JSONObject().apply {
                    put("docKey", docKey)
                    put("displayName", displayName)
                    put("updatedAtMs", System.currentTimeMillis())
                    put("messages", arr)
                }
                val tmp = File(historyDir, "${target.name}.${UUID.randomUUID()}.tmp")
                tmp.writeText(root.toString(2), Charsets.UTF_8)
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                true
            }.getOrDefault(false)
        }
    }

    suspend fun clearMessages(docKey: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(ioLock) {
            runCatching {
                val target = fileForDocKey(docKey)
                if (target.exists()) target.delete() else true
            }.getOrDefault(false)
        }
    }

    suspend fun clearAllHistories(): Int = withContext(Dispatchers.IO) {
        synchronized(ioLock) {
            runCatching {
                var count = 0
                historyDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.delete()) {
                        count++
                    }
                }
                count
            }.getOrDefault(0)
        }
    }
}
