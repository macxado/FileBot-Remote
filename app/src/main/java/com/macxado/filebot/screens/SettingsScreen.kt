package com.macxado.filebot.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.macxado.filebot.ui.DialogText
import com.macxado.filebot.ui.DlgBtn
import com.macxado.filebot.ui.GlassDialog
import com.macxado.filebot.ui.HelpToggle
import com.macxado.filebot.ui.bounceClick
import androidx.compose.ui.graphics.Brush
import com.macxado.filebot.ui.glassEdge
import com.macxado.filebot.ui.liquidEdge
import com.macxado.filebot.R
import com.macxado.filebot.model.Templates
import com.macxado.filebot.model.parentOf
import com.macxado.filebot.net.Api
import com.macxado.filebot.net.Preset
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.net.Presets
import com.macxado.filebot.net.Tmdb
import com.macxado.filebot.ui.AppCard
import com.macxado.filebot.ui.Badge
import com.macxado.filebot.ui.BlurBehind
import com.macxado.filebot.ui.ChoiceChips
import com.macxado.filebot.ui.FolderPickerDialog
import com.macxado.filebot.ui.ListRow
import com.macxado.filebot.ui.LocalApp
import com.macxado.filebot.ui.LocalNav
import com.macxado.filebot.ui.MessageDialog
import com.macxado.filebot.ui.Route
import com.macxado.filebot.ui.S
import com.macxado.filebot.ui.ScreenScaffold
import com.macxado.filebot.ui.SectionTitle
import com.macxado.filebot.ui.ToggleRow
import com.macxado.filebot.ui.copyText
import com.macxado.filebot.ui.icon
import com.macxado.filebot.ui.listPadding
import com.macxado.filebot.ui.readLook
import com.macxado.filebot.ui.theme.LocalLook
import com.macxado.filebot.ui.theme.SEEDS
import com.macxado.filebot.ui.theme.SEED_NAMES
import com.macxado.filebot.ui.theme.seedSwatch
import com.macxado.filebot.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val GITHUB_URL = "https://github.com/macxado/FileBot-Remote"

fun appVersion(c: Context): String = try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "?" } catch (_: Exception) { "?" }

/** Settings sub-page: scrollable column with the standard frame. */
@Composable
private fun SettingsPage(title: String, onBack: (() -> Unit)? = { }, content: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNav.current
    ScreenScaffold(title, onBack = if (onBack != null) ({ nav.pop() }) else null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(listPadding(extra = 24.dp))) { content() }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(horizontal = 24.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun CardNote(text: String) =
    Text(text, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun NavRow(iconId: Int, title: String, sub: String?, onClick: () -> Unit) =
    ListRow(title, sub = sub, titleLines = 1, leading = { Badge(iconId) }, trailing = { Icon(icon(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }, onClick = onClick)

private val CardMod = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)

// ==================================================================== main settings

/** Vivid icon tiles (like iOS settings), one hue per section. */
private val TILE = mapOf(
    "server" to Color(0xFF4F7DF3), "library" to Color(0xFFF29D38), "tmdb" to Color(0xFF14B8C9), "look" to Color(0xFFD45CE6),
    "backup" to Color(0xFF3CB874), "advanced" to Color(0xFF8A8F98), "about" to Color(0xFF7466F0),
)

@Composable
private fun Tile(iconId: Int, color: Color) =
    Box(Modifier.size(36.dp).background(Brush.linearGradient(listOf(color, color.copy(red = color.red * 0.8f, green = color.green * 0.8f, blue = color.blue * 0.85f))),
        RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Icon(icon(iconId), null, Modifier.size(20.dp), tint = Color.White) }

/** Inset grouped list: one rounded glass card, rows separated by hairlines. */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 7.dp).fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)
        .border(glassEdge(), shape), content = content)
}

@Composable
private fun GroupRow(iconId: Int, color: Color, title: String, sub: String? = null, last: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().bounceClick(onClick = onClick).padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(iconId, color)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(icon(R.drawable.ic_chevron), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
    }
    if (!last) Box(Modifier.padding(start = 64.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)))
}

