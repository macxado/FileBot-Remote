package com.macxado.filebot.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Direct TMDB access from the phone with the user's own key (optional, faster and richer). */
object Tmdb {
    fun enabled() = Prefs.tmdbKey().isNotEmpty()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun other(lang: String) = if (lang.startsWith("en")) "es-ES" else "en-US"
    private fun JSONObject.nz(k: String): String = if (isNull(k)) "" else optString(k, "")
    private fun year(r: JSONObject): String = r.nz("first_air_date").ifEmpty { r.nz("release_date") }.take(4)

    private fun get(path: String, query: String?, lang: String): JSONObject {
        val key = Prefs.tmdbKey()
        val bearer = key.startsWith("eyJ")
        val u = StringBuilder("https://api.themoviedb.org/3/").append(path).append("?language=").append(lang)
        if (query != null) u.append('&').append(query)
        if (!bearer) u.append("&api_key=").append(enc(key))
        val c = URL(u.toString()).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/json")
            if (bearer) c.setRequestProperty("Authorization", "Bearer $key")
            val code = c.responseCode
            val body = (if (code >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val j = if (body.isEmpty()) JSONObject() else JSONObject(body)
            if (code >= 400) throw ApiException("TMDB $code: " + j.optString("status_message", body))
            return j
        } finally { c.disconnect() }
    }

    /** db = tv | movie | multi. Returns [{id,title,original,year,overview,poster,db}]. */
    suspend fun search(q: String, db: String, lang: String): JSONArray = withContext(Dispatchers.IO) {
        val multi = db == "multi"
        val t = if (db == "movie") "movie" else if (multi) "multi" else "tv"
        val es = get("search/$t", "query=" + enc(q), lang).optJSONArray("results") ?: JSONArray()
        var en: JSONArray? = null
        val out = JSONArray()
        for (i in 0 until minOf(if (multi) 16 else 12, es.length())) {
            val r = es.getJSONObject(i)
            val kind = if (multi) r.nz("media_type") else t
            if (kind != "tv" && kind != "movie") continue
            var ov = r.nz("overview")
            if (ov.isEmpty()) {
                if (en == null) en = get("search/$t", "query=" + enc(q), other(lang)).optJSONArray("results")
                en?.let { a -> for (k in 0 until a.length()) if (a.getJSONObject(k).optLong("id") == r.optLong("id")) ov = a.getJSONObject(k).nz("overview") }
            }
            out.put(JSONObject().put("id", r.optLong("id")).put("title", r.nz("name").ifEmpty { r.nz("title") })
                .put("original", r.nz("original_name").ifEmpty { r.nz("original_title") }).put("year", year(r)).put("overview", ov)
                .put("poster", if (r.isNull("poster_path")) JSONObject.NULL else r.optString("poster_path")).put("db", kind)
                .put("rating", r.optDouble("vote_average", 0.0)).put("votes", r.optInt("vote_count", 0))
                .put("backdrop", if (r.isNull("backdrop_path")) JSONObject.NULL else r.optString("backdrop_path")))
        }
        out
    }

    /** ids: [{db,id}] → [{db,id,title,year,overview,poster,seasons}]. */
    suspend fun details(ids: JSONArray, lang: String): JSONArray = withContext(Dispatchers.IO) {
        val out = JSONArray()
        for (i in 0 until ids.length()) {
            val x = ids.optJSONObject(i) ?: continue
            try {
                val p = (if (x.optString("db") == "movie") "movie/" else "tv/") + x.optLong("id")
                val r = get(p, null, lang)
                val ov = r.nz("overview").ifEmpty { get(p, null, other(lang)).nz("overview") }
                out.put(JSONObject().put("db", x.optString("db")).put("id", x.optLong("id")).put("title", r.nz("name").ifEmpty { r.nz("title") })
                    .put("year", year(r)).put("overview", ov).put("poster", if (r.isNull("poster_path")) JSONObject.NULL else r.optString("poster_path"))
                    .put("seasons", r.optInt("number_of_seasons", 0))
                    .put("backdrop", if (r.isNull("backdrop_path")) JSONObject.NULL else r.optString("backdrop_path"))
                    .put("rating", r.optDouble("vote_average", 0.0)).put("votes", r.optInt("vote_count", 0)))
            } catch (e: Exception) {
                out.put(JSONObject().put("db", x.optString("db")).put("id", x.optLong("id")).put("error", e.message))
            }
        }
        out
    }

    /** Full sheet of a movie or TV show (information dialog). */
    suspend fun info(db: String, id: Long, lang: String): JSONObject = withContext(Dispatchers.IO) {
        val mv = db == "movie"
        val r = get((if (mv) "movie/" else "tv/") + id, "append_to_response=credits", lang)
        val ov = r.nz("overview").ifEmpty { get((if (mv) "movie/" else "tv/") + id, null, other(lang)).nz("overview") }
        val cr = r.optJSONObject("credits")
        val dir = if (mv) cr?.optJSONArray("crew")?.let { crew ->
            (0 until crew.length()).mapNotNull { crew.optJSONObject(it) }.filter { it.optString("job") == "Director" }.joinToString(", ") { it.nz("name") }
        } ?: "" else ""
        JSONObject()
            .put("title", if (mv) r.nz("title") else r.nz("name"))
            .put("original", if (mv) r.nz("original_title") else r.nz("original_name"))
            .put("tagline", r.nz("tagline")).put("overview", ov)
            .put("date", if (mv) r.nz("release_date") else r.nz("first_air_date"))
            .put("last", if (mv) "" else r.nz("last_air_date"))
            .put("status", r.nz("status")).put("lang", r.nz("original_language"))
            .put("vote", r.optDouble("vote_average", 0.0)).put("votes", r.optInt("vote_count", 0))
            .put("backdrop", if (r.isNull("backdrop_path")) JSONObject.NULL else r.optString("backdrop_path"))
            .put("runtime", if (mv) r.optInt("runtime", 0) else r.optJSONArray("episode_run_time")?.optInt(0) ?: 0)
            .put("seasons", r.optInt("number_of_seasons", 0)).put("episodes", r.optInt("number_of_episodes", 0))
            .put("genres", names(r.optJSONArray("genres"), 5))
            .put("network", names(if (mv) r.optJSONArray("production_companies") else r.optJSONArray("networks"), 3))
            .put("created", if (mv) "" else names(r.optJSONArray("created_by"), 3))
            .put("director", dir)
            .put("cast", names(cr?.optJSONArray("cast"), 6))
    }

    private fun names(a: JSONArray?, max: Int): String =
        if (a == null) "" else (0 until minOf(max, a.length())).mapNotNull { a.optJSONObject(it)?.optString("name") }.joinToString(", ")

    /** All episodes (every season, air order): [{season,episode,title,airdate}]. */
    suspend fun episodes(id: Long, lang: String): JSONArray = withContext(Dispatchers.IO) {
        val l = if (lang.contains("-")) lang else when (lang) { "es" -> "es-ES"; "en" -> "en-US"; else -> lang }
        val seasons = get("tv/$id", null, l).optJSONArray("seasons") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until seasons.length()) {
            val sn = seasons.getJSONObject(i).optInt("season_number", -1)
            if (sn < 0) continue
            val eps = get("tv/$id/season/$sn", null, l).optJSONArray("episodes") ?: continue
            for (k in 0 until eps.length()) {
                val e = eps.getJSONObject(k)
                out.put(JSONObject().put("season", sn).put("episode", e.optInt("episode_number")).put("title", e.nz("name")).put("airdate", e.nz("air_date")))
            }
        }
        out
    }

    suspend fun test() = withContext(Dispatchers.IO) { get("configuration", null, "es-ES"); Unit }
}
