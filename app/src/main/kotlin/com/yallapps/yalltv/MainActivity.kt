package com.yallapps.yalltv

import com.yallapps.yalltv.navigation.PendingDeepLink
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yallapps.yalltv.core.common.FormFactor
import com.yallapps.yalltv.core.designsystem.theme.YallMobileTheme
import com.yallapps.yalltv.core.designsystem.theme.YallTvTheme
import com.yallapps.yalltv.ui.mobile.MobileApp
import com.yallapps.yalltv.ui.tv.TvApp
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single activity for both form factors. The form factor is resolved once at launch and the
 * matching presentation (TV shell or mobile shell) is composed; everything below is shared.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainActivityViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        val formFactor = resolveFormFactor()
        PendingDeepLink.offer(intent)
        if (formFactor == FormFactor.MOBILE) enableEdgeToEdge()

        setContent {
            val reduceMotion by viewModel.reduceMotion.collectAsStateWithLifecycle()
            val appearance by viewModel.appearance.collectAsStateWithLifecycle()
            when (formFactor) {
                FormFactor.TV -> YallTvTheme(reduceMotion = reduceMotion, appearance = appearance) { TvApp() }
                FormFactor.MOBILE -> YallMobileTheme(reduceMotion = reduceMotion, appearance = appearance) { MobileApp() }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        PendingDeepLink.offer(intent)
    }

    private fun resolveFormFactor(): FormFactor {
        val uiModeManager = getSystemService(UiModeManager::class.java)
        // Debug-only override to exercise the TV shell on a phone emulator and vice versa.
        val override = if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_FORM_FACTOR) else null
        return FormFactor.resolve(
            isTelevisionUiMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION,
            hasLeanbackFeature = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
            override = override,
        )
    }

    companion object {
        /** `adb shell am start -n com.yallapps.yalltv.debug/com.yallapps.yalltv.MainActivity --es yalltv.formFactor tv` */
        const val EXTRA_FORM_FACTOR = "yalltv.formFactor"
    }
}
