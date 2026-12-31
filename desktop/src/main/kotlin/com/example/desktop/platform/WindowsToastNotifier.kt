package com.example.desktop.platform

import com.example.data.alerts.AlertScheduleConfig
import com.example.data.alerts.AlertScheduleEvaluator
import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import com.example.data.weather.AlertSeverity
import java.awt.SystemTray
import java.awt.TrayIcon
import java.util.Calendar

/**
 * Cross-platform desktop notification dispatcher (Windows & Linux):
 * - Uses AWT SystemTray balloon when attached & supported.
 * - Falls back to Windows Toast Notifications (WinRT via PowerShell) on Windows.
 * - Falls back to Freedesktop `notify-send` on Linux (GNOME, KDE, Sway, XFCE, etc.).
 * Always enforces Quiet Hours rules and sanitizes all message content.
 */
class WindowsToastNotifier(
    private val trayIconProvider: () -> TrayIcon? = { null },
    private val currentOs: DesktopOs = DesktopPlatform.currentOs
) {
    fun notifySevereAlert(
        title: String,
        body: String,
        severity: AlertSeverity,
        scheduleConfig: AlertScheduleConfig,
        now: Calendar = Calendar.getInstance()
    ): Boolean {
        val hour = now.get(Calendar.HOUR_OF_DAY)
        if (AlertScheduleEvaluator.shouldSuppressAlert(severity, hour, scheduleConfig)) {
            AppDebugLogger.info(
                DebugCategory.WEATHER,
                "Suppressed ${severity.label} notification during Quiet Hours"
            )
            return false
        }
        val msgType = when (severity) {
            AlertSeverity.EXTREME, AlertSeverity.SEVERE -> TrayIcon.MessageType.ERROR
            AlertSeverity.MODERATE -> TrayIcon.MessageType.WARNING
            AlertSeverity.MINOR -> TrayIcon.MessageType.INFO
        }
        return dispatch(title, body, msgType)
    }

    fun notifyMorningBriefing(
        title: String,
        body: String,
        scheduleConfig: AlertScheduleConfig,
        now: Calendar = Calendar.getInstance()
    ): Boolean {
        val hour = now.get(Calendar.HOUR_OF_DAY)
        if (AlertScheduleEvaluator.shouldSuppressSmartOrBriefing(hour, scheduleConfig)) {
            return false
        }
        return dispatch(title, body, TrayIcon.MessageType.INFO)
    }

    fun dispatch(
        title: String,
        body: String,
        messageType: TrayIcon.MessageType = TrayIcon.MessageType.INFO
    ): Boolean {
        val safeTitle = title.replace(Regex("[\\r\\n]+"), " ").trim().take(80)
        val safeBody = body.replace(Regex("[\\r\\n]+"), " ").trim().take(240)
        if (safeTitle.isEmpty()) return false

        val trayIcon = trayIconProvider()
        if (trayIcon != null && SystemTray.isSupported()) {
            return runCatching {
                trayIcon.displayMessage(safeTitle, safeBody, messageType)
                true
            }.getOrDefault(false)
        }

        return when (currentOs) {
            DesktopOs.WINDOWS -> dispatchWindowsToast(safeTitle, safeBody)
            DesktopOs.LINUX -> dispatchLinuxNotifySend(safeTitle, safeBody, messageType)
            else -> false
        }
    }

    private fun dispatchWindowsToast(safeTitle: String, safeBody: String): Boolean {
        return runCatching {
            val xmlTitle = escapeXml(safeTitle)
            val xmlBody = escapeXml(safeBody)
            val script = """
                [Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] | Out-Null
                [Windows.Data.Xml.Dom.XmlDocument, Windows.Data.Xml.Dom.XmlDocument, ContentType = WindowsRuntime] | Out-Null
                ${'$'}xml = New-Object Windows.Data.Xml.Dom.XmlDocument
                ${'$'}xml.LoadXml('<toast><visual><binding template="ToastText02"><text id="1">$xmlTitle</text><text id="2">$xmlBody</text></binding></visual></toast>')
                ${'$'}toast = [Windows.UI.Notifications.ToastNotification]::new(${'$'}xml)
                [Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier('SkyPulse Weather').Show(${'$'}toast)
            """.trimIndent()
            ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", script)
                .redirectErrorStream(true)
                .start()
            true
        }.getOrDefault(false)
    }

    private fun dispatchLinuxNotifySend(
        safeTitle: String,
        safeBody: String,
        messageType: TrayIcon.MessageType
    ): Boolean {
        return runCatching {
            val command = buildLinuxNotifySendCommand(safeTitle, safeBody, messageType)
            ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
            true
        }.getOrDefault(false)
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "")

    companion object {
        internal fun buildLinuxNotifySendCommand(
            title: String,
            body: String,
            messageType: TrayIcon.MessageType = TrayIcon.MessageType.INFO
        ): List<String> {
            val urgency = when (messageType) {
                TrayIcon.MessageType.ERROR -> "critical"
                TrayIcon.MessageType.WARNING -> "normal"
                TrayIcon.MessageType.INFO, TrayIcon.MessageType.NONE -> "low"
            }
            val safeTitle = title.replace(Regex("[\\r\\n]+"), " ").trim().take(80)
            val safeBody = body.replace(Regex("[\\r\\n]+"), " ").trim().take(240)
            return listOf(
                "notify-send",
                "--app-name=SkyPulse Weather",
                "--urgency=$urgency",
                "--",
                safeTitle,
                safeBody
            )
        }
    }
}
