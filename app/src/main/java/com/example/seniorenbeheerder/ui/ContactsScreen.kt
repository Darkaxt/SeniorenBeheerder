package com.example.seniorenbeheerder.ui

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.seniorenbeheerder.SeniorenViewModel
import com.example.seniorenbeheerder.data.SeniorState
import com.example.seniorenbeheerder.relay.ContactPhotos
import com.example.seniorenbeheerder.relay.Commands
import com.example.seniorenbeheerder.relay.RelayLink
import com.example.seniorenbeheerder.relay.RelayMessages

/**
 * Her contacts, blocked numbers and alarms, kept from here.
 *
 * Everything on this screen is a command to the phone in the same words an SMS would use, so it
 * works over the relay and, apart from photos, by plain SMS too. What is shown is what the phone
 * last reported; a change waits under "Pendiente" until the phone has done it and said so.
 */
@Composable
fun ContactsScreen(viewModel: SeniorenViewModel, modifier: Modifier = Modifier) {
    ContactsContent(
        state = viewModel.state,
        onSendCommand = viewModel::sendCommand,
        onSendPhoto = viewModel::sendPhoto,
        onRefresh = viewModel::refresh,
        modifier = modifier,
    )
}

@Composable
fun ContactsContent(
    state: SeniorState,
    onSendCommand: (String) -> Unit,
    onSendPhoto: (Long, android.net.Uri, String?) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<RelayMessages.Contact?>(null) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<RelayMessages.Contact?>(null) }
    var addingAlarm by remember { mutableStateOf(false) }
    // Saveable: opening the camera or the gallery can cost this screen its memory.
    var photoFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val contact = photoFor
        if (uri != null && contact != null) onSendPhoto(contact, uri, null)
        photoFor = null
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val contact = photoFor
        val file = capture
        if (file != null) {
            if (taken && contact != null) onSendPhoto(contact, ContactPhotos.captured(context, file), file)
            else ContactPhotos.discardCapture(context, file)
        }
        photoFor = null
        capture = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Contactos", style = MaterialTheme.typography.headlineMedium)
        state.notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        state.lastReply?.let { Text("El teléfono dice: $it", style = MaterialTheme.typography.bodySmall) }

        PendingCard(state)

        val contacts = state.contacts
        if (contacts == null) {
            Text(
                "El teléfono todavía no ha enviado su lista. Llega con el servidor de la familia, " +
                    "en la próxima visita del teléfono.",
            )
            OutlinedButton(onClick = onRefresh) { Text("Pedir el último estado") }
            return@Column
        }

        SettingsCard("Su lista", Icons.Default.Contacts) {
            Text(
                "Lo que ella ve, en este orden. SOS: recibe el aviso si se cae o pulsa SOS. " +
                    "Órdenes: puede manejar el teléfono por SMS.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            if (contacts.isEmpty()) Text("No tiene ningún contacto guardado.")
            contacts.forEachIndexed { index, contact ->
                ContactRow(
                    contact = contact,
                    canMoveUp = index > 0,
                    canMoveDown = index < contacts.lastIndex,
                    onMove = { delta ->
                        val ids = contacts.map { it.id }.toMutableList()
                        val other = index + delta
                        ids[index] = ids[other].also { ids[other] = ids[index] }
                        onSendCommand("#VOLGORDE " + ids.joinToString(" "))
                    },
                    onOpen = { editing = contact },
                )
                if (index < contacts.lastIndex) HorizontalDivider()
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { adding = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Añadir contacto")
            }
        }

        state.book?.takeIf { it.isNotEmpty() }?.let { BookCard(it, onSendCommand) }
        state.blocked?.let { BlockedCard(it, onSendCommand) }
        state.alarms?.let { AlarmsCard(it, onSendCommand, onAdd = { addingAlarm = true }) }
    }

    if (adding) {
        ContactDialog(
            title = "Añadir contacto",
            initialName = "",
            initialNumber = "",
            onDismiss = { adding = false },
            onSave = { name, number ->
                onSendCommand("#CONTACT $name $number")
                adding = false
            },
        )
    }

    editing?.let { contact ->
        ContactDetailDialog(
            contact = contact,
            onDismiss = { editing = null },
            onSendCommand = { onSendCommand(it); editing = null },
            onPickPhoto = {
                photoFor = contact.id
                editing = null
                picker.launch("image/*")
            },
            onTakePhoto = {
                photoFor = contact.id
                editing = null
                val file = ContactPhotos.newCapture(context)
                capture = file
                try {
                    camera.launch(ContactPhotos.captureTarget(context, file))
                } catch (e: ActivityNotFoundException) {
                    photoFor = null
                    capture = null
                    ContactPhotos.discardCapture(context, file)
                    Toast.makeText(context, "Este teléfono no tiene cámara", Toast.LENGTH_LONG).show()
                }
            },
            onRemove = {
                removing = contact
                editing = null
            },
        )
    }

    removing?.let { contact ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("¿Quitar a ${contact.name}?") },
            text = { Text("Desaparece de su lista. El teléfono no deja quitar a la última persona de SOS ni a la última que puede dar órdenes.") },
            confirmButton = {
                Button(onClick = {
                    onSendCommand(Commands.removeSaved(contact.id))
                    removing = null
                }) { Text("Quitar") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } },
        )
    }

    if (addingAlarm) {
        AlarmDialog(
            onDismiss = { addingAlarm = false },
            onSave = { hour, minute, label ->
                onSendCommand("#WEKKER %02d:%02d %s".format(hour, minute, label).trim())
                addingAlarm = false
            },
        )
    }
}

