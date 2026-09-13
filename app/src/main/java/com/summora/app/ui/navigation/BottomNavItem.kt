package com.summora.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector

sealed class BottomNavItem(
    val route: String, 
    val selectedIcon: ImageVector, 
    val unselectedIcon: ImageVector,
    val label: String
) {
    data object Home : BottomNavItem("home", Icons.Filled.Home, Icons.Outlined.Home, "Home")
    data object AI : BottomNavItem("ai", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "AI")
    data object Library : BottomNavItem("library", Icons.Filled.LibraryBooks, Icons.Outlined.LibraryBooks, "Library")
    data object Profile : BottomNavItem("profile", Icons.Filled.Person, Icons.Outlined.Person, "Profile")
}
