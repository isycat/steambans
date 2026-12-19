package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.isycat.steambans.frontend.data.SteamCache
import com.isycat.steambans.frontend.state.AppTheme
import com.isycat.steambans.frontend.state.M3ResponsiveState
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

@Composable
fun Menu(
    theme: AppTheme,
    responsive: M3ResponsiveState,
    onToggleTheme: () -> Unit,
    onToast: (String) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }

    Div(attrs = { classes("sb-menu-anchor") }) {
        Button(
            attrs = {
                id("menuToggle")
                type(ButtonType.Button)
                attr("aria-label", "Menu")
                attr("aria-expanded", isOpen.toString())
                classes("m3-icon-btn", "m3-tonal", responsive.densityClass)
                onClick { isOpen = !isOpen }
            },
        ) {
            MaterialIcon(MaterialIconPaths.MENU, sizePx = 20)
        }

        if (isOpen) {
            Div(
                attrs = {
                    classes("sb-menu-backdrop")
                    onClick { isOpen = false }
                },
            )
            Div(attrs = { classes("m3-menu") }) {
                Button(
                    attrs = {
                        type(ButtonType.Button)
                        classes("m3-menu-item")
                        onClick {
                            onToggleTheme()
                            isOpen = false
                        }
                    },
                ) {
                    Span(attrs = { classes("m3-menu-item-icon") }) {
                        MaterialIcon(
                            if (theme == AppTheme.DARK) MaterialIconPaths.LIGHT_MODE else MaterialIconPaths.DARK_MODE,
                            sizePx = 18,
                        )
                    }
                    Span {
                        Text(if (theme == AppTheme.DARK) "Switch to light mode" else "Switch to dark mode")
                    }
                }

                Button(
                    attrs = {
                        type(ButtonType.Button)
                        classes("m3-menu-item")
                        onClick {
                            val count = SteamCache.clearCache()
                            isOpen = false
                            onToast("Cleared $count cached entries")
                        }
                    },
                ) {
                    Span(attrs = { classes("m3-menu-item-icon") }) {
                        MaterialIcon(MaterialIconPaths.DELETE_SWEEP, sizePx = 18)
                    }
                    Span {
                        Text("Clear Cache")
                    }
                }
            }
        }
    }
}
