package team.jusu.twelvedroid

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val USB_PERMISSION_ACTION = "team.jusu.twelvedroid.USB_PERMISSION"

private data class UsbDeviceRow(
    val device: UsbDevice,
    val description: String,
    val granted: Boolean
)

@Composable
fun DeviceScreen() {
    val context = LocalContext.current
    val usbManager = remember(context) {
        context.getSystemService(Context.USB_SERVICE) as UsbManager
    }
    val usbRows = remember { mutableStateOf(emptyList<UsbDeviceRow>()) }
    val usbStatus = remember { mutableStateOf("USB host devices have not been scanned yet.") }
    val deviceStatus = remember { mutableStateOf("") }

    fun refreshUsb() {
        usbRows.value = usbManager.deviceList.values.map { device ->
            UsbDeviceRow(
                device = device,
                description = "VID %04X • PID %04X • %d interface(s)".format(
                    Locale.ROOT,
                    device.vendorId,
                    device.productId,
                    device.interfaceCount
                ),
                granted = usbManager.hasPermission(device)
            )
        }.sortedBy { it.device.deviceName }
        usbStatus.value = if (usbRows.value.isEmpty()) {
            "No USB host devices are currently attached. Connect a USB OTG device and scan again."
        } else {
            "Found ${usbRows.value.size} attached USB device(s)."
        }
    }

    val permissionReceiver = remember(context) {
        object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                if (intent?.action != USB_PERMISSION_ACTION) return
                val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                usbStatus.value = if (granted && device != null) {
                    "USB permission granted for ${device.deviceName}. Device is ready for interface inspection."
                } else {
                    "USB permission was denied. No data was read or written."
                }
                refreshUsb()
            }
        }
    }

    DisposableEffect(context, permissionReceiver) {
        val filter = IntentFilter(USB_PERMISSION_ACTION)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(permissionReceiver, filter)
        }
        onDispose {
            runCatching { context.unregisterReceiver(permissionReceiver) }
        }
    }

    fun requestUsbPermission(device: UsbDevice) {
        val intent = Intent(USB_PERMISSION_ACTION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            device.deviceId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        usbManager.requestPermission(device, pendingIntent)
        usbStatus.value = "Waiting for Android's USB permission dialog…"
    }

    val refreshTick = remember { mutableStateOf(0) }
    val batteryManager = remember(context) {
        context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    }
    val connectivityManager = remember(context) {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    val sensors = remember(sensorManager) {
        sensorManager.getSensorList(Sensor.TYPE_ALL)
    }
    val batteryPercent = remember(batteryManager, refreshTick.value) {
        batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
    val networkLabel = remember(connectivityManager, refreshTick.value) {
        val network = connectivityManager.activeNetwork
        val caps = network?.let(connectivityManager::getNetworkCapabilities)
        when {
            caps == null -> "No active network"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected (other transport)"
        }
    }
    val storage = remember(refreshTick.value) {
        val stats = StatFs(Environment.getDataDirectory().absolutePath)
        "/data partition: ${formatBytes(stats.availableBytes)} free of ${formatBytes(stats.totalBytes)}"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Device communication", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Phone details are sampled from Android system APIs. Refresh the snapshot to re-read changing values. Access is limited by Android permissions and the app sandbox.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("This phone", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { refreshTick.value++ }) { Text("Refresh phone snapshot") }
                    DeviceValue("Manufacturer", Build.MANUFACTURER)
                    DeviceValue("Model", Build.MODEL)
                    DeviceValue("Android", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    DeviceValue("Battery", if (batteryPercent in 0..100) "$batteryPercent%" else "Unavailable")
                    DeviceValue("Network", networkLabel)
                    DeviceValue("Sensors", "${sensors.size} reported by SensorManager")
                    DeviceValue("Storage", storage)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("USB host devices", style = MaterialTheme.typography.titleMedium)
                    Text(usbStatus.value, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { refreshUsb() }) { Text("Scan connected USB devices") }
                    if (usbRows.value.isEmpty()) {
                        Text("USB discovery uses Android UsbManager; an OTG adapter may be required.")
                    }
                }
            }
        }
        items(usbRows.value, key = { it.device.deviceId }) { row ->
            UsbDeviceCard(
                row = row,
                usbManager = usbManager,
                onRequestPermission = { requestUsbPermission(row.device) }
            )
        }
        if (sensors.isNotEmpty()) {
            item { Text("Available sensors", style = MaterialTheme.typography.titleMedium) }
            items(sensors, key = { "${it.type}:${it.name}" }) { sensor ->
                Text(
                    "${sensor.name} • ${sensor.vendor} • type ${sensor.type}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (deviceStatus.value.isNotBlank()) item { Text(deviceStatus.value) }
    }
}

@Composable
private fun DeviceValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

private fun formatBytes(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var size = bytes.toDouble()
    var index = 0
    while (size >= 1024 && index < units.lastIndex) {
        size /= 1024
        index++
    }
    return String.format(Locale.ROOT, "%.1f %s", size, units[index])
}


@Composable
private fun UsbDeviceCard(
    row: UsbDeviceRow,
    usbManager: UsbManager,
    onRequestPermission: () -> Unit
) {
    val device = row.device
    val scope = rememberCoroutineScope()
    val transferStatus = remember(device.deviceId) { mutableStateOf("No USB data transfer has been attempted.") }
    val hexInput = remember(device.deviceId) { mutableStateOf("48 65 6C 6C 6F 0A") }
    val endpoints = remember(device.deviceId) {
        (0 until device.interfaceCount).flatMap { interfaceIndex ->
            val usbInterface = device.getInterface(interfaceIndex)
            (0 until usbInterface.endpointCount).map { endpointIndex ->
                usbInterface to usbInterface.getEndpoint(endpointIndex)
            }
        }
    }
    val adbClient = remember(usbManager) { AdbUsbClient(usbManager) }
    val adbCandidate = remember(device.deviceId) { adbClient.findAdbInterface(device) }
    val adbCommand = remember(device.deviceId) { mutableStateOf("getprop ro.product.model") }
    val adbStatus = remember(device.deviceId) { mutableStateOf("ADB command has not been run.") }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(device.deviceName, style = MaterialTheme.typography.titleSmall)
            Text(row.description, style = MaterialTheme.typography.bodySmall)
            Text("Class ${device.deviceClass} • Subclass ${device.deviceSubclass}")
            if (!row.granted) {
                TextButton(onClick = onRequestPermission) { Text("Request Android USB permission") }
            } else {
                Text("USB permission granted", color = MaterialTheme.colorScheme.primary)
                if (endpoints.isEmpty()) {
                    Text("This device exposes no USB interfaces.")
                }
                endpoints.forEachIndexed { index, pair ->
                    val usbInterface = pair.first
                    val endpoint = pair.second
                    val direction = if (endpoint.direction == UsbConstants.USB_DIR_IN) "IN" else "OUT"
                    val type = when (endpoint.type) {
                        UsbConstants.USB_ENDPOINT_XFER_BULK -> "bulk"
                        UsbConstants.USB_ENDPOINT_XFER_INT -> "interrupt"
                        UsbConstants.USB_ENDPOINT_XFER_CONTROL -> "control"
                        UsbConstants.USB_ENDPOINT_XFER_ISOC -> "isochronous"
                        else -> "unknown"
                    }
                    Text(
                        "Interface ${usbInterface.id} • endpoint 0x${endpoint.address.toString(16).uppercase(Locale.ROOT)} " +
                            "• $direction • $type • max packet ${endpoint.maxPacketSize}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    transferStatus.value = "Reading USB endpoint…"
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            performUsbBulkRead(usbManager, device, usbInterface, endpoint)
                                        }
                                    }
                                    transferStatus.value = result.fold(
                                        onSuccess = { it },
                                        onFailure = { "USB read failed: ${it.message ?: "unknown error"}" }
                                    )
                                }
                            },
                            enabled = endpoint.direction == UsbConstants.USB_DIR_IN
                        ) { Text("Read bulk IN") }
                        if (endpoint.direction == UsbConstants.USB_DIR_OUT) {
                            OutlinedTextField(
                                value = hexInput.value,
                                onValueChange = { hexInput.value = it },
                                label = { Text("Bytes to send (hex)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            TextButton(onClick = {
                                val payload = runCatching { parseHexBytes(hexInput.value) }
                                if (payload.isFailure) {
                                    transferStatus.value = "Invalid hex input: ${payload.exceptionOrNull()?.message}"
                                } else {
                                    scope.launch {
                                        transferStatus.value = "Sending USB data…"
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                performUsbBulkWrite(
                                                    usbManager, device, usbInterface, endpoint,
                                                    payload.getOrThrow()
                                                )
                                            }
                                        }
                                        transferStatus.value = result.fold(
                                            onSuccess = { it },
                                            onFailure = { "USB write failed: ${it.message ?: "unknown error"}" }
                                        )
                                    }
                                }
                            }) { Text("Send bytes") }
                        }
                    }
                    if (index != endpoints.lastIndex) androidx.compose.material3.HorizontalDivider()
                }
                if (adbCandidate != null) {
                    androidx.compose.material3.HorizontalDivider()
                    Text("Android Debug Bridge (ADB)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "ADB interface detected. The target must have USB debugging enabled and must authorize the 12Droid RSA key on its screen. Commands execute on the target as the normal adb shell user, not root.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = adbCommand.value,
                        onValueChange = { adbCommand.value = it },
                        label = { Text("Command to run on connected device") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                adbStatus.value = "Connecting and authenticating with ADB…"
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        adbClient.executeShell(device, adbCandidate, adbCommand.value)
                                    }
                                }
                                adbStatus.value = result.fold(
                                    onSuccess = { "ADB completed.\n" + it },
                                    onFailure = { "ADB failed: ${it.message ?: "unknown error"}" }
                                )
                            }
                        },
                        enabled = adbCommand.value.isNotBlank()
                    ) { Text("Run command over ADB") }
                    Text(adbStatus.value, style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        "No standard ADB USB interface on this device. USB serial, storage, and other device protocols require their own drivers/protocols.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "Bulk transfers use this device's own USB protocol. Sending arbitrary bytes may have device-specific effects.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(transferStatus.value, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun performUsbBulkRead(
    manager: UsbManager,
    device: UsbDevice,
    usbInterface: UsbInterface,
    endpoint: UsbEndpoint
): String {
    val connection = manager.openDevice(device) ?: error("Android could not open this USB device.")
    try {
        check(connection.claimInterface(usbInterface, true)) { "Could not claim USB interface ${usbInterface.id}." }
        val buffer = ByteArray(4096)
        val count = connection.bulkTransfer(endpoint, buffer, buffer.size, 1500)
        check(count >= 0) { "USB read timed out or the device returned an error." }
        val hex = buffer.copyOf(count).joinToString(" ") { "%02X".format(Locale.ROOT, it.toInt() and 0xff) }
        return "Read $count byte(s): ${if (hex.isEmpty()) "(empty)" else hex}"
    } finally {
        runCatching { connection.releaseInterface(usbInterface) }
        connection.close()
    }
}

