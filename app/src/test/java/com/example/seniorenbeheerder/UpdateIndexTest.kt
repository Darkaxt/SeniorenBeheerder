package com.example.seniorenbeheerder

import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.relay.RelayMessages
import com.example.seniorenbeheerder.relay.UpdateIndex
import com.example.seniorenbeheerder.ui.updateOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateIndexTest {

    private val index = UpdateIndex.parse(
        """{"apps":{"launcher":{"code":29,"name":"0.8.22","file":"l.apk","size":5,"sha256":"aa","notes":"Más alto"},
           "familia":{"code":3,"name":"0.2.0","file":"f.apk","size":6,"sha256":"bb"}}}"""
    )

    @Test
    fun `only what is newer than what the phone runs is approved`() {
        assertEquals("#UPDATE 7 29 3", index.approval(28, 2, 7))
        assertEquals("#UPDATE 7 29 0", index.approval(28, 3, 7))
        assertEquals("#UPDATE 7 0 3", index.approval(29, 2, 7))
        assertNull(index.approval(29, 3, 7))
    }

    @Test
    fun `nothing is offered to a phone that has not said what it runs`() {
        assertNull(index.approval(null, null, 7))
        assertNull(index.approval(28, null, 7))
        assertNull(index.own)
    }

    @Test
    fun `the state carries the versions of her phone`() {
        val message = RelayMessages.decode("""{"t":"state","at":"x","app":29,"app_n":"0.8.22","fam":3,"fam_n":"0.2.0","upd":"waiting"}""")
        val state = (message as RelayMessages.Incoming.State).state
        assertEquals(29L, state.launcherCode)
        assertEquals("0.2.0", state.installerName)
        assertEquals("waiting", state.updateStatus)
    }

    @Test
    fun `the outcome names what was approved, not what the server has by now`() {
        val state = SeniorState(updates = index, launcherCode = 28, launcherName = "0.8.21", updateStatus = "done", approvedVersions = "28 0")
        assertEquals("Instalada lanzador 0.8.21.", updateOutcome(state))
        assertEquals("No se pudo instalar lanzador 0.8.22.", updateOutcome(state.copy(updateStatus = "failed", approvedVersions = "29 0"))?.substringBefore(" Puede"))
        assertEquals(
            "Instalada lanzador 0.8.21. No se pudo instalar instalador 0.2.0.",
            updateOutcome(state.copy(updateStatus = "failed", approvedVersions = "28 3", installerCode = 2))?.substringBefore(" Puede"),
        )
        assertEquals(
            "Instalada lanzador 0.8.21. Su teléfono está comprobando que todo ha vuelto.",
            updateOutcome(state.copy(updateStatus = "retry")),
        )
        val queued = state.copy(waiting = listOf(RelayMessages.Pending("#UPDATE 7 29 3", null, "Luis")))
        assertEquals("Autorizada lanzador 0.8.22 e instalador 0.2.0.", updateOutcome(queued)?.substringBefore(" Su teléfono"))
        assertNull(updateOutcome(SeniorState()))
    }
}
