package team.jusu.twelvedroid

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TERMINAL_ADB_PERMISSION = "team.jusu.twelvedroid.TERMINAL_ADB_PERMISSION"

@Composable
fun TerminalAdbConsole() {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.USB_SERVICE) as UsbManager }
    val devices = remember { mutableStateOf<List<UsbDevice>>(emptyList()) }
    val selected = remember { mutableStateOf<UsbDevice?>(null) }
    val command = remember { mutableStateOf("getprop ro.product.model") }
    val output = remember { mutableStateOf("Connect another Android device by USB OTG, then scan for ADB.") }
    val busy = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val client = remember(manager) { AdbUsbClient(manager) }

    fun scan() {
        devices.value = manager.deviceList.values
            .filter { client.findAdbInterface(it) != null }
            .sortedBy { it.deviceName }
        if (selected.value == null || devices.value.none { it.deviceName == selected.value?.deviceName }) {
            selected.value = devices.value.firstOrNull()
        }
        output.value = when {
            devices.value.isEmpty() -> "No standard ADB USB interface found. Enable USB debugging on the target and connect it using a data-capable OTG cable."
            else -> "Found ${devices.value.size} ADB USB device(s). Select one and grant USB access."
        }
    }

    val receiver = remember(context) {
        object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                if (intent?.action != TERMINAL_ADB_PERMISSION) return
                val device = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                output.value = if (granted && device != null) {
                    selected.value = device
                    "USB permission granted. Run an ADB shell command below."
                } else "USB permission denied; no ADB command was sent."
                scan()
            }
        }
    }

    DisposableEffect(context, receiver) {
        val filter = IntentFilter(TERMINAL_ADB_PERMISSION)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("External device terminal (ADB)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Runs commands on a connected Android target through real USB ADB. The target must enable USB debugging and authorize the 12Droid RSA key. Commands run as the normal adb shell user, not root.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { scan() }, enabled = !busy.value) { Text("Scan ADB devices") }
                selected.value?.let { device ->
                    TextButton(
                        onClick = {
                            val intent = Intent(TERMINAL_ADB_PERMISSION).setPackage(context.packageName)
                            val pending = PendingIntent.getBroadcast(
                                context, device.deviceId, intent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                            )
                            manager.requestPermission(device, pending)
                            output.value = "Waiting for Android USB permission…"
                        },
                        enabled = !manager.hasPermission(device) && !busy.value
                    ) { Text(if (manager.hasPermission(device)) "USB access granted" else "Grant USB access") }
                }
            }
            devices.value.forEach { device ->
                TextButton(
                    onClick = { selected.value = device },
                    enabled = !busy.value
                ) {
                    Text((if (selected.value?.deviceName == device.deviceName) "● " else "○ ") +
                        "${device.deviceName} • VID ${device.vendorId.toString(16)} PID ${device.productId.toString(16)}")
                }
            }
            OutlinedTextField(
                value = command.value,
                onValueChange = { command.value = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Command to run on connected device") },
                minLines = 1,
                maxLines = 3
            )
            Button(
                onClick = {
                    val device = selected.value
                    val candidate = device?.let(client::findAdbInterface)
                    if (device == null || candidate == null) {
                        output.value = "Select a detected ADB USB device first."
                    } else if (!manager.hasPermission(device)) {
                        output.value = "Grant Android USB access before running a command."
                    } else {
                        busy.value = true
                        output.value = "Authenticating and running command over USB ADB…"
                        scope.launch {
                            val result = runCatching {
                                withContext(Dispatchers.IO) {
                                    client.executeShell(device, candidate, command.value)
                                }
                            }
                            output.value = result.fold(
                                onSuccess = { "ADB completed.\n${it}" },
                                onFailure = { "ADB failed: ${it.message ?: "unknown error"}" }
                            )
                            busy.value = false
                        }
                    }
                },
                enabled = !busy.value && command.value.isNotBlank() && selected.value != null
            ) { Text(if (busy.value) "Running…" else "Run in external device shell") }
            Text(
                output.value,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
