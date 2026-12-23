package com.example.seniorenbeheerder

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.seniorenbeheerder.ui.MAP_USER_AGENT
import org.osmdroid.config.Configuration
import com.example.seniorenbeheerder.sms.SmsReceiver
import com.example.seniorenbeheerder.ui.ContactsScreen
import com.example.seniorenbeheerder.ui.DashboardScreen
import com.example.seniorenbeheerder.ui.SafetyScreen
import com.example.seniorenbeheerder.ui.SettingsScreen
import com.example.seniorenbeheerder.ui.ZorgAgendaScreen
import com.example.seniorenbeheerder.ui.theme.SeniorenBeheerderTheme

class MainActivity : ComponentActivity() {
    // Kept across a rotation, with her lists and the last answer in it.
    private val viewModel: SeniorenViewModel by viewModels {
        viewModelFactory { initializer { SeniorenViewModel(applicationContext) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Before anything can compose a map. osmdroid's default user agent is the package name,
        // and OpenStreetMap answers a package-name user agent -- "com.example." above all -- with
        // a tile that reads "403 Access blocked" instead of the street she is on. Confirmed from
        // this machine: the same tile URL returns a map for our own name and the blocked image
        // for the package name.
        //
        // It has to be saved, and saved into the default preference file, because setting the
        // value in memory does not survive: constructing a MapView makes osmdroid reload its
        // configuration from PreferenceManager's default file, and that reload reads the stored
        // name -- falling back to the package name when nothing is stored. Writing our name
        // there is what makes every later reload harmless.
        // "<package>_preferences" by hand: that is the file PreferenceManager's default points
        // at, and naming it spares the app a preference library it has no other use for.
        val mapPreferences = getSharedPreferences("${packageName}_preferences", Context.MODE_PRIVATE)
        Configuration.getInstance().load(this, mapPreferences)
        Configuration.getInstance().userAgentValue = MAP_USER_AGENT
        Configuration.getInstance().save(this, mapPreferences)

        enableEdgeToEdge()
        setContent {
            SeniorenBeheerderTheme {
                SetupHandler(viewModel)
                SmsListener(viewModel)
                SeniorenBeheerderApp(viewModel)
            }
        }
    }

    // The socket lives only while a son is actually looking at the screen. Her phone cannot afford
    // a standing connection and neither, really, can his: live updates are worth something only
    // while someone is reading them, and the doorbell SMS covers everything else.
    override fun onStart() {
        super.onStart()
        viewModel.connect()
    }

    override fun onStop() {
        viewModel.disconnect()
        super.onStop()
    }
}

@Composable
fun SetupHandler(viewModel: SeniorenViewModel) {
    val context = LocalContext.current
    var showPrivacyDialog by remember { mutableStateOf(!viewModel.state.isPrivacyAccepted) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showPhoneSetupDialog by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        listOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (!allGranted) {
            Toast.makeText(context, "Sin estos permisos la aplicación no puede funcionar.", Toast.LENGTH_LONG).show()
        }
        // Check phone number after permissions
        if (viewModel.needsPhoneNumber()) {
            showPhoneSetupDialog = true
        }
    }

    LaunchedEffect(viewModel.state.isPrivacyAccepted) {
        if (viewModel.state.isPrivacyAccepted) {
            val missingPermissions = requiredPermissions.filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }

            if (missingPermissions.isNotEmpty()) {
                showPermissionDialog = true
            } else if (viewModel.needsPhoneNumber()) {
                showPhoneSetupDialog = true
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Privacidad", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Esta aplicación es para cuidar de ella. Sus datos y los de ella se quedan en la familia.",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("1. Datos: el número que escriba se queda en este teléfono. Lo demás viaja por SMS o por el servidor de la familia.")
                    Text("2. SMS: la aplicación usa SMS normales de su operadora, que puede cobrarlos.")
                    Text("3. Ubicación: una respuesta de posición o un SOS puede mostrarse en el mapa. OpenStreetMap recibe la petición de los trozos de mapa que se ven.")
                    Text("4. Sus derechos: puede borrarlo todo borrando los datos de la aplicación en los ajustes del teléfono.")
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.acceptPrivacy()
                    showPrivacyDialog = false
                }) {
                    Text("De acuerdo")
                }
            }
        )
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Hacen falta permisos", fontWeight = FontWeight.Bold) },
            text = { Text("La aplicación necesita leer y enviar SMS para hablar con su teléfono cuando no hay internet.") },
            confirmButton = {
                Button(onClick = {
                    launcher.launch(requiredPermissions.toTypedArray())
                    showPermissionDialog = false
                }) {
                    Text("Dar permisos")
                }
            }
        )
    }

    if (showPhoneSetupDialog) {
        var tempNumber by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { /* Don't dismiss without action */ },
            title = { Text("Número de su teléfono", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "Escriba el número del teléfono que va a cuidar. Si todavía no tiene tarjeta SIM, " +
                            "puede ponerlo más tarde en Inicio: con el servidor de la familia todo " +
                            "llega igualmente, solo que tarda un poco más."
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = tempNumber,
                        onValueChange = { tempNumber = it },
                        label = { Text("Número de teléfono") },
                        placeholder = { Text("+34600...") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (tempNumber.isNotEmpty()) {
                            viewModel.updatePhoneNumber(tempNumber)
                            showPhoneSetupDialog = false
                        } else {
                            Toast.makeText(context, "Escriba un número válido", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.postponePhoneNumber()
                    showPhoneSetupDialog = false
                }) {
                    Text("Más tarde")
                }
            }
        )
    }
}

@Composable
fun SmsListener(viewModel: SeniorenViewModel) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val body = intent?.getStringExtra(SmsReceiver.BODY) ?: return
                viewModel.handleIncomingSms(body)
            }
        }
        val filter = IntentFilter(SmsReceiver.replyAction(context))
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }
}

@Composable
fun SeniorenBeheerderApp(viewModel: SeniorenViewModel) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.DASHBOARD) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                AppDestinations.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentDestination == destination,
                        onClick = { currentDestination = destination },
                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val modifier = Modifier.padding(innerPadding)
        when (currentDestination) {
            AppDestinations.DASHBOARD -> DashboardScreen(viewModel, modifier)
            AppDestinations.CONTACTOS -> ContactsScreen(viewModel, modifier)
            AppDestinations.ZORG -> ZorgAgendaScreen(viewModel, modifier)
            AppDestinations.INSTELLINGEN -> SettingsScreen(viewModel, modifier)
            AppDestinations.VEILIGHEID -> SafetyScreen(viewModel, modifier)
        }
    }
}

enum class AppDestinations(val label: String, val icon: ImageVector) {
    DASHBOARD("Inicio", Icons.Default.Home),
    CONTACTOS("Contactos", Icons.Default.Contacts),
    ZORG("Cuidados", Icons.Default.DateRange),
    INSTELLINGEN("Ajustes", Icons.Default.Settings),
    VEILIGHEID("Seguridad", Icons.Default.Lock)
}
