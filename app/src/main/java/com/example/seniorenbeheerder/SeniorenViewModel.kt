package com.example.seniorenbeheerder

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.seniorenbeheerder.data.Ages
import com.example.seniorenbeheerder.relay.AppUpdates
import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.relay.RelayConfig
import com.example.seniorenbeheerder.relay.RelayLink
import com.example.seniorenbeheerder.relay.RelayMessages
import com.example.seniorenbeheerder.sms.SmsSender
import com.example.seniorenbeheerder.sms.applyLegacyReply
import com.example.seniorenbeheerder.relay.ContactPhotos

class SeniorenViewModel(context: Context) : ViewModel(), RelayLink.Listener {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("senioren_beheerder", Context.MODE_PRIVATE)

    var state by mutableStateOf(
        SeniorState(
            phoneNumber = prefs.getString("phone_number", "") ?: "",
            isPrivacyAccepted = prefs.getBoolean("privacy_accepted", false),
            isRelayConfigured = RelayConfig.isConfigured(app),
        )
    )
        private set

    private val smsSender = SmsSender(app)
    private val link = RelayLink(app, smsSender).apply { phoneNumber = state.phoneNumber }

    /** Counts the questions for new versions, so that a late answer to an old one is dropped. */
    private var lookups = 0

    fun acceptPrivacy() {
        state = state.copy(isPrivacyAccepted = true)
        prefs.edit().putBoolean("privacy_accepted", true).apply()
    }

    /** Her phone may have no SIM yet. Ask once; after "later" the number is set from the dashboard. */
    fun needsPhoneNumber(): Boolean =
        state.phoneNumber.isEmpty() && !prefs.getBoolean("phone_number_later", false)

    fun postponePhoneNumber() {
        prefs.edit().putBoolean("phone_number_later", true).apply()
    }

    fun updatePhoneNumber(number: String) {
        state = state.copy(phoneNumber = number)
        link.phoneNumber = number
        prefs.edit().putString("phone_number", number).apply()
    }

    /**
     * Point this caregiver's app at the family's relay. Returns false for an address that is not
     * `wss://` or a token too short to be one, which is the whole of the validation there is:
     * the relay itself is the only thing that can say whether a token is right, and it says so
     * by refusing the handshake.
     */
    fun setRelay(url: String, token: String): Boolean {
        val stored = RelayConfig.set(app, url, token)
        if (stored) {
            link.close()
            startAfresh()
            connect()
        }
        return stored
    }

    fun forgetRelay() {
        link.close()
        RelayConfig.clear(app)
        startAfresh()
    }

    /** What one server said about a phone, offered or allowed, says nothing about another. */
    private fun startAfresh() {
        lookups++
        state = SeniorState(
            phoneNumber = state.phoneNumber,
            isPrivacyAccepted = state.isPrivacyAccepted,
            isRelayConfigured = RelayConfig.isConfigured(app),
        )
    }

    /** Let her phone install the versions on the screen. */
    fun approveUpdate() {
        val command = state.updates?.approval(state.launcherCode, state.installerCode, System.currentTimeMillis() / 1000)
            ?: return
        val sent = link.send(command, bySms = false)
        state = state.copy(isSyncing = sent.awaitsReply, notice = sent.notice)
    }

    fun relayUrl(): String = RelayConfig.url(app).orEmpty()

    /** Called when a screen comes to the front: the socket is open only while someone is looking. */
    fun connect() {
        link.open(this)
        if (RelayConfig.isConfigured(app)) {
            val asked = ++lookups
            // An answer from a server that was forgotten or replaced meanwhile is no longer one.
            AppUpdates.look(app) { if (asked == lookups) state = state.copy(updates = it) }
        }
    }

    fun disconnect() {
        link.close()
        // Nothing can answer over a closed socket.
        state = state.copy(isSyncing = false)
    }

    fun refresh() = link.refresh()

