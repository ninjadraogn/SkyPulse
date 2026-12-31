package com.example.desktop.platform

import com.example.data.weather.GeoLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Privacy-first desktop location helper (Windows & Linux).
 * Defaults to manual city search; OS geolocation is only queried when explicitly clicked
 * by the user:
 * - Windows: .NET System.Device.Location (GeoCoordinateWatcher)
 * - Linux: GeoClue2 `where-am-i` helper (if installed and permitted)
 * Never silently sends IP-tracking requests.
 */
object WindowsLocationProvider {

    val defaultFallbackCity = GeoLocation(
        name = "Seattle",
        region = "Washington",
        country = "United States",
        latitude = 47.6062,
        longitude = -122.3321,
        timezone = "America/Los_Angeles"
    )

    val presetCities: List<GeoLocation> = listOf(
        defaultFallbackCity,
        GeoLocation("New York", "New York", "United States", 40.7128, -74.0060, "America/New_York"),
        GeoLocation("Chicago", "Illinois", "United States", 41.8781, -87.6298, "America/Chicago"),
        GeoLocation("Denver", "Colorado", "United States", 39.7392, -104.9903, "America/Denver"),
        GeoLocation("San Francisco", "California", "United States", 37.7749, -122.4194, "America/Los_Angeles"),
        GeoLocation("Austin", "Texas", "United States", 30.2672, -97.7431, "America/Chicago"),
        GeoLocation("Miami", "Florida", "United States", 25.7617, -80.1918, "America/New_York"),
        GeoLocation("London", "England", "United Kingdom", 51.5072, -0.1276, "Europe/London"),
        GeoLocation("Tokyo", "Tokyo", "Japan", 35.6762, 139.6503, "Asia/Tokyo")
    )

    /**
     * Queries the current OS location service only when explicitly requested by the user.
     * Returns null if denied or unavailable.
     */
    suspend fun tryQueryOsLocation(): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        when (DesktopPlatform.currentOs) {
            DesktopOs.WINDOWS -> queryWindowsGeolocation()
            DesktopOs.LINUX -> queryLinuxGeoClueLocation()
            else -> null
        }
    }

    /**
     * Backward-compatible alias for [tryQueryOsLocation].
     */
    suspend fun tryQueryWindowsLocation(): Pair<Double, Double>? = tryQueryOsLocation()

    private fun queryWindowsGeolocation(): Pair<Double, Double>? = runCatching {
        val script = """
            Add-Type -AssemblyName System.Device
            ${'$'}w = New-Object System.Device.Location.GeoCoordinateWatcher
            ${'$'}w.Start()
            ${'$'}i = 0
            while ((${'$'}w.Status -ne 'Ready') -and (${'$'}i -lt 30)) { Start-Sleep -Milliseconds 100; ${'$'}i++ }
            ${'$'}c = ${'$'}w.Position.Location
            ${'$'}w.Stop()
            if (-not ${'$'}c.IsUnknown) { Write-Output ("{0},{1}" -f ${'$'}c.Latitude, ${'$'}c.Longitude) }
        """.trimIndent()
        val proc = ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", script)
            .redirectErrorStream(true)
            .start()
        val finished = proc.waitFor(8, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return@runCatching null
        }
        val out = proc.inputStream.bufferedReader().readText().trim()
        val parts = out.split(",")
        if (parts.size == 2) {
            val lat = parts[0].trim().toDoubleOrNull()
            val lon = parts[1].trim().toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                return@runCatching lat to lon
            }
        }
        null
    }.getOrNull()

    private fun queryLinuxGeoClueLocation(): Pair<Double, Double>? {
        val candidates = listOf(
            "/usr/libexec/geoclue-2.0/demos/where-am-i",
            "/usr/lib/geoclue-2.0/demos/where-am-i",
            "where-am-i"
        )
        for (bin in candidates) {
            if (bin.startsWith("/") && !File(bin).canExecute()) continue
            val parsed = runCatching {
                val proc = ProcessBuilder(bin, "-t", "5")
                    .redirectErrorStream(true)
                    .start()
                val finished = proc.waitFor(7, TimeUnit.SECONDS)
                if (!finished) {
                    proc.destroyForcibly()
                    return@runCatching null
                }
                val out = proc.inputStream.bufferedReader().readText()
                parseGeoClueOutput(out)
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    internal fun parseGeoClueOutput(rawOutput: String): Pair<Double, Double>? {
        val latRegex = Regex("""Latitude:\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
        val lonRegex = Regex("""Longitude:\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
        val lat = latRegex.find(rawOutput)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return null
        val lon = lonRegex.find(rawOutput)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
    }
}