/** What was asked for and her phone has not done yet. Without this an added contact looks lost. */
@Composable
private fun PendingCard(state: SeniorState) {
    val lines = state.waiting.mapNotNull { item ->
        Commands.pendingLine(item, state.contacts.orEmpty())?.let { it to item.from }
    }
    if (lines.isEmpty()) return
    SettingsCard("Pendiente", Icons.Default.Schedule) {
        Text(
            if (state.link == RelayLink.Status.ONLINE) {
                "Guardado en el servidor, a la espera de su teléfono. Cuando responda, desaparece de aquí."
            } else {
                "Sin conexión con el servidor. Esto era lo pendiente la última vez."
            },
            style = MaterialTheme.typography.bodySmall,
        )
        lines.forEach { (line, from) ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(line, fontWeight = FontWeight.Bold)
                Text("Pedido por $from", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun BookCard(book: List<RelayMessages.BookEntry>, onSendCommand: (String) -> Unit) {
    SettingsCard("En la agenda del teléfono", Icons.Default.Person) {
        Text(
            "Números que el teléfono tiene en su agenda y que no están en su lista. " +
                "Puede pasarlos a su lista u ocultarlos.",
            style = MaterialTheme.typography.bodySmall,
        )
        book.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(entry.name)
                    Text(entry.number, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { onSendCommand("#CONTACT ${clean(entry.name)} ${Commands.dialable(entry.number)}") }) {
                    Text("Gestionar")
                }
                TextButton(onClick = { onSendCommand("#VERWIJDER_CONTACT ${Commands.removalTarget(entry.number)}") }) {
                    Text("Quitar")
                }
            }
        }
    }
}

@Composable
private fun BlockedCard(blocked: List<String>, onSendCommand: (String) -> Unit) {
    SettingsCard("Números bloqueados", Icons.Default.Block) {
        if (blocked.isEmpty()) Text("Ninguno.")
        blocked.forEach { number ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(number, modifier = Modifier.weight(1f))
                TextButton(onClick = { onSendCommand("#DEBLOKKEER $number") }) { Text("Desbloquear") }
            }
        }
    }
}

@Composable
private fun AlarmsCard(alarms: List<RelayMessages.Alarm>, onSendCommand: (String) -> Unit, onAdd: () -> Unit) {
    SettingsCard("Alarmas", Icons.Default.Alarm) {
        if (alarms.isEmpty()) Text("Ninguna.")
        alarms.forEach { alarm ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "%02d:%02d  %s%s".format(alarm.hour, alarm.minute, alarm.label, if (alarm.on) "" else " (apagada)"),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onSendCommand("#WEKKER_WEG ${alarm.id}") }) { Text("Quitar") }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { onAdd() }) { Text("Añadir alarma") }
    }
}

