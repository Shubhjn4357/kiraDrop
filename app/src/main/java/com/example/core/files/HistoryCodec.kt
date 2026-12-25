package com.example.core.files

import com.example.data.TransferRecordEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports and imports local transfer history as portable JSON.
 */
object HistoryCodec {
    fun encodeToJson(records: List<TransferRecordEntity>): String {
        val arr = JSONArray()
        records.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("fileName", rec.fileName)
                    put("mimeType", rec.mimeType)
                    put("sizeBytes", rec.sizeBytes)
                    put("direction", rec.direction)
                    put("status", rec.status)
                    put("peerAlias", rec.peerAlias)
                    put("peerPlatform", rec.peerPlatform)
                    put("peerIp", rec.peerIp)
                    put("localUri", rec.localUri ?: JSONObject.NULL)
                    put("textPreview", rec.textPreview ?: JSONObject.NULL)
                    put("sha256", rec.sha256 ?: JSONObject.NULL)
                    put("timestampMs", rec.timestampMs)
                }
            )
        }
        return JSONObject().apply {
            put("app", "kiraDrop")
            put("version", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("records", arr)
        }.toString(2)
    }

    fun decodeFromJson(raw: String): List<TransferRecordEntity> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = runCatching {
            if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).optJSONArray("records") ?: JSONArray()
        }.getOrNull() ?: return emptyList()

        val result = mutableListOf<TransferRecordEntity>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("fileName").trim()
            if (name.isEmpty()) continue
            result.add(
                TransferRecordEntity(
                    fileName = name,
                    mimeType = obj.optString("mimeType", "application/octet-stream"),
                    sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                    direction = obj.optString("direction", "RECEIVE").let { if (it == "SEND") "SEND" else "RECEIVE" },
                    status = obj.optString("status", "COMPLETED"),
                    peerAlias = obj.optString("peerAlias", "Nearby Device"),
                    peerPlatform = obj.optString("peerPlatform", "Android / Phone"),
                    peerIp = obj.optString("peerIp", ""),
                    localUri = obj.optString("localUri").takeIf { it.isNotBlank() && it != "null" },
                    textPreview = obj.optString("textPreview").takeIf { it.isNotBlank() && it != "null" },
                    sha256 = obj.optString("sha256").takeIf { it.isNotBlank() && it != "null" },
                    timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                )
            )
        }
        return result
    }
}
