package com.example.seniorenbeheerder.relay

import org.json.JSONObject

/**
 * The wire format, as PROTOCOL.md defines it. Three codebases have to agree on this one --
 * the phone, the relay and this app -- so it is written out plainly and pinned by tests rather
 * than inferred from whatever happens to arrive.
 *
 * Every field of a state except `at` may be absent, and absent means the phone did not know.
 * Never zero, never a default: "no location permission" and "at the north pole" are not the same
 * answer, and a son reading a battery of 0% because the phone said nothing would act on a lie.
 */
object RelayMessages {

    /** What the phone last said about itself. */
    data class PhoneState(
        val at: String,
        val battery: Int? = null,
        val charging: Boolean? = null,
        val ringer: Int? = null,
        val silent: Boolean? = null,
        val dnd: String? = null,
        val lat: Double? = null,
        val lon: Double? = null,
        val accuracyMetres: Int? = null,
        val fixAgeSeconds: Int? = null,
        /** Whether fall detection is switched on, and how long its countdown is. */
        val fallDetection: Boolean? = null,
        val fallSeconds: Int? = null,
        /** The church circle's radius in metres. Null means no circle is set at all. */
        val quietRadiusMetres: Int? = null,
        /** Whether the phone is inside that circle right now, and so on vibration. */
        val inQuietZone: Boolean? = null,
        /** False when this is the stored state rather than something the phone just said. */
        val fresh: Boolean = true,
    )

    sealed interface Incoming {
        /** The relay accepted us. [phoneOnline] is whether the phone is connected right now. */
        data class Hello(val name: String, val phoneOnline: Boolean) : Incoming

        data class State(val state: PhoneState) : Incoming

        /** An answer to a command, from the phone, broadcast to every caregiver. */
        data class Reply(val id: String, val text: String, val at: String?) : Incoming

        /** The phone was asleep. The command is stored; this is the cue to ring the doorbell. */
        data class Queued(val id: String) : Incoming

        /** The phone arrived or left. */
        data class Phone(val online: Boolean) : Incoming

        data class Error(val code: String, val message: String) : Incoming

        /** Something newer than this app. Ignored on purpose rather than treated as a failure. */
        data class Unknown(val type: String) : Incoming
    }

    fun command(id: String, text: String): String =
        JSONObject().put("t", "cmd").put("id", id).put("text", text).toString()

    /** Ask for the last known state without waking the phone. */
    fun stateRequest(): String = JSONObject().put("t", "state?").toString()

    /**
     * The relay closes anything it has not heard from in ninety seconds, and it counts only
     * messages, not protocol-level ping frames. So the keepalive has to be this one.
     */
    fun ping(): String = JSONObject().put("t", "ping").toString()

    fun decode(raw: String): Incoming {
        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return Incoming.Error("bad_json", "unreadable frame")
        return when (val type = json.optString("t")) {
            "hello" -> Incoming.Hello(
                name = json.optString("name"),
                phoneOnline = json.optBoolean("phone_online", false),
            )
            "state" -> Incoming.State(state(json))
            "reply" -> Incoming.Reply(
                id = json.optString("id"),
                text = json.optString("text"),
                at = json.optString("at").takeIf { it.isNotBlank() },
            )
            "queued" -> Incoming.Queued(json.optString("id"))
            "phone" -> Incoming.Phone(json.optBoolean("online", false))
            "error" -> Incoming.Error(json.optString("code"), json.optString("msg"))
            "ping" -> Incoming.Unknown("ping")
            else -> Incoming.Unknown(type)
        }
    }

    private fun state(json: JSONObject) = PhoneState(
        at = json.optString("at"),
        battery = json.intOrNull("battery"),
        charging = json.booleanOrNull("charging"),
        ringer = json.intOrNull("ringer"),
        silent = json.booleanOrNull("silent"),
        dnd = json.optString("dnd").takeIf { it.isNotBlank() },
        lat = json.doubleOrNull("lat"),
        lon = json.doubleOrNull("lon"),
        accuracyMetres = json.intOrNull("acc"),
        fixAgeSeconds = json.intOrNull("fix_age"),
        fallDetection = json.booleanOrNull("fall"),
        fallSeconds = json.intOrNull("fall_s"),
        quietRadiusMetres = json.intOrNull("quiet_r"),
        inQuietZone = json.booleanOrNull("quiet"),
        fresh = json.optBoolean("fresh", true),
    )

    private fun JSONObject.intOrNull(key: String): Int? = if (has(key) && !isNull(key)) optInt(key) else null
    private fun JSONObject.doubleOrNull(key: String): Double? = if (has(key) && !isNull(key)) optDouble(key) else null
    private fun JSONObject.booleanOrNull(key: String): Boolean? = if (has(key) && !isNull(key)) optBoolean(key) else null
}
