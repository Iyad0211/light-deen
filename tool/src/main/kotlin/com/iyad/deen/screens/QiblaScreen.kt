package com.iyad.deen.screens

import com.iyad.deen.ui.DeenBaseScreen
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.iyad.deen.core.Coordinates
import com.iyad.deen.core.Qibla
import com.iyad.deen.core.SunPosition
import com.iyad.deen.core.compassWords
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SealedLightContext
import com.iyad.deen.ui.CenteredMessage
import com.iyad.deen.ui.DeenScreen
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.gridUnitsAsDp
import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class QiblaViewModel(ctx: SealedLightContext) : PlaceViewModel(ctx)

/** Signed smallest angle from a to b, in (-180, 180]. */
private fun delta(a: Double, b: Double): Double {
    var d = (b - a) % 360.0
    if (d > 180) d -= 360
    if (d <= -180) d += 360
    return d
}

class QiblaScreen(private val sealedActivity: SealedLightActivity) :
    DeenBaseScreen<QiblaViewModel>(sealedActivity) {
    override val viewModelClass = QiblaViewModel::class.java
    override fun createViewModel() = QiblaViewModel(lightContext)

    @Composable
    override fun Body() {
        val s by viewModel.settings.collectAsState()
        DeenScreen("Qibla", onBack = { goBack() }) {
            val settings = s ?: return@DeenScreen
            val place = settings.place
            if (place == null) {
                CenteredMessage("Set your location first.", "Find my location") { viewModel.locate() }
                return@DeenScreen
            }
            val coords = Coordinates(place.lat, place.lon)
            val qibla = Qibla.bearing(coords)
            SunGuide(coords, qibla)
        }
    }

    /**
     * Light tools can't read the compass sensor yet (Light SDK 0.4), so the Qibla is given as a
     * bearing and found from the sun, which works on any phone.
     */
    @Composable
    private fun SunGuide(coords: Coordinates, qibla: Double) {
        val now by viewModel.now.collectAsState()
        val sun = SunPosition.at(Instant.ofEpochSecond(now.epochSecond), coords)
        LightScrollView(Modifier.fillMaxWidth().padding(horizontal = 2f.gridUnitsAsDp())) {
            LightText("${qibla.roundToInt()}°", LightTextVariant.Title)
            LightText("from true north · ${compassWords(qibla)}", LightTextVariant.Copy, lighten = true)
            LightText(
                "Distance to Makkah ${"%,d".format(Qibla.distanceKm(coords).roundToInt())} km. Here is how to find the Qibla by eye.",
                LightTextVariant.Detail,
                lighten = true,
                modifier = Modifier.padding(top = 1f.gridUnitsAsDp(), bottom = 1f.gridUnitsAsDp()),
            )
            if (sun.altitude > 2) {
                val d = delta(sun.azimuth, qibla)
                LightText("Using the sun", LightTextVariant.Subheading)
                LightText(
                    when {
                        abs(d) < 5 -> "Face the sun. The Qibla is straight ahead."
                        abs(d) > 175 -> "Stand with the sun directly behind you. The Qibla is straight ahead."
                        d > 0 -> "Face the sun, then turn ${d.roundToInt()}° to your right."
                        else -> "Face the sun, then turn ${(-d).roundToInt()}° to your left."
                    },
                    LightTextVariant.Copy,
                )
                LightText(
                    "90° is a quarter turn. The sun is at ${sun.azimuth.roundToInt()}° right now; this updates as it moves.",
                    LightTextVariant.Detail,
                    lighten = true,
                    modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
                )
            } else {
                LightText("The sun is down", LightTextVariant.Subheading)
                LightText(
                    "Find north (the Pole Star in the northern hemisphere), then turn ${qibla.roundToInt()}° clockwise. " +
                        "Come back during daylight for sun directions.",
                    LightTextVariant.Copy,
                )
            }
        }
    }
}

