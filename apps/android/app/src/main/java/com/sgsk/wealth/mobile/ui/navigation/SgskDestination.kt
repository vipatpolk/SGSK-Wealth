package com.sgsk.wealth.mobile.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.ui.graphics.vector.ImageVector
import com.sgsk.wealth.mobile.R

enum class SgskTab(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Dashboard("dashboard", R.string.nav_dashboard, Icons.Outlined.Dashboard),
    Holdings("holdings", R.string.nav_holdings, Icons.Outlined.AccountBalanceWallet),
    Analytics("analytics", R.string.nav_analytics, Icons.Outlined.Analytics),
    Dividends("dividends", R.string.nav_dividends, Icons.Outlined.Paid),
    More("more", R.string.common_actions, Icons.Outlined.Menu),
}

object SgskRoutes {
    const val TRANSACTIONS = "transactions"
    const val TOOLS = "tools"
}
