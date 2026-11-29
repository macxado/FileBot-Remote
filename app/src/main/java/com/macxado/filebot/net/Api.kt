package com.macxado.filebot.net

import android.util.Base64
import com.macxado.filebot.R
import com.macxado.filebot.ui.S
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/** Error with a message ready to show to the user. */
class ApiException(message: String) : Exception(message)

/** What the server is doing (for the floating "loading" card). */
data class Busy(val pending: Int = 0, val label: String? = null)

/** Search result: list + whether it has posters + technical reason when empty. */
data class Found(val results: JSONArray, val rich: Boolean, val why: String? = null)

/**
 * FileBot Node client.
 * - Plain GETs run in parallel on the IO dispatcher.
 * - POST /command runs one at a time (FileBot locks its log; in parallel they queue anyway).
 * - "Built-in" engine (any FileBot Node) or "own scripts" (search/preview/apply.groovy).
 */
object Api {
    private val cmdLock = Mutex()
    private val _busy = MutableStateFlow(Busy())
    val busy: StateFlow<Busy> = _busy.asStateFlow()

    fun builtin() = Prefs.engine() != "scripts"

    // ================================================================ HTTP

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun authHeader(user: String, pass: String) = "Basic " + Base64.encodeToString("$user:$pass".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    data class Response(val code: Int, val body: String, val ms: Long)

    fun http(method: String, path: String, jsonBody: String?, auth: Boolean, readTimeoutMs: Int,
             base: String = Prefs.baseUrl(), user: String = Prefs.user(), pass: String = Prefs.password()): Response {
        if (base.isEmpty()) throw IOException(S.t(R.string.err_not_configured))
        val t0 = System.currentTimeMillis()
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 8000
            c.readTimeout = readTimeoutMs
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.setRequestProperty("User-Agent", "FileBotRemote/2")
            c.setRequestProperty("Accept", "application/json, text/plain, */*")
            if (auth) c.setRequestProperty("Authorization", authHeader(user, pass))
            if (jsonBody != null) {
                val b = jsonBody.toByteArray(Charsets.UTF_8)
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setFixedLengthStreamingMode(b.size)
                c.outputStream.use { it.write(b) }
            }
            val code = c.responseCode
            val body = (if (code >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return Response(code, body, System.currentTimeMillis() - t0)
        } finally { c.disconnect() }
    }

    fun friendly(e: Exception): String = when (e) {
        is SocketTimeoutException -> S.t(R.string.err_timeout)
        is ConnectException -> S.t(R.string.err_connect, Prefs.baseUrl())
        is UnknownHostException -> S.t(R.string.err_host, e.message ?: "")
        else -> e.message ?: e.javaClass.simpleName
    }

    fun httpError(r: Response): String {
        when (r.code) { 401 -> return S.t(R.string.err_401); 403 -> return S.t(R.string.err_403); 404 -> return S.t(R.string.err_404) }
        try { val o = JSONTokener(r.body).nextValue(); if (o is JSONObject && o.has("error")) return o.opt("error").toString() } catch (_: Exception) { }
        val b = r.body.trim()
        return "HTTP ${r.code}" + if (b.isEmpty()) "" else ": " + if (b.length > 300) b.take(300) + "…" else b
    }

    private fun unwrap(body: String): Any {
        val o = try { JSONTokener(body).nextValue() } catch (_: Exception) { return body }
        if (o is JSONObject && o.has("success")) {
            if (!o.optBoolean("success")) throw ApiException(o.opt("error").toString())
            return o.opt("data") ?: JSONObject.NULL
        }
        return o
    }

    suspend fun get(path: String, auth: Boolean): Any = withContext(Dispatchers.IO) {
        try {
            val r = http("GET", path, null, auth, 30000)
            if (r.code >= 400) throw ApiException(httpError(r))
            unwrap(r.body)
        } catch (e: IOException) { throw ApiException(friendly(e)) }
    }

    // ================================================================ /command

    /** POST /command in the queue; returns the raw body. */
    private suspend fun commandRaw(label: String, args: List<String>): String {
        _busy.update { it.copy(pending = it.pending + 1) }
        try {
            return cmdLock.withLock {
                _busy.update { it.copy(label = label) }
                withContext(Dispatchers.IO) {
                    try {
                        val r = http("POST", "/command", JSONArray(args).toString(), true, 15 * 60 * 1000)
                        if (r.code >= 400) throw ApiException(httpError(r))
                        r.body
                    } catch (e: IOException) { throw ApiException(friendly(e)) }
                }
            }
        } finally {
            _busy.update { Busy(maxOf(0, it.pending - 1), null) }
        }
    }

    /** POST /command and return the JSON between markers (own line). An object with "error" is an error. */
    suspend fun command(label: String, args: List<String>): Any {
        val body = commandRaw(label, args)
        val raw = Marker.raw(body)
        if (raw == null) {
            val ec = Marker.exitCode(body)
            val t = Marker.tail(body, 700)
            throw ApiException(S.t(R.string.err_no_json, (if (ec != null) " (Exit-Code $ec)" else "") + if (t.isEmpty()) "" else ":\n$t"))
        }
        val o = try {
            try { JSONTokener(raw).nextValue() } catch (_: Exception) { JSONTokener(Marker.cleaned(raw)).nextValue() }
        } catch (e: Exception) { throw ApiException(S.t(R.string.err_invalid, e.message ?: "")) }
        if (o !is JSONObject && o !is JSONArray) throw ApiException(S.t(R.string.err_invalid, if (raw.length > 200) raw.take(200) + "…" else raw))
        if (o is JSONObject && o.has("error") && !o.isNull("error")) throw ApiException(explain(o.optString("error")))
        return o
    }

    fun script(name: String, vararg defs: String): List<String> {
        val a = mutableListOf("-script", Prefs.scriptsDir() + "/" + name + ".groovy")
        val d = defs.filter { !it.endsWith("=") }
        if (d.isNotEmpty()) { a += "--def"; a += d }
        a += listOf("--log", "warning")
        return a
    }

    // ================================================================ own Groovy

    private fun fbmArgs(code: String) = listOf("-script", Prefs.scriptsDir() + "/fbm.groovy", "--def", "code=" + GCode.b64(code), "--log", "warning")

    /** 1 = inline (-script g:), 2 = fbm.groovy in the scripts folder, -1 = unavailable. */
    suspend fun probe(): Int {
        val code = GCode.PROBE
        try {
            val v = command(S.t(R.string.lbl_probe), listOf("-script", "g:$code", "--log", "warning"))
            if (v is JSONObject && v.optInt("ok") == 1) { Prefs.putInt("gmode", 1); return 1 }
        } catch (_: ApiException) { }
        return try {
            val v = command(S.t(R.string.lbl_probe), fbmArgs(code))
            if (v is JSONObject && v.optInt("ok") == 1) { Prefs.putInt("gmode", 2); 2 } else { Prefs.putInt("gmode", -1); -1 }
        } catch (_: ApiException) { Prefs.putInt("gmode", -1); -1 }
    }

    suspend fun groovy(label: String, body: String): Any {
        var mode = Prefs.gmode()
        if (mode == 0) mode = probe()
        if (mode < 0) throw ApiException(S.t(R.string.err_no_scripts))
        val code = GCode.wrap(body)
        return command(label, if (mode == 1) listOf("-script", "g:$code", "--log", "warning") else fbmArgs(code))
    }

    private fun arr(v: Any?): JSONArray? = v as? JSONArray ?: (v as? JSONObject)?.optJSONArray("results")
    private fun Any.asArray(): JSONArray = this as? JSONArray ?: JSONArray()

    // ================================================================ folders and files

    suspend fun folders(path: String): Any = get("/folders?q=" + enc(path), true)

    /** Destination roots: never deleted or renamed. */
    fun protectedTrees(): MutableList<String> = Presets.all().mapNotNull { it.root() }.distinct().toMutableList()

    /** Roots that cannot be deleted or moved: destinations and downloads. */
    private fun fmProtected(): List<String> = protectedTrees().also { l -> Prefs.startDir().let { if (it.isNotEmpty() && it !in l) l += it } }

    suspend fun listAll(path: String, all: Boolean): JSONArray {
        return try { groovy(S.t(R.string.lbl_files), GCode.listDir(path, all)).asArray() }
        catch (e: ApiException) {
            if (builtin()) throw e
            // own-scripts engine: library.groovy as a fallback
            val v = command(S.t(R.string.lbl_library), script("library", "root=$path", "limit=500"))
            val files = (v as? JSONObject)?.optJSONArray("files") ?: JSONArray()
            JSONArray().apply {
                for (i in 0 until files.length()) { val f = files.optJSONObject(i) ?: continue; if (f.optString("path").substringBeforeLast('/') == path) put(f) }
            }
        }
    }

    suspend fun delete(paths: List<String>) = groovy(S.t(R.string.lbl_delete), GCode.delete(JSONArray(paths).toString(), fmProtected(), Prefs.root())).asArray()
    suspend fun transfer(paths: List<String>, dest: String, copy: Boolean) =
        groovy(S.t(R.string.lbl_transfer), GCode.transfer(JSONArray(paths).toString(), dest, copy, fmProtected(), Prefs.root())).asArray()
    suspend fun mkdir(parent: String, name: String) = groovy(S.t(R.string.lbl_rename), GCode.mkdir(parent, name, Prefs.root())) as? JSONObject ?: JSONObject()
    suspend fun info(paths: List<String>) = groovy(S.t(R.string.lbl_info), GCode.info(JSONArray(paths).toString())).asArray()
    suspend fun listVideos(path: String) = groovy(S.t(R.string.lbl_files), GCode.listVideos(path)).asArray()
    suspend fun cleanup(dirs: List<String>, files: List<String>) = groovy(S.t(R.string.lbl_cleanup), GCode.cleanup(dirs, files, protectedTrees(), Prefs.root())).asArray()
    suspend fun renameItem(path: String, newName: String) = groovy(S.t(R.string.lbl_rename), GCode.rename(path, newName, protectedTrees(), Prefs.root())) as? JSONObject ?: JSONObject()
    /** items: [{path,name}] → [{path,ok,newPath,error?}] */
    suspend fun renameMany(items: JSONArray) = groovy(S.t(R.string.lbl_rename), GCode.renameMany(items.toString(), protectedTrees(), Prefs.root())).asArray()
    /** pairs: [{from,to}] in the order they were done. */
    suspend fun revert(pairs: JSONArray) = groovy(S.t(R.string.lbl_undo), GCode.revert(pairs.toString(), fmProtected(), Prefs.root())).asArray()
    suspend fun diag() = groovy(S.t(R.string.lbl_diag), GCode.DIAG)

    // ================================================================ TMDB: search, details, episodes

    /** Chain: user's TMDB key → FileBot (Groovy) → search.groovy (own-scripts engine only). db = tv | movie | multi. */
    suspend fun searchTitles(query: String, db: String): Found {
        if (db == "multi") {
            if (Tmdb.enabled()) {
                try { val a = Tmdb.search(query, "multi", S.tmdbLang()); if (a.length() > 0) return Found(a, true) }
                catch (e: Exception) { return both(query, "TMDB: " + e.message) }
            }
            return both(query, null)
        }
        if (Tmdb.enabled()) {
            try { val a = Tmdb.search(query, db, S.tmdbLang()); if (a.length() > 0) return Found(a, true) }
            catch (e: Exception) { return serverSearch(query, db, "TMDB: " + e.message) }
        }
        return serverSearch(query, db, null)
    }

    private suspend fun both(query: String, prev: String?): Found {
        val tv = try { serverSearch(query, "tv", prev) } catch (e: ApiException) { Found(JSONArray(), false, e.message) }
        val mv = try { serverSearch(query, "movie", prev) } catch (e: ApiException) { Found(JSONArray(), false, e.message) }
        val out = JSONArray()
        for (i in 0 until maxOf(tv.results.length(), mv.results.length())) {
            tv.results.optJSONObject(i)?.let { out.put(it.put("db", "tv")) }
            mv.results.optJSONObject(i)?.let { out.put(it.put("db", "movie")) }
        }
        return Found(out, tv.rich || mv.rich, if (out.length() == 0) tv.why ?: mv.why else null)
    }

    private suspend fun serverSearch(query: String, db: String, prev: String?): Found {
        val why: String? = try {
            val v = groovy(S.t(R.string.lbl_searching, query), GCode.search(query, db, S.tmdbLang()))
            val a = arr(v)
            if (a != null && a.length() > 0) {
                val rich = (0 until a.length()).any { val o = a.optJSONObject(it); o != null && !o.isNull("poster") && o.optString("poster").isNotEmpty() }
                return Found(a, rich)
            }
            (v as? JSONObject)?.optJSONArray("debug")?.toString() ?: prev
        } catch (e: ApiException) { e.message }
        if (builtin()) return Found(JSONArray(), false, why)
        val v = command(S.t(R.string.lbl_searching, query), script("search", "query=$query", "db=$db", "lang=" + if (S.es()) "es" else "en"))
        return Found(arr(v) ?: JSONArray(), false, why)
    }

    /** Details (title, year, synopsis, poster, seasons) of several ids [{db,id}]. */
    suspend fun details(ids: JSONArray): JSONArray =
        if (Tmdb.enabled()) Tmdb.details(ids, S.tmdbLang()) else arr(groovy(S.t(R.string.lbl_posters), GCode.details(ids.toString()))) ?: JSONArray()

    /** Episode list [{season,episode,title,airdate}] of a TV show. */
    suspend fun episodes(id: Long, order: String, lang: String): JSONArray {
        if (Tmdb.enabled() && (order == "Airdate" || order.isEmpty())) {
            try { return Tmdb.episodes(id, lang) } catch (_: Exception) { }
        }
        val v = groovy(S.t(R.string.lbl_episodes), GCode.episodes(id, order.ifEmpty { "Airdate" }, lang))
        val a = arr(v)
        if (a == null || a.length() == 0) {
            val dbg = (v as? JSONObject)?.optJSONArray("debug")?.toString().orEmpty()
            throw ApiException(S.t(R.string.episodes_err) + if (dbg.isEmpty()) "" else "\n$dbg")
        }
        return a
    }

    // ================================================================ preview and apply

    /** Preview without touching the disk: [{from,to}]. Built-in: `filebot -rename --action test`. */
    suspend fun preview(inputs: List<String>, p: Preset, query: String?): JSONArray {
        val input = inputs.first()
        val label = S.t(R.string.lbl_analyzing, if (inputs.size > 1) S.p(R.plurals.files_n, inputs.size) else input.substringAfterLast('/'))
        if (!builtin()) {
            val v = command(label, script("preview", "input=$input", "db=" + p.db(), "query=" + query.orEmpty().trim(), "format=" + p.format.trim(),
                "output=" + p.outputArg().orEmpty(), "lang=" + p.lang.trim(), "datasource=" + p.datasource.trim(), "order=" + p.order.trim(),
                "strict=" + if (p.match == "strict") "yes" else "no"))
            return (v as? JSONObject)?.optJSONArray("renames") ?: (v as? JSONArray) ?: JSONArray()
        }
        val a = mutableListOf("-rename")
        a += inputs
        a += listOf("-r", "--db", p.fileBotDb(), "--format", p.format, "--lang", p.lang.trim().ifEmpty { "en" }, "--action", "test", "--conflict", "skip")
        if (p.match != "strict") a += "-non-strict"
        if (!p.isMovie && p.order.isNotEmpty()) { a += "--order"; a += p.order }
        p.outputArg()?.let { a += "--output"; a += it }
        if (!query.isNullOrBlank()) { a += "--q"; a += query.trim() }
        a += listOf("--log", "info")
        val body = commandRaw(label, a)
        val lines = Marker.testLines(body)
        if (lines.isEmpty()) {
            val t = Marker.tail(body, 500)
            throw ApiException(S.t(R.string.err_no_test_lines, if (t.isEmpty()) "" else "\n\n$t"))
        }
        return JSONArray().apply { lines.forEach { put(JSONObject().put("from", it.first).put("to", it.second)) } }
    }

    /** Applies a plan [{from,to}] with action = move or test → [{from,to,ok,error?}]. */
    suspend fun apply(plan: JSONArray, action: String): JSONArray {
        val label = S.t(if (action == "test") R.string.lbl_testing else R.string.lbl_moving)
        val v: Any = when {
            builtin() -> groovy(label, GCode.applyPlan(plan.toString(), action, Prefs.root()))
            Prefs.planMode() == 1 -> command(label, script("apply", "plan=" + GCode.b64(plan.toString()), "action=$action"))
            else -> {
                val file = Prefs.tmpDir() + "/fbr-plan-" + System.currentTimeMillis() + ".json"
                try { groovy(S.t(R.string.lbl_plan), GCode.writePlan(file, plan.toString())) }
                catch (e: ApiException) { throw ApiException(S.t(R.string.err_plan, e.message ?: "")) }
                command(label, script("apply", "map=$file", "action=$action"))
            }
        }
        return v as? JSONArray ?: (v as? JSONObject)?.optJSONArray("results") ?: JSONArray()
    }

    /** Translates the error codes of the Groovy snippets ("E:code:detail") to the app language. */
    fun explain(e: String?): String {
        if (e == null || !e.startsWith("E:")) return e.orEmpty()
        val p = e.split(":", limit = 3)
        val code = p.getOrElse(1) { "" }
        val arg = p.getOrElse(2) { "" }
        return when (code) {
            "missing" -> S.t(R.string.err_missing, arg)
            "exists" -> S.t(R.string.err_exists, arg)
            "protected" -> S.t(R.string.err_protected)
            "invalid_name" -> S.t(R.string.err_invalid_name)
            "outside" -> S.t(R.string.err_outside, arg)
            "rename" -> S.t(R.string.err_rename) + if (arg.isEmpty()) "" else ": $arg"
            "into_self" -> S.t(R.string.err_into_self, arg)
            "not_dir" -> S.t(R.string.err_not_dir, arg)
            else -> e
        }
    }
}
