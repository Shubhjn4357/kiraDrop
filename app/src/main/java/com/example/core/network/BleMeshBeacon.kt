package com.example.core.network

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

private const val TAG = "BleMeshBeacon"

data class BleNearbyBeacon(
    val shortId: String,
    val rssi: Int,
    val lastSeenMs: Long = System.currentTimeMillis(),
)

/**
 * Lightweight Bluetooth LE proximity beacon for zero-Wi-Fi discovery fallback
 * and auto-reconnect triggers when routers block multicast.
 * Uses neverForLocation on Android 12+ so no location permission is required.
 */
class BleMeshBeacon(
    context: Context,
    private val onBeaconSeen: (BleNearbyBeacon) -> Unit,
) {
    private val appContext = context.applicationContext
    private val serviceUuid = ParcelUuid(UUID.fromString("0000FD5A-4B69-7261-4472-6F704D657368"))

    private val bluetoothAdapter by lazy {
        appContext.getSystemService(BluetoothManager::class.java)?.adapter
    }
    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanner: BluetoothLeScanner? = null

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _nearbyCount = MutableStateFlow(0)
    val nearbyCount: StateFlow<Int> = _nearbyCount.asStateFlow()

    private val seenMap = mutableMapOf<String, BleNearbyBeacon>()

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            Log.d(TAG, "BLE beacon advertising started")
        }
        override fun onStartFailure(errorCode: Int) {
            Log.w(TAG, "BLE advertise failed: $errorCode")
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result ?: return
            val bytes = result.scanRecord?.getServiceData(serviceUuid)
            val shortId = bytes?.toString(Charsets.UTF_8)?.take(8).orEmpty()
                .ifBlank { result.device?.address?.takeLast(5).orEmpty() }
            if (shortId.isBlank()) return
            val beacon = BleNearbyBeacon(shortId = shortId, rssi = result.rssi)
            synchronized(seenMap) {
                seenMap[shortId] = beacon
                _nearbyCount.value = seenMap.size
            }
            onBeaconSeen(beacon)
        }
    }

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun start(selfFingerprint: String): Boolean {
        if (!hasBlePermissions()) return false
        val adapter = bluetoothAdapter ?: return false
        if (!adapter.isEnabled) return false

        val ok = runCatching {
            val adv = adapter.bluetoothLeAdvertiser
            if (adv != null) {
                val settings = AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                    .setConnectable(false)
                    .build()
                val shortPayload = selfFingerprint.take(6).toByteArray(Charsets.UTF_8)
                val data = AdvertiseData.Builder()
                    .addServiceUuid(serviceUuid)
                    .addServiceData(serviceUuid, shortPayload)
                    .setIncludeDeviceName(false)
                    .build()
                adv.startAdvertising(settings, data, advertiseCallback)
                advertiser = adv
            }

            val scn = adapter.bluetoothLeScanner
            if (scn != null) {
                val filter = ScanFilter.Builder().setServiceUuid(serviceUuid).build()
                val scanSettings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                    .build()
                scn.startScan(listOf(filter), scanSettings, scanCallback)
                scanner = scn
            }
            true
        }.onFailure {
            Log.w(TAG, "BLE start skipped: ${it.localizedMessage}")
        }.getOrDefault(false)

        _isActive.value = ok
        return ok
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }
        runCatching { scanner?.stopScan(scanCallback) }
        advertiser = null
        scanner = null
        _isActive.value = false
    }
}
