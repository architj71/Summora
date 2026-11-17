package com.summora.app.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.summora.app.ui.ai.AiScreen
import com.summora.app.ui.creator.CreatorScreen
import com.summora.app.ui.home.HomeScreen
import com.summora.app.ui.library.LibraryScreen
import com.summora.app.ui.podcast.PodcastDetailsScreen
import com.summora.app.ui.profile.ProfileScreen
import com.summora.app.ui.legal.LegalScreen
import com.summora.app.ui.legal.LegalType
import com.summora.app.ui.support.SupportScreen


import com.summora.app.ui.splash.SplashScreen
import com.summora.app.ui.auth.AuthScreen
import com.summora.app.ui.onboarding.OnboardingScreen

private const val IN_APP_AUTH_ROUTE = "auth/in_app"

@Composable
fun SummoraNavGraph(
    navController: NavHostController,
    paddingValues: PaddingValues
) {
    NavHost(
        navController = navController, 
        startDestination = "splash",
        modifier = Modifier
            .padding(paddingValues)
            .consumeWindowInsets(paddingValues)
    ) {
        composable("splash") {
            SplashScreen(
                onNavigateToHome = {
                    navController.navigate(BottomNavItem.Home.route) {
                        popUpTo("splash") { inclusive = true }
                    }
                },
                onNavigateToAuth = {
                    navController.navigate("auth") {
                        popUpTo("splash") { inclusive = true }
                    }
                },
                onNavigateToOnboarding = {
                    navController.navigate("onboarding") {
                        popUpTo("splash") { inclusive = true }
                    }
                }
            )
        }
        composable("auth") {
            AuthScreen(
                onNavigateToHome = {
                    navController.navigate(BottomNavItem.Home.route) {
                        popUpTo("auth") { inclusive = true }
                    }
                },
                onNavigateToOnboarding = {
                    navController.navigate("onboarding") {
                        popUpTo("auth") { inclusive = true }
                    }
                }
            )
        }
        // Sign-in opened from inside the app (Profile, "Sign in to save"): returns to the caller.
        composable(IN_APP_AUTH_ROUTE) {
            AuthScreen(
                onNavigateToHome = { navController.popBackStack() },
                onNavigateToOnboarding = {
                    navController.navigate("onboarding") {
                        popUpTo(IN_APP_AUTH_ROUTE) { inclusive = true }
                    }
                },
                returnAfterSignIn = true
            )
        }
        composable("onboarding") {
            OnboardingScreen(
                onNavigateToHome = {
                    navController.navigate(BottomNavItem.Home.route) {
                        popUpTo("onboarding") { inclusive = true }
                    }
                }
            )
        }
        composable(BottomNavItem.Home.route) {
            HomeScreen(
                onNavigateToCreator = { creatorId ->
                    navController.navigate("creator/$creatorId")
                },
                onNavigateToPodcast = { podcastId ->
                    navController.navigate("podcast/$podcastId")
                },
                onNavigateToSearch = { query ->
                    navController.navigate("search?query=$query")
                },
                onNavigateToCategory = { category ->
                    navController.navigate("category/$category")
                },
                onNavigateToNotifications = {
                    navController.navigate("notifications")
                }
            )
        }
        composable(
            route = "${BottomNavItem.AI.route}?podcastId={podcastId}&query={query}",
            arguments = listOf(
                androidx.navigation.navArgument("podcastId") { 
                    type = androidx.navigation.NavType.StringType 
                    nullable = true
                    defaultValue = null
                },
                androidx.navigation.navArgument("query") { 
                    type = androidx.navigation.NavType.StringType 
                    nullable = true
                    defaultValue = null
                }
            )
        ) {
            AiScreen(
                onNavigateToPodcast = { podcastId ->
                    navController.navigate("podcast/$podcastId")
                },
                onReportProblem = {
                    navController.navigate("support")
                }
            )
        }
        composable(
            route = "${BottomNavItem.Library.route}?tab={tab}",
            arguments = listOf(androidx.navigation.navArgument("tab") {
                type = androidx.navigation.NavType.IntType
                defaultValue = 0
            })
        ) { backStackEntry ->
            val tab = backStackEntry.arguments?.getInt("tab") ?: 0
            LibraryScreen(
                initialTab = tab,
                onNavigateToPodcast = { podcastId ->
                    navController.navigate("podcast/$podcastId")
                },
                onNavigateToCreator = { creatorId ->
                    navController.navigate("creator/$creatorId")
                }
            )
        }
        composable(BottomNavItem.Profile.route) {
            ProfileScreen(
                onNavigateToLibrary = { tabIndex ->
                    navController.navigate("${BottomNavItem.Library.route}?tab=$tabIndex") {
                        popUpTo(navController.graph.startDestinationId) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onNavigateToLegal = { legalRoute ->
                    navController.navigate("legal/$legalRoute")
                },
                onNavigateToSupport = {
                    navController.navigate("support")
                },
                onNavigateToAuth = {
                    navController.navigate(IN_APP_AUTH_ROUTE) { launchSingleTop = true }
                }
            )
        }
        

        
        // Nested / Detail Routes
        composable("creator/{creatorId}") {
            CreatorScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPodcast = { podcastId ->
                    navController.navigate("podcast/$podcastId")
                }
            )
        }
        composable("podcast/{podcastId}") { backStackEntry ->
            val podcastId = backStackEntry.arguments?.getString("podcastId") ?: ""
            PodcastDetailsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAi = {
                    navController.navigate("${BottomNavItem.AI.route}?podcastId=$podcastId")
                },
                onNavigateToAiWithQuery = { query ->
                    val encoded = java.net.URLEncoder.encode(query, "UTF-8")
                    navController.navigate("${BottomNavItem.AI.route}?podcastId=$podcastId&query=$encoded")
                },
                onNavigateToCreator = { creatorId ->
                    navController.navigate("creator/$creatorId")
                },
                onNavigateToAuth = {
                    navController.navigate(IN_APP_AUTH_ROUTE) { launchSingleTop = true }
                },
                onReportProblem = {
                    navController.navigate("support")
                }
            )
        }
        composable(
            route = "search?query={query}",
            arguments = listOf(androidx.navigation.navArgument("query") { type = androidx.navigation.NavType.StringType })
        ) {
            com.summora.app.ui.search.SearchScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPodcast = { podcastId ->
                    navController.navigate("podcast/$podcastId")
                },
                onNavigateToCreator = { creatorId ->
                    navController.navigate("creator/$creatorId")
                }
            )
        }
        composable(
            route = "category/{category}",
            arguments = listOf(androidx.navigation.navArgument("category") { type = androidx.navigation.NavType.StringType })
        ) {
            com.summora.app.ui.category.CategoryScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPodcast = { podcastId ->
                    navController.navigate("podcast/$podcastId")
                }
            )
        }
        
        composable("legal/privacy_policy") {
            LegalScreen(
                type = LegalType.PRIVACY_POLICY,
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable("legal/terms_of_service") {
            LegalScreen(
                type = LegalType.TERMS_OF_SERVICE,
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable("support") {
            SupportScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable("notifications") {
            com.summora.app.ui.home.NotificationsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}

