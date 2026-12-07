package com.sgsk.wealth.mobile.data.auth

import android.net.Uri
import com.sgsk.wealth.mobile.data.model.AuthMeResponse
import com.sgsk.wealth.mobile.data.network.SgskApiClient
import com.sgsk.wealth.mobile.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

data class AuthUiState(
    val initialized: Boolean = false,
    val authenticated: Boolean = false,
    val userId: String? = null,
    val email: String? = null,
    val displayName: String = "Guest",
    val role: String = "guest",
    val canViewCloudPortfolio: Boolean = false,
    val portfolioSource: String = "local",
    val accessToken: String? = null,
    val showAuthScreen: Boolean = false,
    val error: String? = null,
)

class AuthRepository(
    private val apiClient: SgskApiClient,
    private val settingsRepository: SettingsRepository,
) {
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    suspend fun refreshSession() {
        val guestPreferred = settingsRepository.guestModeFlow.first()
        val currentToken = _state.value.accessToken
        val currentUserId = _state.value.userId
        try {
            val me: AuthMeResponse = apiClient.getAuthMe(currentToken, currentUserId)
            _state.value = _state.value.copy(
                initialized = true,
                authenticated = me.authenticated,
                userId = me.userId ?: currentUserId,
                email = me.email,
                displayName = if (me.authenticated) (me.email?.substringBefore("@") ?: "Owner") else "Guest",
                role = me.role,
                canViewCloudPortfolio = me.canViewCloudPortfolio,
                portfolioSource = me.portfolioSource,
                showAuthScreen = !me.authenticated && !guestPreferred,
                error = null,
            )
        } catch (err: Exception) {
            _state.value = _state.value.copy(
                initialized = true,
                authenticated = currentToken != null,
                portfolioSource = "local",
                showAuthScreen = currentToken == null && !guestPreferred,
                error = err.message,
            )
        }
    }

    suspend fun continueAsGuest() {
        settingsRepository.setGuestMode(true)
        _state.value = _state.value.copy(
            initialized = true,
            authenticated = false,
            portfolioSource = "local",
            showAuthScreen = false,
        )
    }

    suspend fun handleDeepLink(uri: Uri) {
        if (uri.scheme == "com.sgsk.wealth.mobile" && uri.host == "auth") {
            refreshSession()
        }
    }

    suspend fun signOut() {
        settingsRepository.setGuestMode(false)
        _state.value = AuthUiState(
            initialized = true,
            showAuthScreen = true,
        )
    }
}
