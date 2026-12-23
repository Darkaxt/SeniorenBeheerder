package com.example.seniorenbeheerder

import com.example.seniorenbeheerder.data.Ages
import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.relay.RelayMessages
import com.example.seniorenbeheerder.sms.applyLegacyReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgesTest {
    private val now = Ages.millis(STAMP)!!

    private val known = SeniorState(latitude = 1.0, longitude = 1.0, accuracyMetres = 9, fixAtMillis = now)

    private fun report(at: String, age: Int? = 20, lat: Double? = 40.1, lon: Double? = -3.2) =
        Ages.withReport(known, RelayMessages.PhoneState(at = at, lat = lat, lon = lon, fixAgeSeconds = age), now)

    @Test
    fun `a position from a report of days ago is days old`() {
        assertEquals("hace 13 días", Ages.ago(report("2026-12-10T20:01:14Z").fixAtMillis!!, now))
    }

    @Test
    fun `an age that cannot be known is not made up`() {
        val unusable = listOf("", "2026-02-29T10:00:00Z", "2026-12-23T22:00:00Zjunk", "2026-12-23T23:16:00Z")
        unusable.forEach {
            assertNull(it, Ages.reportedAt(it, now))
            assertNull(it, report(it).fixAtMillis)
        }
        assertNull(report("2026-12-23T22:00:00Z", age = null).fixAtMillis)
        assertNull(report("2026-12-23T20:46:00Z", age = -7200).fixAtMillis)
    }

    @Test
    fun `a clock a minute ahead does not make a position younger`() {
        assertEquals(now - 600_000, report("2026-12-23T22:47:00Z", age = 600).fixAtMillis)
    }

    @Test
    fun `the same report asked for again does not grow younger`() {
        fun later(at: String, minutes: Int): SeniorState {
            val frame = RelayMessages.PhoneState(at = at, lat = 40.1, lon = -3.2, fixAgeSeconds = 20)
            return Ages.withReport(Ages.withReport(known, frame, now), frame, now + minutes * 60_000L)
        }
        val future = later("2026-12-24T00:46:00Z", 120)
        assertNull(future.lastSeenMillis)
        assertNull(future.fixAtMillis)
        val slightlyAhead = later("2026-12-23T22:47:00Z", 5)
        assertEquals(now, slightlyAhead.lastSeenMillis)
        assertEquals(now - 20_000, slightlyAhead.fixAtMillis)
    }

    @Test
    fun `half a position changes nothing`() {
        listOf(report(STAMP, lon = null), report(STAMP, lat = null), report(STAMP, lat = 91.0)).forEach {
            assertEquals(known.copy(hasState = true, reportStamp = STAMP, lastSeenMillis = now), it)
        }
    }

    @Test
    fun `only a whole number of seconds is an age`() {
        fun age(value: String) =
            (RelayMessages.decode("""{"t":"state","at":"x","fix_age":$value}""") as RelayMessages.Incoming.State).state.fixAgeSeconds
        assertEquals(90, age("90"))
        listOf("-1", "\"soon\"", "null", "true", "1.5", "99999999999").forEach { assertNull(it, age(it)) }
    }

    @Test
    fun `her phone's own answer moves the pin and says nothing of its age`() {
        val answer = "📍 Ubicación: https://www.google.com/maps/search/?api=1&query=40.1,-3.2"
        listOf(answer, "Sionro Remote:\n$answer", answer.replace("Ubicación", "Locatie")).forEach {
            val answered = applyLegacyReply(known, it)
            assertEquals(it, 40.1, answered.latitude!!, 0.0)
            assertEquals(it, -3.2, answered.longitude!!, 0.0)
            assertNull(answered.fixAtMillis)
            assertNull(answered.accuracyMetres)
        }
    }

    @Test
    fun `ages read naturally`() {
        fun ago(seconds: Long) = Ages.ago(now - seconds * 1000, now)
        assertEquals("hace menos de un minuto", ago(59))
        assertEquals("hace un minuto", ago(60))
        assertEquals("hace 59 minutos", ago(3599))
        assertEquals("hace una hora", ago(3600))
        assertEquals("hace 23 horas", ago(86_399))
        assertEquals("hace un día", ago(86_400))
        assertEquals("hace 2 días", ago(172_800))
    }

    private companion object {
        const val STAMP = "2026-12-23T22:46:00Z"
    }
}
