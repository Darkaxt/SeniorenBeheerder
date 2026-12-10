package com.example.seniorenbeheerder

import com.example.seniorenbeheerder.relay.RelayMessages
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The relay's wire format, pinned with the exact frames PROTOCOL.md documents.
 *
 * Three codebases have to agree on these words -- the phone, the relay and this app -- and the
 * only one of the three that can be tested here is this one. So the frames below are copied from
 * the specification rather than from this app's own encoder: a test that asks the parser to agree
 * with the parser would pass through any rename.
 */
class RelayMessagesTest {

    @Test
    fun `a full state arrives with every field intact`() {
        val frame = """{"t":"state","battery":84,"charging":true,"ringer":7,"silent":false,""" +
            """"dnd":"off","lat":40.41,"lon":-3.70,"acc":22,"fix_age":90,"at":"2026-12-09T15:04:05Z"}"""
        val state = (RelayMessages.decode(frame) as RelayMessages.Incoming.State).state

        assertEquals("2026-12-09T15:04:05Z", state.at)
        assertEquals(84, state.battery)
        assertEquals(true, state.charging)
        assertEquals(7, state.ringer)
        assertEquals(false, state.silent)
        assertEquals("off", state.dnd)
        assertEquals(40.41, state.lat!!, 0.0001)
        assertEquals(-3.70, state.lon!!, 0.0001)
        assertEquals(22, state.accuracyMetres)
        assertEquals(90, state.fixAgeSeconds)
        assertTrue(state.fresh)
    }

    /**
     * The whole point of the nullable fields. A phone with no location permission says nothing
     * about where it is; a zero would put her at the Gulf of Guinea and a son would believe it.
     */
    @Test
    fun `fields the phone did not mention stay unknown rather than zero`() {
        val state = (RelayMessages.decode("""{"t":"state","at":"2026-12-09T15:04:05Z"}""")
            as RelayMessages.Incoming.State).state

        assertNull(state.battery)
        assertNull(state.charging)
        assertNull(state.ringer)
        assertNull(state.silent)
        assertNull(state.dnd)
        assertNull(state.lat)
        assertNull(state.lon)
        assertNull(state.accuracyMetres)
        assertNull(state.fixAgeSeconds)
        assertNull(state.fallDetection)
        assertNull(state.fallSeconds)
        assertNull(state.quietRadiusMetres)
        assertNull(state.inQuietZone)
    }

    /**
     * The fall watch and the church circle. An absent `quiet_r` is the phone saying there is no
     * circle at all, which is a different answer from a circle the phone is currently outside.
     */
    @Test
    fun `the fall watch and the church circle come through the state`() {
        val frame = """{"t":"state","at":"2026-12-09T15:04:05Z","fall":true,"fall_s":30,""" +
            """"quiet_r":150,"quiet":false}"""
        val state = (RelayMessages.decode(frame) as RelayMessages.Incoming.State).state

        assertEquals(true, state.fallDetection)
        assertEquals(30, state.fallSeconds)
        assertEquals(150, state.quietRadiusMetres)
        assertEquals(false, state.inQuietZone)

        val noZone = (RelayMessages.decode("""{"t":"state","at":"x","fall":false}""")
            as RelayMessages.Incoming.State).state
        assertEquals(false, noZone.fallDetection)
        assertNull(noZone.quietRadiusMetres)
        assertNull(noZone.inQuietZone)
    }

    @Test
    fun `an explicit false is kept as false, not lost as unknown`() {
        val state = (RelayMessages.decode(
            """{"t":"state","charging":false,"silent":false,"battery":0,"at":"x"}"""
        ) as RelayMessages.Incoming.State).state

        assertEquals(false, state.charging)
        assertEquals(false, state.silent)
        assertEquals(0, state.battery)
    }

    @Test
    fun `the stored state says so`() {
        val state = (RelayMessages.decode("""{"t":"state","at":"x","fresh":false}""")
            as RelayMessages.Incoming.State).state
        assertFalse(state.fresh)
    }

    @Test
    fun `the handshake carries whether the phone is there`() {
        val hello = RelayMessages.decode(
            """{"t":"hello","role":"caregiver","name":"Luis Alberto","phone_online":false}"""
        ) as RelayMessages.Incoming.Hello

        assertEquals("Luis Alberto", hello.name)
        assertFalse(hello.phoneOnline)
    }

    @Test
    fun `a reply keeps the id it answers`() {
        val reply = RelayMessages.decode("""{"t":"reply","id":"c7","text":"Bateria 84%","at":"x"}""")
            as RelayMessages.Incoming.Reply

        assertEquals("c7", reply.id)
        assertEquals("Bateria 84%", reply.text)
        assertEquals("x", reply.at)
    }

    @Test
    fun `a reply without a timestamp has none rather than an empty one`() {
        val reply = RelayMessages.decode("""{"t":"reply","id":"c7","text":"ok"}""")
            as RelayMessages.Incoming.Reply
        assertNull(reply.at)
    }

    /** This is the frame that makes the app ring the doorbell, so its id has to survive. */
    @Test
    fun `queued names the command that is waiting`() {
        val queued = RelayMessages.decode("""{"t":"queued","id":"c7"}""")
            as RelayMessages.Incoming.Queued
        assertEquals("c7", queued.id)
    }

    @Test
    fun `the phone arriving and leaving are different frames`() {
        assertTrue((RelayMessages.decode("""{"t":"phone","online":true}""")
            as RelayMessages.Incoming.Phone).online)
        assertFalse((RelayMessages.decode("""{"t":"phone","online":false}""")
            as RelayMessages.Incoming.Phone).online)
    }

    @Test
    fun `the relay's error codes arrive as they were sent`() {
        val error = RelayMessages.decode("""{"t":"error","id":"c7","code":"queue_full","msg":"20 waiting"}""")
            as RelayMessages.Incoming.Error

        assertEquals("queue_full", error.code)
        assertEquals("20 waiting", error.message)
    }

    /**
     * A relay newer than this app, or a frame meant for the phone. Ignored on purpose: an app that
     * treated an unknown word as a failure would show the sons an alarm about nothing.
     */
    @Test
    fun `an unknown frame is ignored, not an error`() {
        assertEquals("drained", (RelayMessages.decode("""{"t":"drained"}""")
            as RelayMessages.Incoming.Unknown).type)
        assertEquals("ping", (RelayMessages.decode("""{"t":"ping"}""")
            as RelayMessages.Incoming.Unknown).type)
    }

    @Test
    fun `an unreadable frame is an error and not a crash`() {
        val error = RelayMessages.decode("not json at all") as RelayMessages.Incoming.Error
        assertEquals("bad_json", error.code)
    }

    @Test
    fun `a command goes out in the shape the relay expects`() {
        val sent = JSONObject(RelayMessages.command("c7", "#WAAR"))

        assertEquals("cmd", sent.getString("t"))
        assertEquals("c7", sent.getString("id"))
        // The command vocabulary is Dutch and stays Dutch: it is a contract with the phone and
        // the relay, and the words on the screens are translated instead.
        assertEquals("#WAAR", sent.getString("text"))
    }

    @Test
    fun `the state request and the keepalive are the frames the relay reads`() {
        assertEquals("state?", JSONObject(RelayMessages.stateRequest()).getString("t"))
        // A protocol-level ping would not do: the relay runs with ping_interval=None and times a
        // connection out on ninety seconds without a *message*.
        assertEquals("ping", JSONObject(RelayMessages.ping()).getString("t"))
    }
}
