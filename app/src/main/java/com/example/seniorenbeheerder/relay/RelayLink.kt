package com.example.seniorenbeheerder.relay

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.seniorenbeheerder.sms.SmsSender
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * The caregiver's end of the relay.
 *
 * The phone does not hold a connection open -- it cannot afford to -- but this app can: it is
 * open only while a son is actually looking at it, which is the only time a live answer is worth
 * anything. On the way in it asks for the last known state, so the screen has something true on
 * it before the phone has said a word.
 *
 * Two fallbacks, in this order, because the point of the relay is speed and the point of SMS is
 * that it works when nothing else does:
 *
 *  1. The phone is asleep: the relay says `queued`, and this sends the `#SOCKET` doorbell by SMS.
 *     The phone wakes, connects, takes the command and answers over the socket within seconds.
 *  2. There is no relay at all -- no data, no server, nothing configured: the command goes as an
 *     ordinary SMS, exactly as it did before any of this existed, and the answer comes back the
 *     same way.
 */
class RelayLink(private val context: Context, private val sms: SmsSender) {

    enum class Status { OFF, CONNECTING, ONLINE, FAILED }

    /** What was done with something sent, and whether the phone is there to answer it now. */
    data class Sent(val notice: String, val awaitsReply: Boolean = false)

    interface Listener {
        fun onStatus(status: Status, phoneOnline: Boolean)
        /** Whether this caregiver decides about new versions for her phone. */
        fun onApprover(approves: Boolean)
        fun onState(state: RelayMessages.PhoneState)
        fun onReply(text: String)
        /** What the relay still keeps for the phone, unconfirmed. */
        fun onWaiting(items: List<RelayMessages.Pending>)
        /** Something worth a line on the screen: the doorbell rang, the relay refused us. */
        fun onNotice(text: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()
    private val keepalive: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    /** The listener of the live socket. A replaced socket reports late and must not touch this one. */
    @Volatile private var current: Socket? = null
    @Volatile private var socket: WebSocket? = null
    private var heartbeat: ScheduledFuture<*>? = null
    private var listener: Listener? = null
    @Volatile private var status = Status.OFF
    @Volatile private var phoneOnline = false
    /** What was sent and not yet answered, so a `queued` can be told apart. Id to waits-a-week. */
    private val unanswered = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    /** A photo picked while the socket was coming back; the picker closes it. Main thread only. */
    private var waitingPhoto: Pair<Long, ByteArray>? = null
    private var lastRungAt = 0L
    private val commandCount = AtomicLong()

    /** The number the doorbell is sent to, and the fallback's destination. */
    var phoneNumber: String = ""

    fun open(listener: Listener) {
        this.listener = listener
        if (socket != null) return
        val url = RelayConfig.url(context)
        val token = RelayConfig.token(context)
        if (url == null || token == null) {
            report(Status.OFF)
            return
        }
        val next = Socket()
        current = next
        report(Status.CONNECTING)
        val request = runCatching {
            Request.Builder()
                .url(url.replaceFirst("wss://", "https://"))
                // The one place the token ever appears. Never a query parameter: a URL reaches
                // proxy logs, and this one opens her phone.
                .header("Authorization", "Bearer $token")
                .build()
        }.getOrNull()
        if (request == null) {
            report(Status.FAILED)
            notice(DIRECCION_MALA)
            return
        }
        socket = http.newWebSocket(request, next)
    }

    fun close() {
        heartbeat?.cancel(false)
        heartbeat = null
        current = null
        socket?.close(1000, "done")
        socket = null
        unanswered.clear()
        waitingPhoto = null
        listener = null
        phoneOnline = false
        status = Status.OFF
    }

    /**
     * Send a command the fastest way that will actually arrive. [Sent.notice] says what was done,
     * for the line under the button. Not [bySms]: only the relay can vouch for who sends it.
     */
    fun send(command: String, bySms: Boolean = true): Sent {
        val live = socket
        if (status == Status.ONLINE && live != null) {
            val id = "c" + commandCount.incrementAndGet()
            unanswered[id] = Commands.waitsAWeek(command)
            if (live.send(RelayMessages.command(id, command))) {
                return if (phoneOnline) Sent(ENVIADO, awaitsReply = true) else Sent(ENVIADO_DORMIDO)
            }
            // The socket was already closing and took nothing.
            unanswered.remove(id)
        }
        if (!bySms) return Sent(SIN_SERVIDOR)
        return Sent(if (sms.sendSms(phoneNumber, command)) POR_SMS else NO_ENVIADO)
    }

    /**
     * Send a contact photo. Only over the relay: a photo does not fit in a text message, so with
     * no connection the answer is simply that it could not go.
     */
    fun sendPhoto(contact: Long, jpeg: ByteArray): Sent {
        val live = socket
        if (status == Status.CONNECTING) {
            waitingPhoto = contact to jpeg
            return Sent(FOTO_CONECTANDO)
        }
        if (status != Status.ONLINE || live == null) return Sent(FOTO_SIN_SERVIDOR)
        val id = "f" + commandCount.incrementAndGet()
        val encoded = android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP)
        unanswered[id] = true
        if (!live.send(RelayMessages.photo(id, contact, encoded))) {
            unanswered.remove(id)
            return Sent(FOTO_SIN_SERVIDOR)
        }
        return if (phoneOnline) Sent(FOTO_ENVIADA, awaitsReply = true) else Sent(FOTO_GUARDADA)
    }

