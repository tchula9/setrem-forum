package br.com.setrem.forum

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.ServiceLocator
import br.com.setrem.forum.ui.navigation.AppRoot
import br.com.setrem.forum.ui.theme.SetremForumTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Mantém o splash enquanto a sessão salva é verificada (no máximo 1,5 s).
        val start = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition {
            ServiceLocator.auth.state.value is AuthState.Loading &&
                SystemClock.uptimeMillis() - start < 1_500
        }

        enableEdgeToEdge()
        setContent {
            SetremForumTheme {
                AppRoot()
            }
        }
    }
}
