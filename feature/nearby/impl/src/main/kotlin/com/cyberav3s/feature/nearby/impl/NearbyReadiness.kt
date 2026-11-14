package com.cyberav3s.feature.nearby.impl

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

enum class NearbyBlocker { PlayServicesMissing, NoBluetoothHardware, PermissionsNeeded, BluetoothOff, LocationOff }

data class NearbyChecklist(val wifi: Boolean = true, val bluetooth: Boolean = true, val permissions: Boolean = true, val location: Boolean? = null)

enum class ChecklistItem { Wifi, Bluetooth, Permissions, Location }

object NearbyReadiness {

    val requiredPermissions: Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.NEARBY_WIFI_DEVICES,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.ACCESS_FINE_LOCATION,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        else -> arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    val requestPermissions: Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> requiredPermissions
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> requiredPermissions + Manifest.permission.ACCESS_COARSE_LOCATION
        else -> requiredPermissions
    }

    fun blocker(context: Context): NearbyBlocker? {
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS) return NearbyBlocker.PlayServicesMissing
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return NearbyBlocker.NoBluetoothHardware
        if (requiredPermissions.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }) return NearbyBlocker.PermissionsNeeded
        if (!adapter.isEnabled) return NearbyBlocker.BluetoothOff
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            val lm = context.getSystemService(LocationManager::class.java)
            if (lm == null || !LocationManagerCompat.isLocationEnabled(lm)) return NearbyBlocker.LocationOff
        }
        return null
    }

    fun checklist(context: Context): NearbyChecklist {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val location = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            context.getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false
        } else null
        return NearbyChecklist(
            wifi = !wifiOff(context),
            bluetooth = adapter?.isEnabled == true,
            permissions = requiredPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED },
            location = location,
        )
    }

    @Suppress("DEPRECATION")
    fun wifiOff(context: Context): Boolean = context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == false

    fun settingsIntent(blocker: NearbyBlocker): Intent? = when (blocker) {
        NearbyBlocker.BluetoothOff -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        NearbyBlocker.LocationOff -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        else -> null
    }

    fun wifiSettingsIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
}
