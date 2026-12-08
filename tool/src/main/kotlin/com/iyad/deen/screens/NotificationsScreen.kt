package com.iyad.deen.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewModelScope
import com.iyad.deen.core.PlannedAlert
import com.iyad.deen.core.SettingsStore
import com.iyad.deen.core.recentAlerts
import com.iyad.deen.core.refreshAlerts
import com.iyad.deen.core.upcomingAlerts
import com.iyad.deen.ui.CenteredMessage
import com.iyad.deen.ui.DeenAlerts
import com.iyad.deen.ui.DeenBaseScreen
import com.iyad.deen.ui.DeenScreen
import com.iyad.deen.ui.SectionLabel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SealedLightContext
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class NotificationsViewModel(ctx: SealedLightContext) : PlaceViewModel(ctx) {
    /** Clears alerts from the list, and their notification (and the toolbox asterisk) with them. */
    fun dismiss(ids: List<String>) {
        if (ids.isEmpty()) return
        val showing = DeenAlerts.current.value?.id
        viewModelScope.launch {
            SettingsStore.update(ctx.dataStore) { dismissAlerts(ids) }
            ids.forEach { ctx.notifications.cancel(it) }
            if (showing != null && showing in ids) DeenAlerts.close()
        }
    }

    fun setSkipped(id: String, skip: Boolean) {
        viewModelScope.launch {
            SettingsStore.update(ctx.dataStore) { if (skip) skipAlert(id) else unskipAlert(id) }
            refreshAlerts(ctx)
        }
    }
}

private val DAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

private fun whenText(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val t = Instant.ofEpochMilli(ms).atZone(zone)
    val today = LocalDate.now(zone)
    val day = when (t.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> DAY.format(t)
    }
    return "$day ${TIME.format(t)}"
}

/** Deen's notifications: alerts that went off (view, clear one, clear all) and alerts still to come (skip or restore). */
class NotificationsScreen(sealedActivity: SealedLightActivity) :
    DeenBaseScreen<NotificationsViewModel>(sealedActivity) {
    override val viewModelClass = NotificationsViewModel::class.java
    override fun createViewModel() = NotificationsViewModel(lightContext)

    @Composable
    override fun Body() {
        val s by viewModel.settings.collectAsState()
        val now by viewModel.now.collectAsState()
        val settings = s
        val recent = settings?.let { recentAlerts(it, now.toEpochMilli()) }.orEmpty()

        DeenScreen(
            "Notifications",
            onBack = { goBack() },
            right = if (recent.isNotEmpty()) LightBarButton.Text("Clear", onClick = { viewModel.dismiss(recent.map { it.id }) }) else null,
        ) {
            if (settings == null) return@DeenScreen
            val upcoming = upcomingAlerts(settings, now.toEpochMilli())
            if (recent.isEmpty() && upcoming.isEmpty()) {
                CenteredMessage(
                    if (settings.place == null) "Set your location to get prayer alerts."
                    else "No alerts. Turn some on in Settings.",
                )
                return@DeenScreen
            }
            LightScrollView(Modifier.fillMaxWidth().weight(1f)) {
                SectionLabel("Recent")
                if (recent.isEmpty()) {
                    Note("Nothing new.")
                } else {
                    recent.forEach { a ->
                        AlertRow(a, action = "Clear") { viewModel.dismiss(listOf(a.id)) }
                    }
                }
                SectionLabel("Coming up")
                if (upcoming.isEmpty()) Note("Nothing in the next two days.")
                upcoming.forEach { a ->
                    val skipped = a.id in settings.skippedAlerts
                    AlertRow(a, action = if (skipped) "Restore" else "Skip", dimmed = skipped) {
                        viewModel.setSkipped(a.id, !skipped)
                    }
                }
                Note("Skipping turns off just that one alert. Prayer alerts are switched on and off in Settings.")
            }
        }
    }
}

@Composable
private fun AlertRow(a: PlannedAlert, action: String, dimmed: Boolean = false, onAction: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2f.gridUnitsAsDp(), vertical = 0.4f.gridUnitsAsDp()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            LightText(a.title, LightTextVariant.Copy, lighten = dimmed, strikethrough = dimmed, maxLines = 1)
            LightText(whenText(a.atMillis), LightTextVariant.Detail, lighten = true)
        }
        LightText(
            action,
            LightTextVariant.Fine,
            underline = true,
            modifier = Modifier
                .lightClickable(onClick = onAction)
                .padding(start = 1f.gridUnitsAsDp(), top = 0.3f.gridUnitsAsDp(), bottom = 0.3f.gridUnitsAsDp()),
        )
    }
}

@Composable
private fun Note(text: String) {
    LightText(
        text,
        LightTextVariant.Detail,
        lighten = true,
        modifier = Modifier.padding(horizontal = 2f.gridUnitsAsDp(), vertical = 0.4f.gridUnitsAsDp()),
    )
}
