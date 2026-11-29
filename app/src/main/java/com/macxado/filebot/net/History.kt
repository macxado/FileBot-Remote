package com.macxado.filebot.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Local log of the operations done from the app (last 60), used by Activity and Undo. */
object History {
    /** Bumped on every change: Activity recomposes. */
    var version by androidx.compose.runtime.mutableIntStateOf(0)
    fun all(): List<JSONObject> = try {
        val a = JSONArray(Prefs.get("history", "[]"))
        List(a.length()) { a.getJSONObject(it) }
    } catch (_: Exception) { emptyList() }

    /** entry: {date, action, ok, fail, titles:[..], items:[{from,to,ok,error}], cleaned?, reverted?} */
    fun add(entry: JSONObject) {
        val l = listOf(entry) + all()
        Prefs.put("history", JSONArray().apply { l.take(60).forEach { put(it) } }.toString())
        version++
    }

    fun entry(action: String, titles: List<String>, items: JSONArray, ok: Int, fail: Int): JSONObject =
        JSONObject().put("date", System.currentTimeMillis()).put("action", action).put("ok", ok).put("fail", fail)
            .put("titles", JSONArray(titles)).put("items", items)

    /** Logs an in-place rename (no move): items [{from,to,ok}]. */
    fun rename(title: String?, items: JSONArray, ok: Int, fail: Int, poster: String? = null, movie: Boolean? = null, backdrop: String? = null): JSONObject =
        entry("rename", listOfNotNull(title), items, ok, fail).also { art(it, poster, movie, backdrop); add(it) }

    /** Adds the artwork (TMDB poster path) to an entry being created. */
    fun art(e: JSONObject, poster: String?, movie: Boolean?, backdrop: String? = null): JSONObject {
        if (!poster.isNullOrEmpty()) e.put("poster", poster)
        if (!backdrop.isNullOrEmpty()) e.put("backdrop", backdrop)
        if (movie != null) e.put("movie", movie)
        return e
    }

    /** Stores artwork found later for an existing entry ("" = looked up, nothing found). */
    fun setArt(date: Long, poster: String, movie: Boolean?, backdrop: String? = null) {
        val a = JSONArray()
        all().forEach { o -> if (o.optLong("date") == date) { o.put("poster", poster); if (movie != null) o.put("movie", movie); if (!backdrop.isNullOrEmpty()) o.put("backdrop", backdrop) }; a.put(o) }
        Prefs.put("history", a.toString())
        version++
    }

    fun markReverted(date: Long) {
        val a = JSONArray()
        all().forEach { o -> if (o.optLong("date") == date) o.put("reverted", true); a.put(o) }
        Prefs.put("history", a.toString())
        version++
    }

    fun clear() { Prefs.put("history", "[]"); version++ }
}
