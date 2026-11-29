package com.macxado.filebot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.macxado.filebot.ui.theme.Look
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

/** A screen in a tab's back stack. Holds its own state and coroutine scope (cancelled when popped). */
abstract class Route {
    val scope: CoroutineScope = MainScope()
    /** The screen shows its own progress: no global "loading" card. */
    open val ownProgress: Boolean = false
    open fun dispose() = scope.cancel()
    @Composable abstract fun Content()
}

/** Per-tab back stacks (Folders, Rename, Activity, Settings). */
class Nav(roots: List<Route>) {
    val stacks = roots.map { mutableStateListOf(it) }
    var tab by mutableIntStateOf(0)

    fun top(t: Int = tab): Route = stacks[t].last()
    fun atRoot(t: Int = tab) = stacks[t].size == 1
    fun push(r: Route) { stacks[tab].add(r) }
    fun pop(): Boolean {
        val s = stacks[tab]
        if (s.size <= 1) return false
        s.removeAt(s.size - 1).dispose()
        return true
    }
    /** Replaces the current screen (e.g. Assign → Review). */
    fun replace(r: Route) { pop(); push(r) }
    fun popToRoot() { while (pop()) Unit }
}

/** App-wide events and settings that screens react to. */
class AppState(look: Look) {
    var look by androidx.compose.runtime.mutableStateOf(look)
    /** Bumped when files changed on the server: the Folders tab reloads. */
    var filesVersion by mutableIntStateOf(0)
    fun filesChanged() { filesVersion++ }
    /** Bumped when the configuration changes deeply (import, reset): the app rebuilds. */
    var configVersion by mutableIntStateOf(0)
}

val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }
val LocalApp = staticCompositionLocalOf<AppState> { error("no app") }
