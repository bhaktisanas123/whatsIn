package com.whatsin.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.whatsin.app.data.SessionStore
import com.whatsin.app.network.BackendConfig
import com.whatsin.app.network.UserProfile
import com.whatsin.app.ui.CreateAccountScreen
import com.whatsin.app.ui.HomeScreen
import com.whatsin.app.ui.LandingScreen
import com.whatsin.app.ui.LoginScreen
import com.whatsin.app.ui.theme.WhatsInTheme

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
            val context = LocalContext.current
            var themeMode by remember { mutableStateOf(SessionStore.loadThemeMode(context)) }

            WhatsInTheme(
                themeMode = themeMode,
                onThemeModeChange = {
                    themeMode = it
                    SessionStore.saveThemeMode(context, it)
                }
            ) {
                // imePadding() lifts the whole screen above the keyboard so fields never hide.
                Scaffold(modifier = Modifier.fillMaxSize().imePadding()) { innerPadding ->
                    WhatsInApp(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun WhatsInApp(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val savedSession = remember { SessionStore.loadSession(context) }

    var route by remember {
        mutableStateOf(if (savedSession != null) AuthRoute.HOME else AuthRoute.LANDING)
    }
    var backendUrl by remember {
        mutableStateOf(SessionStore.loadBackendUrl(context) ?: BackendConfig.DEFAULT_URL)
    }
    var currentUser by remember { mutableStateOf<UserProfile?>(savedSession?.second) }
    var authToken by remember { mutableStateOf<String?>(savedSession?.first) }

    fun signIn(token: String, user: UserProfile) {
        authToken = token
        currentUser = user
        SessionStore.saveSession(context, token, user)
        route = AuthRoute.HOME
    }

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 10 }) togetherWith
                fadeOut(tween(140))
        },
        label = "route"
    ) { target ->
        when (target) {
            AuthRoute.LANDING -> LandingScreen(
                onGetStarted = { route = AuthRoute.CREATE_ACCOUNT },
                onLoginClick = { route = AuthRoute.LOGIN },
                modifier = modifier
            )

            AuthRoute.CREATE_ACCOUNT -> CreateAccountScreen(
                backendUrl = backendUrl,
                onBackendUrlChange = {
                    backendUrl = it
                    SessionStore.saveBackendUrl(context, it)
                },
                onAuthSuccess = { token, user -> signIn(token, user) },
                onNavigateToLogin = { route = AuthRoute.LOGIN },
                onBackToLanding = { route = AuthRoute.LANDING },
                modifier = modifier
            )

            AuthRoute.LOGIN -> LoginScreen(
                backendUrl = backendUrl,
                onBackendUrlChange = {
                    backendUrl = it
                    SessionStore.saveBackendUrl(context, it)
                },
                onAuthSuccess = { token, user -> signIn(token, user) },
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
                            SessionStore.clearSession(context)
                            route = AuthRoute.LANDING
                        },
                        modifier = modifier
                    )
                }
            }
        }
    }
}
