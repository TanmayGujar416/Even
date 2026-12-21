package com.even.tracker.service

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

enum class OemBrand(val displayName: String) {
    XIAOMI("Xiaomi / Redmi / POCO"),
    OPPO_REALME("Oppo / Realme"),
    VIVO("Vivo / iQOO"),
    ONEPLUS("OnePlus"),
    SAMSUNG("Samsung"),
    PIXEL_STOCK("Google Pixel / Android"),
}

data class OemBatteryGuide(
    val brand: OemBrand,
    val steps: List<String>,
    val componentCandidates: List<Pair<String, String>>,
)

enum class ListenerHealthState {
    NOT_GRANTED,
    NEVER_CONNECTED,
    HEALTHY,
    STALE, // No heartbeat for > 24 hours
}

object OemBatteryIntents {

    const val STALE_HEARTBEAT_THRESHOLD_MS = 24 * 60 * 60_000L

    fun detectBrand(manufacturer: String = Build.MANUFACTURER.orEmpty()): OemBrand {
        val m = manufacturer.lowercase().trim()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> OemBrand.XIAOMI
            m.contains("oppo") || m.contains("realme") -> OemBrand.OPPO_REALME
            m.contains("vivo") || m.contains("iqoo") -> OemBrand.VIVO
            m.contains("oneplus") -> OemBrand.ONEPLUS
            m.contains("samsung") -> OemBrand.SAMSUNG
            else -> OemBrand.PIXEL_STOCK
        }
    }

    fun guideFor(brand: OemBrand): OemBatteryGuide = when (brand) {
        OemBrand.XIAOMI -> OemBatteryGuide(
            brand = brand,
            steps = listOf(
                "Turn on Autostart for Even.",
                "Open Battery saver and choose No restrictions.",
                "Lock Even in Recents if MIUI/HyperOS still stops it.",
            ),
            componentCandidates = listOf(
                "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
                "com.miui.securitycenter" to "com.miui.powercenter.PowerSettings",
            ),
        )
        OemBrand.OPPO_REALME -> OemBatteryGuide(
            brand = brand,
            steps = listOf(
                "Allow Background activity / Auto-launch for Even.",
                "Set Battery optimization to Don't optimize.",
            ),
            componentCandidates = listOf(
                "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                "com.oplus.battery" to "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity",
            ),
        )
        OemBrand.VIVO -> OemBatteryGuide(
            brand = brand,
            steps = listOf(
                "Allow Autostart / Background power consumption for Even.",
                "Turn off High background power restriction.",
            ),
            componentCandidates = listOf(
                "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            ),
        )
        OemBrand.ONEPLUS -> OemBatteryGuide(
            brand = brand,
            steps = listOf(
                "Set Battery optimization to Don't optimize for Even.",
                "Allow Auto-launch so capture restarts after reboot.",
            ),
            componentCandidates = listOf(
                "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
                "com.oplus.battery" to "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity",
            ),
        )
        OemBrand.SAMSUNG -> OemBatteryGuide(
            brand = brand,
            steps = listOf(
                "Open App info → Battery and choose Unrestricted.",
                "Make sure Even is not inside Sleeping apps.",
            ),
            componentCandidates = listOf(
                "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
            ),
        )
        OemBrand.PIXEL_STOCK -> OemBatteryGuide(
            brand = brand,
            steps = listOf(
                "Open App info → App battery usage and select Unrestricted.",
            ),
            componentCandidates = emptyList(),
        )
    }

    fun evaluateListenerHealth(
        hasNotificationAccess: Boolean,
        lastHeartbeatMs: Long,
        nowMs: Long,
    ): ListenerHealthState = when {
        !hasNotificationAccess -> ListenerHealthState.NOT_GRANTED
        lastHeartbeatMs <= 0L -> ListenerHealthState.NEVER_CONNECTED
        (nowMs - lastHeartbeatMs) > STALE_HEARTBEAT_THRESHOLD_MS -> ListenerHealthState.STALE
        else -> ListenerHealthState.HEALTHY
    }

    fun isNotificationAccessGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun openNotificationAccessSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchSafely(context, intent)
    }

    /**
     * Tries OEM-specific autostart/battery screens first, catching both
     * [ActivityNotFoundException] and [SecurityException], then falls back to
     * Battery Optimization settings and finally App Info.
     */
    fun openBatterySettings(context: Context, brand: OemBrand = detectBrand()): Boolean {
        val guide = guideFor(brand)
        for ((pkg, cls) in guide.componentCandidates) {
            val oemIntent = Intent()
                .setComponent(ComponentName(pkg, cls))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launchSafely(context, oemIntent)) return true
        }

        val batteryFallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launchSafely(context, batteryFallback)) return true

        val appInfoFallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchSafely(context, appInfoFallback)
    }

    private fun launchSafely(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