class SettingsRoute : Route() {
    @Composable override fun Content() {
        val nav = LocalNav.current
        val ctx = LocalContext.current
        LocalApp.current.configVersion // recompose after import
        ScreenScaffold(stringResource(R.string.tab_settings)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(listPadding(extra = 24.dp))) {
                // hero: logo with a soft accent glow, name and the server it talks to
                val shape = RoundedCornerShape(30.dp)
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(shape)
                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f), MaterialTheme.colorScheme.surfaceContainerLow)))
                    .border(liquidEdge(0.8f), shape).bounceClick { nav.push(ServerRoute()) }) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(Modifier.size(92.dp).background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), Color.Transparent)), CircleShape))
                            Image(painterResource(R.drawable.logo), null, Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
                        }
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(Prefs.user().ifEmpty { "—" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.padding(top = 6.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).background(if (Prefs.baseUrl().isEmpty()) MaterialTheme.colorScheme.error else Color(0xFF3CB874), CircleShape))
                                Text(Prefs.baseUrl().removePrefix("http://").removePrefix("https://").ifEmpty { stringResource(R.string.set_server_none) },
                                    Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Group {
                    GroupRow(R.drawable.ic_dns, TILE["server"]!!, stringResource(R.string.set_server), Prefs.baseUrl().ifEmpty { stringResource(R.string.set_server_none) }) { nav.push(ServerRoute()) }
                    GroupRow(R.drawable.ic_folder, TILE["library"]!!, stringResource(R.string.set_library), stringResource(R.string.set_library_sub, Prefs.root())) { nav.push(LibraryRoute()) }
                    GroupRow(R.drawable.ic_key, TILE["tmdb"]!!, stringResource(R.string.set_tmdb), stringResource(if (Tmdb.enabled()) R.string.set_tmdb_on else R.string.set_tmdb_off), last = true) { nav.push(TmdbRoute()) }
                }
                Group {
                    GroupRow(R.drawable.ic_palette, TILE["look"]!!, stringResource(R.string.set_appearance)) { nav.push(AppearanceRoute()) }
                    GroupRow(R.drawable.ic_backup, TILE["backup"]!!, stringResource(R.string.set_backup)) { nav.push(BackupRoute()) }
                    GroupRow(R.drawable.ic_build, TILE["advanced"]!!, stringResource(R.string.set_advanced), last = true) { nav.push(AdvancedRoute()) }
                }
                Group {
                    GroupRow(R.drawable.ic_info, TILE["about"]!!, stringResource(R.string.set_about), stringResource(R.string.version, appVersion(ctx)), last = true) { nav.push(AboutRoute()) }
                }
            }
        }
    }
}

// ==================================================================== server + connection test

private class CheckRow(val title: String) {
    var state by mutableIntStateOf(0) // 0 waiting, 1 checking, 2 ok, 3 fail
    var sub by mutableStateOf(S.t(R.string.waiting))
}

/** /status, /auth, /version (+ Groovy probe) with their results. */
private class ConnTest(probe: Boolean) {
    val rows = listOf(CheckRow("/status"), CheckRow("/auth"), CheckRow("/version")) + if (probe) listOf(CheckRow(S.t(R.string.scripts_row))) else emptyList()
    var running by mutableStateOf(false)

    suspend fun run(): Boolean {
        running = true
        check(rows[0], "/status", false)
        val ok = check(rows[1], "/auth", true)
        check(rows[2], "/version", true)
        if (rows.size > 3) {
            val r = rows[3]
            if (!ok) { r.sub = "—" } else {
                r.state = 1; r.sub = S.t(R.string.checking)
                Prefs.putInt("gmode", 0)
                try {
                    val m = Api.probe()
                    r.state = if (m > 0) 2 else 3
                    r.sub = S.t(when (m) { 1 -> R.string.scripts_inline; 2 -> R.string.scripts_fbm; else -> R.string.scripts_none })
                } catch (e: Exception) { r.state = 3; r.sub = e.message ?: "" }
            }
        }
        running = false
        return ok
    }

    private suspend fun check(row: CheckRow, path: String, auth: Boolean): Boolean {
        row.state = 1
        row.sub = S.t(R.string.checking)
        return withContext(Dispatchers.IO) {
            try {
                val r = Api.http("GET", path, null, auth, 10000)
                val ok = r.code < 400
                row.sub = (if (ok) describe(path, r.body) else if (r.code == 401) S.t(R.string.bad_credentials) else "HTTP ${r.code}") + "  ·  ${r.ms} ms"
                row.state = if (ok) 2 else 3
                ok
            } catch (e: Exception) {
                row.sub = e.message ?: e.javaClass.simpleName
                row.state = 3
                false
            }
        }
    }

