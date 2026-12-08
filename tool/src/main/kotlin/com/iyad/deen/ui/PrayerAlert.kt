package com.iyad.deen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import com.iyad.deen.core.AlertKind
import com.iyad.deen.core.Bookmarks
import com.thelightphone.toolmanager.ClientLeafNode
import com.thelightphone.toolmanager.ClientToolManifest
import com.thelightphone.toolmanager.FileBrowserSpec
import com.iyad.deen.core.SettingsStore
import com.iyad.deen.core.prayerOf
import com.thelightphone.sdk.EntryPoint
import com.thelightphone.sdk.LightAlert
import com.thelightphone.sdk.LightEntryPoint
import com.thelightphone.sdk.LightVibrationUsage
import com.thelightphone.sdk.LightVibrationWaveform
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SealedLightContext
import com.thelightphone.sdk.audio.DefaultLightAudio
import com.thelightphone.sdk.audio.LightAudioUsage
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import com.thelightphone.sdk.vibrationAmplitudesOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/**
 * The alert LightOS brought Deen forward for, until the user closes it.
 * LightOS keeps bringing Deen back each time the screen turns off until [LightAlert.dismiss].
 */
object DeenAlerts {
    private val _current = MutableStateFlow<LightAlert?>(null)
    val current: StateFlow<LightAlert?> = _current.asStateFlow()

    fun receive(alert: LightAlert) {
        _current.value = alert
    }

    fun close() {
        _current.value?.dismiss()
        _current.value = null
    }
}

@EntryPoint
object DeenEntryPoint : LightEntryPoint {
    override suspend fun onAlert(alert: LightAlert): Boolean {
        DeenAlerts.receive(alert)
        // A prayer alert is about one moment: never deliver it again after a reboot.
        return true
    }

    /**
     * LightOS 6.10 Tool Manager / Dashboard Live Connection: the Quran bookmarks file can be
     * viewed, downloaded or replaced from a computer, and LightOS can include it in cloud backups.
     */
    override fun getToolManagerManifest(): ClientToolManifest = ClientToolManifest(
        title = "Deen",
        roots = listOf(
            ClientLeafNode(
                FileBrowserSpec(
                    label = "Quran bookmarks",
                    path = Bookmarks.DIR,
                    headerText = "quran-bookmarks.txt holds one surah:ayah per line.",
                ),
                canBeBackedUp = true,
            ),
        ),
    )
}

/** If no one closes an alert, stop LightOS bringing Deen back after this long. */
private const val AUTO_CLOSE_MS = 15 * 60_000L

/**
 * Draws the current alert over the whole screen: the prayer name in Arabic and English, a
 * vibration pattern and, if alert sound is on, a soft chime. Tapping anywhere closes it.
 * Every Deen screen hosts this, so the alert shows whichever screen LightOS brings forward.
 */
@Composable
fun PrayerAlertHost(sealedActivity: SealedLightActivity, ctx: SealedLightContext) {
    val alert by DeenAlerts.current.collectAsState()
    val shown = alert ?: return

    LaunchedEffect(shown.id) {
        val sound = SettingsStore.flow(ctx.dataStore).first().alertSound
        val kind = AlertKind.of(shown.id)
        val strong = kind == AlertKind.Prayer || kind == AlertKind.Test
        sealedActivity.vibrator.vibrate(
            if (strong) LightVibrationWaveform(
                durations = listOf(0, 500, 250, 500, 250, 800).map { it.milliseconds },
                amplitudes = vibrationAmplitudesOf(0, 255, 0, 255, 0, 255),
            ) else LightVibrationWaveform(
                durations = listOf(0, 300).map { it.milliseconds },
                amplitudes = vibrationAmplitudesOf(0, 180),
            ),
            LightVibrationUsage.Alarm,
        )
        if (sound && strong) Chime.play(sealedActivity)
        delay(AUTO_CLOSE_MS)
        DeenAlerts.close()
    }

    val colors = LightThemeTokens.colors
    val prayer = prayerOf(shown.id)
    val arabic = when (AlertKind.of(shown.id)) {
        AlertKind.Prayer, AlertKind.Test -> prayer?.arabic?.let { if (prayer.isSalah) "صلاة $it" else it }
        AlertKind.Reminder -> prayer?.let { "قريبًا: ${it.arabic}" }
        AlertKind.MorningAzkar -> "أذكار الصباح"
        AlertKind.EveningAzkar -> "أذكار المساء"
        null -> null
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .lightClickable { DeenAlerts.close() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 2f.gridUnitsAsDp()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (arabic != null) {
                Text(
                    arabic,
                    style = TextStyle(
                        fontFamily = QuranFont,
                        fontSize = 46.sp,
                        color = colors.content,
                        textAlign = TextAlign.Center,
                        textDirection = TextDirection.Rtl,
                    ),
                )
            }
            LightText(shown.title, LightTextVariant.Subtitle, align = TextAlign.Center)
            if (shown.text.isNotBlank() && shown.text != arabic) {
                Text(
                    shown.text,
                    style = TextStyle(
                        fontFamily = ArabicFont,
                        fontSize = 22.sp,
                        color = colors.contentSecondary,
                        textAlign = TextAlign.Center,
                    ),
                    modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
                )
            }
            LightText(
                "Tap to close",
                LightTextVariant.Detail,
                lighten = true,
                align = TextAlign.Center,
                modifier = Modifier.padding(top = 3f.gridUnitsAsDp()),
            )
        }
    }
}

/** A soft three-note chime, synthesised so the tool ships no audio files. */
private object Chime {
    fun play(sealedActivity: SealedLightActivity) {
        val audio = DefaultLightAudio(sealedActivity)
        val rate = audio.capabilities.sampleRate
        val voice = audio.newVoice(LightAudioUsage.Alarm, rate)
        val notes = listOf(659.25 to 0.45, 783.99 to 0.45, 1046.5 to 1.1) // E5 G5 C6
        val total = notes.sumOf { (rate * it.second).toInt() }
        val pcm = ShortArray(total)
        var pos = 0
        for ((freq, secs) in notes) {
            val n = (rate * secs).toInt()
            for (i in 0 until n) {
                val t = i.toDouble() / rate
                val env = minOf(1.0, t / 0.01) * exp(-3.2 * t)
                val s = sin(2 * PI * freq * t) + 0.25 * sin(4 * PI * freq * t)
                pcm[pos + i] = (s * env * 0.45 * Short.MAX_VALUE / 1.25).toInt().toShort()
            }
            pos += n
        }
        voice.play(pcm)
        // release once it has finished playing
        Thread {
            Thread.sleep(total * 1000L / rate + 300)
            voice.release()
        }.start()
    }
}
