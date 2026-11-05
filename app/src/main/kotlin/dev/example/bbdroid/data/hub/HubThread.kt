package dev.example.bbdroid.data.hub

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** One message of a conversation, as the Hub stores it. [self] = sent by the phone's owner. */
data class HubMessage(val sender: String, val text: String, val time: Long, val self: Boolean)

/**
 * Conversation history kept with a Hub item. Messaging notifications only carry the last few
 * messages, so each update is merged into what we already have; the Hub's copy grows while the
 * conversation goes on (bounded by [MAX]).
 */
object HubThread {
    private const val MAX = 100
    private const val SAME_MESSAGE_WINDOW_MS = 60_000L

    fun decode(json: String): List<HubMessage> = if (json.isBlank()) emptyList() else runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            HubMessage(o.optString("s"), o.optString("t"), o.optLong("at"), o.optBoolean("me"))
        }
    }.getOrDefault(emptyList())

    fun encode(messages: List<HubMessage>): String = JSONArray(
        messages.map { JSONObject().put("s", it.sender).put("t", it.text).put("at", it.time).put("me", it.self) },
    ).toString()

    /** Old + new, oldest first, without duplicates. A reply we added locally matches the app's copy within a minute. */
    fun merge(old: List<HubMessage>, new: List<HubMessage>): List<HubMessage> {
        val out = old.toMutableList()
        for (m in new) {
            val dup = out.any { it.text == m.text && it.self == m.self &&
                (it.time == m.time || (m.self && abs(it.time - m.time) < SAME_MESSAGE_WINDOW_MS)) }
            if (!dup) out += m
        }
        return out.sortedBy { it.time }.takeLast(MAX)
    }
}
