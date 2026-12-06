package com.macxado.filebot.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.FilledTonalButton
import com.macxado.filebot.ui.DlgBtn
import com.macxado.filebot.ui.GlassDialog
import com.macxado.filebot.ui.LocalTopPad
import com.macxado.filebot.ui.glass
import com.macxado.filebot.ui.shadowSoft
import com.macxado.filebot.ui.pressScale
import com.macxado.filebot.ui.rememberHaptics
import com.macxado.filebot.R
import com.macxado.filebot.model.guessMovie
import com.macxado.filebot.model.guessTitle
import com.macxado.filebot.model.nameOf
import com.macxado.filebot.model.parentOf
import com.macxado.filebot.model.seriesKey
import com.macxado.filebot.net.Api
import com.macxado.filebot.net.History
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.net.Presets
import com.macxado.filebot.net.Tmdb
import com.macxado.filebot.ui.ActionTile
import com.macxado.filebot.ui.AppCard
import com.macxado.filebot.ui.InfoDialog
import com.macxado.filebot.ui.LocalApp
import com.macxado.filebot.ui.LocalNav
import com.macxado.filebot.ui.MessageDialog
import com.macxado.filebot.ui.NameDialog
import com.macxado.filebot.ui.Poster
import com.macxado.filebot.ui.PosterViewer
import com.macxado.filebot.ui.Route
import com.macxado.filebot.ui.S
import com.macxado.filebot.ui.ScreenScaffold
import com.macxado.filebot.ui.SearchDialog
import com.macxado.filebot.ui.ToggleRow
import com.macxado.filebot.ui.Undo
import com.macxado.filebot.ui.UndoDialog
import com.macxado.filebot.ui.icon
import com.macxado.filebot.ui.toast
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** A planned rename: from → to, selected, and its result after test/move. */
class Ren(val from: String, val to: String) {
    var sel by mutableStateOf(from != to)
    var state by mutableStateOf(if (from == to) "same" else "")
    var msg by mutableStateOf("")
}

/** One card in Review: a folder, a file, or several loose episodes of the same show. */
class Group(var input: String, val file: Boolean, movie: Boolean) {
    var movie by mutableStateOf(movie)
    var autoType = true
    var flipped = false
    var query: String? = null
    var forceId: String? = null
    var retried = false
    var status by mutableStateOf(0) // 0 pending, 1 analyzing, 2 ready, 3 error
    var error by mutableStateOf<String?>(null)
    var included by mutableStateOf(true)
    var expanded by mutableStateOf(false)
    var detailsDone = false
    var showId by mutableStateOf<String?>(null)
    var title by mutableStateOf<String?>(null)
    var year by mutableStateOf<String?>(null)
    var overview by mutableStateOf<String?>(null)
    var poster by mutableStateOf<String?>(null)
    var backdrop by mutableStateOf<String?>(null)
    var seasons by mutableStateOf(0)
    var others by mutableStateOf<String?>(null)
    var cleanMsg by mutableStateOf<String?>(null)
    var cleanKind by mutableStateOf("")
    val items = mutableStateListOf<Ren>()
    val unmatched = mutableStateListOf<String>()
    /** Loose files grouped with the first one (episodes of the same show). */
    val extra = mutableListOf<String>()

    fun paths(): List<String> = listOf(input) + extra
    fun multi() = extra.isNotEmpty()
    fun replacePath(from: String, to: String) {
        if (from == input) input = to
        val i = extra.indexOf(from)
        if (i >= 0) extra[i] = to
    }
}

private val TMDB_DIR = Regex("/([^/]*?)\\s*[\\[{]?(?:tmdb|tmdbid)[-=](\\d+)")
private val YEAR = Regex("\\((\\d{4})\\)\\s*$")

/**
 * Review: FileBot preview (dry run) for each item, details and posters, test, move with optional cleanup, undo.
 * movie = null → guessed from names; forceId/title pin the match (after assigning episodes or renaming a movie).
 */
