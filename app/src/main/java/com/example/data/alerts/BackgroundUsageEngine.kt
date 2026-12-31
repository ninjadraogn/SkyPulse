package com.example.data.alerts

import android.app.ActivityManager
import android.app.job.JobScheduler
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

const val SEVERE_MONITOR_JOB_ID = 44710
const val WIDGET_REFRESH_JOB_ID = 44711

/**
 * Adaptive power profiles controlling how SkyPulse balances real-time severe alert
 * responsiveness, home-screen widget freshness, and Android Doze/battery efficiency.
 */
enum class BackgroundPowerMode(
    val label: String,
    val badge: String,
    val summary: String,
    val defaultAlertIntervalMinutes: Int,
    val defaultWidgetIntervalMinutes: Int,
    val flexRatio: Double,
    val defaultWifiOnlyWidgets: Boolean,
    val defaultPauseOnPowerSaver: Boolean,
    val defaultPauseOnLowBattery: Boolean
) {
    ECO(
        label = "Battery Saver",
        badge = "Eco",
        summary = "Minimal wakeups • 60m alert checks, 3h Wi-Fi widget sync, pauses on low battery",
        defaultAlertIntervalMinutes = 60,
        defaultWidgetIntervalMinutes = 180,
        flexRatio = 0.35,
        defaultWifiOnlyWidgets = true,
        defaultPauseOnPowerSaver = true,
        defaultPauseOnLowBattery = true
    ),
    BALANCED(
        label = "Balanced",
        badge = "Balanced",
        summary = "Doze-friendly batching • 30m alert checks, 60m widget sync, auto-boosts during storms",
        defaultAlertIntervalMinutes = 30,
        defaultWidgetIntervalMinutes = 60,
        flexRatio = 0.25,
        defaultWifiOnlyWidgets = false,
        defaultPauseOnPowerSaver = true,
        defaultPauseOnLowBattery = true
    ),
    STORM_GUARD(
        label = "Storm Guard",
        badge = "High Alert",
        summary = "Fastest protection • 15m severe checks, 30m widget sync, runs even on low battery",
        defaultAlertIntervalMinutes = 15,
        defaultWidgetIntervalMinutes = 30,
        flexRatio = 0.15,
        defaultWifiOnlyWidgets = false,
        defaultPauseOnPowerSaver = false,
        defaultPauseOnLowBattery = false
    )
}

/**
 * Locally persisted background execution preferences. Zero personal information.
 */
data class BackgroundUsageConfig(
    val powerMode: BackgroundPowerMode = BackgroundPowerMode.BALANCED,
    val widgetBackgroundSyncEnabled: Boolean = true,
    val widgetSyncIntervalMinutes: Int = 60,
    val wifiOnlyWidgetSync: Boolean = false,
    val pauseRoutineSyncOnPowerSaver: Boolean = true,
    val pauseRoutineSyncOnLowBattery: Boolean = true,
    val autoBoostDuringActiveSevereAlert: Boolean = true,
    val autoRescheduleOnBoot: Boolean = true
) {
    fun normalized(): BackgroundUsageConfig = copy(
        widgetSyncIntervalMinutes = when {
            widgetSyncIntervalMinutes <= 30 -> 30
            widgetSyncIntervalMinutes <= 60 -> 60
            widgetSyncIntervalMinutes <= 120 -> 120
            else -> 180
        }
    )

    fun withPowerMode(mode: BackgroundPowerMode): BackgroundUsageConfig = copy(
        powerMode = mode,
        widgetSyncIntervalMinutes = mode.defaultWidgetIntervalMinutes,
        wifiOnlyWidgetSync = mode.defaultWifiOnlyWidgets,
        pauseRoutineSyncOnPowerSaver = mode.defaultPauseOnPowerSaver,
        pauseRoutineSyncOnLowBattery = mode.defaultPauseOnLowBattery
    ).normalized()
}

enum class BackgroundSyncJobType(val label: String) {
    SEVERE_ALERTS("Severe Watch"),
    WIDGET_REFRESH("Widget Sync"),
    COMBINED_SYNC("Manual Sync")
}

enum class BackgroundSyncOutcome(val label: String, val isHealthy: Boolean) {
    SUCCESS("Synced", true),
    SKIPPED_POWER_SAVER("Paused (Power Saver)", true),
    SKIPPED_LOW_BATTERY("Paused (Low Battery)", true),
    SKIPPED_DATA_SAVER("Paused (Data Saver)", true),
    FAILED("Retry Scheduled", false)
}

data class BackgroundRunRecord(
    val timestampMillis: Long,
    val jobType: BackgroundSyncJobType,
    val outcome: BackgroundSyncOutcome,
    val durationMs: Long,
    val summary: String,
    val alertsFound: Int = 0
)

