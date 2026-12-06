package com.macxado.filebot.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.macxado.filebot.R
import com.macxado.filebot.model.nameOf
import com.macxado.filebot.model.parentOf
import com.macxado.filebot.net.Api
import com.macxado.filebot.net.ApiException
import com.macxado.filebot.net.History
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.net.Tmdb
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale

// ================================================================ series or movie?

/** "TV show or movie?" with two square tiles. */
@Composable
fun TypePickerDialog(onDismiss: () -> Unit, onPick: (movie: Boolean) -> Unit) {
    GlassDialog(onDismiss, stringResource(R.string.what_is_it), scroll = false) {
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TypeTile(R.drawable.ic_tv, stringResource(R.string.series), true, Modifier.weight(1f)) { onDismiss(); onPick(false) }
            TypeTile(R.drawable.ic_movie, stringResource(R.string.movie), false, Modifier.weight(1f)) { onDismiss(); onPick(true) }
        }
    }
}

@Composable
private fun TypeTile(iconId: Int, label: String, secondary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg = if (secondary) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val fg = if (secondary) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
    Column(modifier.aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(bg).bounceClick(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon(iconId), null, Modifier.size(40.dp), tint = fg)
        Text(label, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, color = fg, textAlign = TextAlign.Center)
    }
}

// ================================================================ manual rename

/**
 * Manual rename of a file or folder on the server (the extension stays selected out).
 * Logs it in the activity history so it can be undone.
 */
@Composable
fun NameDialog(path: String, dir: Boolean, onDismiss: () -> Unit, onRenamed: (newPath: String) -> Unit) {
    val ctx = LocalContext.current
    val name = nameOf(path)
    var busy by remember { mutableStateOf(false) }
    val ext = if (dir) "" else name.lastIndexOf('.').let { if (it > 0) name.substring(it) else "" }
    var askExt by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val app = LocalApp.current

    // AppScope: the rename finishes even if the dialog goes away
    fun doRename(nn: String) = AppScope.launch {
        busy = true
        try {
            val o = Api.renameItem(path, nn)
            if (!o.optBoolean("ok")) throw ApiException(ctx.getString(R.string.name_err_title))
            val np = o.optString("path")
            History.rename(nameOf(np), JSONArray().put(JSONObject().put("from", path).put("to", np).put("ok", true)), 1, 0)
            toast(ctx, ctx.getString(R.string.name_changed))
            app.filesChanged()
            busy = false
            onDismiss()
            onRenamed(np)
        } catch (e: Exception) { busy = false; error = e.message }
    }

    if (busy) { FullDialogProgress(); return }
    if (askExt == null && error == null) {
        TextFieldDialog(stringResource(R.string.edit_name), stringResource(R.string.name_new), name, stringResource(R.string.change), onDismiss = onDismiss,
            selectUntilDot = !dir, supporting = stringResource(if (dir) R.string.folder_in else R.string.file_in, parentOf(path))) { raw ->
            val nn = raw.replace("\n", "").trim()
            when {
                nn.isEmpty() || nn == name -> onDismiss()
                nn.contains("/") -> { toast(ctx, ctx.getString(R.string.name_no_slash)); onDismiss() }
                !dir && ext.isNotEmpty() && !nn.lowercase(Locale.ROOT).endsWith(ext.lowercase(Locale.ROOT)) -> askExt = nn
                else -> doRename(nn)
            }
        }
    }
    askExt?.let { nn ->
        MessageDialog(stringResource(R.string.ext_change_title), stringResource(R.string.ext_change_msg, ext), onDismiss = { askExt = null },
            confirm = stringResource(R.string.change_anyway), onConfirm = { doRename(nn) }, dismiss = stringResource(R.string.fix))
    }
    error?.let { MessageDialog(stringResource(R.string.name_err_title), it, onDismiss = { error = null; onDismiss() }) }
}

// ================================================================ remote folder picker

