package com.macxado.filebot.net

import com.macxado.filebot.R
import com.macxado.filebot.ui.S
import org.json.JSONArray
import org.json.JSONObject

/** TV shows / Movies destinations (like FileBot's presets): format + destination + language/order/database. */
data class Preset(
    var id: String = "", var name: String = "", var type: String = "tv", var format: String = "",
    var output: String = "", var datasource: String = "", var lang: String = "en", var order: String = "",
    var match: String = "opportunistic", var action: String = "move",
) {
    val isMovie get() = type == "movie"
    /** db= value expected by search/preview.groovy. */
    fun db() = if (isMovie) "movie" else "tv"
    /** FileBot database for -rename. */
    fun fileBotDb() = datasource.ifEmpty { if (isMovie) "TheMovieDB" else "TheMovieDB::TV" }

    /** Destination root: the absolute part of the format, otherwise the destination folder. */
    fun root(): String? {
        if (format.startsWith("/")) {
            val brace = format.indexOf('{')
            val head = if (brace > 0) format.substring(0, brace) else format
            val slash = head.lastIndexOf('/')
            if (slash > 0) return head.substring(0, slash)
        }
        val o = output.trim()
        if (o.isNotEmpty()) { var r = o; while (r.length > 1 && r.endsWith("/")) r = r.dropLast(1); return r }
        return null
    }

    /** --output only for relative formats. */
    fun outputArg(): String? = if (format.startsWith("/")) null else output.trim().ifEmpty { null }

    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("type", type).put("format", format).put("output", output)
        .put("datasource", datasource).put("lang", lang).put("order", order).put("match", match).put("action", action)

    companion object {
        fun from(o: JSONObject): Preset {
            val type = o.optString("type", "tv")
            return Preset(o.optString("id"), o.optString("name"), type, o.optString("format"), o.optString("output", ""),
                o.optString("datasource", if (type == "tv") "TheMovieDB::TV" else "TheMovieDB"), o.optString("lang", "en"),
                o.optString("order", ""), o.optString("match", "opportunistic"), o.optString("action", "move"))
        }
    }
}

object Presets {
    /** Generic defaults for new users (Plex/Jellyfin-like structure inside the destination folder). */
    fun defaults(): List<Preset> = listOf(
        Preset("series", S.t(R.string.tv_shows), "tv", "{ny}/Season {s}/{ny} - {s00e00} - {t}", "", "TheMovieDB::TV", "en", "Airdate"),
        Preset("movies", S.t(R.string.movies_preset), "movie", "{ny}/{ny}{' CD'+pi}{subt}", "", "TheMovieDB", "en", ""),
    )

    fun all(): List<Preset> {
        val raw = Prefs.get("presets", null) ?: return defaults()
        return try {
            val a = JSONArray(raw)
            List(a.length()) { Preset.from(a.getJSONObject(it)) }.ifEmpty { defaults() }
        } catch (_: Exception) { defaults() }
    }

    fun save(l: List<Preset>) = Prefs.put("presets", JSONArray().apply { l.forEach { put(it.json()) } }.toString())

    fun upsert(p: Preset) {
        val l = all().toMutableList()
        val i = l.indexOfFirst { it.id == p.id }
        if (i >= 0) l[i] = p else l.add(p)
        save(l)
    }

    fun defaultOf(movie: Boolean): Preset = defaults().first { it.isMovie == movie }

    /** TV shows / movies destination (always exists). */
    fun of(movie: Boolean): Preset = all().firstOrNull { it.isMovie == movie } ?: defaultOf(movie)

    fun ready(): Boolean = of(false).root() != null && of(true).root() != null
}