class ReviewRoute(inputs: List<String>, files: Set<String>, movie: Boolean? = null, forceId: String? = null, forceTitle: String? = null) : Route() {
    override val ownProgress = true
    val groups = mutableStateListOf<Group>()
    var applying by mutableStateOf(false)
    var done by mutableStateOf(false)
    var noMeta by mutableStateOf<String?>(null)
    var lastEntry by mutableStateOf<JSONObject?>(null)
    var cleanOn by mutableStateOf(Prefs.cleanAfter())
    var haptics: com.macxado.filebot.ui.Haptics? = null
    private var started = false

    // dialogs
    var dlgSearch by mutableStateOf<Group?>(null)
    var dlgName by mutableStateOf<Pair<Group, String>?>(null)
    var dlgInfo by mutableStateOf<Group?>(null)
    var dlgConfirm by mutableStateOf<List<Ren>?>(null)
    var dlgMsg by mutableStateOf<Pair<String, String>?>(null)
    var dlgUndo by mutableStateOf(false)
    var zoom by mutableStateOf<String?>(null)

    init {
        for (f in inputs) {
            val g = Group(f, f in files, movie ?: guessMovie(f))
            if (movie != null || forceId != null) g.autoType = false
            g.forceId = forceId
            if (forceTitle != null) g.query = forceTitle
            groups += g
        }
        if (movie == false) groupLooseEpisodes()
    }

    /** Loose episodes of the same show in the same folder → one card, one FileBot call. */
    private fun groupLooseEpisodes() {
        if (!Api.builtin()) return // the own-scripts engine analyzes one file at a time
        val byKey = HashMap<String, Group>()
        val out = mutableListOf<Group>()
        for (g in groups) {
            if (!g.file) { out += g; continue }
            val k = seriesKey(g.input)
            if (k.length < 2) { out += g; continue }
            val key = parentOf(g.input) + "|" + k
            val first = byKey[key]
            if (first == null) { byKey[key] = g; out += g } else first.extra += g.input
        }
        groups.clear()
        groups.addAll(out)
    }

    fun start() {
        if (started) return
        started = true
        groups.filter { it.status == 0 }.forEach { analyze(it) }
    }

