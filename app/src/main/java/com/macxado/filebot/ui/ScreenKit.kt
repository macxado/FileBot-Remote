package com.macxado.filebot.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import com.macxado.filebot.ui.theme.BackdropSlice
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.macxado.filebot.R
import com.macxado.filebot.ui.theme.LocalLook
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Screen frame. Content runs edge to edge *under* a floating top bar; when something scrolls beneath it the
 * bar turns into blurred glass (Android 12+). The bar hides while scrolling down and comes back on scroll up.
 * Content gets the bar height through [LocalTopPad] / the PaddingValues argument (lists add it to contentPadding).
 * [floating] pieces (bottom buttons) can use Modifier.glass(): they blur the screen content too.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    hideOnScroll: Boolean = true,
    large: Boolean = onBack == null,
    floating: @Composable BoxScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    // iOS-style large title that collapses into a compact glass bar
    val behavior: TopAppBarScrollBehavior = if (hideOnScroll && large) TopAppBarDefaults.exitUntilCollapsedScrollBehavior() else TopAppBarDefaults.pinnedScrollBehavior()
    val haze = rememberHazeState(blurEnabled = LocalLook.current.glass)
    var barH by remember { mutableIntStateOf(0) }
    val topPad = with(LocalDensity.current) { barH.toDp() }
    val overlap by animateFloatAsState(if (behavior.state.overlappedFraction > 0.01f || behavior.state.collapsedFraction > 0.92f) 1f else 0f, label = "bar")
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, LocalHazeState provides haze, LocalTopPad provides topPad) {
        Box(Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection)) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) { content(PaddingValues(top = topPad)) }
            val ty = MaterialTheme.typography
            val cs = MaterialTheme.colorScheme
            val glassOn = LocalLook.current.glass
            Box(Modifier.onSizeChanged { barH = it.height }) {
            // When content is underneath, the bar paints the app's own backdrop (no dark band) and, on top,
            // the content blurred very softly: it reads as frosted glass of the same color as the screen.
            // the backdrop is always painted behind the bar: identical to the screen when nothing is underneath,
            // and it hides content while the large title collapses (no half-transparent states)
            BackdropSlice(Modifier.matchParentSize())
            if (overlap > 0f) {
                if (glassOn) Box(Modifier.matchParentSize().hazeEffect(haze, HazeStyle(
                    backgroundColor = Color.Transparent, tints = listOf(HazeTint(cs.background.copy(alpha = 0.10f))),
                    blurRadius = 26.dp, noiseFactor = 0.03f, fallbackTint = HazeTint(Color.Transparent))) { alpha = overlap })
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(cs.onSurface.copy(alpha = 0.07f * overlap)))
            }
            MaterialTheme(typography = ty.copy(
                headlineMedium = ty.headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
                titleLarge = ty.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )) {
            if (large) LargeTopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                expandedHeight = 116.dp,

                navigationIcon = {
                    if (onBack != null) {
                        val i = remember { MutableInteractionSource() }
                        IconButton(onBack, Modifier.pressScale(i, 0.88f), interactionSource = i) { Icon(icon(R.drawable.ic_back), stringResource(R.string.back)) }
                    }
                },
                actions = actions,
                scrollBehavior = behavior,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
            )
            else TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },

                navigationIcon = {
                    if (onBack != null) {
                        val i = remember { MutableInteractionSource() }
                        IconButton(onBack, Modifier.pressScale(i, 0.88f), interactionSource = i) { Icon(icon(R.drawable.ic_back), stringResource(R.string.back)) }
                    }
                },
                actions = actions,
                scrollBehavior = behavior,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
            )
            }
            }
            floating()
        }
    }
}

/** Modifier for non-list content: starts below the floating top bar. */
@Composable
fun Modifier.belowTopBar(extra: androidx.compose.ui.unit.Dp = 0.dp) = this.padding(top = LocalTopPad.current + extra)

/** Floating glass primary button at the bottom of a screen (above the navigation bar). */
@Composable
fun BoxScope.BottomAction(text: String, iconId: Int, enabled: Boolean, busy: Boolean = false, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)
        .glass(RoundedCornerShape(30.dp)).padding(6.dp)) {
        Button(onClick, Modifier.fillMaxWidth().height(52.dp).pressScale(i), enabled = enabled && !busy, shape = RoundedCornerShape(26.dp), interactionSource = i) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            else Icon(icon(iconId), null)
            Text(text, Modifier.padding(start = 8.dp))
        }
    }
}
