@file:Suppress("LongMethod")

package com.ratb.app.ui.asr

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ratb.app.R
import com.ratb.core.model.AppSettings
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Input types that belong to a connected headset, earbuds, or external mic. */
private val HEADSET_MIC_TYPES = setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_ACCESSORY
)

private val BLUETOOTH_MIC_TYPES = setOf(
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET
)

/**
 * Points recognition at a specific input device. The stored
 * `AudioDeviceInfo.id` is resolved when a session starts, so an unplugged
 * headset falls back to the system default instead of failing the session.
 */
@Composable
internal fun MicrophoneRow(selectedId: Int, onSelect: (Int) -> Unit) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    val devices = remember(selectedId, picking) {
        context.getSystemService(AudioManager::class.java)
            ?.getDevices(AudioManager.GET_DEVICES_INPUTS)
            ?.toList()
            .orEmpty()
    }
    val selected = devices.firstOrNull { device -> device.id == selectedId }
    var bluetoothAllowed by remember { mutableStateOf(canReadBluetoothNames(context)) }
    val headsetName = rememberBluetoothHeadsetName(bluetoothAllowed)
    val requestBluetooth = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> bluetoothAllowed = granted }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.asr_mic))
            Text(
                text = selected?.let { device -> micLabel(device, headsetName) }
                    ?: stringResource(R.string.asr_mic_default),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = {
                picking = true
                // Android 12+ hides device names behind a runtime permission;
                // without it the picker falls back to the generic label.
                if (!bluetoothAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    requestBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
            },
            modifier = Modifier.testTag("asr_mic_change")
        ) {
            Text(stringResource(R.string.asr_mic_change))
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.asr_mic_dialog_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    pickerDevices(devices).forEach { device ->
                        val isSelected =
                            device.id == selectedId || isDefaultBuiltin(selectedId, device)
                        MicOption(
                            label = micLabel(device, headsetName),
                            selected = isSelected,
                            onClick = {
                                onSelect(device.id)
                                picking = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { picking = false }) {
                    Text(stringResource(R.string.asr_mic_close))
                }
            }
        )
    }
}

@Composable
private fun MicOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

/**
 * Connected headsets first, then the phone's main built-in mic. The extra
 * internal mics and the telephony input are not useful for dictating a dhikr.
 */
private fun pickerDevices(inputs: List<AudioDeviceInfo>): List<AudioDeviceInfo> {
    val headsets = inputs.filter { device -> device.type in HEADSET_MIC_TYPES }
    val builtin = inputs.firstOrNull { device ->
        device.type == AudioDeviceInfo.TYPE_BUILTIN_MIC
    }
    return if (builtin == null) headsets else headsets + builtin
}

/** The stored default points at the built-in mic when that is the only input. */
private fun isDefaultBuiltin(selectedId: Int, device: AudioDeviceInfo): Boolean =
    selectedId == AppSettings.DEFAULT_ASR_MIC_DEVICE_ID &&
        device.type == AudioDeviceInfo.TYPE_BUILTIN_MIC

/**
 * The connected Bluetooth headset's own name ("soundcore Life U2i"), or null
 * when Bluetooth is off, nothing is connected, or the permission is missing.
 */
@Composable
private fun rememberBluetoothHeadsetName(enabled: Boolean): String? {
    val context = LocalContext.current
    var name by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(context, enabled) {
        if (!enabled) return@LaunchedEffect
        name = withContext(Dispatchers.IO) { connectedBluetoothHeadsetName(context) }
    }
    return name
}

private fun canReadBluetoothNames(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

/**
 * `AudioDeviceInfo.productName` is not usable for Bluetooth inputs: the SCO
 * device carries no address, and ROMs such as MIUI report the phone model for
 * every input. The headset profile is the only reliable source of the name.
 */
private suspend fun connectedBluetoothHeadsetName(context: Context): String? {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    if (adapter == null || !adapter.isEnabled || !canReadBluetoothNames(context)) return null
    return suspendCancellableCoroutine { continuation ->
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val name = try {
                    proxy.connectedDevices.firstOrNull()?.name
                } catch (_: SecurityException) {
                    null
                }
                adapter.closeProfileProxy(profile, proxy)
                if (continuation.isActive) continuation.resume(name)
            }

            override fun onServiceDisconnected(profile: Int) = Unit
        }
        val requested = adapter.getProfileProxy(context, listener, BluetoothProfile.HEADSET)
        if (!requested && continuation.isActive) continuation.resume(null)
    }
}

@Composable
private fun micLabel(device: AudioDeviceInfo, headsetName: String?): String {
    val kind = stringResource(
        when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> R.string.asr_mic_builtin
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> R.string.asr_mic_wired
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> R.string.asr_mic_bluetooth
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> R.string.asr_mic_usb
            else -> R.string.asr_mic_other
        }
    )
    return when {
        device.type == AudioDeviceInfo.TYPE_BUILTIN_MIC -> kind
        device.type in BLUETOOTH_MIC_TYPES -> headsetName?.takeIf { it.isNotBlank() } ?: kind
        else -> usableProductName(device) ?: kind
    }
}

/** Rejects the phone-model name that some ROMs report for every input. */
private fun usableProductName(device: AudioDeviceInfo): String? {
    val name = device.productName?.toString()?.trim().orEmpty()
    return name.takeIf { it.isNotBlank() && !it.equals(Build.MODEL, ignoreCase = true) }
}
