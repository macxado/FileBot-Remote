package com.macxado.filebot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.hazeSource
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import com.macxado.filebot.R
import com.macxado.filebot.net.Api
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.screens.ActivityRoute
import com.macxado.filebot.screens.FoldersRoute
import com.macxado.filebot.screens.RenameRoute
import com.macxado.filebot.screens.SettingsRoute
import com.macxado.filebot.screens.SetupScreen
import com.macxado.filebot.ui.theme.Backdrop
import com.macxado.filebot.ui.theme.FileBotTheme
import com.macxado.filebot.ui.theme.Look
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Bottom space screens leave free for the floating bar (0 in detail screens). */
val LocalBottomPad = staticCompositionLocalOf { 0.dp }
/** Lets the current screen block swiping between tabs (e.g. while selecting). */
val LocalSwipeLock = staticCompositionLocalOf { mutableStateOf(false) }

fun readLook() = Look(Prefs.themeMode(), Prefs.seedIndex(), Prefs.amoled(), Prefs.glass())

private val TAB_ICONS = intArrayOf(R.drawable.ic_folder, R.drawable.ic_edit, R.drawable.ic_tasks, R.drawable.ic_settings)
private val TAB_LABELS = intArrayOf(R.string.tab_folders, R.string.tab_rename, R.string.tab_activity, R.string.tab_settings)

@Composable
fun App() {
    val app = remember { AppState(readLook()) }
    FileBotTheme(app.look) {
        CompositionLocalProvider(LocalApp provides app) {
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(Modifier.fillMaxSize()) {
                Backdrop()
                var configured by remember(app.configVersion) { mutableStateOf(Prefs.configured()) }
                if (!configured) SetupScreen(onDone = { configured = true })
                else key(app.configVersion) { Tabs() }
            }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun Tabs() {
    val nav = remember { Nav(listOf(FoldersRoute(), RenameRoute(), ActivityRoute(), SettingsRoute())) }
    val pager = rememberPagerState { 4 }
    val scope = rememberCoroutineScope()
    val swipeLock = remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { nav.tab = pager.currentPage }

    BackHandler(enabled = !nav.atRoot()) { nav.pop() }

    val ime = WindowInsets.isImeVisible
    val showNav = nav.atRoot() && !ime
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (showNav) 60.dp + 12.dp + 12.dp + navInset else navInset

    val haze = dev.chrisbanes.haze.rememberHazeState(blurEnabled = com.macxado.filebot.ui.theme.LocalLook.current.glass)
    CompositionLocalProvider(LocalNav provides nav, LocalSwipeLock provides swipeLock) {
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.fillMaxSize().then(Modifier.hazeSourceCompat(haze)), userScrollEnabled = nav.atRoot() && !swipeLock.value, beyondViewportPageCount = 0) { page ->
                CompositionLocalProvider(LocalBottomPad provides if (nav.atRoot(page)) bottomPad else navInset) {
                    TabStack(nav, page)
                }
            }
            AnimatedVisibility(showNav, Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it * 2 } + fadeIn(), exit = slideOutVertically { it * 2 } + fadeOut()) {
                FloatingBar(pager.currentPage, haze, onSelect = { i ->
                    if (i == pager.currentPage) nav.popToRoot() else scope.launch { pager.animateScrollToPage(i) }
                })
            }
            BusyCard(Modifier.align(Alignment.Center), nav, haze)
        }
    }
}

/** Top screen of a tab with push/pop transitions. */
@Composable
private fun TabStack(nav: Nav, page: Int) {
    val stack = nav.stacks[page]
    val depth = stack.size
    var lastDepth by remember { mutableIntStateOf(depth) }
    val forward = depth >= lastDepth
    SideEffect { lastDepth = depth }
    AnimatedContent(stack.last(), transitionSpec = {
        if (forward) (slideInHorizontally { it / 3 } + fadeIn(tween(220))) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut(tween(160)))
        else (slideInHorizontally { -it / 6 } + fadeIn(tween(220))) togetherWith (slideOutHorizontally { it / 3 } + fadeOut(tween(160)))
    }, label = "stack") { r -> r.Content() }
}

// zIndex 1: each screen's own blur source (zIndex 0) stays visible to effects nested inside the pager
private fun Modifier.hazeSourceCompat(h: dev.chrisbanes.haze.HazeState) = this.then(Modifier.hazeSource(h, zIndex = 1f))

/**
 * Floating "liquid glass" bar: very transparent blurred capsule with a light rim; the selection is a soft
 * frosted square that glides between tabs with a little spring.
 */
@Composable
private fun FloatingBar(current: Int, haze: dev.chrisbanes.haze.HazeState, onSelect: (Int) -> Unit) {
    val item = 62.dp
    val h = 48.dp
    val x by animateDpAsState(item * current, spring(dampingRatio = 0.68f, stiffness = 380f), label = "pill")
    val haptics = rememberHaptics()
    val dark = com.macxado.filebot.ui.theme.LocalLook.current.dark
    val fg = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.navigationBarsPadding().padding(bottom = 12.dp)
        .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
        .glass(shape, haze, clear = true).padding(6.dp)) {
        Box(Modifier.offset(x = x).size(item, h).clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(fg.copy(alpha = 0.20f), fg.copy(alpha = 0.10f))))
            .border(1.dp, fg.copy(alpha = 0.10f), RoundedCornerShape(24.dp)))
        Row {
            TAB_ICONS.forEachIndexed { i, ic ->
                val label = stringResource(TAB_LABELS[i])
                val on = i == current
                val s by animateFloatAsState(if (on) 1.12f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "tab")
                val interaction = remember { MutableInteractionSource() }
                Box(Modifier.size(item, h).pressScale(interaction, 0.82f).clip(RoundedCornerShape(24.dp))
                    .clickable(interaction, null, onClickLabel = label) { haptics.tick(); onSelect(i) }, contentAlignment = Alignment.Center) {
                    Icon(icon(ic), label, Modifier.size(24.dp).graphicsLayer { scaleX = s; scaleY = s }, tint = fg.copy(alpha = if (on) 1f else 0.62f))
                }
            }
        }
    }
}

/** Centered floating glass "loading" card while the server works (hidden for quick operations). */
@Composable
private fun BusyCard(modifier: Modifier, nav: Nav, haze: dev.chrisbanes.haze.HazeState) {
    val busy by Api.busy.collectAsState()
    var show by remember { mutableStateOf(false) }
    val own = nav.top().ownProgress
    LaunchedEffect(busy.pending > 0, own) {
        if (busy.pending > 0 && !own) { delay(250); show = true } else show = false
    }
    AnimatedVisibility(show, modifier, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
        Column(Modifier.glass(RoundedCornerShape(28.dp), haze, strong = true).widthIn(min = 150.dp, max = 260.dp).padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(Modifier.size(34.dp), strokeCap = androidx.compose.ui.graphics.StrokeCap.Round)
            val l = busy.label
            Text(when { l == null -> stringResource(R.string.busy_waiting); busy.pending > 1 -> stringResource(R.string.busy_queue, l, busy.pending - 1); else -> stringResource(R.string.busy_label, l) },
                Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

/** Content padding for lists in a tab: room for the floating bar. */
@Composable
fun listPadding(top: Dp = 4.dp, extra: Dp = 16.dp) = PaddingValues(top = LocalTopPad.current + top, bottom = LocalBottomPad.current + extra)