/**
 * Pure Kotlin execution plan produced by [BackgroundPolicyPlanner] and applied
 * directly to Android's JobScheduler for both Severe Alert Watch and Widget Sync.
 */
data class BackgroundSchedulePlan(
    val scheduleAlertJob: Boolean,
    val alertIntervalMinutes: Int,
    val alertFlexMinutes: Int,
    val alertBoostedByActiveStorm: Boolean,
    val alertRequiresBatteryNotLow: Boolean,
    val scheduleWidgetJob: Boolean,
    val widgetIntervalMinutes: Int,
    val widgetFlexMinutes: Int,
    val widgetRequiresUnmeteredWifi: Boolean,
    val widgetRequiresBatteryNotLow: Boolean,
    val persistAcrossReboot: Boolean
)

/**
 * Pure Kotlin policy planner — computes Doze-friendly intervals, flex windows,
 * network/battery constraints, and active-storm auto-boost cadence.
 */
object BackgroundPolicyPlanner {
    fun computePlan(
        usageConfig: BackgroundUsageConfig,
        monitorConfig: RealTimeSevereMonitorConfig,
        notificationsEnabled: Boolean,
        hasActiveSevereAlert: Boolean
    ): BackgroundSchedulePlan {
        val safeUsage = usageConfig.normalized()
        val safeMonitor = monitorConfig.normalized()

        val alertJobEnabled = safeMonitor.enabled && safeMonitor.backgroundPollingEnabled && notificationsEnabled
        val baseAlertMinutes = safeMonitor.backgroundPollMinutes.coerceAtLeast(15)
        val shouldBoost = alertJobEnabled && safeUsage.autoBoostDuringActiveSevereAlert && hasActiveSevereAlert && baseAlertMinutes > 15
        val effectiveAlertMinutes = if (shouldBoost) 15 else baseAlertMinutes

        // Flex window lets Android batch radio wakeups with other apps during Doze
        val alertFlexMinutes = computeFlexMinutes(
            intervalMinutes = effectiveAlertMinutes,
            ratio = if (shouldBoost) 0.20 else safeUsage.powerMode.flexRatio
        )

        val alertRequiresBatteryNotLow = safeUsage.powerMode == BackgroundPowerMode.ECO && !hasActiveSevereAlert

        val widgetJobEnabled = safeUsage.widgetBackgroundSyncEnabled
        val widgetIntervalMinutes = safeUsage.widgetSyncIntervalMinutes.coerceAtLeast(30)
        val widgetFlexMinutes = computeFlexMinutes(
            intervalMinutes = widgetIntervalMinutes,
            ratio = safeUsage.powerMode.flexRatio
        )

        return BackgroundSchedulePlan(
            scheduleAlertJob = alertJobEnabled,
            alertIntervalMinutes = effectiveAlertMinutes,
            alertFlexMinutes = alertFlexMinutes,
            alertBoostedByActiveStorm = shouldBoost,
            alertRequiresBatteryNotLow = alertRequiresBatteryNotLow,
            scheduleWidgetJob = widgetJobEnabled,
            widgetIntervalMinutes = widgetIntervalMinutes,
            widgetFlexMinutes = widgetFlexMinutes,
            widgetRequiresUnmeteredWifi = safeUsage.wifiOnlyWidgetSync,
            widgetRequiresBatteryNotLow = safeUsage.pauseRoutineSyncOnLowBattery,
            persistAcrossReboot = safeUsage.autoRescheduleOnBoot
        )
    }

    private fun computeFlexMinutes(intervalMinutes: Int, ratio: Double): Int {
        // Android JobInfo enforces minimum flex of 5 minutes (or interval/3, whichever fits)
        val raw = (intervalMinutes * ratio).toInt()
        return raw.coerceIn(5, (intervalMinutes / 2).coerceAtLeast(5))
    }
}

enum class BackgroundHealthLevel(val label: String) {
    OPTIMAL("Optimal"),
    LIMITED("Limited"),
    RESTRICTED("Restricted")
}

data class OsBackgroundHealthSnapshot(
    val healthLevel: BackgroundHealthLevel,
    val isBackgroundRestricted: Boolean,
    val isBatteryOptimizationExempt: Boolean,
    val isPowerSaveMode: Boolean,
    val isDataSaverActive: Boolean,
    val standbyBucketLabel: String,
    val notificationsEnabled: Boolean,
    val alertJobScheduled: Boolean,
    val widgetJobScheduled: Boolean,
    val headline: String,
    val guidance: String
)

/**
 * Inspects real Android OS background execution state using strictly read-only,
 * Play-compliant system APIs (zero dangerous or restricted permissions).
 */
