package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.isycat.steambans.frontend.state.M3ResponsiveState
import com.isycat.steambans.shared.logic.AccountAgeFormatter
import com.isycat.steambans.shared.logic.SmurfMatcher
import com.isycat.steambans.shared.logic.SteamInputParser
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SmurfMatchType
import kotlinx.browser.document
import kotlinx.browser.window
import org.jetbrains.compose.web.attributes.ATarget
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.target
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Li
import org.jetbrains.compose.web.dom.Section
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Ul
import org.w3c.dom.HTMLElement
import org.w3c.dom.Node
import org.w3c.dom.events.Event
import kotlin.js.Date

@Composable
fun ProfileSection(
    summary: ProfileSummary?,
    friends: List<FriendData>,
    friendsEmptyMessage: String? = null,
    isLoading: Boolean,
    responsive: M3ResponsiveState,
    onToast: (String) -> Unit,
    onSelectFriend: ((String) -> Unit)? = null,
) {
    var isRecentNamesOpen by remember { mutableStateOf(false) }
    var recentNamesElement by remember { mutableStateOf<HTMLElement?>(null) }

    val friendsAnalysis = remember(friends, summary) {
        if (summary == null) null else SmurfMatcher.analyzeFriends(friends, summary)
    }
    val smurfMatch = friendsAnalysis?.strongestMatch

    DisposableEffect(recentNamesElement) {
        val listener: (Event) -> Unit = { event ->
            val target = event.target as? Node
            val container = recentNamesElement
            if (container != null && target != null && !container.contains(target)) {
                isRecentNamesOpen = false
            }
        }
        document.addEventListener("pointerdown", listener)
        onDispose {
            document.removeEventListener("pointerdown", listener)
        }
    }

    fun copySummary() {
        val current = summary ?: return
        val text = AccountAgeFormatter.generateTextSummary(current)
        try {
            window.navigator.clipboard.writeText(text).then(
                onFulfilled = { onToast("Summary copied to clipboard!") },
                onRejected = {
                    onToast("Failed to copy to clipboard. Make sure you are using HTTPS or localhost.")
                },
            )
        } catch (_: Throwable) {
            onToast("Failed to copy to clipboard. Make sure you are using HTTPS or localhost.")
        }
    }

    val nowEpochSeconds = (Date.now() / 1000.0).toLong()

    Section(attrs = { classes("m3-card", "m3-card-profile") }) {
        Div(attrs = { classes("sb-profile-header") }) {
            Div(attrs = { classes("sb-profile-title-group") }) {
                val safeProfileUrl = SteamInputParser.sanitizeSteamProfileUrl(
                    profileUrl = summary?.profileUrl,
                    fallbackSteamId64 = summary?.id64,
                )
                A(
                    href = safeProfileUrl,
                    attrs = {
                        target(ATarget.Blank)
                        attr("rel", "noopener noreferrer")
                        classes("sb-profile-name")
                    },
                ) {
                    Text(summary?.persona ?: "Account Summary")
                }

                if (summary != null) {
                    Div(
                        attrs = {
                            classes("sb-recent-wrapper")
                            ref { element ->
                                recentNamesElement = element
                                onDispose { recentNamesElement = null }
                            }
                        },
                    ) {
                        Button(
                            attrs = {
                                type(ButtonType.Button)
                                classes("m3-icon-btn", "sb-recent-btn")
                                title("Recent names")
                                attr("aria-label", "Show recent names")
                                attr("aria-expanded", isRecentNamesOpen.toString())
                                onClick { isRecentNamesOpen = !isRecentNamesOpen }
                            },
                        ) {
                            if (isRecentNamesOpen) {
                                MaterialIcon(MaterialIconPaths.EXPAND_MORE, 18, "sb-recent-arrow", "is-open")
                            } else {
                                MaterialIcon(MaterialIconPaths.EXPAND_MORE, 18, "sb-recent-arrow")
                            }
                        }

                        if (isRecentNamesOpen) {
                            Div(attrs = { classes("sb-recent-menu") }) {
                                if (summary.recentNames.isNotEmpty()) {
                                    Ul(attrs = { classes("sb-recent-list") }) {
                                        for (name in summary.recentNames) {
                                            Li(attrs = { classes("sb-recent-item") }) {
                                                Text(name)
                                            }
                                        }
                                    }
                                } else {
                                    Div(attrs = { classes("sb-recent-empty") }) {
                                        Text("No recent names")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (summary != null) {
                ProfileLinks(steamId64 = summary.id64)
            }
        }

        if (summary != null) {
            Div(attrs = { classes("sb-badge-row") }) {
                if (smurfMatch != null) {
                    Badge(
                        variant = if (smurfMatch.type == SmurfMatchType.DIRECT) {
                            BadgeVariant.SMURF
                        } else {
                            BadgeVariant.SMURF_RECENT
                        },
                        strength = smurfMatch.strength,
                        title = smurfMatch.reason ?: if (smurfMatch.type == SmurfMatchType.DIRECT) {
                            "Has friend(s) with current names similar to this profile"
                        } else {
                            "Has friend(s) matching recent names or custom URLs"
                        },
                        text = if (smurfMatch.type == SmurfMatchType.DIRECT) {
                            "Smurf?"
                        } else {
                            "Smurf? · recent name"
                        },
                    )
                }
                BanStatusDisplay(summary = summary)
            }
        }

        if (isLoading) {
            Div(attrs = { classes("sb-loading-box") }) {
                Div(attrs = { classes("m3-spinner") })
            }
        } else {
            if (summary != null) {
                Div(attrs = { classes("sb-meta-row") }) {
                    Div(attrs = { classes("sb-meta-grid") }) {
                        Div {
                            Div(attrs = { classes("sb-meta-term") }) { Text("Account Age") }
                            Div(attrs = { classes("sb-meta-value") }) {
                                val formattedAge = summary.timeCreated?.let {
                                    AccountAgeFormatter.formatDateWithAge(it, nowEpochSeconds)
                                } ?: "—"
                                Text(formattedAge)
                            }
                        }
                        Div {
                            Div(attrs = { classes("sb-meta-term") }) { Text("CS2 Playtime") }
                            Div(attrs = { classes("sb-meta-value") }) {
                                Text(AccountAgeFormatter.formatPlaytime(summary.cs2PlaytimeMinutes))
                            }
                        }
                    }

                    Button(
                        attrs = {
                            type(ButtonType.Button)
                            title("Copy text summary to clipboard")
                            attr("aria-label", "Copy text summary to clipboard")
                            classes("m3-icon-btn", "m3-tonal", responsive.densityClass)
                            onClick { copySummary() }
                        },
                    ) {
                        MaterialIcon(MaterialIconPaths.CONTENT_COPY, sizePx = 18)
                    }
                }
            }
        }
    }

    if (!isLoading && summary != null) {
        Section(attrs = { classes("sb-friends-section") }) {
            FriendsList(
                friends = friends,
                mainProfile = summary,
                analysis = friendsAnalysis,
                emptyMessage = friendsEmptyMessage,
                onSelectFriend = onSelectFriend,
            )
        }
    }
}
