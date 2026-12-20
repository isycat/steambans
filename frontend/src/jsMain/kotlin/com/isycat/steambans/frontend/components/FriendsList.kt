package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.isycat.steambans.shared.logic.AccountAgeFormatter
import com.isycat.steambans.shared.logic.SmurfMatcher
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SmurfMatch
import com.isycat.steambans.shared.model.SmurfMatchType
import org.jetbrains.compose.web.attributes.ATarget
import org.jetbrains.compose.web.attributes.target
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.Li
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Ul

@Composable
fun FriendsList(
    friends: List<FriendData>,
    mainProfile: ProfileSummary,
    analysis: SmurfMatcher.FriendsAnalysis? = null,
    emptyMessage: String? = null,
    onSelectFriend: ((String) -> Unit)? = null,
) {
    if (friends.isEmpty()) {
        Div(attrs = { classes("sb-empty-state") }) {
            Text(emptyMessage ?: "No friends data loaded")
        }
        return
    }

    val resolvedAnalysis = analysis ?: remember(friends, mainProfile) {
        SmurfMatcher.analyzeFriends(friends, mainProfile)
    }
    val vacCount = resolvedAnalysis.vacCount
    val gameCount = resolvedAnalysis.gameCount
    val sortedFriends = resolvedAnalysis.sortedFriends
    val matchesById = resolvedAnalysis.matchesById

    Div(attrs = { classes("sb-friends-header") }) {
        H2(attrs = { classes("sb-friends-title") }) {
            Text("Friends List")
        }
        Div(attrs = { classes("sb-friends-stats") }) {
            Span {
                Text("${friends.size} friends listed")
            }
            if (vacCount > 0) {
                val pct = AccountAgeFormatter.formatPercentage(vacCount, friends.size)
                Badge(
                    variant = BadgeVariant.VAC,
                    text = "$vacCount VAC ban${if (vacCount != 1) "s" else ""} $pct",
                )
            }
            if (gameCount > 0) {
                val pct = AccountAgeFormatter.formatPercentage(gameCount, friends.size)
                Badge(
                    variant = BadgeVariant.GAME,
                    text = "$gameCount Game Ban${if (gameCount != 1) "s" else ""} $pct",
                )
            }
        }
    }

    Ul(attrs = { classes("sb-friend-list") }) {
        for (friend in sortedFriends) {
            key(friend.player.steamid) {
                FriendListItem(
                    friend = friend,
                    smurfMatch = matchesById[friend.player.steamid],
                    onSelectFriend = onSelectFriend,
                )
            }
        }
    }
}

@Composable
private fun FriendListItem(
    friend: FriendData,
    smurfMatch: SmurfMatch?,
    onSelectFriend: ((String) -> Unit)? = null,
) {
    val profilePath = "/${friend.player.steamid}"

    Li(attrs = { classes("sb-friend-entry") }) {
        Div(attrs = { classes("sb-friend-row") }) {
            Div(attrs = { classes("sb-friend-info") }) {
                A(
                    href = profilePath,
                    attrs = {
                        classes("sb-friend-name")
                        if (onSelectFriend != null) {
                            onClick { event ->
                                // Preserve native middle/Ctrl/Cmd/Shift-click for opening in new tab/window
                                if (!event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey && event.button.toInt() == 0) {
                                    event.preventDefault()
                                    onSelectFriend(friend.player.steamid)
                                }
                            }
                        }
                    },
                ) {
                    Text(friend.player.personaname)
                }
                A(
                    href = "https://steamcommunity.com/profiles/${friend.player.steamid}",
                    attrs = {
                        target(ATarget.Blank)
                        attr("rel", "noopener noreferrer")
                        classes("sb-friend-id")
                    },
                ) {
                    Text(friend.player.steamid)
                }
            }

            Div(attrs = { classes("sb-friend-badges") }) {
                if (friend.bans.vacBanned) {
                    val vacLabel = if (friend.bans.numberOfVacBans > 1) {
                        "${friend.bans.numberOfVacBans} VAC"
                    } else {
                        "VAC"
                    }
                    val daysLabel = if (friend.bans.daysSinceLastBan == 1) {
                        "1 day ago"
                    } else {
                        "${friend.bans.daysSinceLastBan} days ago"
                    }
                    Badge(
                        variant = BadgeVariant.VAC,
                        text = vacLabel,
                        title = "VAC ban on record (last ban $daysLabel)",
                    )
                }
                if (friend.bans.numberOfGameBans > 0) {
                    val gameLabel = if (friend.bans.numberOfGameBans > 1) {
                        "${friend.bans.numberOfGameBans} Game Bans"
                    } else {
                        "Game Ban"
                    }
                    val daysLabel = if (friend.bans.daysSinceLastBan == 1) {
                        "1 day ago"
                    } else {
                        "${friend.bans.daysSinceLastBan} days ago"
                    }
                    Badge(
                        variant = BadgeVariant.GAME,
                        text = gameLabel,
                        title = "Game ban on record — includes CS2 Overwatch / permanent VAC Live bans (last ban $daysLabel)",
                    )
                }
                if (friend.bans.communityBanned) {
                    Badge(
                        variant = BadgeVariant.COMMUNITY,
                        text = "Community Ban",
                        title = "Steam Community ban on record",
                    )
                }
                val hasEconBan = friend.bans.economyBan.isNotBlank() &&
                    !friend.bans.economyBan.equals("none", ignoreCase = true)
                if (hasEconBan) {
                    val isProbation = friend.bans.economyBan.equals("probation", ignoreCase = true)
                    Badge(
                        variant = BadgeVariant.ECONOMY,
                        text = if (isProbation) "Trade Probation" else "Trade Ban",
                        title = if (isProbation) "Steam trading probation" else "Steam economy / trading ban",
                    )
                }
                when (smurfMatch?.type) {
                    SmurfMatchType.DIRECT -> {
                        Badge(
                            variant = BadgeVariant.SMURF,
                            text = "Potential Smurf",
                            strength = smurfMatch.strength,
                            title = smurfMatch.reason
                                ?: "Current name matches or is similar to the viewed profile name",
                        )
                    }
                    SmurfMatchType.RECENT -> {
                        Badge(
                            variant = BadgeVariant.SMURF_RECENT,
                            text = "Recent Name Match",
                            strength = smurfMatch.strength,
                            title = smurfMatch.reason
                                ?: "Matches recent name or custom URL history between profiles",
                        )
                    }
                    null -> Unit
                }
            }
        }
    }
}
