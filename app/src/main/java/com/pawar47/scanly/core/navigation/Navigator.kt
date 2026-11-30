package com.pawar47.scanly.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Every destination the app can show. Document screens carry only an id, never bitmaps. */
sealed interface Dest {
    data object Home : Dest
    data object Library : Dest
    data object Tools : Dest
    data object Settings : Dest
    data object Scanner : Dest

    /** Google's ML Kit document scanner: the default scan action. */
    data object SmartScan : Dest
    data class Viewer(val documentId: Long, val pageId: Long? = null) : Dest
    data class Editor(val documentId: Long, val pageId: Long? = null) : Dest
}

/**
 * A minimal back stack.
 *
 * The app needs three things from navigation: a typed destination, a stack that the system
 * back gesture can pop, and full control over transitions so they follow Scanly's motion
 * tokens. Compose Navigation would also bring route strings and saved-state machinery the
 * screens do not need, so this is deliberately small.
 */
@Stable
class Navigator(start: Dest) {

    var stack: List<Dest> by mutableStateOf(listOf(start))
        private set

    val current: Dest get() = stack.last()

    val canGoBack: Boolean get() = stack.size > 1

    fun push(dest: Dest) {
        if (stack.last() == dest) return
        stack = stack + dest
    }

    fun pop(): Boolean {
        if (!canGoBack) return false
        stack = stack.dropLast(1)
        return true
    }

    /** Switches a top-level tab, resetting the detail stack. */
    fun switchTo(dest: Dest) {
        stack = listOf(dest)
    }

    fun replaceCurrent(dest: Dest) {
        stack = stack.dropLast(1) + dest
    }
}

@Composable
fun rememberNavigator(start: Dest = Dest.Home): Navigator = remember { Navigator(start) }