    fun sendCommand(command: String) {
        val sent = link.send(command)
        // Show the new order at once: the next move has to start from it, not from the phone's
        // last report, or two moves made while she sleeps would undo each other.
        val contacts = command.takeIf { it.startsWith("#VOLGORDE ") }?.let { order ->
            val ids = order.split(" ").drop(1).mapNotNull { it.toLongOrNull() }
            state.contacts?.sortedBy { contact -> ids.indexOf(contact.id).let { if (it < 0) ids.size else it } }
        } ?: state.contacts
        state = state.copy(
            contacts = contacts,
            isSyncing = sent.awaitsReply, notice = sent.notice)
    }

    /**
     * Send a picture as the photo of a saved contact. The picture is cropped and shrunk here, on
     * a worker thread; photos go only over the relay, never by SMS. [capture] names the camera's
     * own file, which has no use afterwards; a picture from the gallery has none.
     */
    fun sendPhoto(contactId: Long, picture: Uri, capture: String?) {
        state = state.copy(notice = "Preparando la foto…")
        Thread {
            val prepared = runCatching { ContactPhotos.prepare(app, picture).also { ContactPhotos.remember(app, it) } }
            capture?.let { ContactPhotos.discardCapture(app, it) }
            // The link keeps a photo waiting for its socket on the main thread, so it is sent from there.
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                state = prepared.fold(
                    onSuccess = {
                        val sent = link.sendPhoto(contactId, it)
                        state.copy(notice = sent.notice, isSyncing = sent.awaitsReply)
                    },
                    onFailure = { state.copy(notice = "No se pudo leer esa imagen") },
                )
            }
        }.start()
    }

    fun handleIncomingSms(body: String) {
        state = applyLegacyReply(state, body)
    }

    fun dismissNotice() {
        state = state.copy(notice = null)
    }

    // --- RelayLink.Listener -------------------------------------------------------------------

    override fun onStatus(status: RelayLink.Status, phoneOnline: Boolean) {
        state = state.copy(
            link = status,
            isPhoneOnline = phoneOnline,
            // A phone that has gone cannot answer any more; the order waits at the relay.
            isSyncing = state.isSyncing && phoneOnline && status == RelayLink.Status.ONLINE,
        )
    }

    override fun onApprover(approves: Boolean) {
        state = state.copy(mayApprove = approves)
    }

    override fun onState(reported: RelayMessages.PhoneState) {
        state = Ages.withReport(state, reported, System.currentTimeMillis()).copy(
            isSyncing = false,
            batteryLevel = reported.battery ?: state.batteryLevel,
            isCharging = reported.charging ?: state.isCharging,
            volumeLevel = reported.ringer ?: state.volumeLevel,
            isSilentMode = reported.silent ?: state.isSilentMode,
            doNotDisturb = reported.dnd ?: state.doNotDisturb,
            fallDetection = reported.fallDetection ?: state.fallDetection,
            fallSeconds = reported.fallSeconds ?: state.fallSeconds,
            // Not `?:` -- a report is always the whole of it, stored or fresh, so an absent radius
            // is the phone saying there is no circle.
            quietRadiusMetres = reported.quietRadiusMetres,
            inQuietZone = reported.inQuietZone,
            contacts = reported.contacts ?: state.contacts,
            book = reported.book ?: state.book,
            blocked = reported.blocked ?: state.blocked,
            alarms = reported.alarms ?: state.alarms,
            // A report is always the whole of it: an installer it does not name is not there.
            launcherCode = reported.launcherCode,
            launcherName = reported.launcherName,
            installerCode = reported.installerCode,
            installerName = reported.installerName,
            updateStatus = reported.updateStatus,
            approvedVersions = reported.approvedVersions,
        )
    }

    override fun onReply(text: String) {
        // The same parser the SMS path uses, because the two transports deliberately carry the
        // same words. One vocabulary, one place where it is understood.
        state = applyLegacyReply(state, text).copy(lastReply = text, isSyncing = false)
    }

    override fun onWaiting(items: List<RelayMessages.Pending>) {
        state = state.copy(waiting = items)
    }

    override fun onNotice(text: String) {
        // Every notice is about something that did not reach the phone directly.
        state = state.copy(notice = text, isSyncing = false)
    }

    override fun onCleared() {
        link.shutdown()
        super.onCleared()
    }
}
