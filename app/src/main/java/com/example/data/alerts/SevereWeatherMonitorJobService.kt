package com.example.data.alerts

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.weather.LocalTuningStore
import com.example.data.weather.WeatherApiClient
import com.example.data.weather.WeatherFormatters
import com.example.data.weather.WidgetSnapshotBuilder
import com.example.widget.SkyPulseWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Play-compliant Android JobScheduler background monitor for real-time Tornado, Flash Flood,
 * and High Wind severe weather alerts. Uses Doze-friendly flex windows, persists across reboots,
 * automatically boosts cadence to 15 min during active severe warnings, and logs transparent
 * background execution telemetry.
 */
class SevereWeatherMonitorJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activePollJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val store = LocalTuningStore(applicationContext)
        val config = store.loadRealTimeMonitorConfig()
        val usageConfig = store.loadBackgroundUsageConfig()
        val notificationsEnabled = store.isLocalNotificationsEnabled()
        val monitoredLocation = store.loadMonitoredLocation()

        if (!config.enabled || !config.backgroundPollingEnabled || !notificationsEnabled || monitoredLocation == null) {
            return false
        }

        // Respect Power Saver only if the user is in Eco mode and no active severe warning is underway
        val powerManager = applicationContext.getSystemService(PowerManager::class.java)
        val isPowerSave = runCatching { powerManager?.isPowerSaveMode ?: false }.getOrDefault(false)
        val wasActiveSevere = store.loadActiveSevereAlertFlag()
        if (isPowerSave && usageConfig.powerMode == BackgroundPowerMode.ECO && usageConfig.pauseRoutineSyncOnPowerSaver && !wasActiveSevere) {
            store.recordBackgroundRun(
                BackgroundRunRecord(
                    timestampMillis = System.currentTimeMillis(),
                    jobType = BackgroundSyncJobType.SEVERE_ALERTS,
                    outcome = BackgroundSyncOutcome.SKIPPED_POWER_SAVER,
                    durationMs = 0L,
                    summary = "Deferred in Eco mode while Android Battery Saver is active"
                )
            )
            return false
        }

        activePollJob?.cancel()
        val startedMs = System.currentTimeMillis()
        activePollJob = serviceScope.launch {
            var needsReschedule = false
            try {
                val client = WeatherApiClient()
                val notifier = SevereAlertNotifier(applicationContext)
                val result = client.fetchRealTimeAlertsAndWindSnapshot(monitoredLocation)
                result.fold(
                    onSuccess = { telemetry ->
                        val durationMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
                        store.saveLastRealtimeScanMillis(telemetry.scannedAtMillis)
                        val useMph = store.loadBackgroundUseMph()
                        val minAlertLevel = store.loadBackgroundMinAlertLevel()
                        val dayStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(telemetry.scannedAtMillis))

                        val pushes = SevereAlertClassifier.evaluateRealTimeHazards(
                            alerts = telemetry.alerts,
                            locationName = monitoredLocation.name,
                            windSpeedKmh = telemetry.windSpeedKmh,
                            windGustKmh = telemetry.windGustKmh,
                            precipRateMmPerHour = telemetry.precipRateMmPerHour,
                            config = config,
                            minAlertLevel = minAlertLevel,
                            useMph = useMph,
                            dayStamp = dayStamp
                        )

                        val delivered = notifier.notifyRealTimeHazardPushes(
                            locationTitle = monitoredLocation.displayTitle,
                            pushes = pushes,
                            enabled = true
                        )

                        // Auto-boost polling cadence to 15 min while severe warnings are active,
                        // and relax back to the user's power profile once clear.
                        val hasSevereNow = pushes.isNotEmpty() || telemetry.alerts.isNotEmpty()
                        if (hasSevereNow != wasActiveSevere) {
                            store.saveActiveSevereAlertFlag(hasSevereNow)
                            SevereWeatherMonitorScheduler.syncAllSchedules(applicationContext)
                        }

                        // Refresh local widget alert status so the Severe Alerts Home Screen Widget updates live
                        val existingSnapshot = store.loadWidgetSnapshot()
                        if (existingSnapshot != null) {
                            val topAlert = telemetry.alerts.firstOrNull()
                            val topCategory = topAlert?.let { SevereAlertClassifier.classifyHazard(it) }
                                ?: pushes.firstOrNull()?.category
                            val updatedSnapshot = existingSnapshot.copy(
                                updatedLabel = WeatherFormatters.formatUpdatedClock(telemetry.scannedAtMillis),
                                activeAlertCount = maxOf(telemetry.alerts.size, pushes.size),
                                topAlertBadge = topCategory?.shortBadge ?: "",
                                topAlertTitle = topAlert?.event ?: pushes.firstOrNull()?.title ?: "",
                                topAlertDetail = topAlert?.headline ?: pushes.firstOrNull()?.headline ?: ""
                            )
                            store.saveWidgetSnapshot(updatedSnapshot)
                            SkyPulseWidgetUpdater.updateAllWidgets(applicationContext)

                            val schedule = store.loadAlertScheduleConfig()
                            val nowCal = java.util.Calendar.getInstance()
                            if (AlertScheduleEvaluator.isBriefingDue(nowCal, store.loadLastBriefingDayKey(), schedule)) {
                                val (bTitle, bBody) = AlertScheduleEvaluator.buildSummaryFromSnapshot(
                                    locationName = updatedSnapshot.locationName,
                                    tempDisplay = updatedSnapshot.tempDisplay,
                                    conditionTitle = updatedSnapshot.conditionTitle,
                                    highLowDisplay = updatedSnapshot.highLowDisplay,
                                    rainSummaryLine = updatedSnapshot.rainSummaryLine,
                                    topAlertTitle = updatedSnapshot.topAlertTitle
                                )
                                notifier.notifyMorningBriefing(
                                    title = bTitle,
                                    body = bBody,
                                    locationTitle = monitoredLocation.name
                                )
                            }
                        }

                        val summary = when {
                            delivered.isNotEmpty() -> "${delivered.size} new warning push(es) for ${monitoredLocation.name}"
                            hasSevereNow -> "${maxOf(telemetry.alerts.size, pushes.size)} active alert(s) monitored in ${monitoredLocation.name}"
                            else -> "All clear in ${monitoredLocation.name}"
                        }
                        store.recordBackgroundRun(
                            BackgroundRunRecord(
                                timestampMillis = telemetry.scannedAtMillis,
                                jobType = BackgroundSyncJobType.SEVERE_ALERTS,
                                outcome = BackgroundSyncOutcome.SUCCESS,
                                durationMs = durationMs,
                                summary = summary,
                                alertsFound = maxOf(telemetry.alerts.size, pushes.size)
                            )
                        )
                    },
                    onFailure = { err ->
                        needsReschedule = true
                        store.recordBackgroundRun(
                            BackgroundRunRecord(
                                timestampMillis = System.currentTimeMillis(),
                                jobType = BackgroundSyncJobType.SEVERE_ALERTS,
                                outcome = BackgroundSyncOutcome.FAILED,
                                durationMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L),
                                summary = "Network unavailable — OS retry scheduled (${err.message?.take(36) ?: "timeout"})"
                            )
                        )
                    }
                )
            } catch (e: Exception) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "Background severe alert job error", e.message)
                needsReschedule = true
                store.recordBackgroundRun(
                    BackgroundRunRecord(
                        timestampMillis = System.currentTimeMillis(),
                        jobType = BackgroundSyncJobType.SEVERE_ALERTS,
                        outcome = BackgroundSyncOutcome.FAILED,
                        durationMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L),
                        summary = "Background check interrupted — OS retry scheduled"
                    )
                )
            } finally {
                jobFinished(params, needsReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activePollJob?.cancel()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}

/**
 * Battery-smart background JobService that keeps all 5 SkyPulse Home Screen Widgets
 * (Current, Compact, 5-Hour Strip, Severe Alerts, Detailed Telemetry & 4-Day Outlook)
 * fresh while respecting Android Power Saver, Data Saver, Wi-Fi preferences, and Doze batching.
 */
class SkyPulseWidgetRefreshJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeRefreshJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val store = LocalTuningStore(applicationContext)
        val usageConfig = store.loadBackgroundUsageConfig()
        val monitoredLocation = store.loadMonitoredLocation()
        if (!usageConfig.widgetBackgroundSyncEnabled || monitoredLocation == null) {
            return false
        }

        val powerManager = applicationContext.getSystemService(PowerManager::class.java)
        val isPowerSave = runCatching { powerManager?.isPowerSaveMode ?: false }.getOrDefault(false)
        if (isPowerSave && usageConfig.pauseRoutineSyncOnPowerSaver) {
            store.recordBackgroundRun(
                BackgroundRunRecord(
                    timestampMillis = System.currentTimeMillis(),
                    jobType = BackgroundSyncJobType.WIDGET_REFRESH,
                    outcome = BackgroundSyncOutcome.SKIPPED_POWER_SAVER,
                    durationMs = 0L,
                    summary = "Widget sync paused while Android Battery Saver is on"
                )
            )
            return false
        }

        val cm = applicationContext.getSystemService(ConnectivityManager::class.java)
        val isDataSaver = runCatching {
            cm?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }.getOrDefault(false)
        if (isDataSaver && usageConfig.powerMode == BackgroundPowerMode.ECO) {
            store.recordBackgroundRun(
                BackgroundRunRecord(
                    timestampMillis = System.currentTimeMillis(),
                    jobType = BackgroundSyncJobType.WIDGET_REFRESH,
                    outcome = BackgroundSyncOutcome.SKIPPED_DATA_SAVER,
                    durationMs = 0L,
                    summary = "Widget sync paused while Android Data Saver is on"
                )
            )
            return false
        }

        activeRefreshJob?.cancel()
        val startedMs = System.currentTimeMillis()
        activeRefreshJob = serviceScope.launch {
            var needsReschedule = false
            try {
                val client = WeatherApiClient()
                val result = client.fetchCompleteWeather(monitoredLocation)
                result.fold(
                    onSuccess = { bundle ->
                        val now = System.currentTimeMillis()
                        val durationMs = (now - startedMs).coerceAtLeast(1L)
                        val useF = store.loadBackgroundUseFahrenheit()
                        val useMph = store.loadBackgroundUseMph()

                        val snapshot = WidgetSnapshotBuilder.fromBundle(
                            bundle = bundle,
                            useFahrenheit = useF,
                            useMph = useMph
                        )
                        store.saveWidgetSnapshot(snapshot)
                        store.saveLastWidgetBackgroundSyncMillis(now)
                        store.saveLastRealtimeScanMillis(now)
                        SkyPulseWidgetUpdater.updateAllWidgets(applicationContext)

                        // Also evaluate severe alerts from this already-fetched bundle at zero extra network cost
                        val monitorConfig = store.loadRealTimeMonitorConfig()
                        val notificationsEnabled = store.isLocalNotificationsEnabled()
                        if (monitorConfig.enabled && notificationsEnabled) {
                            val dayStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
                            val pushes = SevereAlertClassifier.evaluateRealTimeHazards(
                                alerts = bundle.alerts,
                                locationName = monitoredLocation.name,
                                windSpeedKmh = bundle.consensus.windSpeedKmh,
                                windGustKmh = bundle.consensus.windGustKmh,
                                precipRateMmPerHour = bundle.consensus.precipitationMm,
                                config = monitorConfig,
                                minAlertLevel = store.loadBackgroundMinAlertLevel(),
                                useMph = useMph,
                                dayStamp = dayStamp
                            )
                            SevereAlertNotifier(applicationContext).notifyRealTimeHazardPushes(
                                locationTitle = monitoredLocation.displayTitle,
                                pushes = pushes,
                                enabled = true
                            )
                            val hasSevere = pushes.isNotEmpty() || bundle.alerts.isNotEmpty()
                            if (hasSevere != store.loadActiveSevereAlertFlag()) {
                                store.saveActiveSevereAlertFlag(hasSevere)
                                SevereWeatherMonitorScheduler.syncAllSchedules(applicationContext)
                            }
                        }

                        store.recordBackgroundRun(
                            BackgroundRunRecord(
                                timestampMillis = now,
                                jobType = BackgroundSyncJobType.WIDGET_REFRESH,
                                outcome = BackgroundSyncOutcome.SUCCESS,
                                durationMs = durationMs,
                                summary = "Updated 5 widgets for ${monitoredLocation.name} (${snapshot.tempDisplay} • ${snapshot.conditionTitle})",
                                alertsFound = bundle.alerts.size
                            )
                        )
                    },
                    onFailure = {
                        needsReschedule = true
                        store.recordBackgroundRun(
                            BackgroundRunRecord(
                                timestampMillis = System.currentTimeMillis(),
                                jobType = BackgroundSyncJobType.WIDGET_REFRESH,
                                outcome = BackgroundSyncOutcome.FAILED,
                                durationMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L),
                                summary = "Widget sync offline — OS backoff retry scheduled"
                            )
                        )
                    }
                )
            } catch (e: Exception) {
                AppDebugLogger.warn(DebugCategory.WEATHER, "Background widget refresh job error", e.message)
                needsReschedule = true
            } finally {
                jobFinished(params, needsReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeRefreshJob?.cancel()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}

/**
 * Restores SkyPulse's Doze-friendly JobScheduler tasks after device reboot or app update
 * when autoRescheduleOnBoot is enabled.
 */
class SkyPulseBootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val store = LocalTuningStore(context.applicationContext)
            if (store.loadBackgroundUsageConfig().autoRescheduleOnBoot) {
                SevereWeatherMonitorScheduler.syncAllSchedules(context.applicationContext)
            }
        }
    }
}

