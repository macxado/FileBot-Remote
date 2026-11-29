package com.macxado.filebot.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import com.macxado.filebot.ui.DialogText
import com.macxado.filebot.ui.DlgBtn
import com.macxado.filebot.ui.GlassDialog
import com.macxado.filebot.ui.appear
import com.macxado.filebot.ui.belowTopBar
import com.macxado.filebot.ui.freshFor
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import com.macxado.filebot.net.Tmdb
import com.macxado.filebot.ui.AmbientArt
import com.macxado.filebot.ui.CardArt
import com.macxado.filebot.ui.Poster
import com.macxado.filebot.ui.bounceClick
import com.macxado.filebot.ui.glassEdge
import com.macxado.filebot.ui.icon
import com.macxado.filebot.ui.shadowSoft
import com.macxado.filebot.R
import com.macxado.filebot.model.nameOf
import com.macxado.filebot.model.parentOf
import com.macxado.filebot.net.History
import com.macxado.filebot.ui.Badge
import com.macxado.filebot.ui.BlurBehind
import com.macxado.filebot.ui.EmptyState
import com.macxado.filebot.ui.ListRow
import com.macxado.filebot.ui.MessageDialog
import com.macxado.filebot.ui.Route
import com.macxado.filebot.ui.S
import com.macxado.filebot.ui.ScreenScaffold
import com.macxado.filebot.ui.Undo
import com.macxado.filebot.ui.UndoDialog
import com.macxado.filebot.ui.fmtDate
import com.macxado.filebot.ui.listPadding
import org.json.JSONObject

/** History of what has been moved / tested / renamed from the app. */
class ActivityRoute : Route() {
    var detail by mutableStateOf<JSONObject?>(null)
    var undo by mutableStateOf<JSONObject?>(null)
    var askClear by mutableStateOf(false)

