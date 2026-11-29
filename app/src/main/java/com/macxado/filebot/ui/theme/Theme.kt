package com.macxado.filebot.ui.theme

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.macxado.filebot.R
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Appearance settings (from Prefs). */
@Immutable
data class Look(val mode: Int = 0, val seed: Int = -1, val amoled: Boolean = false, val glass: Boolean = true)

/** Extra info the screens need besides the M3 color scheme. */
@Immutable
data class AppLook(val dark: Boolean, val glass: Boolean, val glows: List<Color>)

val LocalLook = staticCompositionLocalOf { AppLook(true, false, emptyList()) }

val SEEDS = longArrayOf(0xFF3D6FE0, 0xFF00897B, 0xFF7E57C2, 0xFF2E7D32, 0xFFEF6C00, 0xFFD81B60)
val SEED_NAMES = intArrayOf(R.string.seed_blue, R.string.seed_teal, R.string.seed_violet, R.string.seed_green, R.string.seed_orange, R.string.seed_pink)

// ================================================================ CIELAB/LCh tonal palettes (tone = L*, like HCT)

private object Tone {
    private const val XN = 0.95047
    private const val YN = 1.0
    private const val ZN = 1.08883
    private fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
    private fun delin(v: Double) = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055
    private fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
    private fun finv(t: Double): Double { val t3 = t * t * t; return if (t3 > 216.0 / 24389) t3 else (116 * t - 16) / (24389.0 / 27) }

    fun lch(argb: Long): DoubleArray {
        val r = lin(((argb shr 16) and 255).toInt()); val g = lin(((argb shr 8) and 255).toInt()); val b = lin((argb and 255).toInt())
        val x = 0.4124564 * r + 0.3575761 * g + 0.1804375 * b
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = 0.0193339 * r + 0.1191920 * g + 0.9503041 * b
        val fx = f(x / XN); val fy = f(y / YN); val fz = f(z / ZN)
        val a = 500 * (fx - fy); val bb = 200 * (fy - fz)
        var h = Math.toDegrees(atan2(bb, a)); if (h < 0) h += 360
        return doubleArrayOf(116 * fy - 16, hypot(a, bb), h)
    }

    private fun linRgb(l: Double, c: Double, hDeg: Double): DoubleArray? {
        val hr = Math.toRadians(hDeg)
        val fy = (l + 16) / 116; val fx = fy + c * cos(hr) / 500; val fz = fy - c * sin(hr) / 200
        val x = XN * finv(fx); val y = YN * finv(fy); val z = ZN * finv(fz)
        val r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z
        val g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z
        val b = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z
        val e = 1e-4
        return if (r < -e || g < -e || b < -e || r > 1 + e || g > 1 + e || b > 1 + e) null else doubleArrayOf(r, g, b)
    }

    private fun color(l: DoubleArray) = Color(
        (max(0.0, min(1.0, delin(l[0]))) * 255).roundToInt(), (max(0.0, min(1.0, delin(l[1]))) * 255).roundToInt(),
        (max(0.0, min(1.0, delin(l[2]))) * 255).roundToInt())

    /** Color with exact tone L*, hue h and the highest chroma <= C that fits in sRGB. */
    fun fromLch(l: Double, c: Double, h: Double): Color {
        if (l <= 0) return Color.Black
        if (l >= 100) return Color.White
        linRgb(l, c, h)?.let { return color(it) }
        var lo = 0.0; var hi = c; var best = linRgb(l, 0.0, h)!!
        repeat(22) { val mid = (lo + hi) / 2; val v = linRgb(l, mid, h); if (v != null) { best = v; lo = mid } else hi = mid }
        return color(best)
    }
}

private class Palette(val hue: Double, val chroma: Double) { fun t(tone: Int) = Tone.fromLch(tone.toDouble(), chroma, hue) }