/** Browse server folders inside [top] and pick one. */
@Composable
fun FolderPickerDialog(start: String, top: String = Prefs.root(), title: String = stringResource(R.string.folder_picker_title),
                       onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var path by remember { mutableStateOf(if (Prefs.inRoot(start)) start else top) }
    var dirs by remember { mutableStateOf<List<String>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(path) {
        dirs = null; err = null
        try {
            val v = Api.folders(path)
            val a = v as? JSONArray ?: JSONArray()
            dirs = (0 until a.length()).mapNotNull { i ->
                val o = a.opt(i)
                (if (o is JSONObject) o.optString("path", null) else o?.toString())?.trimEnd('/')?.takeIf { it.isNotEmpty() && it != path && parentOf(it) == path }
            }.sortedWith(String.CASE_INSENSITIVE_ORDER)
        } catch (e: Exception) { err = e.message }
    }
    GlassDialog(onDismiss, title, R.drawable.ic_folder, listOf(
        DlgBtn(stringResource(R.string.cancel)) { onDismiss() },
        DlgBtn(stringResource(R.string.use_this_folder), 1) { onDismiss(); onPick(path) },
    ), scroll = false) {
            Column {
                Text(path, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 2,
                    overflow = TextOverflow.StartEllipsis, textAlign = TextAlign.Center)
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    if (path != top) item {
                        ListRow("..", leading = { Badge(R.drawable.ic_up) }, onClick = { path = parentOf(path) })
                    }
                    when {
                        err != null -> item { Text(err!!, color = MaterialTheme.colorScheme.error) }
                        dirs == null -> item { Loading() }
                        else -> items(dirs!!) { d -> ListRow(nameOf(d), leading = { Badge(R.drawable.ic_folder) }, onClick = { path = d }) }
                    }
                }
            }
    }
}

// ================================================================ TMDB search

/**
 * Search a TV show or movie. db = "tv" | "movie" | "multi" (both, tagged).
 * [allowSwitch] shows the TV show / movie selector.
 */
