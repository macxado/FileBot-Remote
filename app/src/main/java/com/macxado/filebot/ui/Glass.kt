package com.macxado.filebot.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.macxado.filebot.ui.theme.LocalLook
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay

/*
 * Design kit: real background blur ("glass") for floating chrome, symmetric dialogs, bottom sheets,
 * press feedback, staggered list entrance and haptics.
 *
 * Blur uses Haze (RenderEffect, Android 12+): only floating pieces (top bar, navigation bar, floating
 * buttons) blur what scrolls underneath. Lists use cheap translucency. Below Android 12, or with the
 * glass setting off, the same pieces get a solid/translucent tint instead.
 */

/** Blur source of the current screen (content under the top bar and floating buttons). */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Space taken by the floating top bar: lists add it to their top padding so content starts below it. */
val LocalTopPad = staticCompositionLocalOf { 0.dp }

/**
 * Glass looks. clear = "liquid glass" (very transparent, like iOS / YouTube's floating bar),
 * strong = frosted panels (buttons, loading card), default = top bar.
 */
@Composable
fun glassStyle(strong: Boolean = false, clear: Boolean = false): HazeStyle {
    val look = LocalLook.current
    val cs = MaterialTheme.colorScheme
    val base = if (look.dark) cs.surfaceContainerHigh.copy(alpha = 1f) else cs.surfaceContainerLowest.copy(alpha = 1f)
    val a = when { clear -> if (look.dark) 0.30f else 0.42f; strong -> if (look.dark) 0.62f else 0.70f; else -> if (look.dark) 0.66f else 0.74f }
    return HazeStyle(
        backgroundColor = cs.background,
        tints = listOf(HazeTint(base.copy(alpha = a))),
        blurRadius = if (clear) 18.dp else 30.dp,
        noiseFactor = if (clear) 0.03f else 0.06f,
        fallbackTint = HazeTint(base.copy(alpha = 0.94f)),
    )
}

/** Hairline that makes translucent surfaces read as glass. */
@Composable
fun glassEdge(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = if (LocalLook.current.dark) 0.09f else 0.07f))

/** "Liquid" edge: brighter at the top-left, fading towards the bottom-right, like light on a glass rim. */
@Composable
fun liquidEdge(alpha: Float = 1f): BorderStroke {
    val c = if (LocalLook.current.dark) Color.White else Color.Black
    val k = if (LocalLook.current.dark) 1f else 0.6f
    return BorderStroke(1.dp, Brush.linearGradient(listOf(c.copy(alpha = 0.34f * k * alpha), c.copy(alpha = 0.06f * k * alpha), c.copy(alpha = 0.16f * k * alpha))))
}

/**
 * Floating glass panel: blurs [state] behind it when the glass effect is on, otherwise a solid surface.
 * [alpha] fades the glass in/out (e.g. the top bar only when content is under it).
 */
@Composable
fun Modifier.glass(shape: Shape, state: HazeState? = LocalHazeState.current, alpha: Float = 1f, strong: Boolean = false, clear: Boolean = false, edge: Boolean = true): Modifier {
    val look = LocalLook.current
    val cs = MaterialTheme.colorScheme
    var m = this.clip(shape)
    m = if (look.glass && state != null) {
        val style = glassStyle(strong, clear)
        m.hazeEffect(state, style) { this.alpha = alpha }
    } else m.background(cs.surfaceContainerHigh.copy(alpha = alpha), shape)
    if (edge && alpha > 0f) m = m.border(liquidEdge(alpha), shape)
    return m
}

/**
 * Ambient artwork: the poster enlarged, blurred and faded into the surface (Android 12+ blur; older
 * versions just get a faint tinted image). Put it behind a card's content with matchParentSize().
 */
@Composable
fun AmbientArt(path: String?, modifier: Modifier = Modifier, strength: Float = 1f) {
    val img = rememberPoster(path, "w185") ?: return
    val cs = MaterialTheme.colorScheme
    val dark = LocalLook.current.dark
    Box(modifier) {
        androidx.compose.foundation.Image(img, null, Modifier.matchParentSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f; alpha = (if (dark) 0.55f else 0.45f) * strength }
            .blur(36.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(cs.surfaceContainerHigh.copy(alpha = 0.15f), cs.surfaceContainerHigh.copy(alpha = 0.65f)))))
    }
}

/**
 * Card background artwork: the horizontal TMDB backdrop anchored top-right, fading into the card towards the
 * left and the bottom (text stays readable). Without a backdrop (or while it loads) → ambient light of the poster.
 */
