package com.example.seniorenbeheerder.relay

import org.json.JSONArray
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
        /**
         * Her saved contacts, in the order she sees them. Null when the phone did not send the
         * list (an older launcher, or the list left out to fit the frame): keep what is shown.
         */
        val contacts: List<Contact>? = null,
        /** Address-book entries that are not saved contacts. */
        val book: List<BookEntry>? = null,
        val blocked: List<String>? = null,
        val alarms: List<Alarm>? = null,
        /** The versions running on her phone: the launcher and the app that installs updates. */
        val launcherCode: Long? = null,
        val launcherName: String? = null,
        val installerCode: Long? = null,
        val installerName: String? = null,
        val updateStatus: String? = null,
        val approvedVersions: String? = null,
    )

    data class Contact(
        val id: Long,
        val name: String,
        val number: String,
        /** Called and texted when she falls or presses SOS. */
        val sos: Boolean,
        /** May give the phone commands by SMS. */
        val command: Boolean,
        val order: Int,
        /** Eight hex digits naming the photo the phone has, or null for none. */
        val photo: String?,
    )

    data class BookEntry(val name: String, val number: String)

    data class Alarm(val id: Long, val hour: Int, val minute: Int, val label: String, val on: Boolean)

    /** Something the relay is keeping for the phone: a command, or a photo for [photoFor]. */
    data class Pending(val command: String?, val photoFor: Long?, val from: String)

    sealed interface Incoming {
        /** The relay accepted us. [phoneOnline] is whether the phone is connected right now. */
        data class Hello(val name: String, val phoneOnline: Boolean, val approves: Boolean = false) : Incoming

        data class State(val state: PhoneState) : Incoming

        /** An answer to a command, from the phone, broadcast to every caregiver. */
        data class Reply(val id: String, val text: String, val at: String?) : Incoming

        /** The phone was asleep. The command is stored; this is the cue to ring the doorbell. */
        data class Queued(val id: String) : Incoming

        /** Everything the phone has not confirmed yet, always the whole of it. */
        data class Waiting(val items: List<Pending>) : Incoming

        /** The phone arrived or left. */
        data class Phone(val online: Boolean) : Incoming

        data class Error(val code: String, val message: String) : Incoming

        /** Something newer than this app. Ignored on purpose rather than treated as a failure. */
        data class Unknown(val type: String) : Incoming
    }

    /** A contact photo: a JPEG, base64, for the saved contact [contact]. Relay only. */
    fun photo(id: String, contact: Long, jpegBase64: String): String =
        JSONObject().put("t", "photo").put("id", id).put("contact", contact).put("jpeg", jpegBase64).toString()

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
                approves = json.optBoolean("approves", false),
            )
            "state" -> Incoming.State(state(json))
            "reply" -> Incoming.Reply(
                id = json.optString("id"),
                text = json.optString("text"),
                at = json.optString("at").takeIf { it.isNotBlank() },
            )
            "queued" -> Incoming.Queued(json.optString("id"))
            "waiting" -> Incoming.Waiting(
                json.objects("cmds").orEmpty().map { Pending(it.optString("text"), null, it.optString("from")) } +
                    json.objects("photos").orEmpty().map { Pending(null, it.optLong("contact", -1), it.optString("from")) },
            )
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
        // Anything but a whole number of seconds is no age at all: a zero would say "just now".
        fixAgeSeconds = (json.opt("fix_age") as? Int)?.takeIf { it >= 0 },
        fallDetection = json.booleanOrNull("fall"),
        fallSeconds = json.intOrNull("fall_s"),
        quietRadiusMetres = json.intOrNull("quiet_r"),
        inQuietZone = json.booleanOrNull("quiet"),
        fresh = json.optBoolean("fresh", true),
        contacts = json.objects("contacts")?.mapNotNull { item ->
            val id = item.optLong("id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
            Contact(
                id = id,
                name = item.optString("n"),
                number = item.optString("p"),
                sos = item.optBoolean("sos", false),
                command = item.optBoolean("cmd", false),
                order = item.optInt("o", 0),
                photo = item.optString("ph").takeIf { it.isNotBlank() },
            )
        }?.sortedWith(compareBy({ it.order }, { it.id })),
        book = json.objects("book")?.map { BookEntry(it.optString("n"), it.optString("p")) },
        launcherCode = json.intOrNull("app")?.toLong(),
        launcherName = json.optString("app_n").takeIf { it.isNotBlank() },
        installerCode = json.intOrNull("fam")?.toLong(),
        installerName = json.optString("fam_n").takeIf { it.isNotBlank() },
        updateStatus = json.optString("upd").takeIf { it.isNotBlank() },
        approvedVersions = json.optString("upd_v").takeIf { it.isNotBlank() },
        blocked = json.optJSONArray("blocked")?.let { array ->
            (0 until array.length()).mapNotNull { array.optString(it).takeIf { s -> s.isNotBlank() } }
        },
        alarms = json.objects("alarms")?.mapNotNull { item ->
            val id = item.optLong("id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
            Alarm(id, item.optInt("h"), item.optInt("m"), item.optString("l"), item.optBoolean("on", true))
        },
    )

    private fun JSONObject.objects(key: String): List<JSONObject>? {
        val array: JSONArray = optJSONArray(key) ?: return null
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun JSONObject.intOrNull(key: String): Int? = if (has(key) && !isNull(key)) optInt(key) else null
    private fun JSONObject.doubleOrNull(key: String): Double? = if (has(key) && !isNull(key)) optDouble(key) else null
    private fun JSONObject.booleanOrNull(key: String): Boolean? = if (has(key) && !isNull(key)) optBoolean(key) else null
}
