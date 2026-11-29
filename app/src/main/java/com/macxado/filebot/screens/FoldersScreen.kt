package com.macxado.filebot.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.draw.clip
import com.macxado.filebot.ui.ActionSheet
import com.macxado.filebot.ui.ChoiceChips
import com.macxado.filebot.ui.LocalTopPad
import com.macxado.filebot.ui.SheetAction
import com.macxado.filebot.ui.ToggleRow
import com.macxado.filebot.ui.appear
import com.macxado.filebot.ui.bounceClick
import com.macxado.filebot.ui.freshFor
import com.macxado.filebot.ui.glass
import com.macxado.filebot.ui.rememberHaptics
import com.macxado.filebot.R
import com.macxado.filebot.model.humanSize
import com.macxado.filebot.model.nameOf
import com.macxado.filebot.model.parentOf
import com.macxado.filebot.net.Api
import com.macxado.filebot.net.History
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.ui.Badge
import com.macxado.filebot.ui.GradientTile
import com.macxado.filebot.ui.EmptyState
import com.macxado.filebot.ui.FolderPickerDialog
import com.macxado.filebot.ui.LocalApp
import com.macxado.filebot.ui.LocalBottomPad
import com.macxado.filebot.ui.LocalNav
import com.macxado.filebot.ui.LocalSwipeLock
import com.macxado.filebot.ui.ListRow
import com.macxado.filebot.ui.MessageDialog
import com.macxado.filebot.ui.NameDialog
import com.macxado.filebot.ui.Route
import com.macxado.filebot.ui.S
import com.macxado.filebot.ui.ScreenScaffold
import com.macxado.filebot.ui.SearchField
import com.macxado.filebot.ui.TextFieldDialog
import com.macxado.filebot.ui.TypePickerDialog
import com.macxado.filebot.ui.fmtDate
import com.macxado.filebot.ui.icon
import com.macxado.filebot.ui.toast
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.Collator
import java.util.Locale

/** A folder or file on the server. */
data class Entry(val path: String, val dir: Boolean, val size: Long = 0, val mtime: Long = 0, val video: Boolean = true)

/** Folders tab: remote file manager inside the configured root. */
class FoldersRoute : Route() {
    var path by mutableStateOf(Prefs.startDir())
    var haptics: com.macxado.filebot.ui.Haptics? = null
    private val cache = mutableStateMapOf<String, List<Entry>>()
    var loading by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var filter by mutableStateOf("")
    val selected = mutableStateListOf<String>()
    var showAll by mutableStateOf(Prefs.fmShowAll())
    var sort by mutableStateOf(Prefs.fmSort())
    var desc by mutableStateOf(Prefs.fmDesc())
    private var seq = 0

    fun entries(): List<Entry> = cache[path] ?: emptyList()
    /** Preloads a listing (screenshot tests). */
    fun preload(p: String, l: List<Entry>) { path = p; cache[p] = l }

    fun open(p: String) {
        if (!Prefs.inRoot(p)) return
        path = p
        filter = ""
        selected.clear()
        if (cache[p] == null) load()
    }

    fun invalidate() { cache.clear(); if (!Prefs.inRoot(path)) path = Prefs.startDir(); load() }

    /** Sub-folders (FileBot Node /folders) plus files and dates (Groovy listing). */
    fun load(pull: Boolean = false) {
        val p = path
        val s = ++seq
        if (pull) refreshing = true else loading = true
        error = null
        scope.launch {
            try {
                val v = Api.folders(p)
                val a = v as? JSONArray ?: JSONArray()
                val dirs = LinkedHashMap<String, Entry>()
                for (i in 0 until a.length()) {
                    val o = a.opt(i)
                    var sp = (if (o is JSONObject) o.optString("path", null) else o?.toString()) ?: continue
                    sp = sp.trimEnd('/')
                    if (sp.isNotEmpty() && sp != p) dirs[sp] = Entry(sp, true)
                }
                // listing with files and dates (not at the root, like before)
                if (p != Prefs.root()) {
                    try {
                        val l = Api.listAll(p, showAll)
                        for (i in 0 until l.length()) {
                            val f = l.optJSONObject(i) ?: continue
                            val fp = f.optString("path")
                            if (f.optBoolean("dir")) dirs[fp] = (dirs[fp] ?: Entry(fp, true)).copy(mtime = f.optLong("mtime"))
                            else dirs[fp] = Entry(fp, false, f.optLong("size"), f.optLong("mtime"), !f.has("video") || f.optBoolean("video"))
                        }
                    } catch (_: Exception) { }
                }
                if (s == seq) cache[p] = dirs.values.toList()
            } catch (e: Exception) {
                if (s == seq) error = e.message
            } finally {
                if (s == seq) { loading = false; refreshing = false }
            }
        }
    }