private fun performUsbBulkWrite(
    manager: UsbManager,
    device: UsbDevice,
    usbInterface: UsbInterface,
    endpoint: UsbEndpoint,
    payload: ByteArray
): String {
    require(payload.isNotEmpty()) { "Enter at least one byte." }
    require(payload.size <= 16 * 1024) { "A single USB write is limited to 16 KiB." }
    val connection = manager.openDevice(device) ?: error("Android could not open this USB device.")
    try {
        check(connection.claimInterface(usbInterface, true)) { "Could not claim USB interface ${usbInterface.id}." }
        val count = connection.bulkTransfer(endpoint, payload, payload.size, 2000)
        check(count >= 0) { "USB write failed or timed out." }
        return "USB device accepted $count of ${payload.size} byte(s)."
    } finally {
        runCatching { connection.releaseInterface(usbInterface) }
        connection.close()
    }
}

private fun parseHexBytes(value: String): ByteArray {
    val tokens = value.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    require(tokens.isNotEmpty()) { "No bytes supplied." }
    require(tokens.size <= 16 * 1024) { "A single USB write is limited to 16 KiB." }
    require(tokens.all { it.matches(Regex("[0-9A-Fa-f]{2}")) }) {
        "Use two hexadecimal digits per byte, separated by spaces."
    }
    return tokens.map { it.toInt(16).toByte() }.toByteArray()
}
