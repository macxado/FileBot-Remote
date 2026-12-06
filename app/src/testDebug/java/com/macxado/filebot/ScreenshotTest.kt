package com.macxado.filebot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.screens.ActivityRoute
import com.macxado.filebot.screens.RenameRoute
import com.macxado.filebot.screens.SettingsRoute
import com.macxado.filebot.ui.App
import com.macxado.filebot.ui.AppState
import com.macxado.filebot.ui.DlgBtn
import com.macxado.filebot.ui.GlassDialog
import com.macxado.filebot.ui.DialogText
import com.macxado.filebot.ui.Img
import com.macxado.filebot.ui.LocalApp
import com.macxado.filebot.ui.LocalNav
import com.macxado.filebot.ui.Nav
import com.macxado.filebot.ui.Route
import com.macxado.filebot.ui.S
import com.macxado.filebot.ui.readLook
import com.macxado.filebot.ui.theme.Backdrop
import com.macxado.filebot.ui.theme.FileBotTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the main screens to PNG (build/shots) to review the design without a device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "es-w411dp-h891dp-night-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun poster(a: Int, b: Int): Bitmap {
        val bmp = Bitmap.createBitmap(185, 278, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 185f, 278f, a, b, Shader.TileMode.CLAMP) }
        Canvas(bmp).drawRect(0f, 0f, 185f, 278f, p)
        return bmp
    }

    @Before fun setUp() {
        val c = rule.activity
        S.init(c); Prefs.init(c)
        Prefs.put("baseUrl", "http://127.0.0.1:9"); Prefs.put("user", "macxado")
        Prefs.setSetupDone()
        Prefs.put("root", "/HDD"); Prefs.put("startDir", "/HDD/Jdownloader")
        Img.prime("/p1.jpg", poster(0xFFB71C1C.toInt(), 0xFF1A237E.toInt()))
        Img.prime("/p2.jpg", poster(0xFFFF8F00.toInt(), 0xFF004D40.toInt()))
        val items = JSONArray().put(JSONObject().put("from", "/HDD/Jdownloader/a.mkv").put("to", "/HDD/SeriesES/Miénteme (2009)/Season 2/Miénteme - S02E01 - El quid.mkv").put("ok", true))
        val h = JSONArray()
            .put(JSONObject().put("date", 3L).put("action", "move").put("ok", 22).put("fail", 0).put("titles", JSONArray().put("Miénteme (2009)")).put("items", items).put("poster", "/p1.jpg").put("movie", false))
            .put(JSONObject().put("date", 2L).put("action", "rename").put("ok", 1).put("fail", 0).put("titles", JSONArray().put("Los asesinos de la luna (2023)")).put("items", items).put("poster", "/p2.jpg").put("movie", true))
            .put(JSONObject().put("date", 1L).put("action", "test").put("ok", 8).put("fail", 1).put("titles", JSONArray().put("Season 2")).put("items", items).put("poster", ""))
        Prefs.put("history", h.toString())
    }

    @Composable
    private fun Harness(route: Route) {
        val app = remember { AppState(readLook()) }
        FileBotTheme(app.look) {
            CompositionLocalProvider(LocalApp provides app, LocalNav provides remember { Nav(listOf(route)) },
                androidx.compose.material3.LocalContentColor provides androidx.compose.material3.MaterialTheme.colorScheme.onSurface) {
                Box(Modifier.fillMaxSize()) { Backdrop(); route.Content() }
            }
        }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1500)
        captureScreenRoboImage("build/shots/$name.png")
    }

    @Test fun folders() { rule.setContent { App() }; shot("1_folders") }
    @Test fun folders2() {
        val r = com.macxado.filebot.screens.FoldersRoute()
        val base = "/HDD/Jdownloader/Miénteme (2009) - Temporada 2"
        r.preload(base, (1..12).map { com.macxado.filebot.screens.Entry("$base/Miénteme (2009) - S02E%02d.mkv".format(it), false, 2_700_000_000L, 1764400000000L) } +
            listOf(com.macxado.filebot.screens.Entry("$base/Extras", true)))
        rule.setContent { Harness(r) }; shot("6_folders_list")
    }
    @Test fun foldersScrolled() {
        val r = com.macxado.filebot.screens.FoldersRoute()
        val base = "/HDD/Jdownloader/Miénteme (2009) - Temporada 2"
        r.preload(base, (1..20).map { com.macxado.filebot.screens.Entry("$base/Miénteme (2009) - S02E%02d.mkv".format(it), false, 2_700_000_000L, 1764400000000L) })
        rule.setContent { Harness(r) }
        rule.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + bottom * 0.3f) }
        shot("8_folders_scrolled")
    }
    @Test fun renameMovie() {
        val r = RenameRoute()
        r.pick(JSONObject().put("id", 1).put("title", "El Camino: Una película de Breaking Bad").put("year", "2019").put("poster", "/p2.jpg")
            .put("overview", "Tiempo después de los eventos sucedidos tras el último episodio de la serie, el fugitivo Jesse Pinkman huye de sus perseguidores."), "movie")
        rule.setContent { Harness(r) }; shot("9_rename_movie")
    }
    @Test fun renameSeries() {
        Img.prime("/b1.jpg", Bitmap.createBitmap(780, 439, Bitmap.Config.ARGB_8888).also { b ->
            val p = Paint().apply { shader = LinearGradient(0f, 0f, 780f, 439f, 0xFF2E7D32.toInt(), 0xFFFFD54F.toInt(), Shader.TileMode.CLAMP) }
            Canvas(b).drawRect(0f, 0f, 780f, 439f, p) })
        val r = RenameRoute()
        r.item = JSONObject().put("id", 1396).put("title", "Breaking Bad").put("year", "2008").put("poster", "/p1.jpg").put("backdrop", "/b1.jpg")
            .put("rating", 8.9).put("votes", 15000).put("overview", "Un profesor de química con cáncer terminal se asocia con un exalumno suyo para fabricar y vender metanfetamina.")
        r.movie = false
        listOf("Piloto", "El gato está en la bolsa...", "...Y la bolsa está en el río", "Hombre de cáncer", "Materia gris", "Un puñado de nada", "Un acuerdo sin rodeos").forEachIndexed { i, t ->
            r.all += com.macxado.filebot.model.Ep(1, i + 1, t, "2008-01-%02d".format(20 + i)) }
        (1..7).forEach { r.all += com.macxado.filebot.model.Ep(2, it, "Episodio $it", "2009-03-08") }
        rule.setContent { Harness(r) }; shot("11_rename_series")
    }
    @Test fun search() {
        Img.prime("/b1.jpg", Bitmap.createBitmap(780, 439, Bitmap.Config.ARGB_8888).also { b ->
            val p = Paint().apply { shader = LinearGradient(0f, 0f, 780f, 439f, 0xFF2E7D32.toInt(), 0xFFFFD54F.toInt(), Shader.TileMode.CLAMP) }
            Canvas(b).drawRect(0f, 0f, 780f, 439f, p) })
        rule.setContent {
            Harness(RenameRoute())
            val app = remember { AppState(readLook()) }
            FileBotTheme(app.look) {
                GlassDialog({}, "¿Qué es?", buttons = listOf(DlgBtn("Cancelar") {})) {
                    com.macxado.filebot.ui.ResultCard(JSONObject().put("title", "Breaking Bad").put("year", "2008").put("poster", "/p1.jpg").put("rating", 8.9).put("votes", 15000)
                        .put("overview", "Un profesor de química con cáncer terminal se asocia con un exalumno suyo para fabricar y vender metanfetamina."), false, true, {}) {}
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    com.macxado.filebot.ui.ResultCard(JSONObject().put("title", "El Camino: Una película de Breaking Bad").put("year", "2019").put("original", "El Camino: A Breaking Bad Movie").put("poster", "/p2.jpg").put("backdrop", "/b1.jpg").put("rating", 7.3).put("votes", 5000)
                        .put("overview", "Tiempo después de los eventos sucedidos tras el último episodio de la serie."), true, true, {}) {}
                }
            }
        }
        shot("10_search")
    }
    @Test fun review() {
        val r = com.macxado.filebot.screens.ReviewRoute(listOf("/HDD/Jdownloader/Miénteme (2009) - Temporada 2"), emptySet(), false)
        val g = r.groups[0]
        g.status = 2; g.title = "Miénteme"; g.year = "2009"; g.poster = "/p1.jpg"; g.seasons = 2; g.showId = "8358"
        g.overview = "El doctor Cal Lightman es el mayor experto mundial en detectar mentiras a través del lenguaje corporal."
        (1..4).forEach { g.items += com.macxado.filebot.screens.Ren("/HDD/Jdownloader/x/Miénteme (2009) - S02E0$it.mkv", "/HDD/SeriesES/Miénteme (2009) tmdb-8358/Season 2/Miénteme - S02E0$it - Título.mkv") }
        rule.setContent { Harness(r) }; shot("7_review")
    }
    @Test fun activity() { rule.setContent { Harness(ActivityRoute()) }; shot("2_activity") }
    @Test fun rename() { rule.setContent { Harness(RenameRoute()) }; shot("3_rename") }
    @Test fun settings() { rule.setContent { Harness(SettingsRoute()) }; shot("4_settings") }
    @Test fun dialogLong() {
        rule.setContent {
            Harness(ActivityRoute())
            val app = remember { AppState(readLook()) }
            FileBotTheme(app.look) {
                GlassDialog({}, "Clayface (2026), The Child (2026), In the Grey (2026), Mickey's Home Alone (2026), Mother Mary (2026)",
                    buttons = listOf(DlgBtn("Undo") {}, DlgBtn("Close", 1) {}), art = "/p1.jpg") {
                    DialogText("5 Dec 2026 · 20:18")
                    repeat(8) { androidx.compose.material3.Text("✓ Movie $it (2026).mkv\n/HDD/Peliculas/Movie $it (2026) tmdb-1\nfrom /HDD/Jdownloader/movie $it.mkv", Modifier.padding(vertical = 8.dp)) }
                }
            }
        }
        shot("12_dialog_long")
    }
    @Test fun dialog() {
        rule.setContent {
            Harness(ActivityRoute())
            val app = remember { AppState(readLook()) }
            FileBotTheme(app.look) {
                GlassDialog({}, "Miénteme (2009)", buttons = listOf(DlgBtn("Deshacer") {}, DlgBtn("Cerrar", 1) {}), art = "/p1.jpg") {
                    DialogText("29 nov 2026 · 03:33")
                }
            }
        }
        shot("5_dialog")
    }
}
