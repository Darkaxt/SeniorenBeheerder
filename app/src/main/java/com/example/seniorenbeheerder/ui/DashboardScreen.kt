package com.example.seniorenbeheerder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import com.example.seniorenbeheerder.SeniorenViewModel
import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.data.Ages
import com.example.seniorenbeheerder.relay.RelayLink
import kotlinx.coroutines.delay
import com.example.seniorenbeheerder.ui.theme.SeniorenBeheerderTheme

import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/**
 * What this app calls itself to OpenStreetMap's tile servers.
 *
 * Anything but the package name. Their servers are volunteer-run and they block the osmdroid
 * default, which is the application id -- and `com.example.` doubly so.
 */
const val MAP_USER_AGENT = "CuidarFamilia/1.0"

/**
 * OpenStreetMap's standard tiles, under a policy that sends [MAP_USER_AGENT].
 *
 * osmdroid's own MAPNIK source carries the "normalized user agent" flag. With it, every tile
 * request ignores the configured user agent and sends "<application id>/<version code>" instead,
 * which here is "com.example.seniorenbeheerder.debug/1". OpenStreetMap blocks that and answers each
 * tile with a "403 Access blocked" picture. This source keeps MAPNIK's other limits (two
 * downloads at a time, no bulk or preventive fetching) and drops only that flag.
 *
 * It has its own name so that blocked tiles cached under "Mapnik" are never shown again.
 */
val OSM_TILES = XYTileSource(
    "CuidarOSM", 0, 19, 256, ".png",
    arrayOf("https://tile.openstreetmap.org/"),
    "© OpenStreetMap contributors",
    TileSourcePolicy(
        2,
        TileSourcePolicy.FLAG_NO_BULK or TileSourcePolicy.FLAG_NO_PREVENTIVE or
            TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
    )
)

@Composable
fun DashboardScreen(viewModel: SeniorenViewModel, modifier: Modifier = Modifier) {
    DashboardContent(
        state = viewModel.state,
        onUpdatePhoneNumber = viewModel::updatePhoneNumber,
        onSendCommand = viewModel::sendCommand,
        onHandleIncomingSms = viewModel::handleIncomingSms,
        onRefresh = viewModel::refresh,
        onDismissNotice = viewModel::dismissNotice,
        onApproveUpdate = viewModel::approveUpdate,
        modifier = modifier
    )
}

