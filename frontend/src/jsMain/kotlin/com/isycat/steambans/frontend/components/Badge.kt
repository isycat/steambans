package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

enum class BadgeVariant(val cssClass: String) {
    VAC("m3-pill-vac"),
    GAME("m3-pill-game"),
    COMMUNITY("m3-pill-community"),
    ECONOMY("m3-pill-economy"),
    NO_BAN("m3-pill-no-ban"),
    SMURF("m3-pill-smurf"),
    SMURF_RECENT("m3-pill-smurf-recent"),
}

@Composable
fun Badge(
    variant: BadgeVariant,
    text: String,
    title: String? = null,
    strength: Double? = null,
) {
    Span(
        attrs = {
            classes("m3-pill", variant.cssClass)
            if (title != null) {
                title(title)
            }
            if (strength != null) {
                val brightness = 0.85 + strength * 0.15
                val saturate = 0.7 + strength * 0.6
                style {
                    property("filter", "brightness($brightness) saturate($saturate)")
                }
            }
        },
    ) {
        Text(text)
    }
}
