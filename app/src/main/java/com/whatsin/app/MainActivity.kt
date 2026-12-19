package com.whatsin.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.whatsin.app.network.UserProfile
import com.whatsin.app.ui.CreateAccountScreen
import com.whatsin.app.ui.HomeScreen
import com.whatsin.app.ui.LandingScreen
import com.whatsin.app.ui.LoginScreen
import com.whatsin.app.ui.theme.WhatsInTheme

private const val DEFAULT_BACKEND_URL = "http://192.168.0.111:8000"

private enum class AuthRoute {
    LANDING,
    CREATE_ACCOUNT,
    LOGIN,
    HOME
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WhatsInTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    WhatsInApp(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun WhatsInApp(modifier: Modifier = Modifier) {
    var route by remember { mutableStateOf(AuthRoute.LANDING) }
    var backendUrl by remember { mutableStateOf(DEFAULT_BACKEND_URL) }
    var currentUser by remember { mutableStateOf<UserProfile?>(null) }
    var authToken by remember { mutableStateOf<String?>(null) }

    when (route) {
        AuthRoute.LANDING -> LandingScreen(
            onGetStarted = { route = AuthRoute.CREATE_ACCOUNT },
            onLoginClick = { route = AuthRoute.LOGIN },
            modifier = modifier
        )

        AuthRoute.CREATE_ACCOUNT -> CreateAccountScreen(
            backendUrl = backendUrl,
            onBackendUrlChange = { backendUrl = it },
            onAuthSuccess = { token, user ->
                authToken = token
                currentUser = user
                route = AuthRoute.HOME
            },
            onNavigateToLogin = { route = AuthRoute.LOGIN },
            onBackToLanding = { route = AuthRoute.LANDING },
            modifier = modifier
        )

        AuthRoute.LOGIN -> LoginScreen(
            backendUrl = backendUrl,
            onBackendUrlChange = { backendUrl = it },
            onAuthSuccess = { token, user ->
                authToken = token
                currentUser = user
                route = AuthRoute.HOME
            },
            onNavigateToRegister = { route = AuthRoute.CREATE_ACCOUNT },
            onBackToLanding = { route = AuthRoute.LANDING },
            modifier = modifier
        )

        AuthRoute.HOME -> {
            val user = currentUser
            if (user != null) {
                HomeScreen(
                    user = user,
                    backendUrl = backendUrl,
                    authToken = authToken,
                    onLogout = {
                        authToken = null
                        currentUser = null
                        route = AuthRoute.LANDING
                    },
                    modifier = modifier
                )
            } else {
                route = AuthRoute.LANDING
            }
        }
    }
}
