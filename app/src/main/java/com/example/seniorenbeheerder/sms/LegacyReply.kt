package com.example.seniorenbeheerder.sms

import com.example.seniorenbeheerder.data.SeniorState

private val statusVolume = Regex("""(?m)^(🔊|🔕)\s*(Vol:\s*)?(\d+)\s*/\s*\d+""")
private val explicitSilence = Regex("""(?m)^🔕 Stil:\s*(JA|NEE)""")
private val googleMapsLocation = Regex(
    """(?m)^(?:📍 (?:Ubicación|Locatie):\s*|Sionro NOODGEVAL! Ik heb direct hulp nodig\. Locatie:\s*)?(https://(?:www\.google\.com/maps(?:/search/)?|maps\.google\.com/(?:maps)?)\?(?:api=1&query=|q=|query=)([-+]?\d+(?:\.\d+)?),([-+]?\d+(?:\.\d+)?))(?=\s|$)"""
)

internal fun applyLegacyReply(state: SeniorState, body: String): SeniorState {
    var newState = state.copy(isSyncing = false)

    // Verwijder de "Sionro Remote:" prefix als die er is
    val cleanBody = if (body.startsWith("Sionro Remote:")) {
        body.substringAfter("Sionro Remote:").trim()
    } else {
        body.trim()
    }

    // Reset check
    if (cleanBody == "Locatie:") {
        newState = newState.copy(latitude = null, longitude = null, lastLocationUrl = null)
    }

    // 1. Batterij, Volume en Stilte (kunnen in elk bericht zitten)
    if (cleanBody.contains("🔋")) {
        val battery = cleanBody.substringAfter("🔋").trim().substringBefore("%").trim().toIntOrNull()
        if (battery != null) newState = newState.copy(batteryLevel = battery)
    }
    val volume = statusVolume.find(cleanBody)
    if (volume != null) {
        val level = volume.groupValues[3].toIntOrNull()
        if (level != null) newState = newState.copy(volumeLevel = level)
        if (volume.groupValues[2].isNotEmpty()) {
            newState = newState.copy(isSilentMode = volume.groupValues[1] == "🔕")
        }
    }
    val silent = explicitSilence.find(cleanBody)?.groupValues?.get(1)
    if (silent != null) newState = newState.copy(isSilentMode = silent == "JA")

    val map = googleMapsLocation.find(cleanBody)
    if (map != null) {
        val lat = map.groupValues[2].toDoubleOrNull()
        val lon = map.groupValues[3].toDoubleOrNull()
        if (lat != null && lat in -90.0..90.0 && lon != null && lon in -180.0..180.0) {
            // The text does not say how old the position is, and the last one's age is not this one's.
            newState = newState.copy(
                latitude = lat, longitude = lon, lastLocationUrl = map.groupValues[1],
                accuracyMetres = null, fixAtMillis = null,
            )
        }
    }

    // 3. Privacy Status
    if (cleanBody.startsWith("Privacy Status:") || cleanBody.contains("GPS:") || cleanBody.contains("Permissions:")) {
        newState = newState.copy(privacyReport = cleanBody.removePrefix("Privacy Status:").trim())
    }

    // 4. Systeem Info
    if (cleanBody.startsWith("Info:") || cleanBody.contains("Android:") || cleanBody.contains("Storage:")) {
        newState = newState.copy(systemInfo = cleanBody.removePrefix("Info:").trim())
    }

    // 5. Agenda en Wekkers
    if (cleanBody.startsWith("Agenda:") || cleanBody.contains("Afspraken:") || cleanBody.contains("Wekkers:")) {
        val items = cleanBody.substringAfter(":").trim()
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        newState = newState.copy(agendaToday = items)
    }

    // 6. Netwerk Status
    if (cleanBody.startsWith("Netwerk:") || cleanBody.contains("Provider:")) {
        newState = newState.copy(systemInfo = "Netwerk Status:\n$cleanBody")
    }

    // 7. Oproep Details
    if (cleanBody.startsWith("Oproep:") || cleanBody.contains("Laatste oproep:")) {
        newState = newState.copy(systemInfo = "Oproep Details:\n$cleanBody")
    }

    // 8. Lege Agenda meldingen
    if (cleanBody.contains("Geen afspraken vandaag") || cleanBody.contains("Geen wekkers") || cleanBody.contains("Geen actieve wekkers")) {
        newState = newState.copy(agendaToday = emptyList())
    }

    return newState
}
