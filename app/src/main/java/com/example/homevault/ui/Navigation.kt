package com.example.homevault.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.homevault.ui.home.HomeScreen
import com.example.homevault.ui.items.ItemDetailScreen
import com.example.homevault.ui.items.ItemEditScreen
import com.example.homevault.ui.items.ItemListScreen
import com.example.homevault.ui.settings.SettingsScreen

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Default.Home),
    ITEMS("items", "My things", Icons.Default.Inventory2),
    SETTINGS("settings", "Settings", Icons.Default.Settings),
}

fun NavHostController.openItem(id: Long) = navigate("item/$id")
fun NavHostController.editItem(id: Long = 0) = navigate("edit/$id")

@Composable
fun HomeVaultNav(openItemId: Long?, onOpened: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val onTab = Tab.entries.any { it.route == route }

    LaunchedEffect(openItemId) {
        if (openItemId != null) {
            nav.openItem(openItemId)
            onOpened()
        }
    }

    Scaffold(
        bottomBar = {
            if (onTab) NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        // Each screen has its own Scaffold + top bar; only the bottom bar inset is applied here.
        NavHost(nav, startDestination = Tab.HOME.route, modifier = Modifier.padding(bottom = padding.calculateBottomPadding())) {
            composable(Tab.HOME.route) {
                HomeScreen(onOpenItem = nav::openItem, onAddItem = { nav.editItem() }, onSeeAll = {
                    nav.navigate(Tab.ITEMS.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                    }
                })
            }
            composable(Tab.ITEMS.route) {
                ItemListScreen(onOpenItem = nav::openItem, onAddItem = { nav.editItem() })
            }
            composable(Tab.SETTINGS.route) { SettingsScreen() }
            composable("item/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                val id = it.arguments!!.getLong("id")
                ItemDetailScreen(itemId = id, onBack = nav::popBackStack, onEdit = { nav.editItem(id) })
            }
            composable("edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                val id = it.arguments!!.getLong("id")
                ItemEditScreen(
                    itemId = id,
                    onDone = { savedId ->
                        nav.popBackStack()
                        // A brand-new item opens its detail page so documents/AMC can be added next.
                        if (id == 0L && savedId != null) nav.openItem(savedId)
                    },
                )
            }
        }
    }
}
