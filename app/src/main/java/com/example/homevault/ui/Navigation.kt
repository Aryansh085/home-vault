package com.example.homevault.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.homevault.HomeVaultApp
import com.example.homevault.ui.alerts.AlertsScreen
import com.example.homevault.ui.notes.NoteEditScreen
import com.example.homevault.ui.notes.NotesScreen
import com.example.homevault.ui.planner.PlannerScreen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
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
    NOTES("notes", "My notes", Icons.AutoMirrored.Filled.StickyNote2),
    TASKS("tasks", "My tasks", Icons.Default.Checklist),
    ALERTS("alerts", "Alerts", Icons.Default.Notifications),
}

fun NavHostController.openItem(id: Long) = navigate("item/$id")
fun NavHostController.editItem(id: Long = 0) = navigate("edit/$id")
fun NavHostController.openNote(id: Long = 0) = navigate("note/$id")
/** [day] is an epoch day; null opens today. */
fun NavHostController.openPlanner(day: Long? = null, add: Boolean = false) = navigate("planner?day=${day ?: -1}&add=$add")

private fun NavHostController.openTab(tab: Tab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun HomeVaultNav(openItemId: Long?, openAlerts: Boolean, openTaskDay: Long?, onOpened: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val onTab = Tab.entries.any { it.route == route }

    val app = LocalContext.current.applicationContext as HomeVaultApp
    val alerts by remember { app.repository.alerts(app.prefs) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val alertCount = alerts.count { it.snoozedUntil == null }

    // Opened from a notification: jump to the item, or to Alerts for the grouped summary.
    LaunchedEffect(openItemId, openAlerts, openTaskDay) {
        when {
            openItemId != null -> { nav.openItem(openItemId); onOpened() }
            openTaskDay != null -> { nav.openPlanner(openTaskDay); onOpened() }
            openAlerts -> { nav.openTab(Tab.ALERTS); onOpened() }
        }
    }

    Scaffold(
        bottomBar = {
            if (onTab) NavigationBar {
                Tab.entries.forEach { tab ->
                    val selected = route == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { nav.openTab(tab) },
                        icon = {
                            if (tab == Tab.ALERTS && alertCount > 0) {
                                BadgedBox(badge = { Badge { Text(if (alertCount > 99) "99+" else alertCount.toString()) } }) { Icon(tab.icon, null) }
                            } else {
                                Icon(tab.icon, null)
                            }
                        },
                        label = { Text(tab.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1) },
                        // Strong pill + bold label so the open tab is obvious in light, dark and pure black.
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        ),
                    )
                }
            }
        },
    ) { padding ->
        // Each screen has its own Scaffold + top bar; only the bottom bar inset is applied here.
        NavHost(nav, startDestination = Tab.HOME.route, modifier = Modifier.padding(bottom = padding.calculateBottomPadding())) {
            composable(Tab.HOME.route) {
                HomeScreen(
                    onOpenItem = nav::openItem,
                    onAddItem = { nav.editItem() },
                    onAddNote = { nav.openNote() },
                    onAddTask = { nav.openPlanner(add = true) },
                    onSeeAlerts = { nav.openTab(Tab.ALERTS) },
                    onOpenTasks = { nav.openTab(Tab.TASKS) },
                    onOpenSettings = { nav.navigate("settings") },
                )
            }
            composable(Tab.ITEMS.route) {
                ItemListScreen(onOpenItem = nav::openItem, onAddItem = { nav.editItem() }, onOpenNote = nav::openNote)
            }
            composable(Tab.NOTES.route) { NotesScreen(onOpenNote = nav::openNote, onAddNote = { nav.openNote() }) }
            composable(Tab.ALERTS.route) { AlertsScreen(onOpenItem = nav::openItem) }
            composable(Tab.TASKS.route) { PlannerScreen(initialDay = null, onBack = null) }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
            // A specific day (from a reminder), or "Add task" from Home.
            composable(
                "planner?day={day}&add={add}",
                arguments = listOf(
                    navArgument("day") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("add") { type = NavType.BoolType; defaultValue = false },
                ),
            ) {
                val day = it.arguments!!.getLong("day").takeIf { d -> d >= 0 }
                PlannerScreen(initialDay = day, onBack = { nav.popBackStack() }, startAdding = it.arguments!!.getBoolean("add"))
            }
            composable("note/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                NoteEditScreen(noteId = it.arguments!!.getLong("id"), onDone = { nav.popBackStack() })
            }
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
