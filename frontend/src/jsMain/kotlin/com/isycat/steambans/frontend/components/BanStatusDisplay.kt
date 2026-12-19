package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import com.isycat.steambans.shared.model.ProfileSummary
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

@Composable
fun BanStatusDisplay(summary: ProfileSummary) {
    val hasAnyBan = summary.vacBanned || summary.gameBans > 0 || summary.communityBanned || summary.hasEconomyBan
    if (!hasAnyBan) {
        Badge(
            variant = BadgeVariant.NO_BAN,
            text = "No Bans",
            title = "No permanent VAC, Game (Overwatch / VAC Live), Community, or Trade bans on Steam record. " +
                "Note: temporary VAC Live cooldowns are not exposed by the Steam Web API.",
        )
        return
    }

    if (summary.vacBanned) {
        val label = if (summary.vacBans > 1) "${summary.vacBans} VAC Bans" else "VAC Ban"
        Badge(
            variant = BadgeVariant.VAC,
            text = label,
            title = "Permanent Valve Anti-Cheat (VAC) ban on Steam record",
        )
    }

    if (summary.gameBans > 0) {
        val label = if (summary.gameBans > 1) "${summary.gameBans} Game Bans" else "Game Ban"
        Badge(
            variant = BadgeVariant.GAME,
            text = label,
            title = "Permanent Game Ban (includes CS2 Overwatch and permanent VAC Live bans; " +
                "temporary VAC Live cooldowns are not exposed by the Steam Web API)",
        )
    }

    if (summary.communityBanned) {
        Badge(
            variant = BadgeVariant.COMMUNITY,
            text = "Community Ban",
            title = "Account has a Steam Community ban",
        )
    }

    if (summary.hasEconomyBan) {
        val isProbation = summary.economyBan.equals("probation", ignoreCase = true)
        Badge(
            variant = BadgeVariant.ECONOMY,
            text = if (isProbation) "Trade Probation" else "Trade Ban",
            title = if (isProbation) {
                "Account is on Steam trading probation"
            } else {
                "Account has a Steam economy / trading ban"
            },
        )
    }

    if (summary.vacBanned || summary.gameBans > 0) {
        val totalBans = (if (summary.vacBanned) maxOf(1, summary.vacBans) else 0) + summary.gameBans
        val daysText = if (summary.daysSinceLastBan == 1) "1 day ago" else "${summary.daysSinceLastBan} days ago"
        val detail = if (totalBans > 1) {
            "($daysText, $totalBans total)"
        } else {
            "($daysText)"
        }
        Span(attrs = { classes("sb-ban-detail-text") }) {
            Text(detail)
        }
    }
}
