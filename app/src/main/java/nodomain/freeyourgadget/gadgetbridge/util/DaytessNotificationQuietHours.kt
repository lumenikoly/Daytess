package nodomain.freeyourgadget.gadgetbridge.util

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import java.time.LocalTime
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication

/** Local forwarding policy; never changes the phone's sound mode or the band's alarms. */
object DaytessNotificationQuietHours {
    const val NOW = "daytess_notification_quiet_now"
    const val SCHEDULE = "daytess_notification_quiet_schedule"
    const val START = "daytess_notification_quiet_start"
    const val END = "daytess_notification_quiet_end"
    const val FOLLOW_PHONE = "daytess_notification_quiet_follow_phone"

    fun start(prefs: SharedPreferences): LocalTime = time(prefs, START, "22:00")
    fun end(prefs: SharedPreferences): LocalTime = time(prefs, END, "08:00")
    private fun time(prefs: SharedPreferences, key: String, fallback: String): LocalTime =
        runCatching { LocalTime.parse(prefs.getString(key, fallback)) }.getOrElse { LocalTime.parse(fallback) }

    fun contains(now: LocalTime, start: LocalTime, end: LocalTime): Boolean = when {
        start == end -> true
        start < end -> now >= start && now < end
        else -> now >= start || now < end
    }

    @JvmStatic fun isActive(context: Context): Boolean {
        if (!BuildConfig.OPENBAND) return false
        val prefs = GBApplication.getPrefs().preferences
        if (prefs.getBoolean(NOW, false)) return true
        if (prefs.getBoolean(SCHEDULE, false) && contains(LocalTime.now(), start(prefs), end(prefs))) return true
        if (!prefs.getBoolean(FOLLOW_PHONE, false)) return false
        val filter = context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
        return filter == NotificationManager.INTERRUPTION_FILTER_NONE || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
    }
}
