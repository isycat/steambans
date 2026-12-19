package com.isycat.steambans.shared.logic

import com.isycat.steambans.shared.model.ProfileSummary
import kotlin.math.roundToInt

data class SimpleDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
)

object AccountAgeFormatter {
    private val monthShortNames = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )

    /**
     * Converts Unix epoch seconds (UTC) into a Gregorian calendar date using
     * Howard Hinnant's civil-from-days algorithm.
     */
    fun epochSecondsToDate(epochSeconds: Long): SimpleDate {
        val days = floorDiv(epochSeconds, 86400L)
        val z = days + 719468L
        val era = (if (z >= 0L) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + (if (mp < 10L) 3L else -9L)
        val finalYear = y + (if (m <= 2L) 1L else 0L)
        return SimpleDate(finalYear.toInt(), m.toInt(), d.toInt())
    }

    private fun floorDiv(a: Long, b: Long): Long {
        val q = a / b
        val r = a % b
        return if (r != 0L && (a < 0L) != (b < 0L)) q - 1L else q
    }

    fun getYearsBetween(fromDate: SimpleDate, toDate: SimpleDate): Int {
        var years = toDate.year - fromDate.year
        val monthDiff = toDate.month - fromDate.month
        val dayDiff = toDate.day - fromDate.day
        if (monthDiff < 0 || (monthDiff == 0 && dayDiff < 0)) {
            years--
        }
        return years
    }

    fun getMonthsBetween(fromDate: SimpleDate, toDate: SimpleDate): Int {
        var months = (toDate.year - fromDate.year) * 12 + (toDate.month - fromDate.month)
        if (toDate.day < fromDate.day) {
            months--
        }
        return months
    }

    fun getAccountAgeLabel(fromDate: SimpleDate, toDate: SimpleDate): String {
        val months = getMonthsBetween(fromDate, toDate)
        if (months < 1) {
            return "<1 month"
        }
        if (months < 12) {
            return "$months month${if (months != 1) "s" else ""}"
        }
        val years = (months / 12.0).roundToInt()
        return "$years year${if (years != 1) "s" else ""}"
    }

    fun formatUsDate(date: SimpleDate): String {
        val monthName = monthShortNames[date.month - 1]
        return "$monthName ${date.day}, ${date.year}"
    }

    fun formatDateWithAge(timestampSeconds: Long, currentEpochSeconds: Long): String {
        val fromDate = epochSecondsToDate(timestampSeconds)
        val toDate = epochSecondsToDate(currentEpochSeconds)
        val ageLabel = getAccountAgeLabel(fromDate, toDate)
        return "${formatUsDate(fromDate)} ($ageLabel)"
    }

    fun formatPlaytime(minutes: Int?): String {
        if (minutes == null || minutes <= 0) return "—"
        val hours = minutes / 60
        if (hours < 1) return "$minutes min"
        return "${formatWithCommas(hours)} hrs"
    }

    fun formatWithCommas(value: Int): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val sb = StringBuilder()
        var count = 0
        for (i in str.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) {
                sb.append(',')
            }
            sb.append(str[i])
            count++
        }
        return sb.reverse().toString()
    }

    fun formatPercentage(count: Int, total: Int): String {
        if (total <= 0) return ""
        val pct = ((count.toDouble() / total.toDouble()) * 100.0).roundToInt()
        return "($pct%)"
    }

    fun generateTextSummary(summary: ProfileSummary): String {
        val sb = StringBuilder()
        sb.append("${summary.id64}:")

        if (summary.vacBanned || summary.gameBans > 0 || summary.communityBanned || summary.hasEconomyBan) {
            val banParts = mutableListOf<String>()
            if (summary.vacBanned && summary.vacBans > 0) {
                banParts.add("${summary.vacBans} VAC ban${if (summary.vacBans != 1) "s" else ""}")
            } else if (summary.vacBanned) {
                banParts.add("VAC banned")
            }
            if (summary.gameBans > 0) {
                banParts.add("${summary.gameBans} Game Ban${if (summary.gameBans != 1) "s" else ""}")
            }
            if (summary.communityBanned) {
                banParts.add("Community Ban")
            }
            if (summary.hasEconomyBan) {
                val econLabel = if (summary.economyBan.equals("probation", ignoreCase = true)) {
                    "Trade Probation"
                } else {
                    "Trade Ban"
                }
                banParts.add(econLabel)
            }
            sb.append(' ').append(banParts.joinToString(", ")).append(" on record")
        } else {
            sb.append(" No Bans on record")
        }

        summary.timeCreated?.let { ts ->
            val date = epochSecondsToDate(ts)
            val formatted = formatUsDate(date).replace(",", "")
            sb.append(", created ").append(formatted)
        }

        val friendBanParts = mutableListOf<String>()
        if (summary.friendVacCount > 0) {
            friendBanParts.add(
                "${summary.friendVacCount} VAC ban${if (summary.friendVacCount != 1) "s" else ""}" +
                    formatPercentage(summary.friendVacCount, summary.friendCount),
            )
        }
        if (summary.friendGameCount > 0) {
            friendBanParts.add(
                "${summary.friendGameCount} Game Ban${if (summary.friendGameCount != 1) "s" else ""}" +
                    formatPercentage(summary.friendGameCount, summary.friendCount),
            )
        }

        sb.append(". Friends: ")
        sb.append(if (friendBanParts.isNotEmpty()) friendBanParts.joinToString(", ") else "No bans listed")
        return sb.toString()
    }
}
