package com.example.seniorenbeheerder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.seniorenbeheerder.SeniorenViewModel
import kotlin.math.roundToInt

import androidx.compose.ui.tooling.preview.Preview
import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.ui.theme.SeniorenBeheerderTheme

@Composable
fun SafetyScreen(viewModel: SeniorenViewModel, modifier: Modifier = Modifier) {
    SafetyContent(
        state = viewModel.state,
        onSendCommand = viewModel::sendCommand,
        onHandleIncomingSms = viewModel::handleIncomingSms,
        modifier = modifier
    )
}

@Composable
fun SafetyContent(
    state: SeniorState,
    onSendCommand: (String) -> Unit,
    onHandleIncomingSms: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSosDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var blockNumberInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Text("Seguridad", style = MaterialTheme.typography.headlineMedium)

        FallCard(
            enabled = state.fallDetection,
            seconds = state.fallSeconds,
            sosNames = state.contacts?.filter { it.sos }?.map { it.name },
            onSendCommand = onSendCommand,
        )

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleRow(
                    label = "Modo anti-estafa",
                    checked = state.antiScamEnabled,
                    onCheckedChange = { onSendCommand("#VEILIG ${if (it) "AAN" else "UIT"}") }
                )
                Text(
                    "Bloquea las llamadas de números que no están en sus contactos.",
                    style = MaterialTheme.typography.bodySmall
                )
                
                Button(
                    onClick = { showBlockDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Block, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Bloquear un número")
                }
            }
        }

        Card {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleRow(
                    label = "Bloquear los ajustes",
                    checked = state.settingsLocked,
                    onCheckedChange = { onSendCommand("#SLOT ${if (it) "AAN" else "UIT"}") }
                )
                Text(
                    "Evita que cambie sin querer los ajustes importantes.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Text("Ayuda a distancia", style = MaterialTheme.typography.titleMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSendCommand("#PING") },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Preguntar: ¿está bien?")
            }
            Button(
                onClick = { onSendCommand("#SPEAKER") },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.VolumeUp, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Forzar el altavoz")
            }
        }

        Text("Diagnóstico", style = MaterialTheme.typography.titleMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSendCommand("#PRIVACY") },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Shield, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Permisos")
            }
            Button(
                onClick = { onSendCommand("#INFO_PLUS") },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Info, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Información del sistema")
            }
        }

        Button(
            onClick = { onSendCommand("#LAATSTE_OPROEP") },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
        ) {
            Icon(Icons.Default.Call, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Última llamada")
        }

        // Weergave van resultaten
        state.privacyReport?.let { report ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Permisos:", style = MaterialTheme.typography.titleSmall)
                    Text(report, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onHandleIncomingSms("Privacy Status: ") }, modifier = Modifier.align(Alignment.End)) {
                        Text("Cerrar")
                    }
                }
            }
        }

        state.systemInfo?.let { info ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Información del sistema:", style = MaterialTheme.typography.titleSmall)
                    Text(info, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onHandleIncomingSms("Info: ") }, modifier = Modifier.align(Alignment.End)) {
                        Text("Cerrar")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = { showSosDialog = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            contentPadding = PaddingValues(20.dp)
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Text("ACTIVAR SOS AHORA", style = MaterialTheme.typography.headlineSmall)
        }
    }

    if (showSosDialog) {
        AlertDialog(
            onDismissRequest = { showSosDialog = false },
            title = { Text("Confirmar SOS") },
            text = { Text("¿Seguro que quiere activar el SOS a distancia? Avisará a los contactos de emergencia y hará sonar la sirena.") },
            confirmButton = {
                Button(
                    onClick = {
                        onSendCommand("#SOS_NU")
                        showSosDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("SÍ, ACTIVAR")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSosDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text("Bloquear un número") },
            text = {
                OutlinedTextField(
                    value = blockNumberInput,
                    onValueChange = { blockNumberInput = it },
                    label = { Text("Número de teléfono") },
                    placeholder = { Text("Por ejemplo +34600000000") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSendCommand("#BLOKKEER $blockNumberInput")
                    showBlockDialog = false
                    blockNumberInput = ""
                }) {
                    Text("Bloquear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

/**
 * The fall watch.
 *
 * Both halves of it are the phone's to report, and until it has, this says so. A switch drawn in
 * the off position because nobody knows is the one lie that would cost something here: a son would
 * read it as "it is not watching" and turn it on again, or worse, read an off switch as on.
 *
 * The seconds are hers, not his: it is how long she has to press the case and stop the message
 * going out. Thirty is the owner's choice. Shorter means a woman on the floor is reached sooner;
 * longer means fewer messages about a phone that slid off the sofa.
 */
@Composable
private fun FallCard(
    enabled: Boolean?,
    seconds: Int?,
    sosNames: List<String>?,
    onSendCommand: (String) -> Unit,
) {
    SettingsCard(title = "Aviso de caída", icon = Icons.Default.Accessibility) {
        if (enabled == null) {
            Text(
                "El teléfono todavía no ha dicho si está vigilando las caídas.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSendCommand("#VAL AAN") }, modifier = Modifier.weight(1f)) {
                    Text("Activar")
                }
                OutlinedButton(onClick = { onSendCommand("#VAL UIT") }, modifier = Modifier.weight(1f)) {
                    Text("Desactivar")
                }
            }
        } else {
            ToggleRow(
                label = "Vigilar las caídas",
                checked = enabled,
                onCheckedChange = { onSendCommand("#VAL ${if (it) "AAN" else "UIT"}") },
            )
            Text(
                "Si el teléfono nota una caída fuerte y luego nada se mueve, avisa por mensaje " +
                    sosPhrase(sosNames) + ". No llama a nadie.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (seconds != null) {
            var localSeconds by remember(seconds) { mutableStateOf(seconds.toFloat()) }
            Spacer(Modifier.height(16.dp))
            Text("Tiempo para anular: ${localSeconds.roundToInt()} segundos")
            Slider(
                value = localSeconds,
                onValueChange = { localSeconds = it },
                onValueChangeFinished = { onSendCommand("#VAL ${localSeconds.roundToInt()}") },
                valueRange = 10f..90f,
                steps = 15,
            )
            Text(
                "Lo que ella tiene para tocar el estuche y decir que está bien antes de que salga " +
                    "el mensaje.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SafetyPreview() {
    SeniorenBeheerderTheme {
        SafetyContent(
            state = SeniorState(
                antiScamEnabled = true,
                settingsLocked = false,
                fallDetection = true,
                fallSeconds = 30,
                privacyReport = "GPS: OK\nSMS: OK\nBEL: NEE"
            ),
            onSendCommand = {},
            onHandleIncomingSms = {}
        )
    }
}

/**
 * Who the fall message goes to, as the phone reports it: "a Ana y a Pedro". Never fixed names --
 * the list changes from this app, and a card naming someone who was taken off would be believed.
 */
internal fun sosPhrase(names: List<String>?): String = when {
    names == null -> "a los contactos de emergencia"
    names.isEmpty() -> "a nadie: no hay contactos de emergencia"
    names.size == 1 -> "a ${names[0]}"
    else -> names.dropLast(1).joinToString(", ") { "a $it" } + " y a " + names.last()
}
