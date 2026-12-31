package com.example.data.weather

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.os.Build
import android.util.Log
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

private const val TAG = "DeviceLocationProvider"

class DeviceLocationProvider(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): GeoLocation? = withContext(Dispatchers.IO) {
        try {
            val cancellationToken = CancellationTokenSource()
            val freshLocation = withTimeoutOrNull(8_000L) {
                fusedClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cancellationToken.token
                ).await()
            }
            val loc = freshLocation ?: fusedClient.lastLocation.await()
            if (loc == null) {
                AppDebugLogger.warn(DebugCategory.LOCATION, "GPS fix unavailable (fresh + lastLocation null)")
                return@withContext null
            }
            val resolvedName = reverseGeocodeName(loc.latitude, loc.longitude)
            val result = GeoLocation(
                name = resolvedName.first,
                region = resolvedName.second,
                country = resolvedName.third,
                latitude = loc.latitude,
                longitude = loc.longitude
            )
            AppDebugLogger.info(
                DebugCategory.LOCATION,
                "GPS lock resolved to ${result.displayTitle}",
                String.format(Locale.US, "coarse=%.2f, %.2f", loc.latitude, loc.longitude)
            )
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission not granted", e)
            AppDebugLogger.warn(DebugCategory.LOCATION, "Location permission not granted")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Unable to obtain device location", e)
            AppDebugLogger.error(DebugCategory.LOCATION, "Unable to obtain device location", e)
            null
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocodeName(lat: Double, lon: Double): Triple<String, String, String> {
        val fallback = Triple(
            String.format(Locale.US, "Station %.2f, %.2f", lat, lon),
            "GPS",
            ""
        )
        if (!Geocoder.isPresent()) return fallback
        return try {
            val geocoder = Geocoder(appContext, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(3_000L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lon, 1) { addresses ->
                            val addr = addresses.firstOrNull()
                            val city = addr?.locality ?: addr?.subAdminArea ?: fallback.first
                            val region = addr?.adminArea ?: ""
                            val country = addr?.countryName ?: ""
                            cont.resume(Triple(city, region, country))
                        }
                    }
                } ?: fallback
            } else {
                val addr = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                val city = addr?.locality ?: addr?.subAdminArea ?: fallback.first
                val region = addr?.adminArea ?: ""
                val country = addr?.countryName ?: ""
                Triple(city, region, country)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Reverse geocoding failed", e)
            fallback
        }
    }
}