@Composable
private fun ContactRow(
    contact: RelayMessages.Contact,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 8.dp),
    ) {
        ContactPhoto(contact)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(contact.name, fontWeight = FontWeight.Bold)
            Text(contact.number, style = MaterialTheme.typography.bodySmall)
            val marks = listOfNotNull(
                "SOS".takeIf { contact.sos },
                "Órdenes".takeIf { contact.command },
                "Foto".takeIf { contact.photo != null },
            )
            if (marks.isNotEmpty()) Text(marks.joinToString(" · "), style = MaterialTheme.typography.labelMedium)
        }
        IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Subir")
        }
        IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Bajar")
        }
    }
}

@Composable
private fun ContactPhoto(contact: RelayMessages.Contact) {
    val context = LocalContext.current
    val bitmap = remember(contact.photo) {
        ContactPhotos.file(context, contact.photo)?.let { BitmapFactory.decodeFile(it.path) }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp))
        } else {
            // A photo chosen on the phone itself has a fingerprint but no copy here.
            Text(contact.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ContactDetailDialog(
    contact: RelayMessages.Contact,
    onDismiss: () -> Unit,
    onSendCommand: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemove: () -> Unit,
) {
    var editingFields by remember { mutableStateOf(false) }
    if (editingFields) {
        ContactDialog(
            title = "Cambiar ${contact.name}",
            initialName = contact.name,
            initialNumber = contact.number,
            onDismiss = onDismiss,
            onSave = { name, number -> onSendCommand("#CONTACT_WIJZIG ${contact.id} $number $name") },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(contact.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(contact.number)
                ToggleRow(
                    label = "SOS: avisar si se cae",
                    checked = contact.sos,
                    onCheckedChange = { onSendCommand("#SOS ${contact.id} ${if (it) "AAN" else "UIT"}") },
                )
                ToggleRow(
                    label = "Puede dar órdenes por SMS",
                    checked = contact.command,
                    onCheckedChange = { onSendCommand("#BEHEER ${contact.id} ${if (it) "AAN" else "UIT"}") },
                )
                HorizontalDivider()
                TextButton(onClick = { editingFields = true }) { Text("Cambiar nombre o número") }
                TextButton(onClick = onTakePhoto) { Text("Hacer foto con la cámara") }
                TextButton(onClick = onPickPhoto) { Text("Elegir foto de la galería") }
                if (contact.photo != null) {
                    TextButton(onClick = { onSendCommand("#FOTO_WEG ${contact.id}") }) { Text("Quitar foto") }
                }
                TextButton(onClick = onRemove) { Text("Quitar de su lista", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

@Composable
private fun ContactDialog(
    title: String,
    initialName: String,
    initialNumber: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var number by remember { mutableStateOf(initialNumber) }
    val cleanName = clean(name)
    val cleanNumber = number.filter { it.isDigit() || it == '+' }
    val valid = cleanName.isNotEmpty() && Regex("^\\+?[0-9]{3,15}$").matches(cleanNumber)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Número") },
                    placeholder = { Text("+34600...") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                )
            }
        },
        confirmButton = { Button(onClick = { onSave(cleanName, cleanNumber) }, enabled = valid) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun AlarmDialog(onDismiss: () -> Unit, onSave: (Int, Int, String) -> Unit) {
    var time by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    val match = Regex("^(\\d{1,2})[:.](\\d{2})$").find(time.trim())
    val hour = match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..23 }
    val minute = match?.groupValues?.get(2)?.toIntOrNull()?.takeIf { it in 0..59 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir alarma") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Hora (08:30)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Qué es") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(hour!!, minute!!, clean(label)) }, enabled = hour != null && minute != null) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** A name as a command can carry it: the phone splits a text into commands at every '#'. */
internal fun clean(text: String): String = text.replace("#", "").trim().replace(Regex("\\s+"), " ")