    private fun describe(path: String, body: String): String = try {
        var o = JSONTokener(body).nextValue()
        if (o is JSONObject && o.has("data")) o = o.opt("data")
        if (o is JSONObject) when (path) {
            "/status" -> S.t(R.string.ok_node, o.optString("node", "?"))
            "/auth" -> S.t(R.string.ok_user, o.optString("user", ""))
            else -> o.toString()
        } else o.toString()
    } catch (_: Exception) { body.trim().let { if (it.length > 120) it.take(120) + "…" else it } }
}

@Composable
private fun ConnResults(t: ConnTest) {
    Column(Modifier.padding(top = 12.dp)) {
        t.rows.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val (ic, bg, fg) = when (r.state) {
                    2 -> Triple(R.drawable.ic_check, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    3 -> Triple(R.drawable.ic_close, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    else -> Triple(R.drawable.ic_refresh, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Badge(ic, bg, fg, 36)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(r.title, style = MaterialTheme.typography.bodyLarge)
                    Text(r.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** URL, user and password fields; save() validates and stores them. */
private class ServerForm {
    var url by mutableStateOf(Prefs.baseUrl())
    var user by mutableStateOf(Prefs.user())
    var pass by mutableStateOf("")
    var saved by mutableStateOf(Prefs.hasPassword())

    /** Returns an error to show, or null. */
    fun save(): String? {
        val u = url.trim()
        if (!u.startsWith("http://") && !u.startsWith("https://")) return S.t(R.string.url_invalid)
        return try {
            Prefs.setConnection(u, user.trim(), pass.ifEmpty { null })
            if (pass.isNotEmpty()) { pass = ""; saved = true }
            null
        } catch (e: RuntimeException) { e.message ?: S.t(R.string.cant_save) }
    }
}

@Composable
private fun ServerFields(f: ServerForm) {
    OutlinedTextField(f.url, { f.url = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.server_url)) },
        placeholder = { Text(stringResource(R.string.server_url_hint)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
    OutlinedTextField(f.user, { f.user = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.server_user)) }, singleLine = true)
    OutlinedTextField(f.pass, { f.pass = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.server_pass)) },
        placeholder = { if (f.saved) Text(stringResource(R.string.pass_saved_hint)) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
}

class ServerRoute : Route() {
    private val form = ServerForm()
    private val test = ConnTest(true)
    private var shown by mutableStateOf(false)

    @Composable override fun Content() {
        val ctx = LocalContext.current
        val app = LocalApp.current
        SettingsPage(stringResource(R.string.set_server)) {
            AppCard(CardMod) {
                ServerFields(form)
                HelpToggle(stringResource(R.string.pass_note) + " " + stringResource(R.string.http_note), Modifier.padding(vertical = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button({ form.save()?.let { toast(ctx, it) } ?: run { toast(ctx, S.t(R.string.saved)); app.filesChanged() } }, Modifier.weight(1f)) {
                        Icon(icon(R.drawable.ic_check), null); Text(stringResource(R.string.save), Modifier.padding(start = 6.dp))
                    }
                    FilledTonalButton({
                        val err = form.save()
                        if (err != null) toast(ctx, err) else { shown = true; app.filesChanged(); scope.launch { test.run() } }
                    }, Modifier.weight(1f), enabled = !test.running) {
                        Icon(icon(R.drawable.ic_refresh), null); Text(stringResource(R.string.test_conn), Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                }
                if (shown) ConnResults(test)
            }
        }
    }
}

// ==================================================================== library

@Composable
private fun PickRow(iconId: Int, title: String, value: String, enabled: Boolean = true, onClick: () -> Unit) =
    ListRow(title, Modifier.alpha(if (enabled) 1f else 0.45f), sub = value, leading = { Badge(iconId) },
        trailing = { TextButton(onClick, enabled = enabled) { Text(stringResource(R.string.choose)) } }, onClick = if (enabled) onClick else null)

class LibraryRoute : Route() {
    private var pick by mutableIntStateOf(0) // 1 root, 2 downloads
    private var tick by mutableIntStateOf(0)

    @Composable override fun Content() {
        val nav = LocalNav.current
        val app = LocalApp.current
        tick
        SettingsPage(stringResource(R.string.set_library)) {
            SectionTitle(stringResource(R.string.root_folder))
            PickRow(R.drawable.ic_folder, stringResource(R.string.root_folder), Prefs.root()) { pick = 1 }
            PickRow(R.drawable.ic_download, stringResource(R.string.downloads_folder), Prefs.startDir()) { pick = 2 }
            HelpToggle(stringResource(R.string.root_help) + " " + stringResource(R.string.downloads_help), Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
            SectionTitle(stringResource(R.string.destinations))
            for (movie in listOf(false, true)) {
                val p = Presets.of(movie)
                NavRow(if (movie) R.drawable.ic_movie else R.drawable.ic_tv, stringResource(if (movie) R.string.dest_movies else R.string.dest_series),
                    p.root() ?: stringResource(R.string.not_set)) { nav.push(PresetEditRoute(p.copy())) }
            }
            HelpToggle(stringResource(R.string.protected_note), Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
        }
        if (pick == 1) FolderPickerDialog(Prefs.root(), "/", onDismiss = { pick = 0 }) { p ->
            pick = 0
            Prefs.put("root", p)
            if (!Prefs.inRoot(Prefs.startDir())) Prefs.put("startDir", p)
            tick++; app.filesChanged()
        }
        if (pick == 2) FolderPickerDialog(Prefs.startDir(), Prefs.root(), onDismiss = { pick = 0 }) { p ->
            pick = 0
            Prefs.put("startDir", p)
            tick++; app.filesChanged()
        }
    }
}

class PresetEditRoute(private val p: Preset) : Route() {
    private var output by mutableStateOf(p.output)
    private var format by mutableStateOf(p.format)
    private var lang by mutableStateOf(p.lang.ifEmpty { if (S.es()) "es" else "en" })
    private var order by mutableStateOf(p.order)
    private var ds by mutableStateOf(p.datasource.ifEmpty { "TheMovieDB::TV" })
    private var pickOut by mutableStateOf(false)
    private var templates by mutableStateOf(false)

    @Composable override fun Content() {
        val nav = LocalNav.current
        val ctx = LocalContext.current
        val mv = p.isMovie
        SettingsPage(stringResource(if (mv) R.string.dest_movies_title else R.string.dest_series_title)) {
            AppCard(CardMod) {
                Text(stringResource(R.string.dest_folder), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(output.ifEmpty { stringResource(R.string.not_set) }, Modifier.weight(1f).padding(vertical = 8.dp),
                        color = if (output.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    TextButton({ pickOut = true }) { Text(stringResource(R.string.choose)) }
                }
                HelpToggle(stringResource(R.string.dest_folder_help))
                FilledTonalButton({ templates = true }, Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Icon(icon(R.drawable.ic_list_num), null); Text(stringResource(R.string.naming_templates), Modifier.padding(start = 8.dp))
                }
                OutlinedTextField(format, { format = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.format)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), maxLines = 5)
                HelpToggle(stringResource(R.string.format_help), Modifier.padding(vertical = 4.dp))
                val sample = Templates.sample(format, mv)
                val full = if (format.startsWith("/")) sample else output.ifEmpty { "…" } + "/" + sample
                Text(stringResource(R.string.preview_example, "$full.mkv"), Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)).padding(12.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                Label(stringResource(R.string.lang_titles))
                ChoiceChips(listOf("es" to stringResource(R.string.lang_es), "en" to stringResource(R.string.lang_en)), lang) { lang = it }
                if (!mv) {
                    Label(stringResource(R.string.episode_order))
                    ChoiceChips(listOf("Airdate" to stringResource(R.string.order_airdate), "DVD" to stringResource(R.string.order_dvd), "" to stringResource(R.string.order_none)), order) { order = it }
                    Label(stringResource(R.string.database))
                    ChoiceChips(listOf("TheMovieDB::TV" to "TheMovieDB", "TheTVDB" to "TheTVDB"), ds) { ds = it }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Button({
                    val f = format.replace("\n", "")
                    val head = if (f.contains("{")) f.substring(0, f.indexOf('{')) else f
                    val headDir = if (head.endsWith("/")) head.substring(0, maxOf(1, head.length - 1)) else parentOf(head)
                    if (f.startsWith("/") && !Prefs.inRoot(headDir)) { toast(ctx, S.t(R.string.format_must_root, Prefs.root())); return@Button }
                    Presets.upsert(p.copy(format = f, output = output, lang = lang, order = if (mv) p.order else order, datasource = if (mv) p.datasource else ds,
                        match = "opportunistic", action = "move"))
                    toast(ctx, S.t(R.string.saved))
                    nav.pop()
                }, Modifier.fillMaxWidth()) { Icon(icon(R.drawable.ic_check), null); Text(stringResource(R.string.save), Modifier.padding(start = 8.dp)) }
                TextButton({
                    val d = Presets.defaultOf(mv)
                    format = d.format; lang = if (S.es()) "es" else "en"; order = d.order; ds = d.datasource.ifEmpty { "TheMovieDB::TV" }
                }, Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.restore_defaults)) }
            }
        }
        if (pickOut) FolderPickerDialog(output.ifEmpty { Prefs.root() }, Prefs.root(), onDismiss = { pickOut = false }) { output = it; pickOut = false }
        if (templates) {
            val fmts = if (mv) Templates.MOVIES else Templates.SERIES
            val names = if (mv) Templates.MOVIE_NAMES else Templates.SERIES_NAMES
            GlassDialog({ templates = false }, stringResource(R.string.naming_templates), R.drawable.ic_list_num, listOf(DlgBtn(stringResource(R.string.cancel)) { templates = false })) {
                DialogText(stringResource(R.string.naming_templates_sub), Modifier.padding(bottom = 10.dp))
                fmts.forEachIndexed { i, fm ->
                    val cur = fm == format.trim()
                    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (cur) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
                        .bounceClick { format = fm; templates = false }.padding(14.dp)) {
                        Text(stringResource(names[i]), style = MaterialTheme.typography.titleSmall)
                        if (i == 0) Text(stringResource(R.string.tpl_hint_id), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        Text(Templates.sample(fm, mv) + ".mkv", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, Modifier.padding(top = 14.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

// ==================================================================== TMDB

/** TMDB key field + "Save and test" (also used by the setup wizard). */
@Composable
private fun TmdbKeyBox() {
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(Prefs.tmdbKey()) }
    var res by remember { mutableStateOf<Pair<Int, String>?>(null) } // 0 info, 1 ok, 2 error
    OutlinedTextField(key, { key = it.trim() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tmdb_key)) },
        placeholder = { Text(stringResource(R.string.tmdb_key_hint)) }, singleLine = true)
    res?.let { (k, t) ->
        Text(t, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
            color = when (k) { 1 -> MaterialTheme.colorScheme.primary; 2 -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.onSurfaceVariant })
    }
    FilledTonalButton({
        Prefs.put("tmdbKey", key)
        if (key.isEmpty()) { res = 0 to S.t(R.string.no_key_note); return@FilledTonalButton }
        res = 0 to S.t(R.string.checking)
        scope.launch {
            res = try { Tmdb.test(); 1 to "✓ " + S.t(R.string.key_valid) } catch (e: Exception) { 2 to "✗ " + (e.message ?: "") }
        }
    }, Modifier.fillMaxWidth().padding(top = 10.dp)) { Icon(icon(R.drawable.ic_check), null); Text(stringResource(R.string.save_and_test), Modifier.padding(start = 8.dp)) }
}

class TmdbRoute : Route() {
    @Composable override fun Content() {
        SettingsPage(stringResource(R.string.set_tmdb)) {
            AppCard(CardMod) { TmdbKeyBox(); HelpToggle(stringResource(R.string.tmdb_help), Modifier.padding(top = 8.dp)) }
            Note(stringResource(R.string.tmdb_attrib))
        }
    }
}

// ==================================================================== appearance

class AppearanceRoute : Route() {
    @Composable override fun Content() {
        val app = LocalApp.current
        val look = app.look
        val dark = LocalLook.current.dark
        fun update() { app.look = readLook() }
        SettingsPage(stringResource(R.string.set_appearance)) {
            AppCard(CardMod) {
                Text(stringResource(R.string.color), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    Swatch(-1, if (android.os.Build.VERSION.SDK_INT >= 31) listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.tertiary)
                        .takeIf { look.seed < 0 } ?: seedSwatch(SEEDS[0], dark) else seedSwatch(SEEDS[0], dark), stringResource(R.string.color_system), look.seed < 0) { Prefs.putInt("seedIndex", -1); update() }
                    SEEDS.forEachIndexed { i, s -> Swatch(i, seedSwatch(s, dark), stringResource(SEED_NAMES[i]), look.seed == i) { Prefs.putInt("seedIndex", i); update() } }
                }
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                ChoiceChips(listOf("0" to stringResource(R.string.theme_system), "1" to stringResource(R.string.theme_light), "2" to stringResource(R.string.theme_dark)),
                    look.mode.toString(), Modifier.padding(vertical = 6.dp)) { Prefs.putInt("themeMode", it.toInt()); update() }
                ToggleRow(stringResource(R.string.pure_black), stringResource(R.string.pure_black_sub), look.amoled) { Prefs.putBool("amoled", it); update() }
                ToggleRow(stringResource(R.string.glass), stringResource(R.string.glass_sub), look.glass) { Prefs.putBool("glass", it); update() }
            }
        }
    }
}

@Composable
private fun Swatch(idx: Int, c: List<Color>, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(72.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(60.dp).then(if (selected) Modifier.border(BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary), CircleShape) else Modifier), contentAlignment = Alignment.Center) {
            Column(Modifier.size(50.dp).clip(CircleShape)) {
                Box(Modifier.fillMaxWidth().weight(1f).background(c[0]))
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    Box(Modifier.fillMaxSize().weight(1f).background(c[1]))
                    Box(Modifier.fillMaxSize().weight(1f).background(c[2]))
                }
            }
            if (selected) Box(Modifier.size(26.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon(R.drawable.ic_check), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Text(label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ==================================================================== backup

/** Export/import launchers (Storage Access Framework). Import asks for confirmation and rebuilds the app. */
private class BackupState {
    var msg by mutableStateOf<Pair<String, String>?>(null)
    var confirm by mutableStateOf<JSONObject?>(null)
}

@Composable
private fun rememberBackup(history: () -> Boolean): Pair<() -> Unit, () -> Unit> {
    val ctx = LocalContext.current
    val st = remember { BackupState() }
    val app = LocalApp.current
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val data = Prefs.exportJson(history(), appVersion(ctx)).toString(2).toByteArray(Charsets.UTF_8)
            (ctx.contentResolver.openOutputStream(uri, "wt") ?: throw Exception("null stream")).use { it.write(data) }
            toast(ctx, S.t(R.string.backup_saved))
        } catch (e: Exception) { st.msg = S.t(R.string.set_backup) to S.t(R.string.backup_err, e.message ?: "") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val o = try {
            val bytes = (ctx.contentResolver.openInputStream(uri) ?: throw Exception("null stream")).use { s ->
                val b = s.readBytes(); if (b.size > 4 * 1024 * 1024) throw Exception("> 4 MB"); b
            }
            JSONObject(String(bytes, Charsets.UTF_8))
        } catch (e: Exception) { st.msg = S.t(R.string.set_backup) to S.t(R.string.backup_err, e.message ?: ""); return@rememberLauncherForActivityResult }
        if (!Prefs.isBackup(o)) { st.msg = S.t(R.string.set_backup) to S.t(R.string.backup_invalid); return@rememberLauncherForActivityResult }
        st.confirm = o
    }
    st.msg?.let { (t, m) -> MessageDialog(t, m, { st.msg = null }) }
    st.confirm?.let { o ->
        val wh = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(o.optLong("exported")))
        MessageDialog(stringResource(R.string.import_confirm_title), stringResource(R.string.import_confirm_msg, wh, o.optString("version", "?")), { st.confirm = null },
            confirm = stringResource(R.string.backup_import), dismiss = stringResource(R.string.cancel), onConfirm = {
                val needPass = Prefs.importJson(o)
                toast(ctx, S.t(if (needPass) R.string.import_need_pass else R.string.import_done))
                app.look = readLook()
                app.configVersion++
            })
    }
    val name = "FileBotRemote-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date()) + ".json"
    return { exporter.launch(name) } to { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
}

class BackupRoute : Route() {
    @Composable override fun Content() {
        var hist by remember { mutableStateOf(true) }
        val (export, import) = rememberBackup { hist }
        SettingsPage(stringResource(R.string.set_backup)) {
            AppCard(CardMod) {
                HelpToggle(stringResource(R.string.backup_help))
                ToggleRow(stringResource(R.string.backup_history), stringResource(R.string.backup_history_sub), hist) { hist = it }
                Button(export, Modifier.fillMaxWidth().padding(top = 8.dp)) { Icon(icon(R.drawable.ic_upload), null); Text(stringResource(R.string.backup_export), Modifier.padding(start = 8.dp)) }
                FilledTonalButton(import, Modifier.fillMaxWidth().padding(top = 10.dp)) { Icon(icon(R.drawable.ic_download), null); Text(stringResource(R.string.backup_import), Modifier.padding(start = 8.dp)) }
            }
        }
    }
}

// ==================================================================== advanced

class AdvancedRoute : Route() {
    private var engine by mutableStateOf(Prefs.engine())
    private var scriptsDir by mutableStateOf(Prefs.scriptsDir())
    private var tmpDir by mutableStateOf(Prefs.tmpDir())
    private var plan by mutableIntStateOf(Prefs.planMode())
    private var diagText by mutableStateOf<String?>(null)
    private var diagBusy by mutableStateOf(false)
    private var askReset by mutableStateOf(false)

    private fun persist() {
        Prefs.put("scriptsDir", scriptsDir.trim().ifEmpty { "/data/scripts" })
        Prefs.put("tmpDir", tmpDir.trim().ifEmpty { "/tmp" })
    }

    override fun dispose() { persist(); super.dispose() }

    @Composable override fun Content() {
        val ctx = LocalContext.current
        val app = LocalApp.current
        SettingsPage(stringResource(R.string.set_advanced)) {
            SectionTitle(stringResource(R.string.engine))
            AppCard(CardMod) {
                ChoiceChips(listOf("builtin" to stringResource(R.string.engine_builtin), "scripts" to stringResource(R.string.engine_scripts)), engine) { engine = it; Prefs.put("engine", it) }
                HelpToggle(stringResource(R.string.engine_help), Modifier.padding(vertical = 4.dp))
                OutlinedTextField(scriptsDir, { scriptsDir = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.scripts_dir)) }, placeholder = { Text("/data/scripts") }, singleLine = true)
                if (engine == "scripts") {
                    Label(stringResource(R.string.plan_mode))
                    ChoiceChips(listOf("0" to stringResource(R.string.plan_temp), "1" to stringResource(R.string.plan_b64)), plan.toString()) { plan = it.toInt(); Prefs.putInt("planMode", plan) }
                    OutlinedTextField(tmpDir, { tmpDir = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(stringResource(R.string.tmp_dir)) }, placeholder = { Text("/tmp") }, singleLine = true)
                }
                val gm = Prefs.gmode()
                CardNote(stringResource(R.string.scripts_mode, stringResource(when { gm == 1 -> R.string.scripts_inline; gm == 2 -> R.string.scripts_fbm; gm < 0 -> R.string.scripts_none; else -> R.string.mode_unknown })))
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                OutlinedButton({
                    persist()
                    diagBusy = true
                    Prefs.putInt("gmode", 0)
                    scope.launch {
                        diagText = try { Api.diag().let { if (it is JSONObject) it.toString(2) else it.toString() } } catch (e: Exception) { e.message ?: "" }
                        diagBusy = false
                    }
                }, Modifier.fillMaxWidth(), enabled = !diagBusy) { Icon(icon(R.drawable.ic_build), null); Text(stringResource(R.string.diagnostics), Modifier.padding(start = 8.dp)) }
                Button({ askReset = true }, Modifier.fillMaxWidth().padding(top = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
                    Icon(icon(R.drawable.ic_close), null); Text(stringResource(R.string.reset_app), Modifier.padding(start = 8.dp))
                }
            }
        }
        diagText?.let { t ->
            GlassDialog({ diagText = null }, stringResource(R.string.diagnostics), R.drawable.ic_build, listOf(
                DlgBtn(stringResource(R.string.copy)) { copyText(ctx, "diagnostics", t); toast(ctx, S.t(R.string.copied)) },
                DlgBtn(stringResource(R.string.close), 1) { diagText = null },
            )) {
                Text(t, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(16.dp)).padding(12.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        }
        if (askReset) MessageDialog(stringResource(R.string.reset_confirm_title), stringResource(R.string.reset_confirm_msg), { askReset = false },
            confirm = stringResource(R.string.reset_app), dismiss = stringResource(R.string.cancel), iconId = R.drawable.ic_close, danger = true, onConfirm = { Prefs.reset(); app.look = readLook(); app.configVersion++ })
    }
}

// ==================================================================== about

class AboutRoute : Route() {
    @Composable override fun Content() {
        val ctx = LocalContext.current
        SettingsPage(stringResource(R.string.set_about)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(112.dp))
                Text(stringResource(R.string.app_name), Modifier.padding(top = 14.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.version, appVersion(ctx)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.about_tagline), Modifier.padding(top = 8.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(CardMod.fillMaxWidth().background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(24.dp)).padding(16.dp)) {
                Text(stringResource(R.string.about_unofficial_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(stringResource(R.string.about_unofficial), Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            Group {
                GroupRow(R.drawable.ic_code, Color(0xFF4A525C), stringResource(R.string.github_link), stringResource(R.string.github_sub), last = true) {
                    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(GITHUB_URL))) } catch (_: Exception) { }
                }
            }
            AppCard(CardMod) {
                Text(stringResource(R.string.about_requires))
                Text(stringResource(R.string.tmdb_attrib), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.about_author), Modifier.fillMaxWidth().padding(top = 16.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ==================================================================== first-run setup

/** First-run wizard: import a backup, or connect to the server, choose folders and (optionally) a TMDB key. */
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val form = remember { ServerForm() }
    val test = remember { ConnTest(true) }
    var shown by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var pick by remember { mutableIntStateOf(0) } // 1 root, 2 downloads, 3 tv, 4 movies
    val (_, import) = rememberBackup { true }
    tick
    val ready = connected || (Prefs.hasPassword() && Prefs.baseUrl().isNotEmpty())
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(88.dp))
            Text(stringResource(R.string.setup_welcome), Modifier.padding(top = 14.dp, bottom = 6.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(stringResource(R.string.setup_intro), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.about_unofficial_title) + " · " + stringResource(R.string.about_requires), Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        NavRow(R.drawable.ic_backup, stringResource(R.string.setup_import), stringResource(R.string.setup_import_sub), import)

        SectionTitle(stringResource(R.string.step_server))
        AppCard(CardMod) {
            ServerFields(form)
            HelpToggle(stringResource(R.string.pass_note), Modifier.padding(vertical = 6.dp))
            Button({
                val err = form.save()
                if (err != null) { toast(ctx, err); return@Button }
                shown = true
                scope.launch {
                    connected = test.run()
                    if (connected) toast(ctx, S.t(R.string.connected, Prefs.baseUrl()))
                }
            }, Modifier.fillMaxWidth(), enabled = !test.running) { Icon(icon(R.drawable.ic_dns), null); Text(stringResource(R.string.connect), Modifier.padding(start = 8.dp)) }
            if (shown) ConnResults(test)
        }

        Column(Modifier.alpha(if (ready) 1f else 0.4f)) {
            SectionTitle(stringResource(R.string.step_folders))
            PickRow(R.drawable.ic_folder, stringResource(R.string.root_folder), Prefs.root(), ready) { pick = 1 }
            PickRow(R.drawable.ic_download, stringResource(R.string.downloads_folder), Prefs.startDir(), ready) { pick = 2 }
            PickRow(R.drawable.ic_tv, stringResource(R.string.dest_series), Presets.of(false).root() ?: stringResource(R.string.not_set), ready) { pick = 3 }
            PickRow(R.drawable.ic_movie, stringResource(R.string.dest_movies), Presets.of(true).root() ?: stringResource(R.string.not_set), ready) { pick = 4 }
            HelpToggle(stringResource(R.string.root_help), Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
            SectionTitle(stringResource(R.string.step_tmdb))
            AppCard(CardMod) { TmdbKeyBox(); HelpToggle(stringResource(R.string.tmdb_help), Modifier.padding(top = 8.dp)) }
        }
        Button({
            when {
                !ready -> toast(ctx, S.t(R.string.setup_need_server))
                !Presets.ready() -> toast(ctx, S.t(R.string.setup_need_dest))
                else -> { Prefs.setSetupDone(); app.look = readLook(); onDone() }
            }
        }, Modifier.fillMaxWidth().padding(16.dp), enabled = ready && Presets.ready()) {
            Icon(icon(R.drawable.ic_check), null); Text(stringResource(R.string.setup_finish), Modifier.padding(start = 8.dp))
        }
    }
    when (pick) {
        1 -> FolderPickerDialog(Prefs.root(), "/", onDismiss = { pick = 0 }) { p -> pick = 0; Prefs.put("root", p); Prefs.put("startDir", p); tick++ }
        2 -> FolderPickerDialog(Prefs.startDir(), Prefs.root(), onDismiss = { pick = 0 }) { p -> pick = 0; Prefs.put("startDir", p); tick++ }
        3, 4 -> {
            val movie = pick == 4
            FolderPickerDialog(Presets.of(movie).root() ?: Prefs.root(), Prefs.root(), onDismiss = { pick = 0 }) { path ->
                pick = 0
                val p = Presets.of(movie)
                // absolute format → relative to the chosen folder
                Presets.upsert(p.copy(format = if (p.format.startsWith("/")) Presets.defaultOf(movie).format else p.format, output = path, lang = if (S.es()) "es" else "en"))
                tick++
            }
        }
    }
}
