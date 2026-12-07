package com.sgsk.wealth.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.data.auth.AuthUiState
import com.sgsk.wealth.mobile.data.model.AppCurrency
import com.sgsk.wealth.mobile.data.model.AppLanguage
import com.sgsk.wealth.mobile.data.model.AppThemeMode
import com.sgsk.wealth.mobile.data.model.UserPreferences
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserSettingsSheet(
    prefs: UserPreferences,
    authState: AuthUiState,
    onDismiss: () -> Unit,
    onSetTheme: (AppThemeMode) -> Unit,
    onSetCurrency: (AppCurrency) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetPrivacy: (Boolean) -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
) {
    val palette = LocalSgskColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceRaised,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )

            // Account section
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (authState.authenticated) {
                        "Signed in as ${authState.email ?: authState.displayName}"
                    } else {
                        "Guest Mode (Local Portfolio)"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }

            HorizontalDivider(color = palette.border)

            // Theme
            Text(
                text = "Theme",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.themeMode == mode,
                        onClick = { onSetTheme(mode) },
                        label = {
                            Text(
                                text = when (mode) {
                                    AppThemeMode.DARK -> "Dark"
                                    AppThemeMode.LIGHT -> "Light"
                                    AppThemeMode.SYSTEM -> "System"
                                },
                            )
                        },
                    )
                }
            }

            // Currency
            Text(
                text = "Display Currency",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppCurrency.entries.forEach { curr ->
                    FilterChip(
                        selected = prefs.currency == curr,
                        onClick = { onSetCurrency(curr) },
                        label = { Text(text = if (curr == AppCurrency.THB) "THB (฿)" else "USD ($)") },
                    )
                }
            }

            // Language
            Text(
                text = "Language",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = prefs.language == lang,
                        onClick = { onSetLanguage(lang) },
                        label = { Text(text = if (lang == AppLanguage.EN) "English" else "ไทย") },
                    )
                }
            }

            // Privacy Mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Privacy Mode",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Mask monetary values with ••••••",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
                Switch(
                    checked = prefs.privacyMode,
                    onCheckedChange = onSetPrivacy,
                )
            }

            HorizontalDivider(color = palette.border)

            if (authState.authenticated) {
                OutlinedButton(
                    onClick = {
                        onSignOut()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Sign Out", color = palette.plNegative)
                }
            } else {
                Button(
                    onClick = {
                        onSignIn()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                ) {
                    Text(text = "Sign In with Google")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