    fun sorted(): List<Entry> {
        val all = entries()
        val direct = all.filter { parentOf(it.path) == path }
        val list = if (direct.isEmpty() && all.isNotEmpty()) all else direct
        val col = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
        val d = if (desc) -1 else 1
        val f = filter.lowercase(Locale.ROOT)
        return list.filter { f.isEmpty() || nameOf(it.path).lowercase(Locale.ROOT).contains(f) }.sortedWith { a, b ->
            if (a.dir != b.dir) return@sortedWith if (a.dir) -1 else 1
            var r = when (sort) { "date" -> -a.mtime.compareTo(b.mtime); "size" -> if (!a.dir) -a.size.compareTo(b.size) else 0; else -> 0 }
            if (r == 0) r = col.compare(nameOf(a.path), nameOf(b.path))
            r * d
        }
    }

    // dialogs
    var dlgType by mutableStateOf<List<String>?>(null)
    var dlgName by mutableStateOf<Entry?>(null)
    var dlgDelete by mutableStateOf(false)
    var dlgTransfer by mutableStateOf<Boolean?>(null) // copy?
    var dlgNewFolder by mutableStateOf(false)
    var dlgInfo by mutableStateOf<Pair<String, String>?>(null)
    var dlgMsg by mutableStateOf<Pair<String, String>?>(null)

    @Composable override fun Content() = FoldersScreen(this)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoldersScreen(m: FoldersRoute) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val ctx = LocalContext.current
    val swipeLock = LocalSwipeLock.current
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { if (m.entries().isEmpty()) m.load() }
    LaunchedEffect(app.filesVersion) { if (app.filesVersion > 0) m.invalidate() }
    LaunchedEffect(m.selected.size) { swipeLock.value = m.selected.isNotEmpty() }
    LaunchedEffect(m.path) { listState.scrollToItem(0) }

    m.haptics = rememberHaptics()
    val selecting = m.selected.isNotEmpty()
    BackHandler(enabled = selecting || m.path != Prefs.root() && m.path != Prefs.startDir()) {
        if (selecting) m.selected.clear() else m.open(parentOf(m.path))
    }
    val list = m.sorted()
    val byPath = list.associateBy { it.path }

    fun startRename(paths: List<String>) { m.dlgType = paths }

