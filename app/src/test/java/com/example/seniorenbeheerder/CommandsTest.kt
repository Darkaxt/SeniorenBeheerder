package com.example.seniorenbeheerder

import com.example.seniorenbeheerder.relay.Commands
import com.example.seniorenbeheerder.relay.Commands.Doorbell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandsTest {
    private val code = "a".repeat(43)

    @Test
    fun `an address that would crash the app is refused`() {
        assertTrue(Commands.usableRelay("wss://relay.example.org/ws", code))
        listOf("wss://", "wss://relay. example.org", "wss://relay.example.org:port", "https://relay.example.org")
            .forEach { assertFalse(it, Commands.usableRelay(it, code)) }
        assertFalse(Commands.usableRelay("wss://relay.example.org/ws", "short"))
        assertFalse(Commands.usableRelay("wss://relay.example.org/ws", code + "\u00f1"))
    }

    @Test
    fun `without a number nothing rings, and a second command does not ring again`() {
        assertEquals(Doorbell.NO_NUMBER, Commands.shouldRing("", 0, 1_000_000))
        assertNull(Commands.shouldRing("600000001", 0, 1_000_000))
        assertEquals(Doorbell.RECENT, Commands.shouldRing("600000001", 990_000, 1_000_000))
        assertNull(Commands.shouldRing("600000001", 900_000, 1_000_000))
    }

    @Test
    fun `only list edits are promised for a week`() {
        assertTrue(Commands.waitsAWeek("#CONTACT Ana 600000001"))
        assertTrue(Commands.waitsAWeek("#SOS 3 AAN"))
        assertFalse(Commands.waitsAWeek("#SOS_NU"))
        assertFalse(Commands.waitsAWeek("#WEKKER 08:00"))
        assertTrue(Commands.storedNotice(false, Doorbell.NO_NUMBER).contains("se descarta"))
    }

    @Test
    fun `address book numbers are sent as the phone reads them`() {
        assertEquals("+34600000001", Commands.dialable("+34 600-000 001"))
        assertEquals("0 1 6", Commands.removalTarget("016"))
        assertEquals("600000001", Commands.removalTarget("600 000 001"))
    }
}