    fun analyze(g: Group) {
        g.status = 1
        g.error = null
        g.items.clear()
        val p = Presets.of(g.movie)
        val q = if (g.retried && g.forceId != null) g.forceId else g.query
        scope.launch {
            try {
                val a = Api.preview(g.paths(), p, q)
                g.items.clear()
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    g.items += Ren(o.optString("from"), o.optString("to"))
                }
                if (g.items.isEmpty() && g.autoType && !g.flipped && g.forceId == null && g.query == null) {
                    // nothing matched with the guessed type: try the other one
                    g.flipped = true
                    g.movie = !g.movie
                    analyze(g)
                    return@launch
                }
                if (g.items.isEmpty()) {
                    g.status = 3
                    g.error = S.t(if (g.movie) R.string.no_videos_movie else R.string.no_videos_series)
                } else {
                    g.status = 2
                    detectShow(g)
                    if (g.forceId != null && g.forceId != g.showId && !g.retried) {
                        g.retried = true // retry passing the id as the query
                        analyze(g)
                        return@launch
                    }
                }
            } catch (e: Exception) {
                g.status = 3
                g.error = e.message
            }
            afterAnalysis()
            listUnmatched(g)
        }
    }

    /** Show/movie chosen by FileBot, from the destination paths (…/Title (year) tmdb-ID/… or the folder). */
    private fun detectShow(g: Group) {
        val count = LinkedHashMap<String, Int>()
        val titles = HashMap<String, String>()
        for (r in g.items) {
            val m = TMDB_DIR.find(r.to) ?: continue
            val id = m.groupValues[2]
            count[id] = (count[id] ?: 0) + 1
            titles[id] = m.groupValues[1].trim().trimEnd('{', '[').trim()
        }
        val best = count.maxByOrNull { it.value }?.key
        if (best == null) {
            if (g.title == null) {
                val root = Presets.of(g.movie).root()
                val to = g.items[0].to
                var t = nameOf(parentOf(to))
                if (root != null && to.startsWith("$root/")) {
                    val rest = to.substring(root.length + 1)
                    val k = rest.indexOf('/')
                    if (k > 0) t = rest.substring(0, k)
                }
                YEAR.find(t)?.let { g.year = it.groupValues[1]; t = t.substring(0, it.range.first).trim() }
                g.title = t
            }
            if (g.showId == null) searchIdByTitle(g)
            return
        }
        if (best != g.showId) {
            g.showId = best
            g.detailsDone = false
            g.poster = null
            g.backdrop = null
            g.overview = null
            var t = titles[best] ?: ""
            YEAR.find(t)?.let { g.year = it.groupValues[1]; t = t.substring(0, it.range.first).trim() }
            g.title = t
        }
        g.others = count.keys.filter { it != best }.mapNotNull { titles[it] }.joinToString(", ").ifEmpty { null }
    }

    /** Format without tmdb-ID: find the id by title to show the poster (only with a TMDB key, it is fast). */
    private fun searchIdByTitle(g: Group) {
        val t = g.title ?: return
        if (!Tmdb.enabled()) return
        scope.launch {
            try {
                val a = Tmdb.search(t, if (g.movie) "movie" else "tv", S.tmdbLang())
                if (a.length() == 0) return@launch
                val best = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.firstOrNull { g.year != null && it.optString("year") == g.year } ?: a.getJSONObject(0)
                g.showId = best.optLong("id").toString()
                g.poster = if (best.isNull("poster")) null else best.optString("poster", null)
                g.backdrop = if (best.isNull("backdrop")) null else best.optString("backdrop", null)
                g.overview = best.optString("overview", null)
                g.detailsDone = true
            } catch (_: Exception) { }
        }
    }

    private fun afterAnalysis() {
        if (groups.any { it.status <= 1 }) return
        val need = groups.filter { it.status == 2 && it.showId != null && !it.detailsDone }
        if (need.isEmpty()) return
        val ids = JSONArray()
        need.forEach { g -> g.showId?.toLongOrNull()?.let { ids.put(JSONObject().put("db", if (g.movie) "movie" else "tv").put("id", it)) } }
        scope.launch {
            try {
                val a = Api.details(ids)
                var any = false
                for (i in 0 until a.length()) {
                    val d = a.optJSONObject(i) ?: continue
                    if (d.has("error")) continue
                    val id = d.optLong("id").toString()
                    need.filter { it.showId == id }.forEach { g ->
                        g.detailsDone = true
                        if (!d.isNull("title") && d.optString("title").isNotEmpty()) g.title = d.optString("title")
                        if (!d.isNull("year") && d.optString("year").isNotEmpty()) g.year = d.optString("year")
                        g.overview = if (d.isNull("overview")) null else d.optString("overview", null)
                        g.poster = if (d.isNull("poster")) null else d.optString("poster", null)
                        if (!d.isNull("backdrop")) g.backdrop = d.optString("backdrop", null)
                        g.seasons = d.optInt("seasons", 0)
                        if (g.poster != null || !g.overview.isNullOrEmpty()) any = true
                    }
                }
                if (!any) noMeta = S.t(if (Tmdb.enabled()) R.string.no_meta_key else R.string.no_meta_server)
            } catch (_: Exception) {
                need.forEach { it.detailsDone = true }
                noMeta = S.t(if (Tmdb.enabled()) R.string.no_meta_key else R.string.no_meta_server)
            }
        }
    }

    /** Videos FileBot did not match: they can be renamed by hand. */
    private fun listUnmatched(g: Group) {
        if (g.file) {
            g.unmatched.clear()
            val known = g.items.map { it.from }.toSet()
            g.unmatched.addAll(g.paths().filter { g.status == 3 || it !in known })
            return
        }
        val input = g.input
        scope.launch {
            try {
                val a = Api.listVideos(input)
                if (input != g.input) return@launch
                val known = g.items.map { it.from }.toSet()
                g.unmatched.clear()
                for (i in 0 until a.length()) a.optJSONObject(i)?.optString("path")?.takeIf { it !in known }?.let { g.unmatched += it }
            } catch (_: Exception) { }
        }
    }

    /** Videos known for a group (matched + unmatched + its files). */
    fun videosOf(g: Group): List<String> = LinkedHashSet<String>().apply {
        g.items.forEach { add(it.from) }; addAll(g.unmatched); if (g.file) addAll(g.paths())
    }.toList()

    /** After assigning episodes: analyze again pinning the chosen show. */
    fun afterAssign(g: Group, showId: String?, title: String?) {
        g.forceId = showId
        g.query = title
        g.retried = false
        g.autoType = false
        analyze(g)
    }

    fun switchType(g: Group) {
        g.movie = !g.movie; g.autoType = false; g.query = null; g.forceId = null; g.retried = false
        g.showId = null; g.title = null; g.year = null; g.poster = null; g.backdrop = null; g.overview = null; g.seasons = 0
        analyze(g)
    }

    fun pick(g: Group, c: JSONObject, d: String) {
        g.movie = d == "movie"
        g.autoType = false
        g.query = c.optString("title")
        g.forceId = c.optLong("id").toString()
        g.retried = false
        g.showId = g.forceId
        g.title = c.optString("title")
        g.year = if (c.isNull("year")) null else c.optString("year", null)
        g.overview = if (c.isNull("overview")) null else c.optString("overview", null)
        g.poster = if (c.isNull("poster")) null else c.optString("poster", null)
        g.backdrop = if (c.isNull("backdrop")) null else c.optString("backdrop", null)
        g.seasons = 0
        g.detailsDone = g.poster != null || g.overview != null
        analyze(g)
    }

    fun selectedRens(): List<Ren> = groups.filter { it.status == 2 && it.included }.flatMap { g -> g.items.filter { it.sel } }

    fun titles(): List<String> = groups.filter { g -> g.status == 2 && g.included && g.items.any { it.sel } }
        .map { (it.title ?: nameOf(it.input)) + (it.year?.let { y -> " ($y)" } ?: "") }

    fun apply(action: String) {
        if (done) return
        val sel = selectedRens()
        if (sel.isEmpty()) return
        sel.firstOrNull { !Prefs.inRoot(it.from) || !Prefs.inRoot(it.to) }?.let { dlgMsg = "" to S.t(R.string.path_outside, Prefs.root(), it.from); return }
        if (action == "test") run(sel, action) else dlgConfirm = sel
    }

    fun run(sel: List<Ren>, action: String) {
        val plan = JSONArray().apply { sel.forEach { put(JSONObject().put("from", it.from).put("to", it.to)) } }
        val titles = titles()
        applying = true
        scope.launch {
            val res = try { Api.apply(plan, action) } catch (e: Exception) {
                applying = false
                dlgMsg = S.t(if (action == "test") R.string.err_test else R.string.err_move) to (e.message ?: "")
                return@launch
            }
            val byFrom = (0 until res.length()).mapNotNull { res.optJSONObject(it) }.associateBy { it.optString("from") }
            var ok = 0
            var fail = 0
            val hist = JSONArray()
            for (r in sel) {
                val o = byFrom[r.from]
                if (action == "test") {
                    val good = o != null && (o.optBoolean("ok") || o.optBoolean("test") || !o.has("error"))
                    r.state = if (good) "test" else "err"
                    r.msg = if (good) S.t(R.string.test_ok) else if (o == null) S.t(R.string.test_noresp) else Api.explain(o.optString("error", S.t(R.string.failed)))
                    if (good) ok++ else fail++
                } else if (o != null && o.optBoolean("ok")) {
                    r.state = "ok"; r.msg = S.t(R.string.moved); ok++
                } else {
                    r.state = "err"; fail++
                    r.msg = if (o == null) S.t(R.string.no_result) else Api.explain(o.optString("error", o.optString("message", S.t(R.string.failed))))
                }
                hist.put(JSONObject().put("from", r.from).put("to", r.to).put("ok", r.state == "ok" || r.state == "test").put("error", if (r.state == "err") r.msg else ""))
            }
            var cleaned: JSONArray? = null
            if (action != "test" && cleanOn && ok > 0) cleaned = cleanup()
            // one Activity entry per card: each movie on its own, a TV show with all its episodes
            val histByFrom = (0 until hist.length()).mapNotNull { hist.optJSONObject(it) }.associateBy { it.optString("from") }
            val base = System.currentTimeMillis()
            val parts = mutableListOf<JSONObject>()
            groups.filter { it.status == 2 && it.included }.forEach { g ->
                val rs = sel.filter { r -> g.items.any { it === r } }
                if (rs.isEmpty()) return@forEach
                val arr = JSONArray().apply { rs.forEach { r -> histByFrom[r.from]?.let { put(it) } } }
                val okG = rs.count { it.state == "ok" || it.state == "test" }
                val title = (g.title ?: nameOf(g.input)) + (g.year?.let { " ($it)" } ?: "")
                val pe = History.entry(action, listOf(title), arr, okG, rs.size - okG).put("date", base + parts.size)
                History.art(pe, g.poster, g.movie, g.backdrop)
                cleaned?.let { c ->
                    val mine = JSONArray()
                    val paths = g.paths().toSet()
                    for (i in 0 until c.length()) c.optJSONObject(i)?.takeIf { it.optString("path") in paths }?.let { mine.put(it) }
                    if (mine.length() > 0) pe.put("cleaned", mine)
                }
                parts += pe
            }
            parts.asReversed().forEach { History.add(it) } // first card ends up on top
            // the Undo button of this screen reverts everything at once (and marks every part as undone)
            val e = History.entry(action, titles, hist, ok, fail).put("parts", JSONArray(parts.map { it.optLong("date") }))
            if (cleaned != null) e.put("cleaned", cleaned)
            if (action != "test") { lastEntry = e; done = true }
            if (action == "test") groups.forEach { it.expanded = true }
            applying = false
            if (fail == 0) haptics?.confirm() else haptics?.reject()
            dlgMsg = "" to if (action == "test") S.t(R.string.toast_test_done) else S.t(R.string.moved_result, ok) + if (fail > 0) " · " + S.t(R.string.with_errors, fail) else ""
        }
    }

    /** Deletes emptied source folders / sidecars of moved loose files. */
    private suspend fun cleanup(): JSONArray? {
        val dirs = mutableListOf<String>()
        val files = mutableListOf<String>()
        val byInput = HashMap<String, Group>()
        for (g in groups) {
            if (g.status != 2 || !g.included) continue
            val moved = g.items.any { it.state == "ok" }
            val failed = g.items.any { it.state == "err" }
            if (!moved) continue
            when {
                g.file -> g.paths().forEach { files += it; byInput[it] = g }
                !failed -> { dirs += g.input; byInput[g.input] = g }
                else -> { g.cleanKind = "warn"; g.cleanMsg = S.t(R.string.clean_kept_errors) }
            }
        }
        if (dirs.isEmpty() && files.isEmpty()) return null
        return try {
            val res = Api.cleanup(dirs, files)
            for (i in 0 until res.length()) {
                val o = res.optJSONObject(i) ?: continue
                val g = byInput[o.optString("path")] ?: continue
                when (o.optString("status")) {
                    "deleted" -> { g.cleanKind = "ok"; g.cleanMsg = S.t(R.string.clean_deleted, o.optInt("files")) }
                    "kept" -> { g.cleanKind = "warn"; g.cleanMsg = S.t(R.string.clean_kept, o.optInt("videos")) }
                    "protected" -> { g.cleanKind = ""; g.cleanMsg = S.t(R.string.clean_protected) }
                    "sidecars" -> { val n = o.optJSONArray("deleted")?.length() ?: 0; g.cleanKind = if (n > 0) "ok" else ""; g.cleanMsg = if (n > 0) S.t(R.string.clean_sidecars, n) else S.t(R.string.clean_none) }
                    "missing" -> { g.cleanKind = ""; g.cleanMsg = S.t(R.string.clean_missing) }
                    else -> { g.cleanKind = "err"; g.cleanMsg = S.t(R.string.clean_failed) }
                }
            }
            res
        } catch (e: Exception) {
            byInput.values.toSet().forEach { it.cleanKind = "warn"; it.cleanMsg = S.t(R.string.clean_err, e.message ?: "") }
            null
        }
    }

    @Composable override fun Content() = ReviewScreen(this)
}

