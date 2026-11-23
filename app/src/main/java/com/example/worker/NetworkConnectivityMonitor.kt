package com.example.worker

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import com.example.application.ReminderSyncCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object NetworkConnectivityMonitor {

    private const val TAG = "NetworkMonitor"
    private const val RECOVERY_COOLDOWN_MS = 2_500L

    private val registered = AtomicBoolean(false)
    private val lastRecoveryTriggerMs = AtomicLong(0L)
    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    fun register(context: Context) {
        if (!registered.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return

        _isOnline.value = checkCurrentlyConnected(cm)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasOffline = !_isOnline.value
                _isOnline.value = true
                val now = System.currentTimeMillis()
                val prev = lastRecoveryTriggerMs.get()
                if ((wasOffline || prev == 0L) && (now - prev) >= RECOVERY_COOLDOWN_MS) {
                    if (lastRecoveryTriggerMs.compareAndSet(prev, now)) {
                        ReminderSyncCoordinator.onNetworkRestored(appContext)
                    }
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val validated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                } else {
                    true
                }
                val connected = hasInternet && validated
                val wasOffline = !_isOnline.value
                _isOnline.value = connected
                if (connected && wasOffline) {
                    val now = System.currentTimeMillis()
                    val prev = lastRecoveryTriggerMs.get()
                    if ((now - prev) >= RECOVERY_COOLDOWN_MS && lastRecoveryTriggerMs.compareAndSet(prev, now)) {
                        ReminderSyncCoordinator.onNetworkRestored(appContext)
                    }
                }
            }

            override fun onLost(network: Network) {
                _isOnline.value = checkCurrentlyConnected(cm)
            }
        }

        runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.onFailure { err ->
            registered.set(false)
            Log.w(TAG, "Gagal mendaftarkan NetworkCallback: ${err.message}")
        }
    }

    private fun checkCurrentlyConnected(cm: ConnectivityManager): Boolean {
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val validated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            true
        }
        return hasInternet && validated
    }
}
