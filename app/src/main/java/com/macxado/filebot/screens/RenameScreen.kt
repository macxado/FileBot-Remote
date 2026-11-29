package com.macxado.filebot.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.itemsIndexed
import com.macxado.filebot.ui.DlgBtn
import com.macxado.filebot.ui.GlassDialog
import com.macxado.filebot.ui.LocalBottomPad
import com.macxado.filebot.ui.LocalTopPad
import com.macxado.filebot.ui.appear
import com.macxado.filebot.ui.belowTopBar
import com.macxado.filebot.ui.freshFor
import com.macxado.filebot.ui.shadowSoft
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Brush
import com.macxado.filebot.ui.bounceClick
import com.macxado.filebot.R
import com.macxado.filebot.model.Ep
import com.macxado.filebot.model.Eps
import com.macxado.filebot.model.NATURAL
import com.macxado.filebot.model.guessSeason
import com.macxado.filebot.model.guessTitle
import com.macxado.filebot.model.humanSize
import com.macxado.filebot.model.nameOf
import com.macxado.filebot.model.safeName
import com.macxado.filebot.net.Api
import com.macxado.filebot.net.History
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.net.Presets
import com.macxado.filebot.net.Tmdb
import com.macxado.filebot.ui.AppCard
import com.macxado.filebot.ui.BlurBehind
import com.macxado.filebot.ui.BottomAction
import com.macxado.filebot.ui.ChoiceChips
import com.macxado.filebot.ui.EmptyState
import com.macxado.filebot.ui.FolderPickerDialog
import com.macxado.filebot.ui.InfoDialog
import com.macxado.filebot.ui.ListRow
import com.macxado.filebot.ui.LocalApp
import com.macxado.filebot.ui.LocalNav
import com.macxado.filebot.ui.Loading
import com.macxado.filebot.ui.MessageDialog
import com.macxado.filebot.ui.Poster
import com.macxado.filebot.ui.PosterViewer
import com.macxado.filebot.ui.Route
import com.macxado.filebot.ui.S
import com.macxado.filebot.ui.ScreenScaffold
import com.macxado.filebot.ui.SearchDialog
import com.macxado.filebot.ui.SearchField
import com.macxado.filebot.ui.ToggleRow
import com.macxado.filebot.ui.Undo
import com.macxado.filebot.ui.UndoDialog
import com.macxado.filebot.ui.copyText
import com.macxado.filebot.ui.icon
import com.macxado.filebot.ui.listPadding
import com.macxado.filebot.ui.pasteText
import com.macxado.filebot.ui.toast
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private fun JSONObject.nz(k: String): String = if (isNull(k)) "" else optString(k, "")

