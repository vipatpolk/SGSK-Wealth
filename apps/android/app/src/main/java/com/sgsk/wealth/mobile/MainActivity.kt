package com.sgsk.wealth.mobile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.sgsk.wealth.mobile.data.auth.AuthRepository
import com.sgsk.wealth.mobile.data.network.SgskApiClient
import com.sgsk.wealth.mobile.data.portfolio.LocalPortfolioRepository
import com.sgsk.wealth.mobile.data.portfolio.PortfolioRepository
import com.sgsk.wealth.mobile.data.settings.SettingsRepository
import com.sgsk.wealth.mobile.ui.SgskWealthApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var authRepository: AuthRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var localPortfolioRepository: LocalPortfolioRepository
    private lateinit var portfolioRepository: PortfolioRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val apiClient = SgskApiClient()
        settingsRepository = SettingsRepository(applicationContext)
        localPortfolioRepository = LocalPortfolioRepository(applicationContext)
        authRepository = AuthRepository(
            apiClient = apiClient,
            settingsRepository = settingsRepository,
        )
        portfolioRepository = PortfolioRepository(
            apiClient = apiClient,
            localPortfolioRepository = localPortfolioRepository,
        )

        intent?.data?.let { uri ->
            lifecycleScope.launch { authRepository.handleDeepLink(uri) }
        }

        setContent {
            SgskWealthApp(
                authRepository = authRepository,
                settingsRepository = settingsRepository,
                portfolioRepository = portfolioRepository,
                localPortfolioRepository = localPortfolioRepository,
                onLaunchGoogleOAuth = {
                    val oauthUrl = Uri.parse(
                        "https://jjdnxifgpbdvntfwhyzz.supabase.co/auth/v1/authorize" +
                            "?provider=google&redirect_to=com.sgsk.wealth.mobile://auth/callback",
                    )
                    CustomTabsIntent.Builder().build().launchUrl(this, oauthUrl)
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.let { uri ->
            lifecycleScope.launch { authRepository.handleDeepLink(uri) }
        }
    }
}
