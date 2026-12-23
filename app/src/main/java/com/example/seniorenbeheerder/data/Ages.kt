package com.example.seniorenbeheerder.data

import com.example.seniorenbeheerder.relay.RelayMessages
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * How old things are by this phone's clock. Her phone may have been off for days, and what the relay
 * then hands over is its last report: a position that was a minute old when she sent it is not a
 * minute old now.
 */
object Ages {

    /** Her phone reports every quarter of an hour; after this long, something keeps it from it. */
    const val REPORT_LATE_MS = 60 * 60 * 1000L

    /** How far ahead of ours her clock may run and still be believed. */
    private const val CLOCK_SLACK_MS = 2 * 60 * 1000L

    private val TIMESTAMP = Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z")

    /** The protocol's timestamps, ISO-8601 UTC to the second. Null for anything else. */
    internal fun millis(at: String): Long? = if (!TIMESTAMP.matches(at)) null else try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }
            .parse(at)?.time
    } catch (e: ParseException) {
        null
    }

    /**
     * When a report was made, or null when that cannot be known: an unreadable time, or one still to
     * come. A clock that runs ahead would make everything in the report look newer than it is.
     */
    internal fun reportedAt(at: String, now: Long): Long? =
        millis(at)?.takeIf { it <= now + CLOCK_SLACK_MS }?.coerceAtMost(now)

    /**
     * [state] with the time and position of a report.
     *
     * The relay hands over the same report again whenever it is asked. Its time is judged once, when
     * it first arrives: a report from the future would otherwise become a fresh one by waiting.
     */
    fun withReport(state: SeniorState, reported: RelayMessages.PhoneState, now: Long): SeniorState {
        val at = if (reported.at == state.reportStamp) state.lastSeenMillis else reportedAt(reported.at, now)
        return withPosition(state.copy(hasState = true, reportStamp = reported.at, lastSeenMillis = at), reported, at)
    }

    /**
     * Both coordinates, or neither: half of one position and half of another is a place she never
     * was. Accuracy and age belong to the position beside them.
     */
    private fun withPosition(state: SeniorState, reported: RelayMessages.PhoneState, at: Long?): SeniorState {
        val lat = reported.lat?.takeIf { it in -90.0..90.0 } ?: return state
        val lon = reported.lon?.takeIf { it in -180.0..180.0 } ?: return state
        val age = reported.fixAgeSeconds?.takeIf { it >= 0 }
        return state.copy(
            latitude = lat,
            longitude = lon,
            accuracyMetres = reported.accuracyMetres,
            fixAtMillis = if (at == null || age == null) null else at - age * 1000L,
        )
    }

    /** "hace 5 minutos". */
    fun ago(then: Long, now: Long): String {
        val seconds = ((now - then) / 1000).coerceAtLeast(0)
        // The singular is worth its own line. "Hace 1 minutos" is the kind of thing that makes a
        // worried person stop trusting the rest of the screen.
        return when {
            seconds < 60 -> "hace menos de un minuto"
            seconds < 120 -> "hace un minuto"
            seconds < 3600 -> "hace ${seconds / 60} minutos"
            seconds < 7200 -> "hace una hora"
            seconds < 86_400 -> "hace ${seconds / 3600} horas"
            seconds < 172_800 -> "hace un día"
            else -> "hace ${seconds / 86_400} días"
        }
    }
}
