package com.ikylalok.qr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ikylalok.qr.ui.home.HomeScreen
import com.ikylalok.qr.ui.studio.StudioScreen
import com.ikylalok.qr.ui.theme.QrTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        setContent {
            QrTheme {
                QrNavGraph()
            }
        }
    }
}

@Composable
private fun QrNavGraph() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "home",
    ) {
        composable("home") {
            HomeScreen(
                onOpenStudio = { artworkId ->
                    val route = if (artworkId != null) "studio?artworkId=$artworkId" else "studio"
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(
            route = "studio?artworkId={artworkId}",
            arguments = listOf(
                navArgument("artworkId") {
                    type = NavType.IntType
                    defaultValue = -1
                }
            ),
        ) { backStackEntry ->
            val rawId = backStackEntry.arguments?.getInt("artworkId") ?: -1
            val artworkId = if (rawId > 0) rawId else null
            StudioScreen(
                initialArtworkId = artworkId,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
