package dev.t3memo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.t3memo.data.Settings
import dev.t3memo.ui.AppTheme
import dev.t3memo.ui.HomeScreen
import dev.t3memo.ui.LocalGray
import dev.t3memo.ui.MemoScreen
import dev.t3memo.ui.ModelsScreen
import dev.t3memo.ui.SettingsScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as App
        // Read once up front so the first frame already has the chosen theme.
        val initial = runBlocking { app.prefs.flow.first() }
        setContent {
            val settings by app.prefs.flow.collectAsState(initial)
            AppTheme(settings.theme) {
                val dark = LocalGray.current.dark
                LaunchedEffect(dark) {
                    val transparent = android.graphics.Color.TRANSPARENT
                    val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                    enableEdgeToEdge(style, style)
                }
                val nav = rememberNavController()
                NavHost(
                    nav, "home",
                    enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
                ) {
                    composable("home") { HomeScreen(app, { nav.navigate("memo/$it") }, { nav.navigate("settings") }) }
                    composable("memo/{id}") { MemoScreen(app, it.arguments!!.getString("id")!!) { nav.popBackStack() } }
                    composable("settings") { SettingsScreen(app, { nav.popBackStack() }, { nav.navigate("models") }) }
                    composable("models") { ModelsScreen(app) { nav.popBackStack() } }
                }
            }
        }
    }
}