@Composable
fun SearchDialog(initial: String, db: String, allowSwitch: Boolean, onDismiss: () -> Unit, onPick: (JSONObject, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf(initial) }
    var kind by remember { mutableStateOf(if (db == "multi") "tv" else db) }
    var results by remember { mutableStateOf<List<JSONObject>?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf<String?>(null) }
    val multi = db == "multi"
    val ctx = LocalContext.current

    fun run() {
        if (q.isBlank()) return
        busy = true; results = null; note = null
        scope.launch {
            try {
                val f = Api.searchTitles(q.trim(), if (multi) "multi" else kind)
                results = (0 until f.results.length()).mapNotNull { f.results.optJSONObject(it) }
                note = when {
                    results!!.isEmpty() -> ctx.getString(R.string.no_results_msg) + (f.why?.let { "\n\n" + ctx.getString(R.string.tech_detail, it) } ?: "")
                    !f.rich -> ctx.getString(R.string.no_posters_note)
                    else -> null
                }
            } catch (e: Exception) { results = emptyList(); note = ctx.getString(R.string.search_error, e.message ?: "") }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (initial.isNotBlank()) run() }

    GlassDialog(onDismiss, stringResource(R.string.search_title), buttons = listOf(DlgBtn(stringResource(R.string.cancel)) { onDismiss() }), scroll = false) {
            Column {
                SearchField(q, { q = it }, stringResource(R.string.search_hint), onSearch = { q = it; run() })
                if (allowSwitch && !multi) {
                    Spacer(Modifier.size(10.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf("tv" to R.string.series, "movie" to R.string.movie).forEachIndexed { i, (v, l) ->
                            SegmentedButton(kind == v, { kind = v; run() }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(stringResource(l)) }
                        }
                    }
                }
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (busy) item { Loading(stringResource(R.string.searching_tmdb)) }
                    results?.let { list ->
                        items(list) { c ->
                            val d = c.optString("db").let { if (it == "tv" || it == "movie") it else if (multi) "tv" else kind }
                            ResultCard(c, d == "movie", multi, onZoom = { zoom = it }) { onDismiss(); onPick(c, d) }
                        }
                    }
                    note?.let { item { Text(it, Modifier.padding(4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                }
            }
    }
    zoom?.let { PosterViewer(it) { zoom = null } }
}

/** Small type chip with icon: 🎬 Película / 📺 Serie. */
@Composable
fun TypeChip(movie: Boolean) {
    val cs = MaterialTheme.colorScheme
    val bg = if (movie) cs.primaryContainer else cs.tertiaryContainer
    val fg = if (movie) cs.onPrimaryContainer else cs.onTertiaryContainer
    Row(Modifier.background(bg, RoundedCornerShape(7.dp)).padding(start = 5.dp, end = 6.dp, top = 1.dp, bottom = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon(if (movie) R.drawable.ic_movie else R.drawable.ic_tv), null, Modifier.size(11.dp), tint = fg)
        Text(stringResource(if (movie) R.string.movie else R.string.series), Modifier.padding(start = 3.dp), style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

/** ★ 7,3 with a tiny "TMDB" badge (TMDB users' average). */
@Composable
fun RatingRow(rating: Double, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("★", color = Color(0xFFFFC233), style = MaterialTheme.typography.labelMedium)
        Text(String.format(Locale.getDefault(), "%.1f", rating), Modifier.padding(start = 2.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text("TMDB", Modifier.padding(start = 4.dp).background(Color(0xFF01B4E4), RoundedCornerShape(4.dp)).padding(horizontal = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 11.sp), fontWeight = FontWeight.Black, color = Color(0xFF0D253F))
    }
}

/** Search result: poster filling the left side; title, one compact line (type · year · rating) and as much synopsis as fits; ambient light behind. */
@Composable
internal fun ResultCard(c: JSONObject, movie: Boolean, tagged: Boolean, onZoom: (String) -> Unit, onClick: () -> Unit) {
    val title = c.optString("title")
    val year = if (c.isNull("year")) "" else c.optString("year", "")
    val ov = if (c.isNull("overview")) "" else c.optString("overview", "")
    val poster = if (c.isNull("poster")) null else c.optString("poster", null)
    val rating = c.optDouble("rating", 0.0)
    val votes = c.optInt("votes", 0)
    val shape = RoundedCornerShape(24.dp)
    val backdrop = if (c.isNull("backdrop")) null else c.optString("backdrop", null)
    Box(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest).border(glassEdge(), shape).bounceClick(onClick = onClick)) {
        CardArt(backdrop, poster, Modifier.matchParentSize())
        Row(Modifier.padding(10.dp).height(150.dp)) {
            Poster(poster, movie, 100.dp, 150.dp, Modifier.shadowSoft(), onZoom = onZoom)
            Column(Modifier.padding(start = 12.dp, top = 1.dp, end = 2.dp).weight(1f).fillMaxHeight()) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (tagged) { TypeChip(movie); Spacer(Modifier.width(6.dp)) }
                    if (year.isNotEmpty()) Text(year, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (votes > 0 && rating > 0) RatingRow(rating)
                }
                // the synopsis takes all the remaining height
                if (ov.isNotEmpty()) Text(ov, Modifier.padding(top = 5.dp).weight(1f), style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ================================================================ information sheet

/** Full synopsis and TMDB data of a movie or TV show. item: {id,title,year,overview,poster}. */
@Composable
fun InfoDialog(item: JSONObject, movie: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val id = item.optLong("id")
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(Tmdb.enabled() && id > 0) }
    var zoom by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(id) {
        if (!loading) return@LaunchedEffect
        info = try { Tmdb.info(if (movie) "movie" else "tv", id, S.tmdbLang()) } catch (_: Exception) { null }
        loading = false
    }
    val poster = if (item.isNull("poster")) null else item.optString("poster", null)
    val year = if (item.isNull("year")) "" else item.optString("year", "")
    val btns = mutableListOf<DlgBtn>()
    if (id > 0) btns += DlgBtn(stringResource(R.string.open_tmdb)) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.themoviedb.org/" + (if (movie) "movie/" else "tv/") + id))) } catch (_: Exception) { }
    }
    btns += DlgBtn(stringResource(R.string.close), 1) { onDismiss() }
    val bd = (info?.optString("backdrop")?.takeIf { it.isNotEmpty() && it != "null" }) ?: item.optString("backdrop").takeIf { it.isNotEmpty() && it != "null" }
    GlassDialog(onDismiss, null, buttons = btns, art = poster, artMovie = movie, backdrop = bd) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (poster == null) Poster(null, movie, 104.dp, 156.dp)
            Text(item.optString("title") + if (year.isEmpty()) "" else " ($year)", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Box(Modifier.padding(top = 6.dp)) { Tag(stringResource(if (movie) R.string.movie else R.string.series), movie) }
            info?.optString("tagline")?.takeIf { it.isNotEmpty() }?.let {
                Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        val ov = info?.optString("overview")?.takeIf { it.isNotEmpty() } ?: item.optString("overview", "")
        if (ov.isNotEmpty()) Text(ov, Modifier.padding(top = 14.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
        if (loading) Text(stringResource(R.string.info_loading), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        info?.let { o -> InfoRows(o, movie, id) }
    }
    zoom?.let { PosterViewer(it) { zoom = null } }
}

private fun fmtIsoDate(iso: String): String = try {
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(iso)!!)
} catch (_: Exception) { iso }

@Composable
private fun InfoRows(o: JSONObject, movie: Boolean, id: Long) {
    @Composable fun row(label: Int, v: String) {
        if (v.isBlank()) return
        Text(stringResource(label), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(v, style = MaterialTheme.typography.bodyMedium)
    }
    val orig = o.optString("original")
    if (orig.isNotEmpty() && !orig.equals(o.optString("title"), true)) row(R.string.info_original, orig)
    if (movie) row(R.string.info_release, fmtIsoDate(o.optString("date")))
    else {
        val a = fmtIsoDate(o.optString("date")); val b = fmtIsoDate(o.optString("last"))
        val ended = o.optString("status") == "Ended" || o.optString("status") == "Canceled"
        row(R.string.info_aired, if (a.isEmpty()) "" else a + " – " + if (ended && b.isNotEmpty()) b else stringResource(R.string.info_present))
        if (o.optInt("seasons") > 0) row(R.string.info_content, S.p(R.plurals.seasons_n, o.optInt("seasons")) + " · " + S.p(R.plurals.episodes_n, o.optInt("episodes")))
    }
    if (o.optInt("runtime") > 0) row(R.string.info_runtime, stringResource(R.string.info_runtime_v, o.optInt("runtime")))
    row(R.string.info_genres, o.optString("genres"))
    if (o.optInt("votes") > 0) row(R.string.info_rating, stringResource(R.string.info_rating_v, String.format(Locale.getDefault(), "%.1f", o.optDouble("vote")), o.optInt("votes").toString()))
    if (movie) row(R.string.info_director, o.optString("director")) else row(R.string.info_created, o.optString("created"))
    row(R.string.info_cast, o.optString("cast"))
    row(if (movie) R.string.info_studio else R.string.info_network, o.optString("network"))
    row(R.string.info_status, o.optString("status"))
    o.optString("lang").takeIf { it.isNotEmpty() }?.let { row(R.string.info_lang, Locale(it).displayLanguage) }
    row(R.string.tmdb_id, id.toString())
}

/** Never-cancelled scope for short one-shot operations started from dialogs. */
val AppScope = kotlinx.coroutines.MainScope()

/** Small modal spinner while a dialog's operation runs. */
@Composable
fun FullDialogProgress() {
    androidx.compose.ui.window.Dialog({}) {
        androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
        }
    }
}

// ================================================================ undo

object Undo {
    fun pairs(e: JSONObject?): JSONArray {
        val out = JSONArray()
        val it = e?.optJSONArray("items") ?: return out
        for (i in 0 until it.length()) {
            val o = it.optJSONObject(i) ?: continue
            if (!o.optBoolean("ok")) continue
            val f = o.optString("from"); val t = o.optString("to")
            if (f.isEmpty() || t.isEmpty() || f == t) continue
            out.put(JSONObject().put("from", f).put("to", t))
        }
        return out
    }

    fun can(e: JSONObject?): Boolean = e != null && !e.optBoolean("reverted") && e.optString("action").let { it == "move" || it == "rename" } && pairs(e).length() > 0
}

/** Confirms and undoes a history entry (everything goes back to its name and folder). */
@Composable
fun UndoDialog(entry: JSONObject, onDismiss: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = LocalApp.current
    var result by remember { mutableStateOf<Pair<String, String>?>(null) }
    var asked by remember { mutableStateOf(true) }
    val p = remember { Undo.pairs(entry) }
    val haptics = rememberHaptics()
    var running by remember { mutableStateOf(false) }
    if (asked) {
        var msg = stringResource(R.string.undo_msg, S.p(R.plurals.files_n, p.length()))
        if (entry.has("cleaned")) msg += "\n\n" + stringResource(R.string.undo_msg_clean)
        GlassDialog({ if (!running) onDismiss() }, stringResource(R.string.undo_title), R.drawable.ic_backup, listOf(
            DlgBtn(stringResource(R.string.cancel), enabled = !running) { onDismiss() },
            DlgBtn(stringResource(R.string.undo), 1, enabled = !running) {
                running = true
                scope.launch {
                    try {
                        val a = Api.revert(p)
                        var ok = 0
                        val errs = StringBuilder()
                        for (i in 0 until a.length()) {
                            val o = a.optJSONObject(i) ?: continue
                            if (o.optBoolean("ok")) ok++ else errs.append(nameOf(o.optString("to"))).append(": ").append(Api.explain(o.optString("error"))).append('\n')
                        }
                        if (ok > 0) {
                            val parts = entry.optJSONArray("parts")
                            if (parts != null) for (i in 0 until parts.length()) History.markReverted(parts.optLong(i)) else History.markReverted(entry.optLong("date"))
                            entry.put("reverted", true)
                        }
                        app.filesChanged()
                        asked = false
                        if (ok == p.length()) { haptics.confirm(); toast(ctx, ctx.getString(R.string.undo_done)); onDismiss(); onDone() }
                        else { haptics.reject(); result = ctx.getString(R.string.undo_err) to ctx.getString(R.string.undo_partial, ok, p.length(), errs.toString().trim()) }
                    } catch (e: Exception) { haptics.reject(); asked = false; result = ctx.getString(R.string.undo_err) to (e.message ?: "") }
                    running = false
                }
            },
        ), dismissable = !running) {
            DialogText(msg)
            if (running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
        }
    }
    result?.let { (t, m) -> MessageDialog(t, m, onDismiss = { result = null; onDismiss(); onDone() }) }
}

@Composable
fun FmtDate(ms: Long): String = remember(ms) { SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()).format(java.util.Date(ms)) }
fun fmtDate(ms: Long): String = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()).format(java.util.Date(ms))