@Composable
fun DashboardContent(
    state: SeniorState,
    onUpdatePhoneNumber: (String) -> Unit,
    onSendCommand: (String) -> Unit,
    onHandleIncomingSms: (String) -> Unit,
    onRefresh: () -> Unit = {},
    onDismissNotice: () -> Unit = {},
    onApproveUpdate: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showPhoneDialog by remember { mutableStateOf(false) }
    var phoneNumberInput by remember { mutableStateOf(state.phoneNumber) }
    // Ages keep growing while the screen is open; a new report is measured at once.
    val now by produceState(System.currentTimeMillis(), state.lastSeenMillis, state.fixAtMillis) {
        while (true) {
            value = System.currentTimeMillis()
            delay(20_000)
        }
    }
    var popupMessage by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Su teléfono",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (state.phoneNumber.isBlank()) "Sin configurar" else state.phoneNumber,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row {
                    FilledIconButton(
                        onClick = { showPhoneDialog = true },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            // Connected: the relay already knows the last state, and asking for
                            // it does not wake her phone. Not connected: the old way, by SMS.
                            if (state.link == RelayLink.Status.ONLINE) onRefresh() else onSendCommand("#STATUS")
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mirar")
                    }
                }
            }
        }

        LinkRow(state)
        LastReportRow(state, now)

        state.notice?.let { notice ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(notice, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = onDismissNotice) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        OwnUpdateCard(state)
        PhoneUpdateCard(state, onApproveUpdate)
        if (state.updateStatus != "done") {
            updateOutcome(state)?.let { Text(it, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium) }
        }

        if (state.isSyncing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusCard(
                "Batería",
                if (state.hasState || state.batteryLevel > 0) {
                    "${state.batteryLevel}%" + if (state.isCharging == true) " ⚡" else ""
                } else "—",
                if (state.batteryLevel > 20) Icons.Outlined.BatteryFull else Icons.Outlined.BatteryAlert,
                if (state.batteryLevel > 20 || !state.hasState) MaterialTheme.colorScheme.primary else Color.Red,
                Modifier.weight(1f)
            )
            StatusCard(
                "Timbre",
                when {
                    state.isSilentMode -> "Silencio"
                    state.hasState || state.volumeLevel > 0 -> "${state.volumeLevel}/15"
                    else -> "—"
                },
                if (state.isSilentMode) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                if (state.isSilentMode) Color.Red else MaterialTheme.colorScheme.tertiary,
                Modifier.weight(1f),
                onClick = { onSendCommand("#VOLUME 10") }
            )
            StatusCard(
                "No molestar",
                when (state.doNotDisturb) {
                    null -> "—"
                    "off" -> "No"
                    else -> state.doNotDisturb.replaceFirstChar { it.uppercase() }
                },
                Icons.Outlined.Bedtime,
                if (state.doNotDisturb != null && state.doNotDisturb != "off") Color.Red
                else MaterialTheme.colorScheme.secondary,
                Modifier.weight(1f)
            )
        }

        SectionHeader("Dónde está")

        if (state.latitude != null && state.longitude != null) {
            val geoPoint = GeoPoint(state.latitude, state.longitude)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { context ->
                            MapView(context).apply {
                                // After the constructor, not before it: building a MapView makes
                                // osmdroid reload its configuration. OSM_TILES then sends this
                                // value; see there for why MAPNIK would not.
                                Configuration.getInstance().userAgentValue = MAP_USER_AGENT
                                setTileSource(OSM_TILES)
                                setMultiTouchControls(true)
                                controller.setZoom(16.0)
                                controller.setCenter(geoPoint)

                                val marker = Marker(this)
                                marker.position = geoPoint
                                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                marker.title = "Su posición"
                                overlays.add(marker)

                                setOnTouchListener { v, _ ->
                                    v.parent.requestDisallowInterceptTouchEvent(true)
                                    false
                                }
                            }
                        },
                        update = { view ->
                            view.controller.animateTo(geoPoint)
                            val marker = view.overlays.filterIsInstance<Marker>().firstOrNull()
                            marker?.position = geoPoint
                            view.invalidate()
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                        tonalElevation = 4.dp
                    ) {
                        IconButton(onClick = { onHandleIncomingSms("Locatie: ") }) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            // A pin without its age is a lie: it looks the same a minute old and an hour old.
            Text(
                text = pinAge(state, now),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedActionTile(
                title = "Pedir una posición nueva",
                subtitle = "Su teléfono la busca y la envía en unos segundos",
                icon = Icons.Outlined.MyLocation,
                onClick = { onSendCommand("#WAAR") }
            )
        } else {
            OutlinedActionTile(
                title = "Pedir su posición",
                subtitle = "Su teléfono la busca y la envía en unos segundos",
                icon = Icons.Outlined.LocationOn,
                onClick = { onSendCommand("#WAAR") }
            )
        }

        SectionHeader("Hablar con ella")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ModernActionButton(
                text = "Que me llame",
                icon = Icons.Outlined.Call,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
                onClick = { onSendCommand("#BEL_TERUG") }
            )
            ModernActionButton(
                text = "Abrir WhatsApp",
                icon = Icons.Outlined.Chat,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
                onClick = { onSendCommand("#OPEN WhatsApp") }
            )
        }
        ModernActionButton(
            text = "Hacer sonar el teléfono",
            icon = Icons.Outlined.NotificationsActive,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onSendCommand("LAUN_ZOEK") }
        )

        state.lastReply?.let { reply ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Última respuesta del teléfono",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(reply, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Herramientas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Linterna", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)

                    Row {
                        FilledTonalIconButton(onClick = { onSendCommand("#LAMP AAN") }) {
                            Icon(Icons.Default.FlashlightOn, contentDescription = "Encender")
                        }
                        Spacer(Modifier.width(4.dp))
                        FilledTonalIconButton(onClick = { onSendCommand("#LAMP UIT") }) {
                            Icon(Icons.Default.FlashlightOff, contentDescription = "Apagar")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mensaje en su pantalla", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = popupMessage,
                        onValueChange = { popupMessage = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Escriba un mensaje para ella...") },
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            IconButton(onClick = {
                                onSendCommand("#BERICHT $popupMessage")
                                popupMessage = ""
                            }) {
                                Icon(Icons.Default.Send, contentDescription = "Enviar", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }

    if (showPhoneDialog) {
        AlertDialog(
            onDismissRequest = { showPhoneDialog = false },
            title = { Text("Número de teléfono") },
            text = {
                OutlinedTextField(
                    value = phoneNumberInput,
                    onValueChange = { phoneNumberInput = it },
                    label = { Text("Su número") },
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePhoneNumber(phoneNumberInput)
                    showPhoneDialog = false
                }) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPhoneDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

/**
 * Two facts, in the order a worried son wants them: can this app reach the family's server at
 * all, and is her phone awake right now. The second is normal to be "no": her phone sleeps on
 * purpose, and a command sent to a sleeping phone still arrives, just with a text to wake it.
 */
@Composable
private fun LinkRow(state: SeniorState) {
    val (text, colour) = when {
        !state.isRelayConfigured -> "Servidor sin configurar — todo irá por SMS" to MaterialTheme.colorScheme.onSurfaceVariant
        state.link == RelayLink.Status.ONLINE && state.isPhoneOnline -> "Servidor conectado · su teléfono despierto" to MaterialTheme.colorScheme.primary
        state.link == RelayLink.Status.ONLINE -> "Servidor conectado · su teléfono dormido" to MaterialTheme.colorScheme.primary
        state.link == RelayLink.Status.CONNECTING -> "Conectando con el servidor..." to MaterialTheme.colorScheme.onSurfaceVariant
        state.link == RelayLink.Status.FAILED -> "El servidor no nos acepta" to Color.Red
        else -> "Sin conexión con el servidor — todo irá por SMS" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(colour)
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = colour)
    }
}

private fun pinAge(state: SeniorState, now: Long): String {
    val age = state.fixAtMillis?.let { Ages.ago(it, now) } ?: "antigüedad desconocida"
    val accuracy = state.accuracyMetres
    return age.replaceFirstChar { it.uppercase() } + if (accuracy == null) "" else " · precisión $accuracy m"
}

/** The battery, ringer and position below are as old as this says, however alive the server is. */
@Composable
private fun LastReportRow(state: SeniorState, now: Long) {
    if (!state.hasState) return
    val seen = state.lastSeenMillis
    val late = seen == null || now - seen > Ages.REPORT_LATE_MS
    Text(
        "Último informe de su teléfono: ${seen?.let { Ages.ago(it, now) } ?: "hora desconocida"}",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (late) FontWeight.Bold else FontWeight.Normal,
        color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        color = MaterialTheme.colorScheme.onBackground
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusCard(title: String, value: String, icon: ImageVector, iconColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    Card(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ModernActionButton(text: String, icon: ImageVector, containerColor: Color, contentColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(64.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor),
        contentPadding = PaddingValues(12.dp)
    ) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutlinedActionTile(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = CardDefaults.outlinedCardBorder(),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Preview(showBackground = true)
@Composable
fun DashboardPreview() {
    SeniorenBeheerderTheme {
        DashboardContent(
            state = SeniorState(
                phoneNumber = "+34600000000",
                batteryLevel = 85,
                volumeLevel = 10,
                hasState = true,
                isCharging = true,
                doNotDisturb = "off",
                fixAtMillis = System.currentTimeMillis() - 180_000,
                lastSeenMillis = System.currentTimeMillis(),
                accuracyMetres = 22,
                link = RelayLink.Status.ONLINE,
            ),
            onUpdatePhoneNumber = {},
            onSendCommand = {},
            onHandleIncomingSms = {}
        )
    }
}