@Composable
private fun ReviewScreen(m: ReviewRoute) {
    val nav = LocalNav.current
    val app = LocalApp.current
    LaunchedEffect(Unit) { m.start() }
    m.haptics = rememberHaptics()
    LaunchedEffect(m.done) { if (m.done) app.filesChanged() }
    val pending = m.groups.count { it.status <= 1 }
    val files = m.selectedRens().size
    ScreenScaffold(
        title = if (m.groups.size == 1) stringResource(R.string.review_title) else stringResource(R.string.review_title_n, m.groups.size),
        onBack = { nav.pop() },
        floating = {
            val enabled = m.done || (!m.applying && pending == 0 && files > 0)
            val canUndo = m.done && Undo.can(m.lastEntry)
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)
                .glass(RoundedCornerShape(32.dp), strong = true).padding(8.dp)) {
                if (m.applying) LinearProgressIndicator(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!m.done || canUndo) {
                        val i1 = remember { MutableInteractionSource() }
                        FilledTonalButton({ if (m.done) m.dlgUndo = true else m.apply("test") }, Modifier.weight(1f).height(52.dp).pressScale(i1),
                            enabled = enabled, shape = RoundedCornerShape(26.dp), interactionSource = i1) {
                            Icon(icon(if (m.done) R.drawable.ic_backup else R.drawable.ic_play), null, Modifier.size(20.dp))
                            Text(stringResource(if (m.done) R.string.undo else R.string.btn_test), Modifier.padding(start = 6.dp), maxLines = 1)
                        }
                    }
                    val i2 = remember { MutableInteractionSource() }
                    Button({ if (m.done) nav.pop() else m.apply("move") }, Modifier.weight(1f).height(52.dp).pressScale(i2), enabled = enabled,
                        shape = RoundedCornerShape(26.dp), interactionSource = i2) {
                        Icon(icon(if (m.done) R.drawable.ic_check else R.drawable.ic_move), null, Modifier.size(20.dp))
                        Text(if (m.done) stringResource(R.string.btn_done) else if (files > 0) stringResource(R.string.btn_move_n, files) else stringResource(R.string.btn_move),
                            Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                }
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = LocalTopPad.current + 4.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            m.noMeta?.let { n -> item { Text(n, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(16.dp)).padding(14.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer) } }
            items(m.groups, key = { it.input }) { g -> GroupCard(m, g) }
        }
    }
    ReviewDialogs(m)
}

