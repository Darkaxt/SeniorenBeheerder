package com.example.seniorenbeheerder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.seniorenbeheerder.SeniorenViewModel
import kotlin.math.roundToInt

import androidx.compose.ui.tooling.preview.Preview
import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.ui.theme.SeniorenBeheerderTheme

@Composable
fun SettingsScreen(viewModel: SeniorenViewModel, modifier: Modifier = Modifier) {
    SettingsContent(
        state = viewModel.state,
        onSendCommand = viewModel::sendCommand,
        relayUrl = viewModel.relayUrl(),
        onSetRelay = viewModel::setRelay,
        onForgetRelay = viewModel::forgetRelay,
        modifier = modifier
    )
}

@Composable
fun SettingsContent(
    state: SeniorState,
    onSendCommand: (String) -> Unit,
    relayUrl: String = "",
    onSetRelay: (String, String) -> Boolean = { _, _ -> false },
    onForgetRelay: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var localVolume by remember(state.volumeLevel) { mutableStateOf(state.volumeLevel.toFloat()) }
    var localMediaVolume by remember(state.mediaVolumeLevel) { mutableStateOf(state.mediaVolumeLevel.toFloat()) }
    var localBrightness by remember(state.brightnessLevel) { mutableStateOf(state.brightnessLevel.toFloat()) }
    var localTextSize by remember(state.brightnessLevel) { mutableStateOf(3f) } // Placeholder

    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    
    var showOpenAppDialog by remember { mutableStateOf(false) }
    var appNameInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Text("Ajustes del teléfono", style = MaterialTheme.typography.headlineMedium)

        RelayCard(
            configured = state.isRelayConfigured,
            url = relayUrl,
            onSetRelay = onSetRelay,
            onForgetRelay = onForgetRelay,
        )

        // Volume Sliders
        SettingsCard(title = "Volumen del timbre", icon = Icons.Default.VolumeUp) {
            Slider(
                value = localVolume,
                onValueChange = { localVolume = it },
                onValueChangeFinished = { onSendCommand("#VOLUME ${localVolume.roundToInt()}") },
                valueRange = 0f..15f,
                steps = 14
            )
            Text("${localVolume.roundToInt()}/15", modifier = Modifier.align(Alignment.End))
        }

        SettingsCard(title = "Volumen de la música", icon = Icons.Default.MusicNote) {
            Slider(
                value = localMediaVolume,
                onValueChange = { localMediaVolume = it },
                onValueChangeFinished = { onSendCommand("#VOLUME_MEDIA ${localMediaVolume.roundToInt()}") },
                valueRange = 0f..10f,
                steps = 9
            )
            Text("${localMediaVolume.roundToInt()}/10", modifier = Modifier.align(Alignment.End))
        }

        SettingsCard(title = "Brillo de la pantalla", icon = Icons.Default.BrightnessMedium) {
            Slider(
                value = localBrightness,
                onValueChange = { localBrightness = it },
                onValueChangeFinished = { onSendCommand("#HELDER ${localBrightness.roundToInt()}") },
                valueRange = 1f..10f,
                steps = 8
            )
            Text("${localBrightness.roundToInt()}/10", modifier = Modifier.align(Alignment.End))
        }

        // Toggles
        Card {
            Column(modifier = Modifier.padding(16.dp)) {
                OnOffRow("Wi-Fi") { onSendCommand("#WIFI ${if (it) "AAN" else "UIT"}") }
                HorizontalDivider()
                OnOffRow("Bluetooth") { onSendCommand("#BT ${if (it) "AAN" else "UIT"}") }
                HorizontalDivider()
                // Vibration, not silence. A phone she cannot hear is a phone her sons cannot
                // reach, and she is hard of hearing: the buzz against her is the only channel
                // left once the sound is gone. Full silence is not offered here on purpose.
                ToggleRow(
                    label = "Solo vibración",
                    checked = state.isSilentMode,
                    onCheckedChange = { onSendCommand("#STIL ${if (it) "TRIL" else "UIT"}") }
                )
            }
        }

        ChurchCard(
            known = state.hasState,
            radiusMetres = state.quietRadiusMetres,
            inside = state.inQuietZone,
            onSendCommand = onSendCommand,
        )

        Text("Pantalla y letras", style = MaterialTheme.typography.titleMedium)
        
        SettingsCard(title = "Tamaño de la letra", icon = Icons.Default.TextFormat) {
            Slider(
                value = localTextSize,
                onValueChange = { localTextSize = it },
                onValueChangeFinished = { onSendCommand("#LETTER ${localTextSize.roundToInt()}") },
                valueRange = 1f..5f,
                steps = 3
            )
            val labels = listOf("Pequeña", "Normal", "Grande", "Muy grande", "Enorme")
            Text(labels[localTextSize.roundToInt() - 1], modifier = Modifier.align(Alignment.End))
        }

        SettingsCard(title = "Tiempo de pantalla", icon = Icons.Default.Timer) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1", "2", "5", "MAX").forEach { min ->
                    OutlinedButton(
                        onClick = { onSendCommand("#SCHERM_TIJD $min") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${min}m")
                    }
                }
            }
        }

        Text("Aplicaciones", style = MaterialTheme.typography.titleMedium)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showOpenAppDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir una app")
                }
                Button(onClick = { onSendCommand("#APP_LIJST") }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.List, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Ver sus apps")
                }
            }
            Button(
                onClick = { onSendCommand("#NOTIFICATIES_WEG") },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Icon(Icons.Default.NotificationsOff, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Limpiar avisos")
            }
        }

        Text("Sistema y seguridad", style = MaterialTheme.typography.titleMedium)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showPinDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Lock, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Cambiar el PIN")
            }
            
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSendCommand("#UPDATE_CHECK") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Buscar actualización")
                }
                Button(
                    onClick = { onSendCommand("#RESTART") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Reiniciar el lanzador")
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Cambiar el PIN") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4) pinInput = it },
                    label = { Text("PIN nuevo de 4 cifras") },
                    placeholder = { Text("Por ejemplo 1234") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSendCommand("#PIN $pinInput")
                    showPinDialog = false
                    pinInput = ""
                }) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showOpenAppDialog) {
        AlertDialog(
            onDismissRequest = { showOpenAppDialog = false },
            title = { Text("Abrir una app en su teléfono") },
            text = {
                OutlinedTextField(
                    value = appNameInput,
                    onValueChange = { appNameInput = it },
                    label = { Text("Nombre de la app") },
                    placeholder = { Text("Por ejemplo WhatsApp") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSendCommand("#OPEN $appNameInput")
                    showOpenAppDialog = false
                    appNameInput = ""
                }) {
                    Text("Abrir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOpenAppDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun SettingsPreview() {
    SeniorenBeheerderTheme {
        SettingsContent(
            state = SeniorState(
                volumeLevel = 10,
                hasState = true,
                isSilentMode = false,
                quietRadiusMetres = 150,
                inQuietZone = false
            ),
            onSendCommand = {}
        )
    }
}


/**
 * The church.
 *
 * She cannot turn the ringer down any more -- that was the first thing the owner asked for -- so
 * the one place it should be quiet has to be decided for her. The phone already says where it is
 * every quarter of an hour, so marking the circle once is enough: inside it the phone only
 * vibrates, and on the walk home it rings again by itself.
 *
 * Marked from the phone's own position rather than this one's. A son standing in Almería and a
 * mother in her village are not in the same place, and the only position that means anything here
 * is hers. For setting it up from the sofa there is a second way in, pasting the coordinates from
 * a map.
 */
@Composable
private fun ChurchCard(
    known: Boolean,
    radiusMetres: Int?,
    inside: Boolean?,
    onSendCommand: (String) -> Unit,
) {
    var localRadius by remember(radiusMetres) { mutableStateOf((radiusMetres ?: 150).toFloat()) }
    var showElsewhere by remember { mutableStateOf(false) }
    var coordinatesInput by remember { mutableStateOf("") }

    SettingsCard(title = "En la iglesia solo vibra", icon = Icons.Default.Vibration) {
        when {
            !known -> Text(
                "El teléfono todavía no ha dicho si tiene una zona marcada.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            radiusMetres == null -> Text(
                "No hay ninguna zona marcada: el teléfono suena en todas partes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            inside == true -> Text(
                "Está dentro de la zona de ${radiusMetres} m: ahora solo vibra.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            inside == false -> Text(
                "Zona marcada de ${radiusMetres} m. Ahora está fuera y suena normal.",
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> Text(
                "Zona marcada de ${radiusMetres} m.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Spacer(Modifier.height(8.dp))
        Text("Tamaño de la zona: ${localRadius.roundToInt()} m")
        Slider(
            value = localRadius,
            onValueChange = { localRadius = it },
            valueRange = 50f..500f,
            steps = 8,
        )
        Button(
            onClick = { onSendCommand("#KERK HIER ${localRadius.roundToInt()}") },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.PushPin, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Marcar aquí la iglesia")
        }
        Text(
            "Use este botón cuando ella esté en la iglesia: marca el sitio donde está el teléfono.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { showElsewhere = true }) { Text("Otro sitio...") }
            if (radiusMetres != null) {
                TextButton(onClick = { onSendCommand("#KERK UIT") }) { Text("Quitar la zona") }
            }
        }
    }

    if (showElsewhere) {
        AlertDialog(
            onDismissRequest = { showElsewhere = false },
            title = { Text("Marcar otro sitio") },
            text = {
                Column {
                    Text(
                        "Copie las coordenadas de la iglesia desde un mapa.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = coordinatesInput,
                        onValueChange = { coordinatesInput = it },
                        label = { Text("Latitud, longitud") },
                        placeholder = { Text("40.4168, -3.7038") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleaned = coordinatesInput.trim().replace(" ", "")
                    onSendCommand("#KERK $cleaned ${localRadius.roundToInt()}")
                    showElsewhere = false
                    coordinatesInput = ""
                }) {
                    Text("Marcar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showElsewhere = false }) { Text("Cancelar") }
            },
        )
    }
}

/**
 * The family's server, typed in once per caregiver.
 *
 * Each of the two or three of them has a code of their own. The code is shown while it is being
 * typed and never again: once it is stored it is of no further use on this screen, and a field on
 * a phone is the one place a secret cannot be taken back from.
 */
@Composable
private fun RelayCard(
    configured: Boolean,
    url: String,
    onSetRelay: (String, String) -> Boolean,
    onForgetRelay: () -> Unit,
) {
    var urlInput by remember(url) { mutableStateOf(url.ifBlank { "wss://" }) }
    var tokenInput by remember { mutableStateOf("") }
    var complaint by remember { mutableStateOf<String?>(null) }

    SettingsCard(title = "Servidor de la familia", icon = Icons.Default.Cloud) {
        if (configured) {
            Text(
                "Servidor guardado: $url",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onForgetRelay) { Text("Olvidar este servidor") }
        } else {
            Text(
                "Sin servidor, todo funciona igual pero por SMS, que es más lento y cuesta dinero.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = { Text("Dirección") },
            placeholder = { Text("wss://...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it },
            label = { Text("Su código") },
            singleLine = true,
            // Hidden while it is typed. The code opens her phone, and a screen in a waiting room
            // is read by whoever is behind you; once it is stored there is no reason to show it
            // again, which is why this field empties itself on success.
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        complaint?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                if (onSetRelay(urlInput, tokenInput)) {
                    tokenInput = ""
                    complaint = null
                } else {
                    complaint = "Hace falta una dirección wss:// y un código largo."
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Guardar el servidor")
        }
    }
}

/** For a setting the phone never reports: two buttons, because a switch would have to claim a position. */
@Composable
fun OnOffRow(label: String, onSet: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f))
        TextButton(onClick = { onSet(true) }) { Text("Activar") }
        TextButton(onClick = { onSet(false) }) { Text("Desactivar") }
    }
}

@Composable
fun SettingsCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
