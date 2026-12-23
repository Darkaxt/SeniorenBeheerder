package com.example.seniorenbeheerder.relay

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The decisions about a command that need no phone to check: where it goes, how long the relay
 * keeps it, and what may honestly be said about it.
 */
object Commands {

    /** Edits to her lists. The relay (LIST_EDITS in relay.py) keeps these a week, the rest an hour. */
    private val LIST_EDITS = setOf(
        "#CONTACT", "#CONTACT_WIJZIG", "#VERWIJDER_CONTACT", "#VOLGORDE", "#SOS", "#BEHEER",
        "#FOTO_WEG", "#BLOKKEER", "#DEBLOKKEER", "#WEKKER_WEG",
    )

    fun waitsAWeek(command: String): Boolean =
        command.trim().substringBefore(' ').uppercase() in LIST_EDITS

    enum class Doorbell { NO_NUMBER, RECENT, RUNG, FAILED }

    /** Ring once, not once per command: three taps while she sleeps are one text, not three. */
    fun shouldRing(number: String, lastRungAt: Long, now: Long): Doorbell? = when {
        number.isBlank() -> Doorbell.NO_NUMBER
        lastRungAt > 0 && now - lastRungAt < DOORBELL_QUIET_MS -> Doorbell.RECENT
        else -> null
    }

    /** What to say when the relay has stored something for a phone that is asleep. */
    fun storedNotice(waitsAWeek: Boolean, doorbell: Doorbell): String {
        val kept = if (waitsAWeek) {
            "Guardado en el servidor hasta 7 días; llegará cuando el teléfono se conecte."
        } else {
            "El teléfono duerme. Si no se conecta en una hora, esta orden se descarta."
        }
        return when (doorbell) {
            Doorbell.NO_NUMBER -> kept
            Doorbell.RECENT, Doorbell.RUNG -> "$kept Le hemos mandado un SMS para despertarlo."
            Doorbell.FAILED -> "$kept El SMS para despertarlo no salió."
        }
    }

    /** Address-book numbers come with spaces and dashes; the phone reads the last word as the number. */
    fun dialable(number: String): String = number.filter { it.isDigit() || it == '+' }

    /** A bare number of up to six digits would be read as a contact's id; spaced out it cannot be. */
    fun removalTarget(number: String): String {
        val digits = dialable(number)
        return if (digits.length <= 6) digits.toList().joinToString(" ") else digits
    }

    /** Whether the address and code can be used at all. OkHttp throws on what this refuses. */
    fun usableRelay(url: String, token: String): Boolean =
        url.startsWith("wss://") &&
            url.replaceFirst("wss://", "https://").toHttpUrlOrNull() != null &&
            token.length >= SHORTEST_CREDIBLE_TOKEN &&
            token.all { it in '!'..'~' }

    /** Short enough to be a typo, not a token. The relay issues 32 random bytes, base64url. */
    private const val SHORTEST_CREDIBLE_TOKEN = 24
    private const val DOORBELL_QUIET_MS = 60_000L
}
