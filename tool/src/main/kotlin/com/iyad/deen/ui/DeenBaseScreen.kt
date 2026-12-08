package com.iyad.deen.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity

/**
 * Every Deen screen: its own [Body], with the prayer alert drawn on top whenever LightOS
 * brings Deen forward for one, whichever screen happens to be open.
 */
abstract class DeenBaseScreen<VM : LightViewModel<Unit>>(
    private val deenActivity: SealedLightActivity,
) : LightScreen<Unit, VM>(deenActivity) {

    @Composable
    abstract fun Body()

    @Composable
    final override fun Content() {
        Box(Modifier.fillMaxSize()) {
            Body()
            DeenTheme { PrayerAlertHost(deenActivity, lightContext) }
        }
    }
}
