package com.example.seniorenbeheerder

import com.example.seniorenbeheerder.relay.Commands
import com.example.seniorenbeheerder.relay.Commands.Doorbell
import com.example.seniorenbeheerder.relay.RelayMessages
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
    fun `the relay keeps for a week exactly what this app promises`() {
        // The same file as tests/list_edits.txt of the relay, whose tests read it too.
        val shared = requireNotNull(javaClass.getResource("/list_edits.txt")).readText()
        assertEquals(shared.split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet(), Commands.LIST_EDITS)
    }

    @Test
    fun `what is waiting is told in words, and only edits are`() {
        val ana = RelayMessages.Contact(3, "Ana", "+34600000001", sos = false, command = false, order = 0, photo = null)
        fun line(command: String) = Commands.pendingLine(RelayMessages.Pending(command, null, "Luis"), listOf(ana))
        assertEquals("Añadir a Eva María", line("#CONTACT Eva María +34600000002"))
        assertEquals("Cambiar a Ana: Ana P, 600000003", line("#CONTACT_WIJZIG 3 600000003 Ana P"))
        assertEquals("Quitar a Ana", line("#VERWIJDER_CONTACT 3"))
        assertEquals("#VERWIJDER_CONTACT 000003", Commands.removeSaved(3))
        assertEquals("Quitar a Ana", line(Commands.removeSaved(3)))
        assertEquals("Quitar a Ana", line("#VERWIJDER_CONTACT +34600000001"))
        assertEquals("Quitar a 016", line("#VERWIJDER_CONTACT 0 1 6"))
        assertEquals("Avisar a Ana en un SOS", line("#SOS 3 AAN"))
        assertEquals("No dejar que un contacto dé órdenes", line("#BEHEER 9 UIT"))
        assertNull(line("#LUID"))
        assertEquals("Poner la foto de Ana", Commands.pendingLine(RelayMessages.Pending(null, 3, "Luis"), listOf(ana)))
        Commands.LIST_EDITS.forEach { assertTrue(it, line("$it 3 AAN") != null) }
    }

    @Test
    fun `address book numbers are sent as the phone reads them`() {
        assertEquals("+34600000001", Commands.dialable("+34 600-000 001"))
        assertEquals("0 1 6", Commands.removalTarget("016"))
        assertEquals("600000001", Commands.removalTarget("600 000 001"))
    }
}
