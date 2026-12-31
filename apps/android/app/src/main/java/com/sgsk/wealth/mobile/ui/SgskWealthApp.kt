package com.sgsk.wealth.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sgsk.wealth.mobile.R
import com.sgsk.wealth.mobile.data.auth.AuthRepository
import com.sgsk.wealth.mobile.data.model.AppCurrency
import com.sgsk.wealth.mobile.data.model.AppThemeMode
import com.sgsk.wealth.mobile.data.model.UserPreferences
import com.sgsk.wealth.mobile.data.portfolio.LocalPortfolioRepository
import com.sgsk.wealth.mobile.data.portfolio.PortfolioRepository
import com.sgsk.wealth.mobile.data.settings.SettingsRepository
import com.sgsk.wealth.mobile.ui.components.BootLoadingScreen
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.navigation.SgskRoutes
import com.sgsk.wealth.mobile.ui.navigation.SgskTab
import com.sgsk.wealth.mobile.ui.screens.AnalyticsScreen
import com.sgsk.wealth.mobile.ui.screens.AuthScreen
import com.sgsk.wealth.mobile.ui.screens.DashboardScreen
import com.sgsk.wealth.mobile.ui.screens.DividendsScreen
import com.sgsk.wealth.mobile.ui.screens.HoldingsScreen
import com.sgsk.wealth.mobile.ui.screens.LocalPortfolioSheet
import com.sgsk.wealth.mobile.ui.screens.ToolsScreen
import com.sgsk.wealth.mobile.ui.screens.TransactionsScreen
import com.sgsk.wealth.mobile.ui.screens.UserSettingsSheet
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors
import com.sgsk.wealth.mobile.ui.theme.SgskWealthTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SgskWealthApp(
    authRepository: AuthRepository,
    settingsRepository: SettingsRepository,
    portfolioRepository: PortfolioRepository,
    localPortfolioRepository: LocalPortfolioRepository,
    onLaunchGoogleOAuth: () -> Unit,
) {
    val prefs by settingsRepository.preferencesFlow.collectAsState(initial = UserPreferences())
    val authState by authRepository.state.collectAsState()
    val portfolioState by portfolioRepository.state.collectAsState()
    var isAppReady by remember { mutableStateOf(false) }
    var hasCompletedInitialLoad by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showLocalDataSheet by remember { mutableStateOf(false) }
    var txSymbolFilter by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        authRepository.refreshSession()
        isAppReady = true
    }

    LaunchedEffect(isAppReady, authState.authenticated, authState.showAuthScreen, prefs.currency, prefs.language) {
        if (isAppReady && !authState.showAuthScreen) {
            portfolioRepository.loadPortfolio(
                authState = authState,
                currency = prefs.currency,
                language = prefs.language,
            )
            hasCompletedInitialLoad = true
        }
    }

    val darkTheme = when (prefs.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    SgskWealthTheme(darkTheme = darkTheme) {
        val palette = LocalSgskColors.current
        when {
            !isAppReady -> BootLoadingScreen()
            authState.showAuthScreen -> AuthScreen(
                onGoogleSignIn = onLaunchGoogleOAuth,
                onContinueAsGuest = { scope.launch { authRepository.continueAsGuest() } },
            )
            !hasCompletedInitialLoad || (
                portfolioState.isLoading &&
                    portfolioState.holdings.openPositions.isEmpty() &&
                    portfolioState.holdings.closedPositions.isEmpty()
                ) -> BootLoadingScreen()
            else -> {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: SgskTab.Dashboard.route

                val navigateTab: (String) -> Unit = { route ->
                    navController.navigate(route) {
                        popUpTo(SgskTab.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                val triggerRefresh: () -> Unit = {
                    scope.launch {
                        portfolioRepository.loadPortfolio(
                            authState = authState,
                            currency = prefs.currency,
                            language = prefs.language,
                            isRefresh = true,
                        )
                    }
                }

                if (showSettingsSheet) {
                    UserSettingsSheet(
                        prefs = prefs,
                        authState = authState,
                        onDismiss = { showSettingsSheet = false },
                        onSetTheme = { mode -> scope.launch { settingsRepository.setThemeMode(mode) } },
                        onSetCurrency = { curr -> scope.launch { settingsRepository.setCurrency(curr) } },
                        onSetLanguage = { lang -> scope.launch { settingsRepository.setLanguage(lang) } },
                        onSetPrivacy = { enabled -> scope.launch { settingsRepository.setPrivacyMode(enabled) } },
                        onSignIn = onLaunchGoogleOAuth,
                        onSignOut = { scope.launch { authRepository.signOut() } },
                    )
                }

                if (showLocalDataSheet) {
                    LocalPortfolioSheet(
                        localPortfolioRepository = localPortfolioRepository,
                        onPortfolioChanged = triggerRefresh,
                        onDismiss = { showLocalDataSheet = false },
                    )
                }

                Scaffold(
                    containerColor = palette.surface,
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                )
                            },
                            actions = {
                                TextButton(
                                    onClick = {
                                        val next = if (prefs.currency == AppCurrency.THB) AppCurrency.USD else AppCurrency.THB
                                        scope.launch { settingsRepository.setCurrency(next) }
                                    },
                                ) {
                                    Text(
                                        text = prefs.currency.name,
                                        color = palette.accent,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch { settingsRepository.setPrivacyMode(!prefs.privacyMode) }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (prefs.privacyMode) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = stringResource(R.string.header_privacy),
                                        tint = palette.textSecondary,
                                    )
                                }
                                IconButton(onClick = { showSettingsSheet = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Settings",
                                        tint = palette.textSecondary,
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = palette.surfaceRaised,
                            ),
                        )
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = palette.surfaceRaised,
                        ) {
                            SgskTab.entries.forEach { tab ->
                                val isSelected = currentRoute == tab.route ||
                                    (tab == SgskTab.More && (currentRoute == SgskRoutes.TRANSACTIONS || currentRoute == SgskRoutes.TOOLS))
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            maxLines = 1,
                                        )
                                    },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = SgskTab.Dashboard.route,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.surface)
                            .padding(innerPadding),
                    ) {
                        composable(SgskTab.Dashboard.route) {
                            DashboardScreen(
                                portfolioState = portfolioState,
                                prefs = prefs,
                                onRefresh = triggerRefresh,
                                onNavigateToHoldings = { navigateTab(SgskTab.Holdings.route) },
                                onNavigateToAnalytics = { navigateTab(SgskTab.Analytics.route) },
                                onNavigateToDividends = { navigateTab(SgskTab.Dividends.route) },
                                onNavigateToTransactions = {
                                    txSymbolFilter = null
                                    navController.navigate(SgskRoutes.TRANSACTIONS)
                                },
                                onNavigateToTools = { navController.navigate(SgskRoutes.TOOLS) },
                                onOpenLocalData = { showLocalDataSheet = true },
                            )
                        }
                        composable(SgskTab.Holdings.route) {
                            HoldingsScreen(
                                portfolioState = portfolioState,
                                prefs = prefs,
                                onRefresh = triggerRefresh,
                                onLoadFactsheet = { sym, type, fundName ->
                                    portfolioRepository.fetchFactsheet(sym, type, fundName, authState)
                                },
                                onViewSymbolTransactions = { sym ->
                                    txSymbolFilter = sym
                                    navController.navigate(SgskRoutes.TRANSACTIONS)
                                },
                            )
                        }
                        composable(SgskTab.Analytics.route) {
                            AnalyticsScreen(
                                portfolioState = portfolioState,
                                prefs = prefs,
                                onRefresh = triggerRefresh,
                                onSelectTimeframe = { tf ->
                                    scope.launch {
                                        portfolioRepository.loadPortfolio(
                                            authState = authState,
                                            currency = prefs.currency,
                                            language = prefs.language,
                                            timeframe = tf,
                                        )
                                    }
                                },
                            )
                        }
                        composable(SgskTab.Dividends.route) {
                            DividendsScreen(
                                portfolioState = portfolioState,
                                prefs = prefs,
                                onRefresh = triggerRefresh,
                            )
                        }
                        composable(SgskTab.More.route) {
                            MoreMenuScreen(
                                isLocalMode = portfolioState.isLocalMode,
                                onOpenTransactions = {
                                    txSymbolFilter = null
                                    navController.navigate(SgskRoutes.TRANSACTIONS)
                                },
                                onOpenTools = { navController.navigate(SgskRoutes.TOOLS) },
                                onOpenSettings = { showSettingsSheet = true },
                                onOpenLocalData = { showLocalDataSheet = true },
                            )
                        }
                        composable(SgskRoutes.TRANSACTIONS) {
                            TransactionsScreen(
                                portfolioState = portfolioState,
                                prefs = prefs,
                                initialSymbolFilter = txSymbolFilter,
                            )
                        }
                        composable(SgskRoutes.TOOLS) {
                            ToolsScreen(
                                portfolioState = portfolioState,
                                prefs = prefs,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreMenuScreen(
    isLocalMode: Boolean,
    onOpenTransactions: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocalData: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            MoreMenuRow(
                icon = Icons.Outlined.ReceiptLong,
                title = stringResource(R.string.nav_transactions),
                subtitle = "Unified trade ledger, filters & CSV export",
                onClick = onOpenTransactions,
            )
        }
        item {
            MoreMenuRow(
                icon = Icons.Outlined.Calculate,
                title = stringResource(R.string.nav_tools),
                subtitle = "Avg Cost simulator, TVM compounding & Rebalance planner",
                onClick = onOpenTools,
            )
        }
        item {
            MoreMenuRow(
                icon = Icons.Outlined.FolderOpen,
                title = "Local Data",
                subtitle = if (isLocalMode) "Active guest portfolio · CSV import & JSON export" else "Manage on-device local transactions",
                onClick = onOpenLocalData,
            )
        }
        item {
            MoreMenuRow(
                icon = Icons.Outlined.Settings,
                title = "Settings",
                subtitle = "Theme, currency, language, privacy & account",
                onClick = onOpenSettings,
            )
        }
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalSgskColors.current
    SgskCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = palette.accent,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = palette.textMuted,
            )
        }
    }
}
