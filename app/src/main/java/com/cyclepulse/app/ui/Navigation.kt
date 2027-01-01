package com.cyclepulse.app.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cyclepulse.app.ui.screens.HomeScreen
import com.cyclepulse.app.ui.screens.LiveRideScreen
import com.cyclepulse.app.ui.screens.RideSummaryScreen
import com.cyclepulse.app.ui.screens.SettingsScreen

object Routes {
    const val HOME = "home"
    const val LIVE = "live"
    const val SUMMARY = "summary/{rideId}"
    const val SETTINGS = "settings"

    fun summary(rideId: Long) = "summary/$rideId"
}

@Composable
fun CyclePulseNavHost(vm: MainViewModel = viewModel()) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                vm = vm,
                onStartLiveRide = { navController.navigate(Routes.LIVE) },
                onOpenRide = { id -> navController.navigate(Routes.summary(id)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }
        composable(Routes.LIVE) {
            LiveRideScreen(
                vm = vm,
                onFinished = {
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
            )
        }
        composable(
            route = Routes.SUMMARY,
            arguments = listOf(navArgument("rideId") { type = NavType.LongType })
        ) { entry ->
            val rideId = entry.arguments?.getLong("rideId") ?: 0L
            RideSummaryScreen(
                rideId = rideId,
                vm = vm,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                vm = vm,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
