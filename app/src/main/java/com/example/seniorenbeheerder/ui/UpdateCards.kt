package com.example.seniorenbeheerder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.relay.AppUpdates
import com.example.seniorenbeheerder.relay.UpdateIndex

/** A new version of this app. Nothing is shown when there is none. */
@Composable
fun OwnUpdateCard(state: SeniorState) {
    val context = LocalContext.current
    val release = UpdateIndex.newer(state.updates?.own, AppUpdates.ownCode(context)) ?: return
    SettingsCard(title = "Hay una versión nueva", icon = Icons.Default.SystemUpdate) {
        Text("Cuidar ${release.name}. Al instalarla la aplicación se cierra; vuelva a abrirla después.")
        Notes(release)
        AppUpdates.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { AppUpdates.install(context.applicationContext, release) },
            enabled = !AppUpdates.isWorking,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (AppUpdates.isWorking) "Descargando…" else "Instalar") }
    }
}

/**
 * A new version for her phone. It goes there only when the one person who decides says so; to
 * everybody else this shows nothing to press.
 */
@Composable
fun PhoneUpdateCard(state: SeniorState, onApprove: () -> Unit) {
    val index = state.updates ?: return
    index.approval(state.launcherCode, state.installerCode, 0) ?: return
    if (!state.mayApprove) return
    SettingsCard(title = "Versión nueva para su teléfono", icon = Icons.Default.SystemUpdate) {
        UpdateIndex.newer(index.launcher, state.launcherCode)?.let { Offer("Su lanzador", state.launcherName, it) }
        UpdateIndex.newer(index.installer, state.installerCode)?.let { Offer("Su instalador", state.installerName, it) }
        Text("Se instala sola de noche, mientras el teléfono está cargando. Ella no tiene que hacer nada.")
        Spacer(Modifier.height(8.dp))
        Button(onClick = onApprove, modifier = Modifier.fillMaxWidth()) { Text("Autorizar") }
    }
}

@Composable
private fun Offer(app: String, running: String?, release: UpdateIndex.Release) {
    Text("$app: ${release.name} (ahora tiene la ${running ?: "anterior"})", fontWeight = FontWeight.Bold)
    Notes(release)
}

/** Which versions are running, here and there, and what became of the last approval. */
@Composable
fun VersionsCard(state: SeniorState) {
    SettingsCard(title = "Versiones", icon = Icons.Default.SystemUpdate) {
        Text("Cuidar, en este teléfono: ${AppUpdates.ownName(LocalContext.current)}")
        Text("Su lanzador: ${state.launcherName ?: "no lo ha dicho todavía"}")
        state.installerName?.let { Text("Su instalador: $it") }
        updateOutcome(state)?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Text(
            if (state.updates == null) "No se ha podido mirar si hay versiones nuevas."
            else "Si hay una versión nueva, se ve en Inicio.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Notes(release: UpdateIndex.Release) {
    if (release.notes.isNotBlank()) Text(release.notes, style = MaterialTheme.typography.bodySmall)
}

/**
 * What became of the last approval: first what the relay still keeps, then what the phone says. It
 * names its own versions, because the server may have newer ones by now.
 */
internal fun updateOutcome(state: SeniorState): String? {
    val waiting = state.waiting.lastOrNull { it.command?.startsWith("#UPDATE", ignoreCase = true) == true }
    if (waiting != null) {
        return "Autorizada ${targets(state, waiting.command!!.trim().split(" ").drop(2))}. Su teléfono lo sabrá en cuanto se conecte."
    }
    val codes = state.approvedVersions?.split(" ").orEmpty()
    if (state.updateStatus == "done") return "Instalada ${targets(state, codes)}."
    // One of the two may be in already: what runs is told apart from what is still to come.
    val runs = listOf(state.launcherCode, state.installerCode)
    fun only(reached: Boolean) = codes.mapIndexed { app, code ->
        if (((runs.getOrNull(app) ?: 0L) >= (code.toLongOrNull() ?: 0L)) == reached) code else "0"
    }
    val before = only(true).takeIf { reached -> reached.any { it != "0" } }?.let { "Instalada ${targets(state, it)}. " }.orEmpty()
    if (only(false).all { it == "0" } && before.isNotEmpty()) {
        return if (state.updateStatus == null) null else before + "Su teléfono está comprobando que todo ha vuelto."
    }
    val what = targets(state, only(false))
    val now = when (state.updateStatus) {
        "waiting" -> "Autorizada $what. Se instalará de noche, cargando."
        "retry" -> "Autorizada $what. No ha podido todavía; lo vuelve a intentar sola."
        "failed" -> "No se pudo instalar $what. Puede autorizarla otra vez."
        else -> return null
    }
    return before + now
}

/** "30 4" in words. The name when the server's list or the phone gives it, else the number. */
private fun targets(state: SeniorState, codes: List<String>): String {
    fun name(app: String, code: String?, offered: UpdateIndex.Release?, running: Long?, runningName: String?): String? {
        val number = code?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return "$app " + when (number) {
            offered?.code -> offered.name
            running -> runningName ?: "n.º $number"
            else -> "n.º $number"
        }
    }
    return listOfNotNull(
        name("lanzador", codes.getOrNull(0), state.updates?.launcher, state.launcherCode, state.launcherName),
        name("instalador", codes.getOrNull(1), state.updates?.installer, state.installerCode, state.installerName),
    ).joinToString(" e ").ifEmpty { "la versión nueva" }
}
