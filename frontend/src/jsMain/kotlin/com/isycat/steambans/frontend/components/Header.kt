package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.H1
import org.jetbrains.compose.web.dom.Header as HtmlHeader
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

@Composable
fun Header() {
    HtmlHeader(attrs = { classes("sb-header") }) {
        H1(attrs = { classes("sb-title") }) {
            A(href = "/", attrs = { classes("sb-title-link") }) {
                Text("Steam VAC & Friends Checker")
            }
        }
        P(attrs = { classes("sb-subtitle") }) {
            Text("Enter a Steam profile ")
            Span(attrs = { classes("sb-subtitle-strong") }) { Text("vanity name") }
            Text(", a full ")
            Span(attrs = { classes("sb-subtitle-strong") }) { Text("profile URL") }
            Text(", or a ")
            Span(attrs = { classes("sb-subtitle-strong") }) { Text("Steam ID") }
            Text(" (64/32/SteamID/SteamID3).")
        }
    }
}