@Composable
fun CardArt(backdrop: String?, poster: String?, modifier: Modifier = Modifier) {
    val img = rememberPoster(backdrop, "w780")
    val dark = LocalLook.current.dark
    androidx.compose.animation.Crossfade(img, modifier, label = "art") { b ->
        if (b == null) AmbientArt(poster, Modifier.fillMaxSize())
        else {
            val base = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
            val shade = if (dark) Color.Black else Color.White
            Box(Modifier.fillMaxSize()) {
                // slightly blurred and dimmed so text on top stays readable whatever the picture is
                androidx.compose.foundation.Image(b, null, Modifier.matchParentSize().graphicsLayer { scaleX = 1.04f; scaleY = 1.04f }.blur(3.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopEnd)
                Box(Modifier.matchParentSize().background(shade.copy(alpha = if (dark) 0.38f else 0.45f)))
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to base.copy(alpha = 0.97f), 0.42f to base.copy(alpha = 0.82f),
                    0.75f to base.copy(alpha = 0.45f), 1f to base.copy(alpha = 0.25f))))
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to base.copy(alpha = 0.95f))))
            }
        }
    }
}

/** Dialog banner: the backdrop across the top, melting into the dialog color; ambient light otherwise. */
@Composable
fun BannerArt(backdrop: String?, poster: String?, modifier: Modifier = Modifier) {
    val img = rememberPoster(backdrop, "w780")
    if (img == null) { AmbientArt(poster, modifier); return }
    val base = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)
    Box(modifier) {
        Box(Modifier.fillMaxWidth().height(220.dp)) {
            androidx.compose.foundation.Image(img, null, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to base.copy(alpha = 0.30f), 0.5f to base.copy(alpha = 0.65f), 1f to base)))
        }
    }
}

/** Bright accent gradient (primary → tertiary) for hero icons. */
@Composable
fun accentBrush(): Brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))

// ================================================================ motion

/** Slight shrink while pressed (springy release). */
@Composable
fun Modifier.pressScale(interaction: InteractionSource, pressed: Float = 0.97f): Modifier {
    val p by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(if (p) pressed else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "press")
    return this.graphicsLayer { scaleX = s; scaleY = s }
}

/** Click with press-scale feedback. */
@Composable
fun Modifier.bounceClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val i = remember { MutableInteractionSource() }
    return this.pressScale(i).clickable(interactionSource = i, indication = androidx.compose.material3.ripple(), enabled = enabled, onClick = onClick)
}

/** Short staggered fade + rise when an item first appears (first ~12 items only, and only if [enabled]). */
@Composable
fun Modifier.appear(index: Int, enabled: Boolean = true): Modifier {
    val a = remember { Animatable(if (enabled && index < 12) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) { delay(index * 28L); a.animateTo(1f, tween(260)) }
    }
    return this.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 24.dp.toPx() }
}

/** True during the first moments after [key] changes: lists animate their entrance only then. */
@Composable
fun freshFor(key: Any?): Boolean {
    val t = remember(key) { System.currentTimeMillis() }
    return System.currentTimeMillis() - t < 900
}

/** Haptic helper: confirm (success), reject (error) and light tick. */
class Haptics(private val h: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    fun confirm() = h.performHapticFeedback(HapticFeedbackType.Confirm)
    fun reject() = h.performHapticFeedback(HapticFeedbackType.Reject)
    fun tick() = h.performHapticFeedback(HapticFeedbackType.SegmentTick)
}

@Composable
fun rememberHaptics(): Haptics {
    val h = LocalHapticFeedback.current
    return remember(h) { Haptics(h) }
}

// ================================================================ dialogs

/** A dialog button. kind: 0 = secondary (tonal), 1 = primary (filled), 2 = destructive (filled error), 3 = text. */
data class DlgBtn(val text: String, val kind: Int = 0, val enabled: Boolean = true, val onClick: () -> Unit)

/**
 * Symmetric dialog: optional round icon on top, centered title, content, and equal-width buttons
 * (a third "neutral" action goes below as a text button). Background blurred on Android 12+.
 */