    ScreenScaffold(
        title = if (selecting) stringResource(R.string.selected_n, m.selected.size) else stringResource(R.string.tab_folders),
        actions = { if (selecting) SelectionActions(m, list) else BrowseActions(m, list) },
        floating = {
            val bottom = LocalBottomPad.current
            AnimatedVisibility(selecting, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 8.dp),
                enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                    if (m.selected.size == 1) GlassPill(R.drawable.ic_edit, stringResource(R.string.edit_name), false) { m.dlgName = byPath[m.selected[0]] ?: Entry(m.selected[0], true) }
                    val renamable = m.selected.filter { p -> byPath[p]?.let { it.dir || it.video } ?: true }
                    if (renamable.isNotEmpty()) GlassPill(R.drawable.ic_auto, if (renamable.size > 1) stringResource(R.string.fab_rename_n, renamable.size) else stringResource(R.string.fab_rename), true) {
                        startRename(renamable)
                    }
                }
            }
        },
    ) {
        val topPad = LocalTopPad.current
        val pull = rememberPullToRefreshState()
        val fresh = freshFor(m.path)
        PullToRefreshBox(m.refreshing, { m.load(pull = true) }, Modifier.fillMaxSize(), state = pull,
            indicator = { PullToRefreshDefaults.Indicator(pull, m.refreshing, Modifier.align(Alignment.TopCenter).padding(top = topPad)) }) {
            LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(top = topPad, bottom = LocalBottomPad.current + if (selecting) 88.dp else 16.dp)) {
                // header scrolls away with the list: search, path, hint
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        SearchField(m.filter, { m.filter = it }, stringResource(R.string.folders_search_hint))
                        Crumbs(m.path) { m.open(it) }
                    }
                }
                when {
                    m.error != null && list.isEmpty() -> item {
                        EmptyState(R.drawable.ic_close, stringResource(R.string.list_error), m.error, stringResource(R.string.retry)) { m.load() }
                    }
                    list.isEmpty() && m.loading -> item { Box(Modifier.fillMaxWidth().padding(48.dp)) }
                    list.isEmpty() && m.filter.isNotEmpty() -> item { EmptyState(R.drawable.ic_search, stringResource(R.string.no_match_title), stringResource(R.string.no_match_msg, m.filter)) }
                    list.isEmpty() -> item {
                        EmptyState(R.drawable.ic_folder, stringResource(R.string.empty_folder_title), stringResource(R.string.empty_folder_msg) + "\n" + nameOf(m.path),
                            if (m.path == Prefs.root()) null else stringResource(R.string.rename_this_folder)) { startRename(listOf(m.path)) }
                    }
                    else -> itemsIndexed(list, key = { _, it -> it.path }) { idx, e ->
                        val sel = e.path in m.selected
                        ListRow(
                            nameOf(e.path),
                            Modifier.animateItem().appear(idx, fresh),
                            sub = if (!e.dir) humanSize(e.size) + (if (e.mtime > 0) " · " + fmtDate(e.mtime) else "") else if (e.mtime > 0) fmtDate(e.mtime) else null,
                            selected = sel,
                            leading = {
                                androidx.compose.animation.Crossfade(sel, label = "sel") { on ->
                                    when {
                                        on -> GradientTile(R.drawable.ic_check, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
                                        e.dir -> GradientTile(R.drawable.ic_folder, androidx.compose.ui.graphics.Color(0xFFF7B548), androidx.compose.ui.graphics.Color(0xFFE8873A))
                                        e.video -> GradientTile(R.drawable.ic_movie, androidx.compose.ui.graphics.Color(0xFF8C7CF5), androidx.compose.ui.graphics.Color(0xFFD45CB4))
                                        else -> GradientTile(R.drawable.ic_file, androidx.compose.ui.graphics.Color(0xFF9AA0AA), androidx.compose.ui.graphics.Color(0xFF6E737C))
                                    }
                                }
                            },
                            trailing = if (e.dir && !selecting) ({ Icon(icon(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }) else null,
                            onLongClick = { if (sel) m.selected.remove(e.path) else m.selected.add(e.path) },
                            onClick = {
                                when {
                                    selecting -> if (sel) m.selected.remove(e.path) else m.selected.add(e.path)
                                    e.dir -> m.open(e.path)
                                    else -> m.selected.add(e.path)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
    FolderDialogs(m)
}

@Composable
private fun Crumbs(path: String, onOpen: (String) -> Unit) {
    val root = Prefs.root()
    val parts = mutableListOf(root to (if (root == "/") "/" else nameOf(root)))
    if (path != root) {
        var acc = if (root == "/") "" else root
        for (p in (if (root == "/") path.substring(1) else path.substring(root.length + 1)).split("/")) { acc += "/$p"; parts += acc to p }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(path) { scroll.animateScrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, (target, label) ->
            if (i > 0) Icon(icon(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
            TextButton({ onOpen(target) }) {
                Text(label, color = if (i == parts.size - 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun BrowseActions(m: FoldersRoute, list: List<Entry>) {
    var sheet by androidx.compose.runtime.remember { mutableStateOf(false) }
    IconButton({ m.dlgNewFolder = true }) { Icon(icon(R.drawable.ic_new_folder), stringResource(R.string.fm_new_folder)) }
    IconButton({ sheet = true }) { Icon(icon(R.drawable.ic_more), stringResource(R.string.fm_more)) }
    if (sheet) ActionSheet(nameOf(m.path), listOf(
        SheetAction(R.drawable.ic_visibility, stringResource(if (m.showAll) R.string.fm_show_videos else R.string.fm_show_all)) {
            m.showAll = !m.showAll; Prefs.putBool("fmShowAll", m.showAll); m.invalidate()
        },
        SheetAction(R.drawable.ic_download, stringResource(R.string.fm_go_downloads)) { m.open(Prefs.startDir()) },
        SheetAction(R.drawable.ic_select_all, stringResource(R.string.fm_select_all)) { m.selected.clear(); m.selected.addAll(list.map { it.path }) },
        SheetAction(R.drawable.ic_info, stringResource(R.string.fm_info)) { showInfo(m, listOf(m.path)) },
        SheetAction(R.drawable.ic_new_folder, stringResource(R.string.fm_new_folder)) { m.dlgNewFolder = true },
        SheetAction(R.drawable.ic_refresh, stringResource(R.string.refresh)) { m.invalidate() },
    ), { sheet = false }) {
        Text(stringResource(R.string.sort_by), Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        ChoiceChips(listOf("name" to stringResource(R.string.fm_sort_name), "date" to stringResource(R.string.fm_sort_date), "size" to stringResource(R.string.fm_sort_size)), m.sort) {
            m.sort = it; Prefs.put("fmSort", it)
        }
        ToggleRow(stringResource(R.string.fm_sort_desc), null, m.desc) { m.desc = it; Prefs.putBool("fmDesc", it) }
    }
}

@Composable
private fun SelectionActions(m: FoldersRoute, list: List<Entry>) {
    var sheet by androidx.compose.runtime.remember { mutableStateOf(false) }
    IconButton({ m.dlgDelete = true }) { Icon(icon(R.drawable.ic_delete), stringResource(R.string.fm_delete)) }
    IconButton({ m.dlgTransfer = false }) { Icon(icon(R.drawable.ic_move), stringResource(R.string.fm_move)) }
    IconButton({ sheet = true }) { Icon(icon(R.drawable.ic_more), stringResource(R.string.fm_more)) }
    IconButton({ m.selected.clear() }) { Icon(icon(R.drawable.ic_close), stringResource(R.string.cancel)) }
    if (sheet) ActionSheet(stringResource(R.string.selected_n, m.selected.size), listOf(
        SheetAction(R.drawable.ic_move, stringResource(R.string.fm_move)) { m.dlgTransfer = false },
        SheetAction(R.drawable.ic_copy, stringResource(R.string.fm_copy)) { m.dlgTransfer = true },
        SheetAction(R.drawable.ic_info, stringResource(R.string.fm_info)) { showInfo(m, m.selected.toList()) },
        SheetAction(R.drawable.ic_select_all, stringResource(R.string.fm_select_all)) { m.selected.clear(); m.selected.addAll(list.map { it.path }) },
        SheetAction(R.drawable.ic_close, stringResource(R.string.cancel)) { m.selected.clear() },
        SheetAction(R.drawable.ic_delete, stringResource(R.string.fm_delete), danger = true) { m.dlgDelete = true },
    ), { sheet = false })
}

/** Floating glass pill button (primary = filled accent). */
@Composable
private fun GlassPill(iconId: Int, text: String, primary: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    Row(Modifier.then(if (primary) Modifier.clip(shape).background(cs.primary) else Modifier.glass(shape, strong = true)).bounceClick(onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon(iconId), null, Modifier.size(20.dp), tint = if (primary) cs.onPrimary else cs.onSurface)
        Text(text, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = if (primary) cs.onPrimary else cs.onSurface)
    }
}

private fun countLabel(m: FoldersRoute, l: List<String>): String {
    val dirs = m.entries().filter { it.dir }.map { it.path }.toSet()
    val f = l.count { it !in dirs }
    val d = l.size - f
    return when { f == 0 -> S.p(R.plurals.folders_n, d); d == 0 -> S.p(R.plurals.files_n, f); else -> S.p(R.plurals.items_n, l.size) }
}

private fun names(l: List<String>) = l.take(6).joinToString("\n") { "• " + nameOf(it) } + if (l.size > 6) "\n…" else ""

/** Common result: count ok/errors, refresh and summarize. */
private fun report(m: FoldersRoute, a: JSONArray, key: String, total: Int, doneRes: Int, refresh: () -> Unit) {
    var ok = 0
    val errs = StringBuilder()
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i) ?: continue
        if (o.optBoolean("ok")) ok++ else errs.append(nameOf(o.optString(key))).append(": ").append(Api.explain(o.optString("error"))).append('\n')
    }
    m.selected.clear()
    refresh()
    if (ok == total) m.haptics?.confirm() else m.haptics?.reject()
    if (ok == total) m.dlgMsg = "" to S.t(doneRes, S.p(R.plurals.items_n, ok))
    else m.dlgMsg = S.t(R.string.fm_err_title) to S.t(R.string.fm_partial, ok, total, errs.toString().trim())
}

private fun showInfo(m: FoldersRoute, l: List<String>) {
    if (l.isEmpty()) return
    m.scope.launch {
        try {
            val a = Api.info(l)
            var size = 0L; var mtime = 0L; var files = 0; var dirs = 0; var partial = false
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                if (o.has("error")) continue
                size += o.optLong("size"); files += o.optInt("files"); dirs += o.optInt("dirs")
                mtime = maxOf(mtime, o.optLong("mtime")); partial = partial || o.optBoolean("partial")
            }
            val sb = StringBuilder()
            sb.append(S.t(R.string.fm_info_size)).append('\n').append(humanSize(size)).append(if (partial) "+" else "").append("\n\n")
            sb.append(S.t(R.string.fm_info_content)).append('\n').append(S.t(R.string.fm_info_n, S.p(R.plurals.files_n, files), S.p(R.plurals.folders_n, dirs))).append("\n\n")
            if (l.size == 1 && mtime > 0) sb.append(S.t(R.string.fm_info_modified)).append('\n').append(fmtDate(mtime)).append("\n\n")
            sb.append(S.t(R.string.fm_info_path)).append('\n').append(if (l.size == 1) l[0] else parentOf(l[0]))
            m.dlgInfo = (if (l.size == 1) nameOf(l[0]) else countLabel(m, l)) to sb.toString()
        } catch (e: Exception) { m.dlgMsg = S.t(R.string.fm_err_title) to (e.message ?: "") }
    }
}

@Composable
private fun FolderDialogs(m: FoldersRoute) {
    val nav = LocalNav.current
    val app = LocalApp.current
    val ctx = LocalContext.current
    m.dlgType?.let { paths ->
        TypePickerDialog({ m.dlgType = null }) { movie ->
            val files = paths.filter { p -> m.entries().firstOrNull { it.path == p }?.dir == false }.toSet()
            m.selected.clear()
            nav.push(ReviewRoute(paths, files, movie = movie))
        }
    }
    m.dlgName?.let { e -> NameDialog(e.path, e.dir, { m.dlgName = null }) { m.selected.clear(); app.filesChanged() } }
    if (m.dlgDelete) {
        val l = m.selected.toList()
        MessageDialog(stringResource(R.string.fm_delete_title, countLabel(m, l)), stringResource(R.string.fm_delete_msg, names(l)), { m.dlgDelete = false },
            confirm = stringResource(R.string.fm_delete), dismiss = stringResource(R.string.cancel), iconId = R.drawable.ic_delete, danger = true, onConfirm = {
                m.scope.launch {
                    try { report(m, Api.delete(l), "path", l.size, R.string.fm_deleted) { app.filesChanged() } }
                    catch (e: Exception) { m.dlgMsg = S.t(R.string.fm_err_title) to (e.message ?: "") }
                }
            })
    }
    m.dlgTransfer?.let { copy ->
        val l = m.selected.toList()
        FolderPickerDialog(m.path, onDismiss = { m.dlgTransfer = null }) { dest ->
            if (dest == m.path) return@FolderPickerDialog
            if (copy) toast(ctx, ctx.getString(R.string.fm_copy_wait))
            m.scope.launch {
                try {
                    val a = Api.transfer(l, dest, copy)
                    if (!copy) {
                        val items = JSONArray()
                        var ok = 0
                        for (i in 0 until a.length()) {
                            val o = a.optJSONObject(i) ?: continue
                            if (o.optBoolean("ok")) ok++
                            items.put(JSONObject().put("from", o.optString("from")).put("to", o.optString("to")).put("ok", o.optBoolean("ok")).put("error", o.optString("error", "")))
                        }
                        if (ok > 0) History.add(History.entry("move", listOf(nameOf(dest)), items, ok, a.length() - ok))
                    }
                    report(m, a, "from", l.size, if (copy) R.string.fm_copied else R.string.fm_moved) { app.filesChanged() }
                } catch (e: Exception) { m.dlgMsg = S.t(R.string.fm_err_title) to (e.message ?: "") }
            }
        }
    }
    if (m.dlgNewFolder) {
        TextFieldDialog(stringResource(R.string.fm_new_folder), stringResource(R.string.fm_folder_name), "", stringResource(R.string.fm_create), { m.dlgNewFolder = false }) { n ->
            m.dlgNewFolder = false
            m.scope.launch {
                try {
                    val o = Api.mkdir(m.path, n)
                    if (o.optBoolean("ok")) { toast(ctx, ctx.getString(R.string.fm_created)); app.filesChanged() }
                    else m.dlgMsg = S.t(R.string.fm_err_title) to Api.explain(o.optString("error"))
                } catch (e: Exception) { m.dlgMsg = S.t(R.string.fm_err_title) to (e.message ?: "") }
            }
        }
    }
    m.dlgInfo?.let { (t, s) -> MessageDialog(t, s, { m.dlgInfo = null }, confirm = stringResource(R.string.close), iconId = R.drawable.ic_info) }
    m.dlgMsg?.let { (t, s) ->
        if (t.isEmpty()) { LaunchedEffect(s) { toast(ctx, s); m.dlgMsg = null } }
        else MessageDialog(t, s, { m.dlgMsg = null })
    }
}
