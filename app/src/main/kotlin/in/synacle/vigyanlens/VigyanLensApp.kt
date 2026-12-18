package `in`.synacle.vigyanlens

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point. Nothing ML, AR or network is initialised here
 * (PERFORMANCE_RULES.md section 3): every heavy component starts lazily from the screen that
 * needs it.
 */
@HiltAndroidApp
class VigyanLensApp : Application()
