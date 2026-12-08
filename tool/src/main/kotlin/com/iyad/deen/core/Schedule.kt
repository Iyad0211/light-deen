package com.iyad.deen.core

import com.thelightphone.sdk.LightJob
import com.thelightphone.sdk.LightJobHandler
import com.thelightphone.sdk.LightJobResult
import com.thelightphone.sdk.LightWork
import com.thelightphone.sdk.SealedLightContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.hours

private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun formatClock(epochSec: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    CLOCK.format(Instant.ofEpochSecond(epochSec).atZone(zone))

/** How many days ahead alerts are handed to LightOS at once (each one is an exact alarm). */
private const val ALERT_DAYS = 5

/** Every alert id this tool uses starts with this, so stale ones can be told apart. */
const val ALERT_PREFIX = "deen:"

/** What kind of alert an id is; encoded in the id so it survives a process restart. */
enum class AlertKind(val code: String) {
    Prayer("p"), Reminder("r"), MorningAzkar("am"), EveningAzkar("ae"), Test("t");

    companion object {
        fun of(id: String): AlertKind? = entries.firstOrNull { id.startsWith("$ALERT_PREFIX${it.code}:") }
    }
}

/** One alert to hand to LightOS. [id] is stable for a given event, so re-scheduling replaces it. */
data class PlannedAlert(val id: String, val atMillis: Long, val title: String, val text: String)

private fun alertId(kind: AlertKind, prayer: Prayer?, atMillis: Long) =
    "$ALERT_PREFIX${kind.code}:${prayer?.name ?: "-"}:${atMillis / 60_000}"

/** The prayer an alert id refers to, if any. */
fun prayerOf(id: String): Prayer? =
    id.removePrefix(ALERT_PREFIX).split(':').getOrNull(1)?.let { n -> Prayer.entries.firstOrNull { it.name == n } }

/** Epoch millis an alert id was scheduled for. */
fun timeOf(id: String): Long? =
    id.substringAfterLast(':').toLongOrNull()?.times(60_000)

/** The next [ALERT_DAYS] days of alerts, from the current settings. */
fun buildAlerts(s: DeenSettings, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): List<PlannedAlert> {
    val place = s.place ?: return emptyList()
    if (!s.anyAlertOn) return emptyList()
    val coords = Coordinates(place.lat, place.lon)
    val events = upcomingPrayers(coords, s.params(), zone, now, ALERT_DAYS)
    val out = ArrayList<PlannedAlert>()
    for ((prayer, t) in events) {
        val at = t * 1000
        if (s.alerts[prayer] == true) {
            out += if (prayer == Prayer.Sunrise) {
                PlannedAlert(alertId(AlertKind.Prayer, prayer, at), at, "Sunrise · ${formatClock(t, zone)}", "The time for Fajr has ended.")
            } else {
                PlannedAlert(
                    alertId(AlertKind.Prayer, prayer, at), at,
                    "${prayer.english} · ${formatClock(t, zone)}",
                    "حان الآن موعد صلاة ${prayer.arabic.removePrefix("ال")}",
                )
            }
            if (s.reminderMinutes > 0 && prayer.isSalah) {
                val r = at - s.reminderMinutes * 60_000L
                out += PlannedAlert(
                    alertId(AlertKind.Reminder, prayer, r), r,
                    "${prayer.english} in ${s.reminderMinutes} min",
                    "${prayer.english} at ${formatClock(t, zone)}",
                )
            }
        }
        if (prayer == Prayer.Fajr && s.morningAzkarReminder) {
            val a = at + 20 * 60_000L
            out += PlannedAlert(alertId(AlertKind.MorningAzkar, null, a), a, "Morning azkar", "أذكار الصباح")
        }
        if (prayer == Prayer.Asr && s.eveningAzkarReminder) {
            val a = at + 20 * 60_000L
            out += PlannedAlert(alertId(AlertKind.EveningAzkar, null, a), a, "Evening azkar", "أذكار المساء")
        }
    }
    val nowMs = now.toEpochMilli()
    return out.filter { it.atMillis > nowMs }.sortedBy { it.atMillis }
}

/**
 * Hands the planned alerts to LightOS through the SDK's alerts API: schedules what is new,
 * cancels Deen alerts that are no longer wanted (a setting changed, or the place moved).
 * Safe to call often; an unchanged plan schedules nothing new.
 */
suspend fun refreshAlerts(ctx: SealedLightContext) {
    val n = ctx.notifications
    val settings = SettingsStore.get(ctx.dataStore)
    val wanted = buildAlerts(settings).filter { it.id !in settings.skippedAlerts }
    val wantedIds = wanted.mapTo(HashSet()) { it.id }
    val scheduled = n.scheduledAlertIds.value
    // a test alert is left alone; everything else of ours that isn't wanted any more goes
    scheduled
        .filter { it.startsWith(ALERT_PREFIX) && it !in wantedIds && AlertKind.of(it) != AlertKind.Test }
        .forEach { n.cancel(it) }
    wanted.filter { it.id !in scheduled }.forEach {
        try {
            n.schedule(it.id, it.atMillis, it.title, it.text)
        } catch (_: IllegalStateException) {
            return // alerts capability missing: nothing more can be scheduled
        }
    }
}

/**
 * If Deen's process was restarted while an alert was showing, nothing on screen can close it,
 * and LightOS would keep bringing Deen back. Clears alerts from the last day that are more than
 * 15 minutes old. The alert currently on screen is never touched.
 */
suspend fun clearStaleAlerts(ctx: SealedLightContext, showingId: String? = com.iyad.deen.ui.DeenAlerts.current.value?.id) {
    val now = System.currentTimeMillis()
    val s = SettingsStore.get(ctx.dataStore)
    buildAlerts(s, Instant.ofEpochMilli(now - 24 * 3_600_000L))
        .filter { it.atMillis < now - 15 * 60_000L && it.id != showingId }
        .forEach { ctx.notifications.cancel(it.id) }
}

/** Alerts that have already gone off in the last day and that the user hasn't cleared, newest first. */
fun recentAlerts(s: DeenSettings, now: Long = System.currentTimeMillis()): List<PlannedAlert> =
    buildAlerts(s, Instant.ofEpochMilli(now - 24 * 3_600_000L))
        .filter { it.atMillis <= now && it.id !in s.dismissedAlerts && it.id !in s.skippedAlerts }
        .sortedByDescending { it.atMillis }

/** Alerts still to come in the next two days (skipped ones included, so they can be restored). */
fun upcomingAlerts(s: DeenSettings, now: Long = System.currentTimeMillis()): List<PlannedAlert> =
    buildAlerts(s, Instant.ofEpochMilli(now)).filter { it.atMillis <= now + 48 * 3_600_000L }

/** Fires an alert a few seconds from now, so the user can see and hear what one looks like. */
fun scheduleTestAlert(ctx: SealedLightContext, inSeconds: Int = 10) {
    val at = System.currentTimeMillis() + inSeconds * 1000L
    ctx.notifications.schedule(
        "${ALERT_PREFIX}${AlertKind.Test.code}:${Prayer.Dhuhr.name}:${at / 60_000}",
        at,
        "Test alert",
        "حان الآن موعد الصلاة",
    )
}

const val REFRESH_JOB = "refresh-prayer-alerts"

/** Keeps the alert list topped up even if the tool isn't opened for days. */
fun ensureRefreshJob(ctx: SealedLightContext) {
    LightWork.enqueuePeriodic(ctx, REFRESH_JOB, repeatInterval = 12.hours)
}

@LightJob("refresh-prayer-alerts")
val refreshPrayerAlerts: LightJobHandler = { ctx, _ ->
    refreshAlerts(ctx)
    LightJobResult.Success(outputFilePath = null, message = null)
}
