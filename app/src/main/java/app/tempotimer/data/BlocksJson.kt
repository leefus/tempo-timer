package app.tempotimer.data

import app.tempotimer.model.Block
import org.json.JSONArray
import org.json.JSONObject

/** JSON form of the multi-segment timer's extra blocks (used by both stores). */
object BlocksJson {
    fun toJson(blocks: List<Block>): JSONArray = JSONArray().apply {
        blocks.forEach { b ->
            put(JSONObject().put("name", b.name).put("work", b.work).put("rest", b.rest).put("cycles", b.cycles)
                .put("sets", b.sets).put("restBetweenSets", b.restBetweenSets).put("restBefore", b.restBefore))
        }
    }

    /** Tolerant: a bad entry is skipped. */
    fun fromJson(arr: JSONArray?): List<Block> {
        if (arr == null) return emptyList()
        val d = Block()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Block(
                name = o.optString("name"), work = o.optInt("work", d.work), rest = o.optInt("rest", d.rest),
                cycles = o.optInt("cycles", d.cycles), sets = o.optInt("sets", d.sets),
                restBetweenSets = o.optInt("restBetweenSets", d.restBetweenSets),
                restBefore = o.optInt("restBefore", d.restBefore),
            ).sanitized()
        }
    }

    fun parse(text: String?): List<Block> =
        if (text.isNullOrBlank()) emptyList() else runCatching { fromJson(JSONArray(text)) }.getOrDefault(emptyList())
}