/** Episode number in a tonal circle. */
@Composable
private fun EpBadge(text: String, on: Boolean = true) {
    Box(Modifier.size(40.dp).background(if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
            color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ==================================================================== Rename tab

/**
 * "Rename" tab: search a TV show or a movie on TMDB.
 * TV shows: like FileBot's Episodes panel (see/copy episodes, or use them to rename a folder in place).
 * Movies: rename a folder or its files with the official title.
 */
class RenameRoute : Route() {
    var query by mutableStateOf("")
    var item by mutableStateOf<JSONObject?>(null)
    var movie by mutableStateOf(false)
    val all = mutableStateListOf<Ep>()
    var season by mutableIntStateOf(1)
    var order by mutableStateOf("Airdate")
    var lang by mutableStateOf(if (S.es()) "es" else "en")
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var dlgSearch by mutableStateOf(false)
    var dlgInfo by mutableStateOf(false)
    var dlgFolder by mutableStateOf(false)
    var zoom by mutableStateOf<String?>(null)
    private var seq = 0

    fun title() = item?.optString("title") ?: ""
    fun year() = item?.nz("year") ?: ""
    fun movieName() = safeName(title()) + year().let { if (it.isEmpty()) "" else " ($it)" }

    fun pick(c: JSONObject, d: String) {
        item = c
        movie = d == "movie"
        all.clear()
        query = ""
        error = null
        if (!movie) load()
    }

    fun load() {
        val id = item?.optLong("id") ?: return
        val s = ++seq
        all.clear()
        error = null
        loading = true
        scope.launch {
            try {
                val a = Eps.parse(Api.episodes(id, order, lang))
                if (s != seq) return@launch
                all.addAll(a)
                val ss = Eps.seasons(a)
                if (season !in ss) season = ss.firstOrNull() ?: 1
            } catch (e: Exception) {
                if (s == seq) error = e.message
            } finally {
                if (s == seq) loading = false
            }
        }
    }

    fun copyAll(ctx: android.content.Context) {
        if (movie) { copyText(ctx, "movie", movieName()); toast(ctx, S.t(R.string.copied_name)); return }
        copyText(ctx, "episodes", Eps.ofSeason(all, season).joinToString("\n") { it.line(title()) })
        toast(ctx, S.t(R.string.list_copied))
    }

    @Composable override fun Content() = RenameScreen(this)
}

@Composable
private fun RenameScreen(m: RenameRoute) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val cur = m.item
    val list = rememberLazyListState()
    // scrolling the episodes folds the header (search, synopsis and options go away; the poster stays, smaller)
    var collapsed by remember { mutableStateOf(false) }
    LaunchedEffect(list, cur) {
        snapshotFlow { Triple(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, list.isScrollInProgress) }.collect { (i, o, moving) ->
            if (!collapsed && (i > 0 || o > 80)) collapsed = true
            else if (collapsed && i == 0 && o < 4 && !moving) collapsed = false
        }
    }
    LaunchedEffect(cur, m.season) { collapsed = false; list.scrollToItem(0) }
    ScreenScaffold(
        title = stringResource(R.string.tab_rename),
        large = cur == null,
        actions = { if (cur != null && (m.movie || m.all.isNotEmpty())) IconButton({ m.copyAll(ctx) }) { Icon(icon(R.drawable.ic_copy), stringResource(R.string.copy)) } },
    ) {
        if (cur == null) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = LocalTopPad.current, bottom = LocalBottomPad.current + 16.dp)) {
                item(key = "search") {
                    SearchField(m.query, { q -> m.query = q }, stringResource(R.string.episodes_search_hint), Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { m.dlgSearch = true }
                }
                item(key = "empty") {
                    EmptyState(R.drawable.ic_edit, stringResource(R.string.episodes_empty_title), stringResource(R.string.episodes_empty_msg) +
                        if (!Tmdb.enabled()) "\n\n" + stringResource(R.string.episodes_need_key) else "", modifier = Modifier.padding(top = 24.dp))
                }
            }
            return@ScreenScaffold
        }
        Column(Modifier.fillMaxSize().belowTopBar()) {
            AnimatedVisibility(!collapsed, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                SearchField(m.query, { q -> m.query = q }, stringResource(R.string.episodes_search_hint), Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { m.dlgSearch = true }
            }
            Header(m, cur, collapsed)
            if (m.movie) {
                ListRow(m.movieName() + ".mkv", Modifier.padding(top = 4.dp), overline = stringResource(R.string.movie_name_preview), sub = stringResource(R.string.tap_to_copy),
                    leading = { com.macxado.filebot.ui.GradientTile(R.drawable.ic_movie, androidx.compose.ui.graphics.Color(0xFF8C7CF5), androidx.compose.ui.graphics.Color(0xFFD45CB4)) }) { m.copyAll(ctx) }
                return@Column
            }
            val ss = Eps.seasons(m.all)
            if (ss.size > 1) SeasonTabs(ss, m.season) { v -> m.season = v }
            when {
                m.loading -> Loading(stringResource(R.string.loading_episodes))
                m.error != null -> EmptyState(R.drawable.ic_close, stringResource(R.string.episodes_err), m.error, stringResource(R.string.retry)) { m.load() }
                else -> {
                    val fresh = freshFor(m.season to m.all.size)
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = 2.dp, bottom = LocalBottomPad.current + 16.dp)) {
                        itemsIndexed(Eps.ofSeason(m.all, m.season), key = { i, e -> "ep${m.season}-$i-${e.episode}" }) { idx, e ->
                            EpisodeRow(e, Modifier.appear(idx, fresh)) { copyText(ctx, "episode", e.line(m.title())); toast(ctx, S.t(R.string.copied)) }
                        }
                    }
                }
            }
        }
    }
    if (m.dlgSearch) SearchDialog(m.query, "multi", false, { m.dlgSearch = false }) { c, d -> m.pick(c, d) }
    if (m.dlgInfo) cur?.let { o -> InfoDialog(o, m.movie) { m.dlgInfo = false } }
    if (m.dlgFolder && cur != null) FolderPickerDialog(Prefs.startDir(), onDismiss = { m.dlgFolder = false }) { path ->
        m.dlgFolder = false
        if (m.movie) nav.push(MovieRenameRoute(path, cur))
        else if (m.all.isNotEmpty()) {
            val first = Eps.ofSeason(m.all, m.season).firstOrNull()?.episode ?: 1
            nav.push(EpisodeAssignRoute.forFolder(path, cur, m.all.toList(), m.season, first, m.order, m.lang))
        }
    }
    m.zoom?.let { z -> PosterViewer(z) { m.zoom = null } }
}

/** Settings row inside the header: icon + label on the left, chips on the right. */
@Composable
private fun OptionRow(iconId: Int, label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon(iconId), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, Modifier.padding(start = 10.dp).width(64.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun Hairline() = Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)))

/**
 * Header: backdrop (or ambient light) behind; poster, title, "year · seasons · episodes", synopsis, type and rating;
 * then the order / language options and the "rename a folder" action. Scrolling folds it to poster + title.
 */