object BackgroundHealthInspector {
    fun inspect(context: Context): OsBackgroundHealthSnapshot {
        val appContext = context.applicationContext
        val activityManager = appContext.getSystemService(ActivityManager::class.java)
        val powerManager = appContext.getSystemService(PowerManager::class.java)
        val connectivityManager = appContext.getSystemService(ConnectivityManager::class.java)
        val jobScheduler = appContext.getSystemService(JobScheduler::class.java)

        val isBgRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { activityManager?.isBackgroundRestricted ?: false }.getOrDefault(false)
        } else {
            false
        }

        val isBatteryExempt = runCatching {
            powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) ?: false
        }.getOrDefault(false)

        val isPowerSave = runCatching {
            powerManager?.isPowerSaveMode ?: false
        }.getOrDefault(false)

        val isDataSaver = runCatching {
            connectivityManager?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }.getOrDefault(false)

        val standbyBucketLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val usageManager = appContext.getSystemService(UsageStatsManager::class.java)
                when (usageManager?.appStandbyBucket) {
                    UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "Active"
                    UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "Working Set"
                    UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "Frequent"
                    UsageStatsManager.STANDBY_BUCKET_RARE -> "Rare"
                    45 -> "Restricted" // STANDBY_BUCKET_RESTRICTED (API 30+)
                    else -> "Standard"
                }
            }.getOrDefault("Standard")
        } else {
            "Standard"
        }

        val notificationsEnabled = runCatching {
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        }.getOrDefault(true)

        val alertScheduled = runCatching {
            jobScheduler?.getPendingJob(SEVERE_MONITOR_JOB_ID) != null
        }.getOrDefault(false)

        val widgetScheduled = runCatching {
            jobScheduler?.getPendingJob(WIDGET_REFRESH_JOB_ID) != null
        }.getOrDefault(false)

        val healthLevel = when {
            isBgRestricted || standbyBucketLabel == "Restricted" -> BackgroundHealthLevel.RESTRICTED
            !notificationsEnabled || isPowerSave || isDataSaver || standbyBucketLabel == "Rare" -> BackgroundHealthLevel.LIMITED
            else -> BackgroundHealthLevel.OPTIMAL
        }

        val headline = when (healthLevel) {
            BackgroundHealthLevel.RESTRICTED -> "Android is restricting background usage"
            BackgroundHealthLevel.LIMITED -> when {
                !notificationsEnabled -> "System notifications are turned off"
                isPowerSave -> "Android Battery Saver is active"
                isDataSaver -> "Android Data Saver is limiting background sync"
                else -> "Android placed SkyPulse in a low-priority standby bucket"
            }
            BackgroundHealthLevel.OPTIMAL -> if (isBatteryExempt) {
                "Unrestricted background protection active"
            } else {
                "Battery-smart background sync healthy"
            }
        }

        val guidance = when (healthLevel) {
            BackgroundHealthLevel.RESTRICTED ->
                "Open Android App Battery Usage below and switch SkyPulse from Restricted to Optimized (or Unrestricted for fastest storm alerts)."
            BackgroundHealthLevel.LIMITED -> when {
                !notificationsEnabled ->
                    "Enable notifications in Android App Settings so Tornado, Flash Flood, and High Wind pushes can alert you."
                isPowerSave ->
                    "Routine widget sync pauses automatically while Battery Saver is on; Tornado alerts resume as soon as the OS grants a window."
                isDataSaver ->
                    "Allow unrestricted data for SkyPulse in App Info if you want cellular severe weather checks while Data Saver is enabled."
                else ->
                    "Pinning a home screen widget or setting App Battery Usage to Unrestricted keeps background checks timely."
            }
            BackgroundHealthLevel.OPTIMAL -> if (isBatteryExempt) {
                "SkyPulse can run timely Tornado/Flood checks and keep all 5 widgets fresh with minimal wakeups."
            } else {
                "Doze-batched JobScheduler sync is running smoothly. Choose Unrestricted in Android Battery Settings only if you want zero Doze delay during severe storms."
            }
        }

        return OsBackgroundHealthSnapshot(
            healthLevel = healthLevel,
            isBackgroundRestricted = isBgRestricted,
            isBatteryOptimizationExempt = isBatteryExempt,
            isPowerSaveMode = isPowerSave,
            isDataSaverActive = isDataSaver,
            standbyBucketLabel = standbyBucketLabel,
            notificationsEnabled = notificationsEnabled,
            alertJobScheduled = alertScheduled,
            widgetJobScheduled = widgetScheduled,
            headline = headline,
            guidance = guidance
        )
    }
}

/**
 * Play-compliant Intent helpers that send the user to standard Android system settings
 * for managing Background App Usage without requesting restricted battery exemptions.
 */
object BackgroundSettingsIntents {
    fun openAppBackgroundUsageSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openBatteryOptimizationList(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return if (opened) true else openAppBackgroundUsageSettings(context)
    }
}