    /** Ask the relay for the last state it was told, without waking the phone. */
    fun refresh() {
        if (status == Status.ONLINE) socket?.send(RelayMessages.stateRequest())
    }

    /** For the view model's end: nothing may keep running for a screen that is gone. */
    fun shutdown() {
        close()
        keepalive.shutdown()
    }

    private fun report(next: Status) {
        status = next
        val online = phoneOnline
        tell { onStatus(next, online) }
    }

    private fun notice(text: String) = tell { onNotice(text) }

    /** On the main thread, and only if the connection it is about has not been replaced by then. */
    private fun tell(about: Socket? = current, what: Listener.() -> Unit) {
        main.post { if (about === current) listener?.what() }
    }

    private inner class Socket : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (this !== current) return
            socket = webSocket
            report(Status.ONLINE)
            webSocket.send(RelayMessages.stateRequest())
            heartbeat = keepalive.scheduleWithFixedDelay(
                { runCatching { webSocket.send(RelayMessages.ping()) } },
                PING_EVERY_S,
                PING_EVERY_S,
                TimeUnit.SECONDS,
            )
            main.post {
                waitingPhoto?.let { (contact, jpeg) ->
                    waitingPhoto = null
                    notice(sendPhoto(contact, jpeg).notice)
                }
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (this !== current) return
            when (val message = RelayMessages.decode(text)) {
                is RelayMessages.Incoming.Hello -> {
                    phoneOnline = message.phoneOnline
                    report(Status.ONLINE)
                    tell(this) { onApprover(message.approves) }
                }
                is RelayMessages.Incoming.State -> tell(this) { onState(message.state) }
                is RelayMessages.Incoming.Waiting -> tell(this) { onWaiting(message.items) }
                is RelayMessages.Incoming.Reply -> {
                    unanswered.remove(message.id)
                    tell(this) { onReply(message.text) }
                }
                is RelayMessages.Incoming.Queued -> {
                    val waitsAWeek = unanswered.remove(message.id) ?: false
                    // On the main thread: a refused SMS shows a toast, which this thread cannot.
                    main.post { stored(waitsAWeek) }
                }
                is RelayMessages.Incoming.Phone -> {
                    phoneOnline = message.online
                    if (message.online) main.post { lastRungAt = 0L }
                    report(status)
                }
                is RelayMessages.Incoming.Error -> notice("El servidor rechazó la orden: ${message.code}")
                is RelayMessages.Incoming.Unknown -> Unit
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (this !== current) return
            dropWaitingPhoto()
            heartbeat?.cancel(false)
            heartbeat = null
            socket = null
            phoneOnline = false
            report(if (response?.code == 401) Status.FAILED else Status.OFF)
            if (response?.code == 401) notice(TOKEN_RECHAZADO)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (this !== current) return
            heartbeat?.cancel(false)
            heartbeat = null
            socket = null
            phoneOnline = false
            report(Status.OFF)
        }
    }

    /**
     * The phone was asleep. One text with `#SOCKET` in it wakes it; it connects, empties the
     * queue and hangs up. This is the only SMS the fast path ever sends, and it carries nothing
     * but the word.
     */
    private fun stored(waitsAWeek: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        val doorbell = Commands.shouldRing(phoneNumber, lastRungAt, now)
            ?: if (sms.sendSms(phoneNumber, DOORBELL)) {
                lastRungAt = now
                Commands.Doorbell.RUNG
            } else {
                Commands.Doorbell.FAILED
            }
        notice(Commands.storedNotice(waitsAWeek, doorbell))
    }

    private fun dropWaitingPhoto() = main.post {
        if (waitingPhoto != null) {
            waitingPhoto = null
            notice(FOTO_SIN_SERVIDOR)
        }
    }

    companion object {
        const val DOORBELL = "#SOCKET"

        private const val CONNECT_TIMEOUT_S = 15L
        private const val PING_EVERY_S = 45L

        private const val ENVIADO = "Enviado al teléfono"
        private const val ENVIADO_DORMIDO = "Enviado al servidor"
        private const val POR_SMS = "Mandado por SMS; sin confirmar todavía"
        private const val SIN_SERVIDOR = "Para autorizar hace falta conexión con el servidor. Inténtelo otra vez."
        private const val NO_ENVIADO = "No se pudo enviar"
        private const val FOTO_SIN_SERVIDOR = "Las fotos solo van por el servidor, y ahora no hay conexión."
        private const val FOTO_ENVIADA = "Foto enviada al teléfono"
        private const val FOTO_GUARDADA = "Foto guardada en el servidor; llegará cuando el teléfono se conecte."
        private const val FOTO_CONECTANDO = "Conectando para mandar la foto…"
        private const val DIRECCION_MALA = "La dirección del servidor no vale. Revísala en Ajustes."
        private const val TOKEN_RECHAZADO = "El servidor no acepta este código. Revísalo en Ajustes."
    }
}
