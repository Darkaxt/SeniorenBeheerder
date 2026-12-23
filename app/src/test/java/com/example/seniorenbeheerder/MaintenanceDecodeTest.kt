package com.example.seniorenbeheerder

import com.example.seniorenbeheerder.relay.ContactPhotos
import com.example.seniorenbeheerder.relay.RelayMessages
import com.example.seniorenbeheerder.ui.clean
import com.example.seniorenbeheerder.ui.sosPhrase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The maintenance lists in the phone's state and the photo frame, as PROTOCOL.md writes them. */
class MaintenanceDecodeTest {

    private val frame = """{"t":"state","at":"2026-12-10T10:00:00Z",""" +
        """"contacts":[{"id":2,"n":"Pedro","p":"+34600000002","sos":false,"cmd":true,"o":1},""" +
        """{"id":1,"n":"Ana","p":"+34600000001","sos":true,"cmd":true,"o":0,"ph":"0a1b2c3d"}],""" +
        """"book":[{"n":"Fontanero","p":"+34600000099"}],"blocked":["+34600000088"],""" +
        """"alarms":[{"id":4,"h":8,"m":30,"l":"Pastillas","on":true}]}"""

    @Test
    fun `the lists arrive in her order with every mark`() {
        val state = (RelayMessages.decode(frame) as RelayMessages.Incoming.State).state
        val contacts = state.contacts!!
        assertEquals(listOf(1L, 2L), contacts.map { it.id })
        assertEquals("Ana", contacts[0].name)
        assertTrue(contacts[0].sos)
        assertTrue(contacts[0].command)
        assertEquals("0a1b2c3d", contacts[0].photo)
        assertFalse(contacts[1].sos)
        assertNull(contacts[1].photo)
        assertEquals(RelayMessages.BookEntry("Fontanero", "+34600000099"), state.book!!.single())
        assertEquals(listOf("+34600000088"), state.blocked)
        assertEquals(RelayMessages.Alarm(4, 8, 30, "Pastillas", true), state.alarms!!.single())
    }

    @Test
    fun `a state without lists says nothing about them`() {
        val state = (RelayMessages.decode("""{"t":"state","at":"x","battery":5}""") as RelayMessages.Incoming.State).state
        assertNull(state.contacts)
        assertNull(state.book)
        assertNull(state.blocked)
        assertNull(state.alarms)
    }

    @Test
    fun `an empty list is an empty list, not an unknown one`() {
        val state = (RelayMessages.decode("""{"t":"state","at":"x","contacts":[]}""") as RelayMessages.Incoming.State).state
        assertEquals(emptyList<RelayMessages.Contact>(), state.contacts)
    }

    @Test
    fun `the waiting list arrives whole, commands and photos`() {
        val frame = """{"t":"waiting","cmds":[{"text":"#CONTACT Ana 600000001","from":"Luis"}],"photos":[{"contact":4,"from":"Eva"}]}"""
        assertEquals(
            listOf(
                RelayMessages.Pending("#CONTACT Ana 600000001", null, "Luis"),
                RelayMessages.Pending(null, 4, "Eva"),
            ),
            (RelayMessages.decode(frame) as RelayMessages.Incoming.Waiting).items,
        )
        val empty = RelayMessages.decode("""{"t":"waiting","cmds":[],"photos":[]}""") as RelayMessages.Incoming.Waiting
        assertTrue(empty.items.isEmpty())
    }

    @Test
    fun `the photo frame has the agreed fields`() {
        val json = JSONObject(RelayMessages.photo("f1", 7, "/9j/AAAA"))
        assertEquals("photo", json.getString("t"))
        assertEquals("f1", json.getString("id"))
        assertEquals(7L, json.getLong("contact"))
        assertEquals("/9j/AAAA", json.getString("jpeg"))
    }

    @Test
    fun `the fingerprint is the first four bytes of the SHA-1, as the phone takes it`() {
        // SHA-1("abc") = a9993e36...
        assertEquals("a9993e36", ContactPhotos.fingerprint("abc".toByteArray()))
    }

    @Test
    fun `the fall card names whoever the phone reports`() {
        assertEquals("a Ana", sosPhrase(listOf("Ana")))
        assertEquals("a Ana y a Pedro", sosPhrase(listOf("Ana", "Pedro")))
        assertEquals("a Ana, a Pedro y a Luis", sosPhrase(listOf("Ana", "Pedro", "Luis")))
        assertEquals("a los contactos de emergencia", sosPhrase(null))
    }

    @Test
    fun `a name cannot smuggle a second command`() {
        assertEquals("Ana WAAR", clean("Ana  #WAAR"))
    }
}
