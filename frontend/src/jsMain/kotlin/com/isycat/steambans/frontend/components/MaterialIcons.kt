package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import org.jetbrains.compose.web.ExperimentalComposeWebSvgApi
import org.jetbrains.compose.web.svg.Path
import org.jetbrains.compose.web.svg.Svg

/**
 * Inline Material Symbols Outlined SVGs rendered directly via Compose HTML.
 * Zero external icon font requests and zero icon text flash on reload.
 */
@OptIn(ExperimentalComposeWebSvgApi::class)
@Composable
fun MaterialIcon(
    pathData: String,
    sizePx: Int = 20,
    vararg extraClasses: String,
) {
    val allClasses = buildList {
        add("sb-svg-icon")
        extraClasses.forEach { cls ->
            if (cls.isNotBlank()) add(cls)
        }
    }.toTypedArray()

    Svg(
        viewBox = "0 -960 960 960",
        attrs = {
            attr("width", sizePx.toString())
            attr("height", sizePx.toString())
            attr("fill", "currentColor")
            attr("aria-hidden", "true")
            classes(*allClasses)
        },
    ) {
        Path(d = pathData)
    }
}

object MaterialIconPaths {
    const val MENU = "M120-240v-80h720v80H120Zm0-200v-80h720v80H120Zm0-200v-80h720v80H120Z"
    const val LIGHT_MODE = "M480-360q50 0 85-35t35-85q0-50-35-85t-85-35q-50 0-85 35t-35 85q0 50 35 85t85 35Zm0 80q-83 0-141.5-58.5T280-480q0-83 58.5-141.5T480-680q83 0 141.5 58.5T680-480q0 83-58.5 141.5T480-280ZM200-440H40v-80h160v80Zm720 0H760v-80h160v80ZM440-760v-160h80v160h-80Zm0 720v-160h80v160h-80ZM256-650l-101-97 57-59 96 100-52 56Zm492 496-97-101 53-55 101 97-57 59Zm-98-550 97-101 59 57-100 96-56-52ZM154-212l101-97 55 53-97 101-59-57Z"
    const val DARK_MODE = "M480-120q-150 0-255-105T120-480q0-150 105-255t255-105q14 0 27.5 1t26.5 3q-41 29-65.5 75.5T444-660q0 90 63 153t153 63q55 0 101-24.5t75-65.5q2 13 3 26.5t1 27.5q0 150-105 255T480-120Zm0-80q88 0 158-48.5T740-375q-20 5-40 8t-40 3q-123 0-209.5-86.5T364-660q0-20 3-40t8-40q-78 32-126.5 102T200-480q0 116 82 198t198 82Z"
    const val DELETE_SWEEP = "M600-240v-80h160v80H600Zm0-320v-80h280v80H600Zm0 160v-80h240v80H600ZM120-640H80v-80h160v-60h160v60h160v80h-40v360q0 33-23.5 56.5T440-200H200q-33 0-56.5-23.5T120-280v-360Zm80 0v360h240v-360H200Z"
    const val EXPAND_MORE = "M480-344 240-584l56-56 184 184 184-184 56 56-240 240Z"
    const val CONTENT_COPY = "M360-240q-33 0-56.5-23.5T280-320v-480q0-33 23.5-56.5T360-880h360q33 0 56.5 23.5T800-800v480q0 33-23.5 56.5T720-240H360Zm0-80h360v-480H360v480ZM200-80q-33 0-56.5-23.5T120-160v-560h80v560h440v80H200Z"
    const val CLOSE = "m256-200-56-56 224-224-224-224 56-56 224 224 224-224 56 56-224 224 224 224-56 56-224-224-224 224Z"
    const val SEARCH = "M784-120 532-372q-30 24-69 38t-83 14q-109 0-184.5-75.5T120-580q0-109 75.5-184.5T380-840q109 0 184.5 75.5T640-580q0 44-14 83t-38 69l252 252-56 56ZM380-400q75 0 127.5-52.5T560-580q0-75-52.5-127.5T380-760q-75 0-127.5 52.5T200-580q0 75 52.5 127.5T380-400Z"
    const val ARROW_FORWARD = "M647-440H160v-80h487L423-744l57-56 320 320-320 320-57-56 224-224Z"
}
