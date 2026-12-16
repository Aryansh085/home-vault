package com.example.homevault.ui

import com.example.homevault.data.VehiclePaper
import com.example.homevault.ui.people.PersonScreen
import com.example.homevault.ui.people.PeopleScreen
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.homevault.ui.theme.LocalDarkTheme
import androidx.compose.ui.unit.dp
import java.time.LocalDate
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

/** Bottom-bar tabs. Each has its own colour; the open tab shows a filled icon, the others an outline. */
private enum class Tab(val route: String, val label: String, val icon: ImageVector, val outline: ImageVector, val color: Color) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, Color(0xFF1E88E5)),
    ITEMS("items", "My things", Icons.Filled.Inventory2, Icons.Outlined.Inventory2, Color(0xFF00897B)),
    NOTES("notes", "My notes", Icons.AutoMirrored.Filled.StickyNote2, Icons.AutoMirrored.Outlined.StickyNote2, Color(0xFFEF6C00)),
    TASKS("tasks", "My tasks", Icons.Filled.Checklist, Icons.Outlined.Checklist, Color(0xFF8E24AA)),
    ALERTS("alerts", "Alerts", Icons.Filled.Notifications, Icons.Outlined.Notifications, Color(0xFFE53935)),
}

fun NavHostController.openItem(id: Long) = navigate("item/$id")
fun NavHostController.editItem(id: Long = 0) = navigate("edit/$id")

/** A vehicle's folder of papers; [add] opens straight to adding that one (its "Add PUC" etc.). */
fun NavHostController.openVehiclePapers(vehicleId: Long, add: VehiclePaper? = null) =
    navigate("vehicle/$vehicleId/papers?add=${add?.name.orEmpty()}")
fun NavHostController.openNote(id: Long = 0) = navigate("note/$id")
fun NavHostController.openPerson(name: String) = navigate("person?name=${Uri.encode(name)}")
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
    // Today's tasks not yet done, for the badge on My tasks.
    val todayTasks by remember { app.repository.tasks.observeDay(LocalDate.now().toEpochDay()) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val tasksLeft = todayTasks.count { !it.done }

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
            val dark = LocalDarkTheme.current
            if (onTab) NavigationBar(tonalElevation = 6.dp) {
                Tab.entries.forEach { tab ->
                    val selected = route == tab.route
                    // A little bounce when a tab is chosen.
                    val scale by animateFloatAsState(
                        if (selected) 1.12f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "tab-${tab.route}",
                    )
                    val count = when (tab) {
                        Tab.ALERTS -> alertCount
                        Tab.TASKS -> tasksLeft
                        else -> 0
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { nav.openTab(tab) },
                        icon = {
                            val icon = @Composable { Icon(if (selected) tab.icon else tab.outline, null, Modifier.scale(scale)) }
                            if (count > 0) {
                                BadgedBox(badge = {
                                    // On the open tab's coloured pill the badge flips to white so it stays visible.
                                    Badge(
                                        containerColor = if (selected) Color.White else tab.color,
                                        contentColor = if (selected) tab.color else Color.White,
                                    ) { Text(if (count > 99) "99+" else count.toString()) }
                                }) { icon() }
                            } else {
                                icon()
                            }
                        },
                        label = { Text(tab.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1) },
                        // Each tab in its own colour: a solid pill and coloured label make the open tab obvious.
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            indicatorColor = tab.color,
                            // Lighter label on dark backgrounds so purple and red stay readable.
                            selectedTextColor = if (dark) lerp(tab.color, Color.White, 0.4f) else tab.color,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    onAddItem = { nav.editItem() },
                    onAddNote = { nav.openNote() },
                    onAddTask = { nav.openPlanner(add = true) },
                    onOpenSettings = { nav.navigate("settings") },
                    onOpenPeople = { nav.navigate("people") },
                )
            }
            composable(Tab.ITEMS.route) {
                ItemListScreen(onOpenItem = nav::openItem, onAddItem = { nav.editItem() }, onOpenNote = nav::openNote, onOpenPerson = nav::openPerson)
            }
            composable(Tab.NOTES.route) { NotesScreen(onOpenNote = nav::openNote, onAddNote = { nav.openNote() }) }
            composable(Tab.ALERTS.route) { AlertsScreen(onOpenItem = nav::openItem) }
            composable(Tab.TASKS.route) { PlannerScreen(initialDay = null, onBack = null) }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
            // Family documents: one folder per person.
            composable("people") { PeopleScreen(onBack = { nav.popBackStack() }, onOpenPerson = nav::openPerson) }
            composable("person?name={name}", arguments = listOf(navArgument("name") { type = NavType.StringType; defaultValue = "" })) {
                PersonScreen(startName = it.arguments?.getString("name").orEmpty(), onBack = { nav.popBackStack() }, onOpenItem = nav::openItem)
            }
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
                ItemDetailScreen(itemId = id, onBack = nav::popBackStack, onEdit = { nav.editItem(id) }, onOpenItem = nav::openItem, onOpenVehiclePapers = { add -> nav.openVehiclePapers(id, add) })
            }
            composable(
                "vehicle/{id}/papers?add={add}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("add") { type = NavType.StringType; defaultValue = "" },
                ),
            ) {
                val id = it.arguments!!.getLong("id")
                val add = VehiclePaper.entries.firstOrNull { k -> k.name == it.arguments?.getString("add") }
                PersonScreen(startName = "", onBack = { nav.popBackStack() }, onOpenItem = nav::openItem, vehicleId = id, startAdding = add)
            }
            composable("edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                val id = it.arguments!!.getLong("id")
                ItemEditScreen(
                    itemId = id,
                    onOpenPeople = { nav.popBackStack(); nav.navigate("people") },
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
