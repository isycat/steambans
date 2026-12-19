package com.isycat.steambans.frontend.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.browser.window
import org.w3c.dom.events.Event

/**
 * Material 3 Window Size Class & Expressive density state:
 * - Desktop (>= 600px, fine pointer): M3 Expressive XS (`m3-xs`: 32px buttons/icons, 38px field)
 * - Compact / Touch (< 600px or coarse pointer): M3 Expressive S (`m3-s`: 40px buttons/icons, 44px field)
 */
enum class M3WindowClass {
    COMPACT,  // < 600px
    MEDIUM,   // 600px..839px
    EXPANDED, // >= 840px
}

data class M3ResponsiveState(
    val windowClass: M3WindowClass,
    val isDesktopXs: Boolean,
) {
    val densityClass: String get() = if (isDesktopXs) "m3-xs" else "m3-s"
}

private fun computeResponsiveState(): M3ResponsiveState {
    val width = window.innerWidth
    val windowClass = when {
        width < 600 -> M3WindowClass.COMPACT
        width < 840 -> M3WindowClass.MEDIUM
        else -> M3WindowClass.EXPANDED
    }
    val isCoarsePointer = try {
        window.matchMedia("(pointer: coarse)").matches
    } catch (_: Throwable) {
        false
    }
    val isDesktopXs = windowClass != M3WindowClass.COMPACT && !isCoarsePointer
    return M3ResponsiveState(
        windowClass = windowClass,
        isDesktopXs = isDesktopXs,
    )
}

@Composable
fun rememberM3ResponsiveState(): M3ResponsiveState {
    var state by remember { mutableStateOf(computeResponsiveState()) }

    DisposableEffect(Unit) {
        val listener: (Event) -> Unit = {
            state = computeResponsiveState()
        }
        window.addEventListener("resize", listener)
        onDispose {
            window.removeEventListener("resize", listener)
        }
    }

    return state
}