@Composable
private fun GroupCard(m: ReviewRoute, g: Group) {
    val nav = LocalNav.current
    AppCard(Modifier.alpha(if (g.included || g.status != 2) 1f else 0.55f).animateContentSize(), padding = PaddingValues(14.dp), art = g.poster, backdrop = g.backdrop) {
        Row {
            Poster(g.poster, g.movie, 84.dp, 126.dp, Modifier.shadowSoft(), onZoom = { m.zoom = it })
            Column(Modifier.weight(1f).padding(start = 14.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = g.status == 2) { m.dlgInfo = g }) {
                Text((if (g.status == 2 && g.title != null) g.title!! else guessTitle(g.input)) + if (g.status == 2 && g.year != null) " (${g.year})" else "",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.macxado.filebot.ui.TypeChip(g.movie)
                    val extra = listOfNotNull(if (g.seasons > 0) S.p(R.plurals.seasons_n, g.seasons) else null,
                        if (g.status == 1) stringResource(R.string.analyzing_short) else null).joinToString("  ·  ")
                    if (extra.isNotEmpty()) Text(extra, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                g.overview?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            if (g.status == 2 && !m.done) Checkbox(g.included, { g.included = it })
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon(if (g.file) R.drawable.ic_file else R.drawable.ic_folder), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (g.multi()) S.p(R.plurals.files_n, g.paths().size) + " · " + nameOf(g.input) else nameOf(g.input), Modifier.padding(start = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        if (g.status <= 1) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)); return@AppCard }
        if (g.status == 3) Text(g.error ?: "", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        g.others?.let { Text(stringResource(R.string.also_detected, it), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary) }
        if (!m.done) Row(Modifier.padding(top = 12.dp)) {
            ActionTile(R.drawable.ic_search, stringResource(if (g.status == 3) R.string.act_search else R.string.act_change)) { m.dlgSearch = g }
            if (!g.movie) ActionTile(R.drawable.ic_list_num, stringResource(R.string.act_episodes)) { nav.push(EpisodeAssignRoute.forReview(m, g)) }
            if (!g.multi()) ActionTile(R.drawable.ic_edit, stringResource(R.string.act_name)) { m.dlgName = g to g.input }
            ActionTile(if (g.movie) R.drawable.ic_tv else R.drawable.ic_movie, stringResource(if (g.movie) R.string.act_as_series else R.string.act_as_movie)) { m.switchType(g) }
            if (g.status == 3) ActionTile(R.drawable.ic_refresh, stringResource(R.string.act_retry)) { m.analyze(g) }
        }
        if (!m.done && g.unmatched.isNotEmpty()) UnmatchedBox(m, g)
        if (g.status != 2) return@AppCard
        val sel = g.items.count { it.sel }
        val same = g.items.count { it.state == "same" }
        val ok = g.items.count { it.state == "ok" }
        val err = g.items.count { it.state == "err" }
        var count = when {
            m.done -> stringResource(R.string.moved_result, ok) + if (err > 0) " · " + stringResource(R.string.with_errors, err) else ""
            g.movie && g.items.size == 1 -> stringResource(R.string.one_file)
            else -> stringResource(if (g.movie) R.string.of_files else R.string.of_episodes, sel, g.items.size)
        }
        if (!m.done && same > 0) count += " · " + stringResource(R.string.already_ok, same)
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { g.expanded = !g.expanded }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(count, style = MaterialTheme.typography.titleSmall, color = if (m.done && err > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                Text("→ " + commonDest(g), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
            }
            Icon(icon(if (g.expanded) R.drawable.ic_up else R.drawable.ic_arrow_down), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        g.cleanMsg?.let { StatusText(g.cleanKind, it, Modifier.padding(top = 8.dp)) }
        if (g.expanded) g.items.forEach { r -> ItemRow(m, r) }
    }
}

@Composable
private fun StatusText(kind: String, text: String, modifier: Modifier = Modifier) {
    val c = when (kind) { "ok" -> MaterialTheme.colorScheme.primary; "err" -> MaterialTheme.colorScheme.error; "warn" -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.onSurfaceVariant }
    Text(text, modifier.background(c.copy(alpha = 0.12f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium, color = c)
}

@Composable
private fun ItemRow(m: ReviewRoute, r: Ren) {
    val enabled = r.state != "same" && !m.done
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled) { r.sel = !r.sel }, verticalAlignment = Alignment.Top) {
        Checkbox(r.sel, { r.sel = it }, enabled = enabled)
        Column(Modifier.weight(1f).padding(top = 10.dp, end = 4.dp, bottom = 6.dp)) {
            Text(nameOf(r.to), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(nameOf(r.from), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = if (r.from != r.to) TextDecoration.LineThrough else null)
            if (r.state.isNotEmpty() && r.state != "same") StatusText(if (r.state == "ok") "ok" else if (r.state == "err") "err" else "", r.msg, Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun UnmatchedBox(m: ReviewRoute, g: Group) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(16.dp)).padding(start = 12.dp, top = 10.dp, bottom = 6.dp)) {
        Text(S.p(R.plurals.unmatched_n, g.unmatched.size), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
        Text(stringResource(R.string.unmatched_help, if (g.movie) "Title (2021)" else (g.title ?: "Show") + " S03E05"), Modifier.padding(end = 8.dp, top = 2.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
        g.unmatched.take(30).forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (p.startsWith(g.input + "/")) p.substring(g.input.length + 1) else nameOf(p), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.MiddleEllipsis, color = MaterialTheme.colorScheme.onTertiaryContainer)
                IconButton({ m.dlgName = g to p }) { Icon(icon(R.drawable.ic_edit), stringResource(R.string.edit_name), tint = MaterialTheme.colorScheme.onTertiaryContainer) }
            }
        }
        if (g.unmatched.size > 30) Text(stringResource(R.string.more_n, g.unmatched.size - 30), style = MaterialTheme.typography.bodySmall)
    }
}

private fun commonDest(g: Group): String {
    var common: String? = null
    for (r in g.items) {
        val d = parentOf(r.to)
        if (common == null) common = d
        else while (d != common && !d.startsWith("$common/") && common!!.length > 1) common = parentOf(common)
    }
    return common ?: ""
}

@Composable
private fun ReviewDialogs(m: ReviewRoute) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    m.dlgSearch?.let { g ->
        SearchDialog(if (g.title != null && g.status == 2) g.title!! else guessTitle(g.input), if (g.movie) "movie" else "tv", true, { m.dlgSearch = null }) { c, d -> m.pick(g, c, d) }
    }
    m.dlgName?.let { (g, p) -> NameDialog(p, !g.file && p == g.input, { m.dlgName = null }) { np -> g.replacePath(p, np); m.analyze(g) } }
    m.dlgInfo?.let { g ->
        val o = remember(g) {
            JSONObject().put("id", g.showId?.toLongOrNull() ?: 0).put("title", g.title ?: guessTitle(g.input)).put("year", g.year ?: "")
                .put("overview", g.overview ?: "").put("poster", g.poster ?: JSONObject.NULL).put("backdrop", g.backdrop ?: JSONObject.NULL)
        }
        InfoDialog(o, g.movie) { m.dlgInfo = null }
    }
    m.dlgConfirm?.let { sel ->
        val sb = StringBuilder()
        for (g in m.groups) {
            if (g.status != 2 || !g.included) continue
            val n = g.items.count { it.sel }
            if (n > 0) sb.append("• ").append((g.title ?: nameOf(g.input)) + (g.year?.let { " ($it)" } ?: "")).append(" — ").append(S.p(R.plurals.files_n, n)).append('\n')
        }
        GlassDialog({ m.dlgConfirm = null }, stringResource(R.string.move_confirm_title), R.drawable.ic_move, listOf(
            DlgBtn(stringResource(R.string.cancel)) { m.dlgConfirm = null },
            DlgBtn(stringResource(R.string.btn_move), 1) { m.dlgConfirm = null; m.run(sel, "move") },
        )) {
            Text(sb.toString().trim(), Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(18.dp)).padding(14.dp),
                style = MaterialTheme.typography.bodyMedium)
            ToggleRow(stringResource(R.string.clean_title), null, m.cleanOn, Modifier.padding(top = 6.dp)) { m.cleanOn = it; Prefs.putBool("cleanAfter", it) }
        }
    }
    m.dlgMsg?.let { (t, s) ->
        if (t.isEmpty()) LaunchedEffect(s) { toast(ctx, s); m.dlgMsg = null } else MessageDialog(t, s, { m.dlgMsg = null })
    }
    if (m.dlgUndo) m.lastEntry?.let { e -> UndoDialog(e, { m.dlgUndo = false }) { nav.pop() } }
    m.zoom?.let { PosterViewer(it) { m.zoom = null } }
}