object SevereWeatherMonitorScheduler {
    fun syncSchedule(
        context: Context,
        config: RealTimeSevereMonitorConfig,
        notificationsEnabled: Boolean
    ) {
        val store = LocalTuningStore(context.applicationContext)
        syncAllSchedules(
            context = context,
            usageConfig = store.loadBackgroundUsageConfig(),
            monitorConfig = config,
            notificationsEnabled = notificationsEnabled,
            hasActiveSevereAlert = store.loadActiveSevereAlertFlag()
        )
    }

    fun syncAllSchedules(context: Context) {
        val store = LocalTuningStore(context.applicationContext)
        syncAllSchedules(
            context = context,
            usageConfig = store.loadBackgroundUsageConfig(),
            monitorConfig = store.loadRealTimeMonitorConfig(),
            notificationsEnabled = store.isLocalNotificationsEnabled(),
            hasActiveSevereAlert = store.loadActiveSevereAlertFlag()
        )
    }

    fun syncAllSchedules(
        context: Context,
        usageConfig: BackgroundUsageConfig,
        monitorConfig: RealTimeSevereMonitorConfig,
        notificationsEnabled: Boolean,
        hasActiveSevereAlert: Boolean
    ) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
        val plan = BackgroundPolicyPlanner.computePlan(
            usageConfig = usageConfig,
            monitorConfig = monitorConfig,
            notificationsEnabled = notificationsEnabled,
            hasActiveSevereAlert = hasActiveSevereAlert
        )

