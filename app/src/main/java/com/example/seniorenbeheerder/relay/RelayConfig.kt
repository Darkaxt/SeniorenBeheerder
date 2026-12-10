package com.example.seniorenbeheerder.relay

import android.content.Context

/**
 * Where the family's relay is, and this caregiver's own token for it.
 *
 * Each of the two or three caregivers installs this app with a token of their own, issued once
 * when the relay was set up. The token is not a password and there is no recovery: a lost one is
 * replaced by issuing another, which is a two-minute job on a family of four.
 *
 * It lives in the app's private preferences and goes out in exactly one place -- the
 * `Authorization` header of the WebSocket handshake. Never in a URL, never in a log, and never on
 * a screen after it has been typed.
 */
object RelayConfig {

    private const val PREFS = "senioren_beheerder"
    private const val KEY_URL = "relay_url"
    private const val KEY_TOKEN = "relay_token"

    /** Short enough to be a typo, not a token. The relay issues 32 random bytes, base64url. */
    private const val SHORTEST_CREDIBLE_TOKEN = 24

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun url(context: Context): String? = prefs(context).getString(KEY_URL, null)?.takeIf { it.isNotBlank() }

    /** Only the transport ever asks for this. */
    internal fun token(context: Context): String? =
        prefs(context).getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun isConfigured(context: Context): Boolean = url(context) != null && token(context) != null

    /**
     * Store the pair, or refuse it. Returns false for anything that cannot be a relay: the
     * address has to be `wss://`, because a token must not travel in the clear, and a token has
     * to be long enough to be one.
     */
    fun set(context: Context, url: String, token: String): Boolean {
        val cleanUrl = url.trim()
        val cleanToken = token.trim()
        if (!cleanUrl.startsWith("wss://")) return false
        if (cleanToken.length < SHORTEST_CREDIBLE_TOKEN) return false
        prefs(context).edit().putString(KEY_URL, cleanUrl).putString(KEY_TOKEN, cleanToken).apply()
        return true
    }

    /** For a caregiver who hands the phone on, or who was issued a new token. */
    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_URL).remove(KEY_TOKEN).apply()
    }
}
