package com.example.crash_shield.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.crash_shield.ui.screens.auth.LoginScreen
import com.example.crash_shield.ui.screens.auth.SignupScreen
import com.example.crash_shield.ui.screens.contacts.EmergencyContactsScreen
import com.example.crash_shield.ui.screens.dashboard.DashboardScreen
import com.example.crash_shield.ui.screens.ride.ActiveRideScreen
import com.example.crash_shield.ui.screens.settings.SettingsScreen
import com.example.crash_shield.ui.viewmodel.AuthViewModel

sealed class Screen(val route: String) {
    data object Login : Screen("login")
    data object Signup : Screen("signup")
    data object Dashboard : Screen("dashboard")
    data object EmergencyContacts : Screen("emergency_contacts")
    data object Settings : Screen("settings")
    data object ActiveRide : Screen("active_ride")
}

@Composable
fun CrashShieldNavGraph(
    navController: NavHostController = rememberNavController(),
    authViewModel: AuthViewModel = viewModel(),
    startDestination: String = if (authViewModel.isUserLoggedIn()) Screen.Dashboard.route else Screen.Login.route
) {
    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        // Auth Screens
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToSignup = {
                    navController.navigate(Screen.Signup.route)
                },
                viewModel = authViewModel
            )
        }

        composable(Screen.Signup.route) {
            SignupScreen(
                onSignupSuccess = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToLogin = {
                    navController.popBackStack()
                },
                viewModel = authViewModel
            )
        }

        // Main App Screens
        composable(Screen.Dashboard.route) {
            DashboardScreen(
                onNavigateToRide = {
                    navController.navigate(Screen.ActiveRide.route)
                },
                onNavigateToContacts = {
                    navController.navigate(Screen.EmergencyContacts.route)
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onLogout = {
                    authViewModel.resetState()
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.EmergencyContacts.route) {
            EmergencyContactsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.ActiveRide.route) {
            ActiveRideScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}
