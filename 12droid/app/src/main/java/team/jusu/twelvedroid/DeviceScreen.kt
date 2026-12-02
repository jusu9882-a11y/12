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
import android.hardware.usb.UsbDevice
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale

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
    val batteryPercent = remember(batteryManager) {
        batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
    val networkLabel = remember(connectivityManager) {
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
    val storage = remember {
        val stats = StatFs(Environment.getDataDirectory().absolutePath)
        "App device storage: ${formatBytes(stats.availableBytes)} free of ${formatBytes(stats.totalBytes)}"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Device communication", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Live values read from Android system APIs. Access is limited by Android permissions and the app sandbox.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("This phone", style = MaterialTheme.typography.titleMedium)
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
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(row.device.deviceName, style = MaterialTheme.typography.titleSmall)
                    Text(row.description, style = MaterialTheme.typography.bodySmall)
                    Text("Class ${row.device.deviceClass} • Subclass ${row.device.deviceSubclass}")
                    if (row.granted) {
                        Text("Android USB permission granted", color = MaterialTheme.colorScheme.primary)
                        (0 until row.device.interfaceCount).map(row.device::getInterface).forEach { usbInterface ->
                            Text(
                                "Interface ${usbInterface.id}: class ${usbInterface.interfaceClass}, " +
                                    "subclass ${usbInterface.interfaceSubclass}, endpoints ${usbInterface.endpointCount}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text("Enumeration is active. Data transfer support is the next USB layer.")
                    } else {
                        TextButton(onClick = { requestUsbPermission(row.device) }) {
                            Text("Request Android USB permission")
                        }
                    }
                }
            }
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
