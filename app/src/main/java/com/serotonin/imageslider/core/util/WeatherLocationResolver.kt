package com.serotonin.imageslider.core.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class WeatherCoordinates(val latitude: Double, val longitude: Double)

object WeatherLocationResolver {
    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): WeatherCoordinates? = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext null
        val manager = context.getSystemService(LocationManager::class.java)
        val remembered = manager.getProviders(true).mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let { WeatherCoordinates(it.latitude, it.longitude) }
        if (remembered != null) return@withContext remembered
        if (Build.VERSION.SDK_INT < 30) return@withContext null
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) } ?: return@withContext null
        withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                manager.getCurrentLocation(provider, cancellation, context.mainExecutor) { location ->
                    if (continuation.isActive) continuation.resume(location?.let { WeatherCoordinates(it.latitude, it.longitude) })
                }
            }
        }
    }
}
