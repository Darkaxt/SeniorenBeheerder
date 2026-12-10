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

    interface Listener {
        fun onStatus(status: Status, phoneOnline: Boolean)
        fun onState(state: RelayMessages.PhoneState)
        fun onReply(text: String)
        /** Something worth a line on the screen: the doorbell rang, the relay refused us. */
        fun onNotice(text: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()
    private val keepalive: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    private var socket: WebSocket? = null
    private var heartbeat: ScheduledFuture<*>? = null
    private var listener: Listener? = null
    private var status = Status.OFF
    private var phoneOnline = false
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
        report(Status.CONNECTING)
        val request = Request.Builder()
            .url(url.replaceFirst("wss://", "https://"))
            // The one place the token ever appears. Never a query parameter: a URL reaches
            // proxy logs, and this one opens her phone.
            .header("Authorization", "Bearer $token")
            .build()
        socket = http.newWebSocket(request, Socket())
    }

    fun close() {
        heartbeat?.cancel(false)
        heartbeat = null
        socket?.close(1000, "done")
        socket = null
        listener = null
        phoneOnline = false
        status = Status.OFF
    }

    /**
     * Send a command the fastest way that will actually arrive. Returns the description of what
     * was done, for the line under the button.
     */
    fun send(command: String): String {
        val live = socket
        if (status == Status.ONLINE && live != null) {
            val id = "c" + commandCount.incrementAndGet()
            live.send(RelayMessages.command(id, command))
            return if (phoneOnline) ENVIADO else ENVIADO_DORMIDO
        }
        return if (sms.sendSms(phoneNumber, command)) POR_SMS else NO_ENVIADO
    }

    /**
     * Send a contact photo. Only over the relay: a photo does not fit in a text message, so with
     * no connection the answer is simply that it could not go.
     */
    fun sendPhoto(contact: Long, jpeg: ByteArray): String {
        val live = socket
        if (status != Status.ONLINE || live == null) return FOTO_SIN_SERVIDOR
        val id = "f" + commandCount.incrementAndGet()
        val encoded = android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP)
        live.send(RelayMessages.photo(id, contact, encoded))
        return if (phoneOnline) FOTO_ENVIADA else FOTO_GUARDADA
    }

    /** Ask the relay for the last state it was told, without waking the phone. */
    fun refresh() {
        if (status == Status.ONLINE) socket?.send(RelayMessages.stateRequest())
    }

    private fun report(next: Status) {
        status = next
        val online = phoneOnline
        main.post { listener?.onStatus(next, online) }
    }

    private fun notice(text: String) = main.post { listener?.onNotice(text) }

    private inner class Socket : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            report(Status.ONLINE)
            webSocket.send(RelayMessages.stateRequest())
            heartbeat = keepalive.scheduleWithFixedDelay(
                { runCatching { webSocket.send(RelayMessages.ping()) } },
                PING_EVERY_S,
                PING_EVERY_S,
                TimeUnit.SECONDS,
            )
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            when (val message = RelayMessages.decode(text)) {
                is RelayMessages.Incoming.Hello -> {
                    phoneOnline = message.phoneOnline
                    report(Status.ONLINE)
                }
                is RelayMessages.Incoming.State -> main.post { listener?.onState(message.state) }
                is RelayMessages.Incoming.Reply -> main.post { listener?.onReply(message.text) }
                is RelayMessages.Incoming.Queued -> ringDoorbell()
                is RelayMessages.Incoming.Phone -> {
                    phoneOnline = message.online
                    report(status)
                }
                is RelayMessages.Incoming.Error -> notice("El servidor rechazó la orden: ${message.code}")
                is RelayMessages.Incoming.Unknown -> Unit
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            heartbeat?.cancel(false)
            heartbeat = null
            socket = null
            phoneOnline = false
            report(if (response?.code == 401) Status.FAILED else Status.OFF)
            if (response?.code == 401) notice(TOKEN_RECHAZADO)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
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
    private fun ringDoorbell() {
        val rung = sms.sendSms(phoneNumber, DOORBELL)
        notice(if (rung) AVISADO else AVISO_FALLIDO)
    }

    companion object {
        const val DOORBELL = "#SOCKET"

        private const val CONNECT_TIMEOUT_S = 15L
        private const val PING_EVERY_S = 45L

        private const val ENVIADO = "Enviado al teléfono"
        private const val ENVIADO_DORMIDO = "Enviado al servidor"
        private const val POR_SMS = "Enviado por SMS"
        private const val NO_ENVIADO = "No se pudo enviar"
        private const val FOTO_SIN_SERVIDOR = "Las fotos solo van por el servidor, y ahora no hay conexión."
        private const val FOTO_ENVIADA = "Foto enviada al teléfono"
        private const val FOTO_GUARDADA = "Foto guardada en el servidor; llegará cuando el teléfono se conecte."
        private const val AVISADO = "El teléfono dormía. Le hemos avisado por SMS."
        private const val AVISO_FALLIDO = "El teléfono dormía y el aviso por SMS no salió."
        private const val TOKEN_RECHAZADO = "El servidor no acepta este código. Revísalo en Ajustes."
    }
}