    @Composable override fun Content() {
        val v = History.version
        val list = remember(v) { History.all() }
        val fresh = freshFor(Unit)
        ScreenScaffold(
            stringResource(R.string.tab_activity),
            actions = { if (list.isNotEmpty()) TextButton({ askClear = true }) { Text(stringResource(R.string.delete)) } },
        ) {
            if (list.isEmpty()) EmptyState(R.drawable.ic_tasks, stringResource(R.string.activity_empty_title), stringResource(R.string.activity_empty_msg), modifier = Modifier.belowTopBar(60.dp))
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
                items(list.size, key = { i -> "" + list[i].optLong("date") + "-" + i }) { i -> Box(Modifier.appear(i, fresh)) { EntryRow(list[i]) { detail = list[i] } } }
            }
        }
        detail?.let { e -> Detail(e) }
        undo?.let { e -> UndoDialog(e, { undo = null }) { } }
        if (askClear) MessageDialog(stringResource(R.string.clear_confirm_title), stringResource(R.string.clear_confirm_msg), { askClear = false },
            confirm = stringResource(R.string.delete), dismiss = stringResource(R.string.cancel), onConfirm = { History.clear() })
    }

    @Composable
    private fun EntryRow(e: JSONObject, onClick: () -> Unit) {
        val action = e.optString("action")
        val test = action == "test"
        val ren = action == "rename"
        val ok = e.optInt("ok")
        val fail = e.optInt("fail")
        var what = when {
            test -> stringResource(R.string.act_test, ok + fail)
            ren -> stringResource(R.string.renamed_result, ok)
            else -> stringResource(R.string.moved_result, ok)
        }
        if (fail > 0) what += " · " + stringResource(R.string.with_errors, fail)
        if (e.optBoolean("reverted")) what += " · " + stringResource(R.string.undone_tag)
        val cs = MaterialTheme.colorScheme
        val poster = e.optString("poster").ifEmpty { null }
        val movie = e.optBoolean("movie", false)
        LaunchedEffect(e.optLong("date")) { findArt(e) }
        val (ic, bg, fg) = when {
            fail > 0 -> Triple(R.drawable.ic_close, cs.error, cs.onError)
            test -> Triple(R.drawable.ic_play, cs.secondary, cs.onSecondary)
            ren -> Triple(R.drawable.ic_edit, cs.tertiary, cs.onTertiary)
            else -> Triple(R.drawable.ic_check, cs.primary, cs.onPrimary)
        }
        val shape = RoundedCornerShape(24.dp)
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clip(shape).background(cs.surfaceContainerLow)
            .border(glassEdge(), shape).bounceClick(onClick = onClick)) {
            if (poster != null || e.has("backdrop")) CardArt(e.optString("backdrop").ifEmpty { null }, poster, Modifier.matchParentSize())
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    if (poster != null) Poster(poster, movie, 50.dp, 75.dp, Modifier.shadowSoft())
                    else Box(Modifier.size(50.dp, 75.dp).background(cs.surfaceContainerHighest, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Icon(icon(if (action == "move" && !e.has("movie")) R.drawable.ic_folder else R.drawable.ic_movie), null, tint = cs.onSurfaceVariant)
                    }
                    Box(Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).size(24.dp).background(bg, CircleShape).border(2.dp, cs.surface, CircleShape),
                        contentAlignment = Alignment.Center) { Icon(icon(ic), null, Modifier.size(14.dp), tint = fg) }
                }
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(fmtDate(e.optLong("date")), style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    Text(titles(e), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(what, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2)
                }
            }
        }
    }

    /** Older entries have no artwork: look it up once on TMDB by "Title (Year)" and store it. */
    private suspend fun findArt(e: JSONObject) {
        if (e.has("poster") || !Tmdb.enabled()) return
        val m = Regex("^(.+?)\\s*\\((\\d{4})\\)$").find(titles(e).split(", ").first().trim())
        if (m == null) { History.setArt(e.optLong("date"), "", null); return }
        val (t, y) = m.destructured
        try {
            val a = Tmdb.search(t, "multi", S.tmdbLang())
            val hit = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.firstOrNull { it.optString("year") == y } ?: a.optJSONObject(0)
            val p = hit?.takeIf { !it.isNull("poster") }?.optString("poster").orEmpty()
            History.setArt(e.optLong("date"), p, hit?.optString("db")?.let { it == "movie" }, hit?.takeIf { !it.isNull("backdrop") }?.optString("backdrop"))
        } catch (_: Exception) { }
    }

    private fun titles(e: JSONObject): String {
        val t = e.optJSONArray("titles")
        return if (t == null || t.length() == 0) S.t(R.string.renamed_generic) else (0 until t.length()).joinToString(", ") { t.optString(it) }
    }

    @Composable
    private fun Detail(e: JSONObject) {
        val items = e.optJSONArray("items")
        val btns = mutableListOf<DlgBtn>()
        if (Undo.can(e)) btns += DlgBtn(stringResource(R.string.undo)) { detail = null; undo = e }
        btns += DlgBtn(stringResource(R.string.close), 1) { detail = null }
        GlassDialog({ detail = null }, titles(e), R.drawable.ic_tasks, btns, art = e.optString("poster").ifEmpty { null }, artMovie = e.optBoolean("movie"), backdrop = e.optString("backdrop").ifEmpty { null }) {
            DialogText(fmtDate(e.optLong("date")), Modifier.padding(bottom = 8.dp))
            if (items != null) for (i in 0 until items.length()) {
                val it = items.optJSONObject(i) ?: continue
                val ok = it.optBoolean("ok")
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Text((if (ok) "✓ " else "✗ ") + nameOf(it.optString("to")), fontWeight = FontWeight.SemiBold,
                        color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
                    Text(parentOf(it.optString("to")), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    Text(stringResource(R.string.from_path, it.optString("from")), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    if (!ok && it.optString("error").isNotEmpty()) Text(it.optString("error"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
