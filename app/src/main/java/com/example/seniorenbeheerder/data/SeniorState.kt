package com.example.seniorenbeheerder.data

import com.example.seniorenbeheerder.relay.RelayLink
import com.example.seniorenbeheerder.relay.RelayMessages
import com.example.seniorenbeheerder.relay.UpdateIndex

data class SeniorState(
    val phoneNumber: String = "",
    val batteryLevel: Int = 0,
    val volumeLevel: Int = 0,
    val mediaVolumeLevel: Int = 0,
    val brightnessLevel: Int = 5,
    val isSilentMode: Boolean = false,
    val lastLocationUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isSyncing: Boolean = false,
    val privacyReport: String? = null,
    val systemInfo: String? = null,
    val agendaToday: List<String> = emptyList(),
    val isPrivacyAccepted: Boolean = false,

    // What the relay adds over plain SMS. Each of these is null until the phone has actually
    // said it: a blank is the truth, and a zero would be a lie a son might act on.
    /** True once at least one state has arrived, so the screen can tell nothing from zero. */
    val hasState: Boolean = false,
    val isCharging: Boolean? = null,
    val doNotDisturb: String? = null,
    val accuracyMetres: Int? = null,
    /** When the position was taken. Without it a map pin looks the same at a minute and an hour. */
    val fixAtMillis: Long? = null,
    /** When the phone built the state it last sent. Null with [hasState]: it came with no usable time. */
    val lastSeenMillis: Long? = null,
    /** That state's time as the phone wrote it, to know the same report when it comes again. */
    val reportStamp: String? = null,
    val link: RelayLink.Status = RelayLink.Status.OFF,
    val isPhoneOnline: Boolean = false,
    /**
     * The fall watch, as the phone reports it. Null while the phone has not said: a switch drawn
     * off when nobody knows is the lie that matters most here, because it is the one a son would
     * act on by not acting.
     */
    val fallDetection: Boolean? = null,
    val fallSeconds: Int? = null,
    /** The church circle's radius in metres, or null when no circle is set. */
    val quietRadiusMetres: Int? = null,
    /** Whether the phone is inside the circle right now, and therefore on vibration. */
    val inQuietZone: Boolean? = null,
    /** The last answer the phone gave, whichever way it came back. */
    val lastReply: String? = null,
    /** One line about what just happened: the doorbell rang, the token was refused. */
    val notice: String? = null,
    val isRelayConfigured: Boolean = false,

    // Her maintenance lists, as the phone last reported them. Null until it has: an empty list
    // would say "she has no contacts", which is a different thing from "we do not know yet".
    val contacts: List<RelayMessages.Contact>? = null,
    val book: List<RelayMessages.BookEntry>? = null,
    val blocked: List<String>? = null,
    val alarms: List<RelayMessages.Alarm>? = null,
    /** What the relay keeps for her phone and the phone has not confirmed. */
    val waiting: List<RelayMessages.Pending> = emptyList(),

    /** The versions her phone says it runs, and how the last approved update stands. */
    val launcherCode: Long? = null,
    val launcherName: String? = null,
    val installerCode: Long? = null,
    val installerName: String? = null,
    val updateStatus: String? = null,
    /** What the last approval was for: "30 4", the launcher and its installer. */
    val approvedVersions: String? = null,
    /** The relay's word that this caregiver decides about new versions for her phone. */
    val mayApprove: Boolean = false,
    /** What the family's server has. Null until it could be read. */
    val updates: UpdateIndex? = null,
)
