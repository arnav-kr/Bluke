package dev.arnv.bluke.ui

import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.bluetooth.BluetoothState

@Composable
internal fun ProfileNotSupportedScreen(
    bluetoothState: BluetoothState,
    onEnableBluetooth: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit
) {
    val resourceContext = androidx.compose.ui.platform.LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (bluetoothState is BluetoothState.CheckingCapabilities || bluetoothState is BluetoothState.InitializingCapabilities) {
                Icons.AutoMirrored.Filled.BluetoothSearching
            } else {
                Icons.Default.BluetoothDisabled
            },
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = when (bluetoothState) {
                is BluetoothState.InitializingCapabilities, is BluetoothState.CheckingCapabilities -> resourceContext.getString(R.string.ui_checking_compatibility)
                is BluetoothState.PermissionRequired -> resourceContext.getString(R.string.ui_permissions_needed)
                is BluetoothState.Unsupported -> resourceContext.getString(R.string.ui_bluetooth_not_supported)
                is BluetoothState.ProfileNotSupported -> resourceContext.getString(R.string.ui_device_not_compatible)
                else -> resourceContext.getString(R.string.ui_bluetooth_is_off)
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        if (bluetoothState is BluetoothState.CheckingCapabilities || bluetoothState is BluetoothState.InitializingCapabilities) {
            Text(
                text = resourceContext.getString(R.string.ui_verifying_that_this_phone_s_firmware_provides_the_bluetooth_hid_device_r),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        } else if (bluetoothState is BluetoothState.ProfileNotSupported) {
            Text(
                text = resourceContext.getString(R.string.ui_bluke_could_not_access_the_bluetooth_hid_device_role_after_repeated_atte),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = resourceContext.getString(R.string.ui_compatibility_depends_on_the_exact_firmware_not_just_the_phone_brand_or_),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        } else {
            Text(
                text = when (bluetoothState) {
                    BluetoothState.PermissionRequired -> resourceContext.getString(
                        if (android.os.Build.VERSION.SDK_INT >= 31) R.string.ui_bluetooth_connect_advertise_scan_permissions_are_required
                        else R.string.ui_location_permission_is_required_on_android_10_and_earlier_to_use_bluetoo
                    )
                    is BluetoothState.Unsupported -> resourceContext.getString(R.string.ui_this_device_does_not_have_bluetooth_hardware)
                    else -> resourceContext.getString(R.string.ui_please_enable_bluetooth_to_connect_devices)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(32.dp))
        if (bluetoothState is BluetoothState.CheckingCapabilities || bluetoothState is BluetoothState.InitializingCapabilities) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
        } else if (bluetoothState is BluetoothState.PermissionRequired) {
            Button(onClick = onOpenSettings) { Text(stringResource(R.string.ui_open_settings)) }
        } else if (bluetoothState is BluetoothState.BluetoothOff) {
            Button(
                onClick = onEnableBluetooth,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(stringResource(R.string.ui_turn_on_bluetooth))
            }
        } else if (bluetoothState is BluetoothState.ProfileNotSupported) {
            OutlinedButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_retry))
            }
        }
    }
}