@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    title: String?,
    iconId: Int? = null,
    buttons: List<DlgBtn> = emptyList(),
    neutral: DlgBtn? = null,
    dismissable: Boolean = true,
    scroll: Boolean = true,
    art: String? = null,
    artMovie: Boolean = false,
    backdrop: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(onDismissRequest = { if (dismissable) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = dismissable, dismissOnBackPress = dismissable)) {
        BlurBehind()
        val cs = MaterialTheme.colorScheme
        // never taller than the screen: the body scrolls, the buttons always stay visible
        val maxH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp - 56.dp
        Surface(
            Modifier.padding(horizontal = 22.dp).widthIn(max = 440.dp).fillMaxWidth().heightIn(max = maxH),
            shape = RoundedCornerShape(34.dp), color = cs.surfaceContainerHigh.copy(alpha = 1f), tonalElevation = 0.dp,
            border = liquidEdge(0.7f),
        ) {
          Box {
            if (art != null || backdrop != null) BannerArt(backdrop, art, Modifier.matchParentSize())
            Column(Modifier.padding(top = 26.dp, start = 22.dp, end = 22.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
              Column(Modifier.weight(1f, fill = false).then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                  horizontalAlignment = Alignment.CenterHorizontally) {
                if (art != null) {
                    var zoom by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
                    Poster(art, artMovie, 104.dp, 156.dp, Modifier.shadowSoft(), onZoom = { zoom = it })
                    zoom?.let { PosterViewer(it) { zoom = null } }
                    Gap(16)
                } else if (iconId != null) {
                    Box(Modifier.size(60.dp).background(accentBrush(), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(icon(iconId), null, Modifier.size(28.dp), tint = cs.onPrimary)
                    }
                    Gap(14)
                }
                if (title != null) Text(title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                if (content != null) {
                    Column(Modifier.fillMaxWidth().padding(top = if (title != null) 12.dp else 0.dp), content = content)
                }
              }
                if (buttons.isNotEmpty()) {
                    Gap(20)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        buttons.forEach { b -> DialogButton(b, Modifier.weight(1f)) }
                    }
                }
                if (neutral != null) TextButton(neutral.onClick, Modifier.fillMaxWidth().padding(top = 4.dp), enabled = neutral.enabled) { Text(neutral.text) }
            }
          }
        }
    }
}

/** Soft drop shadow for posters. */
fun Modifier.shadowSoft() = this.shadow(14.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))

@Composable
private fun DialogButton(b: DlgBtn, modifier: Modifier) {
    val i = remember { MutableInteractionSource() }
    val m = modifier.heightIn(min = 50.dp).pressScale(i)
    val shape = RoundedCornerShape(25.dp)
    when (b.kind) {
        1 -> Button(b.onClick, m, enabled = b.enabled, shape = shape, interactionSource = i) { Text(b.text, maxLines = 1) }
        2 -> Button(b.onClick, m, enabled = b.enabled, shape = shape, interactionSource = i,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text(b.text, maxLines = 1) }
        3 -> TextButton(b.onClick, m, enabled = b.enabled, shape = shape, interactionSource = i) { Text(b.text, maxLines = 1) }
        else -> FilledTonalButton(b.onClick, m, enabled = b.enabled, shape = shape, interactionSource = i) { Text(b.text, maxLines = 1) }
    }
}

/** Centered helper text inside a dialog. */
@Composable
fun DialogText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

// ================================================================ bottom sheet with action grid

data class SheetAction(val iconId: Int, val label: String, val danger: Boolean = false, val selected: Boolean = false, val onClick: () -> Unit)

/** Bottom sheet with a grid of square actions (3 per row), optional title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(title: String?, actions: List<SheetAction>, onDismiss: () -> Unit, extra: (@Composable ColumnScope.() -> Unit)? = null) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(onDismiss, sheetState = state, containerColor = cs.surfaceContainerHigh.copy(alpha = 1f), shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            if (title != null) Text(title, Modifier.fillMaxWidth().padding(bottom = 14.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            actions.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { a -> SheetTile(a, Modifier.weight(1f)) { onDismiss(); a.onClick() } }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
            extra?.invoke(this)
        }
    }
}

@Composable
private fun SheetTile(a: SheetAction, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = when { a.selected -> cs.secondaryContainer; a.danger -> cs.errorContainer; else -> cs.surfaceContainerHighest }
    val fg = when { a.selected -> cs.onSecondaryContainer; a.danger -> cs.onErrorContainer; else -> cs.onSurface }
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(bg).bounceClick(onClick = onClick).padding(vertical = 16.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon(a.iconId), null, Modifier.size(26.dp), tint = fg)
        Text(a.label, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = fg, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Small "ⓘ" toggle that reveals secondary help text (keeps screens clean). */
@Composable
fun HelpToggle(text: String, modifier: Modifier = Modifier) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { open = !open }.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon(com.macxado.filebot.R.drawable.ic_info), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(androidx.compose.ui.res.stringResource(if (open) com.macxado.filebot.R.string.help_less else com.macxado.filebot.R.string.help_more),
                Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Text(text, Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

