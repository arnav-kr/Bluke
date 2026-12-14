package dev.arnv.bluke

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

internal fun requiredBluetoothPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.BLUETOOTH_SCAN,
    ) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

internal fun Context.hasBluetoothPermissions(): Boolean =
    requiredBluetoothPermissions().all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }
