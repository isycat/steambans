package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import org.jetbrains.compose.web.attributes.ATarget
import org.jetbrains.compose.web.attributes.target
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Img

@Composable
private fun ExternalLinkButton(
    href: String,
    title: String,
    iconUrl: String,
    alt: String,
) {
    A(
        href = href,
        attrs = {
            target(ATarget.Blank)
            attr("rel", "noopener noreferrer")
            title(title)
            classes("m3-icon-btn", "sb-ext-link")
        },
    ) {
        Img(
            src = iconUrl,
            alt = alt,
            attrs = {
                classes("sb-ext-link-icon")
                attr("loading", "lazy")
                attr("decoding", "async")
                attr("referrerpolicy", "no-referrer")
                attr("width", "18")
                attr("height", "18")
            },
        )
    }
}

@Composable
fun ProfileLinks(steamId64: String) {
    Div(attrs = { classes("sb-profile-links") }) {
        ExternalLinkButton(
            href = "https://www.faceit.com/en/search/player/$steamId64",
            title = "Faceit",
            iconUrl = "https://www.faceit.com/favicon.ico",
            alt = "Faceit",
        )
        ExternalLinkButton(
            href = "https://csstats.gg/player/$steamId64",
            title = "CSStats.gg",
            iconUrl = "https://csstats.gg/favicon.ico",
            alt = "CSStats.gg",
        )
        ExternalLinkButton(
            href = "https://leetify.com/app/profile/$steamId64",
            title = "Leetify",
            iconUrl = "https://leetify.com/favicon.ico",
            alt = "Leetify",
        )
        ExternalLinkButton(
            href = "https://cstracker.gg/players/$steamId64",
            title = "CSTracker.gg",
            iconUrl = "https://cstracker.gg/favicon.ico",
            alt = "CSTracker.gg",
        )
    }
}
