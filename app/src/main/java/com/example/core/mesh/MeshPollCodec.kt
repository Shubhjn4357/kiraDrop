package com.example.core.mesh

import com.example.core.model.MeshChatMessage
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class MeshPollPayload(
    val pollId: String,
    val question: String,
    val options: List<String>,
)

data class MeshPollVotePayload(
    val pollId: String,
    val optionIndex: Int,
    val voterId: String,
)

data class MeshPollTally(
    val counts: Map<Int, Int>,
    val totalVotes: Int,
    val myVoteIndex: Int?,
)

/**
 * Encodes/decodes offline polls inside standard MeshChatMessage payloads
 * so polls and live vote tallies sync seamlessly across LAN peers without
 * breaking the wire protocol.
 */
object MeshPollCodec {
    const val PREFIX_POLL = "::POLL::"
    const val PREFIX_VOTE = "::POLL_VOTE::"

    fun encodePoll(question: String, options: List<String>, pollId: String = UUID.randomUUID().toString()): String {
        val cleanOpts = options.map { it.trim() }.filter { it.isNotEmpty() }.take(6)
        return PREFIX_POLL + JSONObject().apply {
            put("id", pollId)
            put("q", question.trim().take(160))
            put("opts", JSONArray(cleanOpts))
        }.toString()
    }

    fun encodeVote(pollId: String, optionIndex: Int, voterId: String): String {
        return PREFIX_VOTE + JSONObject().apply {
            put("pollId", pollId)
            put("opt", optionIndex)
            put("voter", voterId)
        }.toString()
    }

    fun decodePoll(text: String): MeshPollPayload? {
        if (!text.startsWith(PREFIX_POLL)) return null
        return runCatching {
            val obj = JSONObject(text.removePrefix(PREFIX_POLL))
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
            val q = obj.optString("q").takeIf { it.isNotBlank() } ?: return null
            val arr = obj.optJSONArray("opts") ?: return null
            val opts = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
            if (opts.size < 2) return null
            MeshPollPayload(id, q, opts)
        }.getOrNull()
    }

    fun decodeVote(text: String): MeshPollVotePayload? {
        if (!text.startsWith(PREFIX_VOTE)) return null
        return runCatching {
            val obj = JSONObject(text.removePrefix(PREFIX_VOTE))
            val pollId = obj.optString("pollId").takeIf { it.isNotBlank() } ?: return null
            val opt = obj.optInt("opt", -1)
            val voter = obj.optString("voter").ifBlank { "anon" }
            if (opt < 0) return null
            MeshPollVotePayload(pollId, opt, voter)
        }.getOrNull()
    }

    fun isVotePacket(text: String): Boolean = text.startsWith(PREFIX_VOTE)

    fun computeTallies(messages: List<MeshChatMessage>, myVoterId: String): Map<String, MeshPollTally> {
        // Latest vote per (pollId, voterId) wins
        val latestVotes = mutableMapOf<String, MutableMap<String, Int>>()
        messages.sortedBy { it.timestampMs }.forEach { msg ->
            val vote = decodeVote(msg.text) ?: return@forEach
            val voterKey = msg.senderFingerprint.ifBlank { vote.voterId }
            latestVotes.getOrPut(vote.pollId) { mutableMapOf() }[voterKey] = vote.optionIndex
        }
        return latestVotes.mapValues { (_, voterMap) ->
            val counts = mutableMapOf<Int, Int>()
            voterMap.values.forEach { idx -> counts[idx] = (counts[idx] ?: 0) + 1 }
            MeshPollTally(
                counts = counts,
                totalVotes = voterMap.size,
                myVoteIndex = voterMap[myVoterId],
            )
        }
    }
}