        // 1. Severe Weather Real-Time Watch Job
        if (!plan.scheduleAlertJob) {
            scheduler.cancel(SEVERE_MONITOR_JOB_ID)
        } else {
            val intervalMs = plan.alertIntervalMinutes * 60_000L
            val flexMs = plan.alertFlexMinutes * 60_000L
            val component = ComponentName(appContext, SevereWeatherMonitorJobService::class.java)
            val builder = JobInfo.Builder(SEVERE_MONITOR_JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(intervalMs, flexMs)
                .setBackoffCriteria(60_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(plan.persistAcrossReboot)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setRequiresBatteryNotLow(plan.alertRequiresBatteryNotLow)
            }
            val result = runCatching { scheduler.schedule(builder.build()) }.getOrDefault(JobScheduler.RESULT_FAILURE)
            if (result == JobScheduler.RESULT_SUCCESS) {
                val boostTag = if (plan.alertBoostedByActiveStorm) " [Storm Auto-Boost]" else ""
                AppDebugLogger.info(
                    DebugCategory.WEATHER,
                    "Scheduled severe alert watch (every ${plan.alertIntervalMinutes}m, flex ${plan.alertFlexMinutes}m)$boostTag"
                )
            }
        }

        // 2. Full Weather & 5-Widget Background Sync Job
        if (!plan.scheduleWidgetJob) {
            scheduler.cancel(WIDGET_REFRESH_JOB_ID)
        } else {
            val intervalMs = plan.widgetIntervalMinutes * 60_000L
            val flexMs = plan.widgetFlexMinutes * 60_000L
            val component = ComponentName(appContext, SkyPulseWidgetRefreshJobService::class.java)
            val netType = if (plan.widgetRequiresUnmeteredWifi) {
                JobInfo.NETWORK_TYPE_UNMETERED
            } else {
                JobInfo.NETWORK_TYPE_ANY
            }
            val builder = JobInfo.Builder(WIDGET_REFRESH_JOB_ID, component)
                .setRequiredNetworkType(netType)
                .setPeriodic(intervalMs, flexMs)
                .setBackoffCriteria(120_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(plan.persistAcrossReboot)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setRequiresBatteryNotLow(plan.widgetRequiresBatteryNotLow)
            }
            val result = runCatching { scheduler.schedule(builder.build()) }.getOrDefault(JobScheduler.RESULT_FAILURE)
            if (result == JobScheduler.RESULT_SUCCESS) {
                val netLabel = if (plan.widgetRequiresUnmeteredWifi) "Wi-Fi only" else "any network"
                AppDebugLogger.info(
                    DebugCategory.WEATHER,
                    "Scheduled 5-widget background sync (every ${plan.widgetIntervalMinutes}m, $netLabel)"
                )
            }
        }
    }
}
