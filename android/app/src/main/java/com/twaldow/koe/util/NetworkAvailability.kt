package com.twaldow.koe.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEBOUNCE_MS = 800L

/**
 * Lädt neu, sobald wieder eine Internet-fähige Verbindung da ist - ohne Transport-Filter
 * (WLAN/Mobil/VPN), damit es auch greift, wenn Tailscale nach dem App-Start hochkommt (siehe
 * spec-v1.md Abschnitt 3 "Fehlerfall"). Nur im Vordergrund aktiv: registriert in ON_START,
 * abgemeldet in ON_STOP. Mehrere Änderungen kurz hintereinander werden debounct, damit kein
 * Reload-Sturm entsteht.
 */
@Composable
fun ObserveNetworkAvailability(onAvailable: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner, context) {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        var debounceJob: Job? = null

        fun scheduleReload() {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(DEBOUNCE_MS)
                onAvailable()
            }
        }

        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = scheduleReload()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = scheduleReload()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> runCatching { connectivityManager?.registerNetworkCallback(networkRequest, callback) }
                Lifecycle.Event.ON_STOP -> {
                    debounceJob?.cancel()
                    runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            debounceJob?.cancel()
            runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
        }
    }
}
