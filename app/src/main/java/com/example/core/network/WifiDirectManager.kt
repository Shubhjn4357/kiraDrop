package com.example.core.network

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WifiDirectGroupState(
    val isActive: Boolean = false,
    val isNegotiating: Boolean = false,
    val groupOwnerIp: String = "",
    val networkName: String = "",
    val passphrase: String = "",
    val statusMessage: String = "Off",
)

/**
 * Automatic Wi-Fi Direct (P2P) group negotiation using Android's WifiP2pManager.
 * Uses NEARBY_WIFI_DEVICES (neverForLocation) on Android 13+ and falls back to
 * ACCESS_FINE_LOCATION on Android 12 and below.
 */
class WifiDirectManager(
    private val context: Context,
    private val onGroupReady: (groupOwnerIp: String) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val manager: WifiP2pManager? = appContext.getSystemService(WifiP2pManager::class.java)
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false

    private val _groupState = MutableStateFlow(WifiDirectGroupState())
    val groupState: StateFlow<WifiDirectGroupState> = _groupState.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION) {
                val ch = channel ?: return
                val mgr = manager ?: return
                runCatching {
                    mgr.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
                        if (info != null && info.groupFormed) {
                            val ip = info.groupOwnerAddress?.hostAddress.orEmpty()
                            _groupState.value = _groupState.value.copy(
                                isActive = true,
                                isNegotiating = false,
                                groupOwnerIp = ip,
                                statusMessage = if (ip.isNotBlank()) "Group active at $ip" else "Group formed",
                            )
                            if (ip.isNotBlank()) onGroupReady(ip)
                            runCatching {
                                mgr.requestGroupInfo(ch) { group ->
                                    if (group != null) {
                                        _groupState.value = _groupState.value.copy(
                                            isActive = true,
                                            isNegotiating = false,
                                            networkName = group.networkName.orEmpty(),
                                            passphrase = group.passphrase.orEmpty(),
                                        )
                                    }
                                }
                            }
                        } else if (_groupState.value.isActive) {
                            _groupState.value = WifiDirectGroupState(statusMessage = "Group ended")
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startGroup(): Boolean {
        val mgr = manager ?: run {
            _groupState.value = WifiDirectGroupState(statusMessage = "Wi-Fi Direct unavailable on this device")
            return false
        }
        val ch = channel ?: mgr.initialize(appContext, Looper.getMainLooper(), null).also { channel = it }
        if (ch == null) {
            _groupState.value = WifiDirectGroupState(statusMessage = "Failed to initialize Wi-Fi Direct")
            return false
        }
        registerReceiverIfNeeded()
        _groupState.value = WifiDirectGroupState(isNegotiating = true, statusMessage = "Starting Wi-Fi Direct group…")
        return runCatching {
            mgr.createGroup(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    _groupState.value = _groupState.value.copy(
                        isActive = true,
                        isNegotiating = false,
                        statusMessage = "Negotiating group info…",
                    )
                    runCatching {
                        mgr.requestGroupInfo(ch) { group ->
                            if (group != null) {
                                _groupState.value = _groupState.value.copy(
                                    isActive = true,
                                    isNegotiating = false,
                                    networkName = group.networkName.orEmpty(),
                                    passphrase = group.passphrase.orEmpty(),
                                    statusMessage = "Ready · ${group.networkName}",
                                )
                            }
                        }
                    }
                }

                override fun onFailure(reason: Int) {
                    val label = when (reason) {
                        WifiP2pManager.BUSY -> "Wi-Fi Direct busy — try again"
                        WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct not supported"
                        else -> "Permission denied or Wi-Fi off"
                    }
                    _groupState.value = WifiDirectGroupState(statusMessage = label)
                }
            })
            true
        }.getOrElse {
            _groupState.value = WifiDirectGroupState(statusMessage = "Unable to start group: ${it.localizedMessage}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopGroup() {
        val mgr = manager
        val ch = channel
        if (mgr != null && ch != null) {
            runCatching { mgr.removeGroup(ch, null) }
        }
        unregisterReceiver()
        _groupState.value = WifiDirectGroupState(statusMessage = "Off")
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        runCatching {
            ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    private fun unregisterReceiver() {
        if (!receiverRegistered) return
        runCatching { appContext.unregisterReceiver(receiver) }
        receiverRegistered = false
    }

    fun release() {
        if (_groupState.value.isActive) stopGroup() else unregisterReceiver()
    }

    companion object {
        fun requiredPermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(android.Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
            }
    }
}