/** "Tonal spot" scheme from a seed color. */
private fun seedScheme(seed: Long, dark: Boolean): ColorScheme {
    val s = Tone.lch(seed); val h = s[2]
    val p = Palette(h, max(36.0, min(s[1], 48.0)))
    val se = Palette(h, 14.0)
    val te = Palette((h + 60) % 360, 24.0)
    val n = Palette(h, 4.0)
    val nv = Palette(h, 8.0)
    return if (dark) darkColorScheme(
        primary = p.t(80), onPrimary = p.t(20), primaryContainer = p.t(30), onPrimaryContainer = p.t(90),
        secondary = se.t(80), onSecondary = se.t(20), secondaryContainer = se.t(30), onSecondaryContainer = se.t(90),
        tertiary = te.t(80), onTertiary = te.t(20), tertiaryContainer = te.t(30), onTertiaryContainer = te.t(90),
        background = n.t(6), onBackground = n.t(90), surface = n.t(6), onSurface = n.t(90),
        surfaceVariant = nv.t(30), onSurfaceVariant = nv.t(80), outline = nv.t(60), outlineVariant = nv.t(30),
        surfaceContainerLowest = n.t(4), surfaceContainerLow = n.t(10), surfaceContainer = n.t(12),
        surfaceContainerHigh = n.t(17), surfaceContainerHighest = n.t(22), surfaceBright = n.t(24), surfaceDim = n.t(6),
        inverseSurface = n.t(90), inverseOnSurface = n.t(20), inversePrimary = p.t(40),
    ) else lightColorScheme(
        primary = p.t(40), onPrimary = p.t(100), primaryContainer = p.t(90), onPrimaryContainer = p.t(10),
        secondary = se.t(40), onSecondary = se.t(100), secondaryContainer = se.t(90), onSecondaryContainer = se.t(10),
        tertiary = te.t(40), onTertiary = te.t(100), tertiaryContainer = te.t(90), onTertiaryContainer = te.t(10),
        background = n.t(98), onBackground = n.t(10), surface = n.t(98), onSurface = n.t(10),
        surfaceVariant = nv.t(90), onSurfaceVariant = nv.t(30), outline = nv.t(50), outlineVariant = nv.t(80),
        surfaceContainerLowest = n.t(100), surfaceContainerLow = n.t(96), surfaceContainer = n.t(94),
        surfaceContainerHigh = n.t(92), surfaceContainerHighest = n.t(90), surfaceBright = n.t(98), surfaceDim = n.t(87),
        inverseSurface = n.t(20), inverseOnSurface = n.t(95), inversePrimary = p.t(80),
    )
}

/** Three colors (primary, secondary, tertiary) to draw a seed swatch. */
fun seedSwatch(seed: Long, dark: Boolean): List<Color> {
    val h = Tone.lch(seed)[2]
    val c = max(36.0, min(Tone.lch(seed)[1], 48.0))
    return listOf(Tone.fromLch(if (dark) 80.0 else 40.0, c, h), Tone.fromLch(if (dark) 70.0 else 80.0, 14.0, h), Tone.fromLch(70.0, 24.0, (h + 60) % 360))
}

@Composable
fun FileBotTheme(look: Look, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = look.mode == 2 || (look.mode == 0 && isSystemInDarkTheme())
    var cs = if (look.seed < 0 && Build.VERSION.SDK_INT >= 31) {
        // Material You of the system as is (even when the wallpaper palette is grayscale)
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else seedScheme(SEEDS[look.seed.coerceIn(0, SEEDS.size - 1)], dark)
    if (dark && look.amoled) cs = cs.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0B0B0D), surfaceContainer = Color(0xFF111114))
    val glows = listOf(cs.primary.copy(alpha = if (dark) 0.30f else 0.40f), cs.tertiary.copy(alpha = if (dark) 0.24f else 0.34f),
        cs.secondary.copy(alpha = if (dark) 0.22f else 0.32f))
    if (look.glass) {
        // translucent cards and lists over the soft backdrop; dialogs and menus stay opaque
        cs = cs.copy(surfaceContainerLow = cs.surfaceContainerHigh.copy(alpha = if (dark) 0.55f else 0.62f),
            surfaceContainer = cs.surfaceContainerHighest.copy(alpha = if (dark) 0.62f else 0.70f))
    }
    CompositionLocalProvider(LocalLook provides AppLook(dark, look.glass, glows)) {
        MaterialTheme(colorScheme = cs, typography = Typography(), content = content)
    }
}

/** Draws the app background as if the canvas started at the window's top-left corner and measured w × h. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBackdrop(look: AppLook, base: Color, w: Float, h: Float) {
    drawRect(base)
    if (!look.glass) return
    val m = max(w, h)
    val spots = listOf(Triple(Offset(0.05f * w, 0.08f * h), 0.75f * m, 0), Triple(Offset(w, 0.48f * h), 0.65f * m, 1), Triple(Offset(0.15f * w, 0.98f * h), 0.7f * m, 2))
    for ((c, r, i) in spots) {
        val col = look.glows.getOrNull(i) ?: continue
        drawCircle(Brush.radialGradient(listOf(col, col.copy(alpha = col.alpha / 2), Color.Transparent), c, r), r, c)
    }
}

/** App background: base color plus three very soft color glows when the glass effect is on (static, GPU-drawn). */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val base = MaterialTheme.colorScheme.background
    Canvas(modifier.fillMaxSize()) { drawBackdrop(look, base, size.width, size.height) }
}

/**
 * The same background, cut to this element (e.g. behind the top bar and the status bar): content scrolling
 * underneath disappears without a dark band. Assumes the element starts at the window's top edge.
 */
@Composable
fun BackdropSlice(modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val base = MaterialTheme.colorScheme.background
    val win = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    Canvas(modifier.then(Modifier.clipToBounds())) { drawBackdrop(look, base, win.width.toFloat(), win.height.toFloat()) }
}
