package com.example.myapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun RefillFinderRootApp(
    viewModel: RefillFinderViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val user = state.userProfile
    var showAdminPanel by remember(user?.uid, user?.isAdmin) {
        mutableStateOf(user?.isAdmin == true)
    }

    when {
        user == null -> {
            AuthScreen(
                isLoading = state.isAuthLoading,
                errorMessage = state.authError,
                onClearError = { viewModel.clearAuthError() },
                onLogin = { email, password, asAdmin ->
                    viewModel.loginUser(email, password, asAdmin)
                },
                onRegister = { email, password, age, gender, asAdmin, adminCode ->
                    viewModel.registerUser(email, password, age, gender, asAdmin, adminCode)
                }
            )
        }

        user.isAdmin && showAdminPanel -> {
            AdminPanelScreen(
                state = state,
                onMarkStationWorking = { stationId ->
                    viewModel.markStationWorkingByAdmin(stationId)
                },
                onSendBrokenNotification = { station, message ->
                    viewModel.sendAdminBroadcastNotification(station, message)
                },
                onSetFilter = { viewModel.setFilter(it) },
                onSwitchToStudentView = { showAdminPanel = false },
                onLogout = { viewModel.logout() },
                onClearBanner = { viewModel.clearBannerMessage() }
            )
        }

        else -> {
            RefillFinderScreen(
                viewModel = viewModel,
                state = state,
                onOpenAdminPanel = if (user.isAdmin) {
                    { showAdminPanel = true }
                } else {
                    null
                }
            )
        }
    }
}

class MainActivity2 : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannels(this)
        setContent {
            MaterialTheme {
                RefillFinderRootApp()
            }
        }
    }
}