@Composable
private fun Header(m: RenameRoute, it: JSONObject, collapsed: Boolean) {
    val poster = it.nz("poster").ifEmpty { null }
    val backdrop = it.nz("backdrop").ifEmpty { null }
    val spec = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.85f, stiffness = 420f)
    val pw by animateDpAsState(if (collapsed) 44.dp else 92.dp, spec, label = "pw")
    AppCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 420f)),
        padding = PaddingValues(if (collapsed) 10.dp else 16.dp), art = poster, backdrop = backdrop) {
        Row(verticalAlignment = if (collapsed) Alignment.CenterVertically else Alignment.Top) {
            Poster(poster, m.movie, pw, pw * 1.5f, Modifier.shadowSoft(), onZoom = { z -> m.zoom = z })
            Column(Modifier.weight(1f).padding(start = 14.dp).clip(RoundedCornerShape(12.dp)).clickable { m.dlgInfo = true }) {
                Text(m.title(), style = if (collapsed) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = if (collapsed) 1 else 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(m.year().ifEmpty { null },
                    if (!m.movie && m.all.isNotEmpty()) S.p(R.plurals.seasons_n, Eps.seasons(m.all).size) else null,
                    if (!m.movie && m.all.isNotEmpty()) S.p(R.plurals.episodes_n, m.all.size) else null).joinToString("  ·  ")
                if (meta.isNotEmpty()) Text(meta, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                val ov = it.nz("overview")
                AnimatedVisibility(!collapsed) {
                    Column {
                        if (ov.isNotEmpty()) Text(ov, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            com.macxado.filebot.ui.TypeChip(m.movie)
                            val r = it.optDouble("rating", 0.0)
                            if (r > 0 && it.optInt("votes", 0) > 0) com.macxado.filebot.ui.RatingRow(r, Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
        }
        AnimatedVisibility(!collapsed) {
            Column {
                if (!m.movie) {
                    Hairline()
                    OptionRow(R.drawable.ic_sort, stringResource(R.string.order_short)) {
                        ChoiceChips(listOf("Airdate" to stringResource(R.string.order_airdate), "DVD" to stringResource(R.string.order_dvd), "Absolute" to stringResource(R.string.order_absolute)),
                            m.order) { v -> m.order = v; m.load() }
                    }
                    OptionRow(R.drawable.ic_language, stringResource(R.string.language)) {
                        ChoiceChips(listOf("es" to stringResource(R.string.lang_es), "en" to stringResource(R.string.lang_en)), m.lang) { v -> m.lang = v; m.load() }
                    }
                }
                if (m.movie || m.all.isNotEmpty()) {
                    val shape = RoundedCornerShape(22.dp)
                    Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        .border(com.macxado.filebot.ui.glassEdge(), shape).bounceClick { m.dlgFolder = true }.padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon(R.drawable.ic_folder), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(if (m.movie) R.string.use_movie_in_folder else R.string.use_in_folder), Modifier.weight(1f).padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyLarge)
                        Icon(icon(R.drawable.ic_chevron), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Season tabs: selected one is a filled pill with a light rim, the rest plain text. */
@Composable
private fun SeasonTabs(seasons: List<Int>, current: Int, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(vertical = 6.dp)) {
        items(seasons) { s ->
            val on = s == current
            val shape = RoundedCornerShape(20.dp)
            Text(Eps.seasonLabel(s), Modifier.clip(shape)
                .then(if (on) Modifier.background(Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.38f), cs.primary.copy(alpha = 0.22f)))).border(1.dp, cs.primary.copy(alpha = 0.55f), shape) else Modifier)
                .bounceClick { onPick(s) }.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = if (on) cs.onSurface else cs.onSurfaceVariant)
        }
    }
}

/** Episode row: number tile, code, title and air date with a calendar icon; hairline between rows. */
@Composable
private fun EpisodeRow(e: Ep, modifier: Modifier, onCopy: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = onCopy, onClick = onCopy).padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(cs.onSurface.copy(alpha = 0.07f), RoundedCornerShape(12.dp)).border(com.macxado.filebot.ui.glassEdge(), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center) { Text(e.episode.toString(), style = MaterialTheme.typography.titleSmall) }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(e.code(), style = MaterialTheme.typography.labelSmall, color = cs.primary)
                Text(e.title.ifEmpty { e.code() }, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (e.airdate.isNotEmpty()) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon(R.drawable.ic_calendar), null, Modifier.size(13.dp), tint = cs.onSurfaceVariant)
                    Text(e.airdate, Modifier.padding(start = 5.dp), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            Icon(icon(R.drawable.ic_copy), null, Modifier.size(18.dp), tint = cs.onSurfaceVariant.copy(alpha = 0.6f))
        }
        Box(Modifier.padding(start = 58.dp).fillMaxWidth().height(1.dp).background(cs.onSurface.copy(alpha = 0.06f)))
    }
}

// ==================================================================== assign episodes

/**
 * Assign episodes to files (for names TMDB does not recognise): source files are renamed in place to
 * "Show - S03E05 - Title.ext". From Review it re-analyzes with the chosen show; from the Rename tab (or a pasted
 * list) it renames the folder locally and then offers to review and move.
 */
class EpisodeAssignRoute private constructor(
    private val review: ReviewRoute?, private val group: Group?, val input: String, val isFile: Boolean,
) : Route() {
    val fromReview = review != null
    var epOrder: String? = null
    var epLang: String? = null
    var pasted by mutableStateOf(false)
    var lastEntry by mutableStateOf<JSONObject?>(null)
    var seriesId by mutableStateOf<String?>(null)
    var seriesTitle by mutableStateOf<String?>(null)
    var seriesYear by mutableStateOf<String?>(null)
    var seriesPoster by mutableStateOf<String?>(null)
    var seriesBackdrop by mutableStateOf<String?>(null)
    val all = mutableStateListOf<Ep>()
    val files = mutableStateListOf<String>()
    val assigned = mutableStateMapOf<String, Ep>()
    var season by mutableIntStateOf(1)
    var start by mutableIntStateOf(1)
    var busy by mutableStateOf(false)
    var loadingEps by mutableStateOf(false)
    var loadingFiles by mutableStateOf(false)
    var epsError by mutableStateOf<String?>(null)
    var filesError by mutableStateOf<String?>(null)
    var dlgSearch by mutableStateOf(false)
    var dlgPick by mutableStateOf<String?>(null)
    var dlgMsg by mutableStateOf<Pair<String, String>?>(null)
    var dlgDone by mutableStateOf<Pair<Int, Int>?>(null)
    var dlgUndo by mutableStateOf(false)
    var zoom by mutableStateOf<String?>(null)
    private var started = false

    companion object {
        fun forReview(r: ReviewRoute, g: Group) = EpisodeAssignRoute(r, g, g.input, g.file).apply {
            if (!g.movie && g.showId != null) { seriesId = g.showId; seriesTitle = g.title; seriesYear = g.year; seriesPoster = g.poster; seriesBackdrop = g.backdrop }
            guessSeason(g.input).takeIf { it > 0 }?.let { season = it }
        }

        fun forFolder(folder: String, series: JSONObject, eps: List<Ep>, season: Int, start: Int, order: String, lang: String) =
            EpisodeAssignRoute(null, null, folder, false).apply {
                seriesId = series.optLong("id").toString()
                seriesTitle = series.optString("title")
                seriesYear = series.nz("year").ifEmpty { null }
                seriesPoster = series.nz("poster").ifEmpty { null }
                seriesBackdrop = series.nz("backdrop").ifEmpty { null }
                all.addAll(eps)
                this.season = season
                this.start = start
                epOrder = order
                epLang = lang
            }
    }

    fun start() {
        if (started) return
        started = true
        loadFiles()
        when {
            all.isNotEmpty() -> Unit
            seriesId != null -> loadEpisodes()
            else -> dlgSearch = true
        }
    }

    fun chooseSeries(c: JSONObject) {
        seriesId = c.optLong("id").toString()
        seriesTitle = c.optString("title")
        seriesYear = c.nz("year").ifEmpty { null }
        seriesPoster = c.nz("poster").ifEmpty { null }
        seriesBackdrop = c.nz("backdrop").ifEmpty { null }
        pasted = false
        loadEpisodes()
    }

    fun loadEpisodes() {
        val id = seriesId?.toLongOrNull() ?: return
        val p = Presets.of(false)
        val ord = epOrder ?: p.order.ifEmpty { "Airdate" }
        val lg = epLang ?: p.lang.ifEmpty { "en" }
        loadingEps = true
        epsError = null
        all.clear()
        scope.launch {
            try {
                all.addAll(Eps.parse(Api.episodes(id, ord, lg)))
                val ss = Eps.seasons(all)
                if (season !in ss && ss.isNotEmpty()) season = if (1 in ss) 1 else ss[0]
                autoAssign(true)
            } catch (e: Exception) {
                epsError = e.message
            } finally { loadingEps = false }
        }
    }

    fun paste(ctx: android.content.Context) {
        val p = Eps.parseList(pasteText(ctx))
        if (p.eps.isEmpty()) { dlgMsg = S.t(R.string.paste_list) to S.t(R.string.paste_empty); return }
        if (p.show != null && (seriesTitle == null || !p.show.equals(seriesTitle, true))) {
            // the list is for another show: its name is used (no TMDB id; Review will search it)
            seriesTitle = p.show; seriesId = null; seriesYear = null; seriesPoster = null; seriesBackdrop = null
        }
        if (seriesTitle == null) seriesTitle = guessTitle(input)
        all.clear()
        all.addAll(p.eps)
        epsError = null
        pasted = true
        season = p.eps[0].season
        start = p.eps[0].episode
        autoAssign(false)
        toast(ctx, S.t(R.string.paste_done, p.eps.size))
    }

    fun loadFiles() {
        files.clear()
        filesError = null
        if (isFile) { files.addAll(group?.paths() ?: listOf(input)); autoAssign(true); return }
        review?.let { r -> group?.let { files.addAll(r.videosOf(it).sortedWith { a, b -> NATURAL.compare(nameOf(a), nameOf(b)) }) } }
        if (files.isNotEmpty()) { autoAssign(true); return }
        loadingFiles = true
        scope.launch {
            try {
                val a = Api.listVideos(input)
                files.addAll((0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("path") }.sortedWith { x, y -> NATURAL.compare(nameOf(x), nameOf(y)) })
                autoAssign(true)
            } catch (e: Exception) { filesError = e.message } finally { loadingFiles = false }
        }
    }

    /** smart = keep the SxxEyy a name already has; otherwise in order from "start" of the chosen season. */
    fun autoAssign(smart: Boolean) {
        if (all.isEmpty()) return
        assigned.clear()
        val eps = sequence()
        var idx = 0
        for (f in files) {
            var hit: Ep? = null
            if (smart) Eps.codeIn(nameOf(f))?.let { (s, e) -> hit = all.firstOrNull { it.season == s && it.episode == e } }
            if (hit == null && idx < eps.size) hit = eps[idx++]
            hit?.let { assigned[f] = it }
        }
    }

    /** Episodes from (season, start) in order; continues into the following seasons (no specials). */
    private fun sequence(): List<Ep> {
        if (pasted) {
            val i = all.indexOfFirst { it.season == season && it.episode >= start }
            return if (i < 0) emptyList() else all.subList(i, all.size).toList()
        }
        val l = mutableListOf<Ep>()
        for (s in Eps.seasons(all)) {
            if (s < season || (s == 0 && season != 0)) continue
            Eps.ofSeason(all, s).forEach { if (s > season || it.episode >= start) l += it }
            if (season == 0) break
        }
        return l
    }

    fun count() = files.count { it in assigned }

    fun applyNames(onReviewDone: () -> Unit) {
        val title = seriesTitle ?: return
        val items = JSONArray()
        for (f in files) {
            val e = assigned[f] ?: continue
            val name = nameOf(f)
            val dot = name.lastIndexOf('.')
            val ext = if (dot > 0) name.substring(dot) else ""
            val nn = safeName(title) + " - " + e.code() + (if (e.title.isEmpty()) "" else " - " + safeName(e.title)) + ext
            if (nn != name) items.put(JSONObject().put("path", f).put("name", nn))
        }
        if (items.length() == 0) { finish(0, 0, onReviewDone); return }
        busy = true
        val total = items.length()
        scope.launch {
            try {
                val a = Api.renameMany(items)
                var ok = 0
                val errs = StringBuilder()
                val hist = JSONArray()
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    hist.put(JSONObject().put("from", o.optString("path")).put("to", o.optString("newPath", o.optString("path"))).put("ok", o.optBoolean("ok")).put("error", o.optString("error", "")))
                    if (o.optBoolean("ok")) {
                        ok++
                        if (group != null && group.file) group.replacePath(o.optString("path"), o.optString("newPath"))
                    } else errs.append(nameOf(o.optString("path"))).append(": ").append(Api.explain(o.optString("error"))).append('\n')
                }
                lastEntry = History.rename(title, hist, ok, total - ok, seriesPoster, false, seriesBackdrop)
                busy = false
                if (ok < total) dlgMsg = S.t(R.string.name_err_title) to S.t(R.string.assign_partial, ok, total, errs.toString())
                finish(ok, total, onReviewDone)
            } catch (e: Exception) {
                busy = false
                dlgMsg = S.t(R.string.name_err_title) to (e.message ?: "")
            }
        }
    }

    private fun finish(ok: Int, total: Int, onReviewDone: () -> Unit) {
        if (review != null && group != null) {
            onReviewDone()
            review.afterAssign(group, seriesId, seriesTitle)
            return
        }
        // folder mode: renamed locally; moving is optional and goes through Review (test + confirm)
        if (total > 0) { assigned.clear(); loadFiles() }
        dlgDone = ok to total
    }

    @Composable override fun Content() = AssignScreen(this)
}

@Composable
private fun AssignScreen(m: EpisodeAssignRoute) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val app = LocalApp.current
    LaunchedEffect(Unit) { m.start() }
    val n = m.count()
    ScreenScaffold(
        stringResource(R.string.assign_episodes), onBack = { nav.pop() },
        floating = { BottomAction(stringResource(R.string.apply_names, n), R.drawable.ic_check, n > 0 && m.seriesTitle != null, m.busy) {
            m.applyNames { app.filesChanged(); toast(ctx, S.t(R.string.assign_done)); nav.pop() }
        } },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = LocalTopPad.current, bottom = 120.dp)) {
            item {
                AppCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), padding = PaddingValues(14.dp), art = m.seriesPoster, backdrop = m.seriesBackdrop) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Poster(m.seriesPoster, false, 56.dp, 84.dp, Modifier.shadowSoft(), onZoom = { m.zoom = it })
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(m.seriesTitle?.let { t -> t + (m.seriesYear?.let { " ($it)" } ?: "") } ?: stringResource(R.string.choose_series),
                                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (m.all.isNotEmpty()) Text((if (m.pasted) stringResource(R.string.pasted_list) + " · " else "") + S.p(R.plurals.episodes_n, m.all.size),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(nameOf(m.input), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        }
                        TextButton({ m.dlgSearch = true }) { Text(stringResource(R.string.change_series)) }
                    }
                }
            }
            item { Controls(m) }
            item {
                Text(stringResource(if (m.fromReview) R.string.assign_help else R.string.assign_local_help), Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                m.loadingFiles -> item { Loading(stringResource(R.string.loading)) }
                m.filesError != null -> item { EmptyState(R.drawable.ic_close, stringResource(R.string.list_error), m.filesError) }
                m.files.isEmpty() -> item { Text(stringResource(R.string.files_none), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium) }
                else -> items(m.files.toList(), key = { it }) { f ->
                    val e = m.assigned[f]
                    ListRow(e?.let { it.title.ifEmpty { it.code() } } ?: nameOf(f), overline = e?.code() ?: stringResource(R.string.unassigned), sub = nameOf(f),
                        leading = { EpBadge(e?.episode?.toString() ?: "–", e != null) }) { if (m.all.isNotEmpty()) m.dlgPick = f }
                }
            }
        }
    }
    if (m.dlgSearch) SearchDialog(m.seriesTitle ?: guessTitle(m.input), "tv", false, { m.dlgSearch = false }) { c, _ -> m.chooseSeries(c) }
    m.dlgPick?.let { f ->
        val eps = if (m.pasted) m.all.toList() else Eps.ofSeason(m.all, m.season)
        GlassDialog({ m.dlgPick = null }, stringResource(R.string.choose_episode), R.drawable.ic_list_num, listOf(
            DlgBtn(stringResource(R.string.remove)) { m.assigned.remove(f); m.dlgPick = null },
            DlgBtn(stringResource(R.string.cancel), 1) { m.dlgPick = null },
        ), scroll = false) {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(eps) { e ->
                    val on = m.assigned[f] == e
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (on) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { m.assigned[f] = e; m.dlgPick = null }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(e.code(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(e.title, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    m.dlgMsg?.let { (t, s) -> MessageDialog(t, s, { m.dlgMsg = null }) }
    m.dlgDone?.let { (ok, total) ->
        MessageDialog(stringResource(R.string.local_done_title), stringResource(R.string.local_done_msg, ok, total), { m.dlgDone = null },
            confirm = stringResource(R.string.review_and_move), onConfirm = { nav.replace(ReviewRoute(listOf(m.input), emptySet(), false, m.seriesId, m.seriesTitle)) },
            dismiss = stringResource(R.string.not_now),
            neutral = if (Undo.can(m.lastEntry)) stringResource(R.string.undo) else null, onNeutral = { m.dlgUndo = true })
    }
    if (m.dlgUndo) m.lastEntry?.let { e -> UndoDialog(e, { m.dlgUndo = false }) { m.assigned.clear(); m.loadFiles() } }
    m.zoom?.let { PosterViewer(it) { m.zoom = null } }
    val haptics = com.macxado.filebot.ui.rememberHaptics()
    LaunchedEffect(m.lastEntry) { m.lastEntry?.let { e -> app.filesChanged(); if (e.optInt("fail") == 0) haptics.confirm() else haptics.reject() } }
}

@Composable
private fun Controls(m: EpisodeAssignRoute) {
    val ctx = LocalContext.current
    AppCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), padding = PaddingValues(14.dp)) {
        when {
            m.loadingEps -> Loading(stringResource(R.string.loading_episodes))
            m.epsError != null -> EmptyState(R.drawable.ic_close, stringResource(R.string.episodes_err), m.epsError, stringResource(R.string.retry)) { m.loadEpisodes() }
            m.all.isNotEmpty() -> {
                val ss = Eps.seasons(m.all)
                ChoiceChips(ss.map { it.toString() to Eps.seasonLabel(it) }, m.season.toString()) { v -> m.season = v.toInt(); m.start = 1; m.autoAssign(false) }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.start_at, m.start), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton({ if (m.start > 1) m.start-- }) { Icon(icon(R.drawable.ic_arrow_down), null) }
                    IconButton({ m.start++ }) { Icon(icon(R.drawable.ic_up), null) }
                }
            }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.all.isNotEmpty()) FilledTonalButton({ m.autoAssign(false) }, Modifier.weight(1f)) {
                Icon(icon(R.drawable.ic_list_num), null, Modifier.size(18.dp)); Text(stringResource(R.string.auto_assign), Modifier.padding(start = 6.dp), maxLines = 1)
            }
            FilledTonalButton({ m.paste(ctx) }, Modifier.weight(1f)) {
                Icon(icon(R.drawable.ic_paste), null, Modifier.size(18.dp)); Text(stringResource(R.string.paste_list), Modifier.padding(start = 6.dp), maxLines = 1)
            }
        }
    }
}

// ==================================================================== rename a movie locally

private const val MIN_REAL = 50L * 1024 * 1024

private fun isSample(path: String, size: Long) = nameOf(path).lowercase(Locale.ROOT).matches(Regex(".*\\bsample\\b.*")) || (size in 1 until MIN_REAL)

/**
 * Rename a movie locally: the chosen files become "Title (Year).ext" (or " CD1", " CD2"…) and, if it is its own
 * folder, the folder too. Then Review & move is offered (test + confirm).
 */
class MovieRenameRoute(var folder: String, val movie: JSONObject) : Route() {
    val ownFolder = folder != Prefs.root() && folder != Prefs.startDir() && folder != "/" && folder !in Api.protectedTrees()
    val files = mutableStateListOf<Pair<String, Long>>()
    val sel = mutableStateListOf<String>()
    var renameFolder by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var lastEntry by mutableStateOf<JSONObject?>(null)
    var dlgMsg by mutableStateOf<Pair<String, String>?>(null)
    var dlgDone by mutableStateOf<List<String>?>(null)
    var dlgUndo by mutableStateOf(false)
    var zoom by mutableStateOf<String?>(null)
    private val hist = JSONArray()
    private var started = false

    fun base() = safeName(movie.optString("title")) + movie.nz("year").let { if (it.isEmpty()) "" else " ($it)" }
    fun doFolder() = ownFolder && renameFolder && nameOf(folder) != base()

    fun start() {
        if (started) return
        started = true
        renameFolder = ownFolder && nameOf(folder) != base()
        loadFiles()
    }

    fun loadFiles() {
        loading = true
        error = null
        scope.launch {
            try {
                val a = Api.listVideos(folder)
                val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { it.optString("path") to it.optLong("size") }
                    .sortedWith { x, y -> NATURAL.compare(nameOf(x.first), nameOf(y.first)) }
                files.clear(); files.addAll(l)
                sel.clear()
                // own folder with 1-2 real videos: preselected; in loose downloads the user picks
                val real = l.filter { !isSample(it.first, it.second) }
                if (ownFolder && real.size in 1..2) sel.addAll(real.map { it.first })
            } catch (e: Exception) { error = e.message } finally { loading = false }
        }
    }

    fun chosen() = files.map { it.first }.filter { it in sel }

    fun newName(f: String, ch: List<String>): String {
        val n = nameOf(f)
        val dot = n.lastIndexOf('.')
        return base() + (if (ch.size > 1) " CD" + (ch.indexOf(f) + 1) else "") + if (dot > 0) n.substring(dot) else ""
    }

    fun applyNames() {
        val ch = chosen()
        val items = JSONArray()
        ch.forEach { f -> newName(f, ch).takeIf { it != nameOf(f) }?.let { items.put(JSONObject().put("path", f).put("name", it)) } }
        busy = true
        while (hist.length() > 0) hist.remove(0)
        val renamed = ch.toMutableList()
        scope.launch {
            try {
                var ok = 0
                val total = items.length()
                val errs = StringBuilder()
                if (total > 0) {
                    val a = Api.renameMany(items)
                    for (i in 0 until a.length()) {
                        val o = a.optJSONObject(i) ?: continue
                        hist.put(JSONObject().put("from", o.optString("path")).put("to", o.optString("newPath", o.optString("path"))).put("ok", o.optBoolean("ok")).put("error", o.optString("error", "")))
                        if (o.optBoolean("ok")) { ok++; renamed.indexOf(o.optString("path")).takeIf { it >= 0 }?.let { renamed[it] = o.optString("newPath") } }
                        else errs.append(nameOf(o.optString("path"))).append(": ").append(Api.explain(o.optString("error"))).append('\n')
                    }
                }
                if (ok < total) {
                    record()
                    dlgMsg = S.t(R.string.name_err_title) to S.t(R.string.assign_partial, ok, total, errs.toString())
                    busy = false
                    loadFiles()
                    return@launch
                }
                var out: List<String> = renamed
                if (doFolder()) {
                    val o = Api.renameItem(folder, base())
                    if (!o.optBoolean("ok")) throw Exception(Api.explain(o.optString("error")))
                    val nf = o.optString("path")
                    hist.put(JSONObject().put("from", folder).put("to", nf).put("ok", true))
                    val old = folder
                    out = renamed.map { if (it.startsWith("$old/")) nf + it.substring(old.length) else it }
                    folder = nf
                }
                record()
                busy = false
                loadFiles()
                dlgDone = out
            } catch (e: Exception) {
                busy = false
                record()
                dlgMsg = S.t(R.string.name_err_title) to (e.message ?: "")
            }
        }
    }

    private fun record() {
        val n = hist.length()
        val ok = (0 until n).count { hist.optJSONObject(it).optBoolean("ok") }
        if (n > 0) lastEntry = History.rename(base(), hist, ok, n - ok, movie.nz("poster").ifEmpty { null }, true, movie.nz("backdrop").ifEmpty { null })
    }

    @Composable override fun Content() = MovieRenameScreen(this)
}

@Composable
private fun MovieRenameScreen(m: MovieRenameRoute) {
    val nav = LocalNav.current
    val app = LocalApp.current
    LaunchedEffect(Unit) { m.start() }
    val haptics = com.macxado.filebot.ui.rememberHaptics()
    LaunchedEffect(m.lastEntry) { m.lastEntry?.let { e -> app.filesChanged(); if (e.optInt("fail") == 0) haptics.confirm() else haptics.reject() } }
    val n = m.sel.size
    ScreenScaffold(
        stringResource(R.string.tab_rename), onBack = { nav.pop() },
        floating = {
            BottomAction(if (n == 0 && m.doFolder()) stringResource(R.string.rename_folder_only) else stringResource(R.string.rename_n, n), R.drawable.ic_check,
                n > 0 || m.doFolder(), m.busy) { m.applyNames() }
        },
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = LocalTopPad.current, bottom = 120.dp)) {
            item {
                AppCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), padding = PaddingValues(14.dp), art = m.movie.nz("poster").ifEmpty { null }, backdrop = m.movie.nz("backdrop").ifEmpty { null }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Poster(m.movie.nz("poster").ifEmpty { null }, true, 56.dp, 84.dp, Modifier.shadowSoft(), onZoom = { m.zoom = it })
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(m.base(), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(m.folder, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                        }
                    }
                    if (m.ownFolder) ToggleRow(stringResource(R.string.rename_folder_too), nameOf(m.folder) + "  →  " + m.base(), m.renameFolder, Modifier.padding(top = 8.dp)) { m.renameFolder = it }
                }
            }
            item {
                Text(stringResource(R.string.movie_files_help), Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                m.loading -> item { Loading(stringResource(R.string.loading)) }
                m.error != null -> item { EmptyState(R.drawable.ic_close, stringResource(R.string.list_error), m.error, stringResource(R.string.retry)) { m.loadFiles() } }
                m.files.isEmpty() -> item { Text(stringResource(R.string.files_none), Modifier.padding(24.dp)) }
                else -> {
                    val ch = m.chosen()
                    items(m.files.toList(), key = { it.first }) { (f, size) ->
                        val on = f in m.sel
                        val toggle = { if (!m.busy) { if (on) m.sel.remove(f) else m.sel.add(f) } }
                        val rel = if (f.startsWith(m.folder + "/")) f.substring(m.folder.length + 1) else nameOf(f)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow).clickable { toggle() }
                            .padding(end = 12.dp, top = 4.dp, bottom = 8.dp)) {
                            Checkbox(on, { toggle() }, enabled = !m.busy)
                            Column(Modifier.weight(1f).padding(top = 10.dp)) {
                                if (on) {
                                    Text(m.newName(f, ch), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(rel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)
                                } else Text(rel, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.MiddleEllipsis)
                                Text(humanSize(size) + if (isSample(f, size)) " · " + stringResource(R.string.sample_tag) else "",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    m.dlgMsg?.let { (t, s) -> MessageDialog(t, s, { m.dlgMsg = null }) }
    m.dlgDone?.let { renamed ->
        MessageDialog(stringResource(R.string.local_done_title), stringResource(R.string.movie_done_msg), { m.dlgDone = null },
            confirm = stringResource(R.string.review_and_move), onConfirm = {
                val ins = if (m.ownFolder) listOf(m.folder) else renamed
                if (ins.isNotEmpty()) nav.replace(ReviewRoute(ins, if (m.ownFolder) emptySet() else renamed.toSet(), true, m.movie.optLong("id").toString(), m.base()))
            },
            dismiss = stringResource(R.string.not_now),
            neutral = if (Undo.can(m.lastEntry)) stringResource(R.string.undo) else null, onNeutral = { m.dlgUndo = true })
    }
    if (m.dlgUndo) m.lastEntry?.let { e -> UndoDialog(e, { m.dlgUndo = false }) { nav.pop() } }
    m.zoom?.let { PosterViewer(it) { m.zoom = null } }
}
