package com.sitediary.app

import android.app.Activity
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.sync.SyncClient
import com.sitediary.app.sync.SyncScheduler
import com.sitediary.app.ui.components.IconBadge
import com.sitediary.app.ui.screens.HomeScreen
import com.sitediary.app.ui.screens.IntelligentSearchScreen
import com.sitediary.app.ui.screens.JournalScreen
import com.sitediary.app.ui.screens.ReportsScreen
import com.sitediary.app.ui.screens.SettingsScreen
import com.sitediary.app.ui.theme.SiteDiaryTheme
import kotlinx.coroutines.launch

private data class NavDestination(
    val label: String,
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val database = SiteDatabase(this)
        val appPrefs = getSharedPreferences("site_diary_preferences", MODE_PRIVATE)
        com.sitediary.app.data.DemoDataSeeder.seedIfEmpty(this, database, appPrefs)
        SyncClient(this, database).initialize()
        SyncScheduler.schedule(this)
        setContent { SiteDiaryApp(database, appPrefs) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SiteDiaryApp(db: SiteDatabase, preferences: SharedPreferences) {
    var selected by remember { mutableStateOf("Home") }
    var themeMode by remember {
        mutableStateOf(
            preferences.getString(
                "theme_mode",
                if (preferences.getBoolean("dark_theme", false)) "dark" else "system"
            ) ?: "system"
        )
    }
    var highVisibility by remember { mutableStateOf(preferences.getBoolean("high_visibility", false)) }
    val darkTheme = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    var projects by remember { mutableStateOf(db.projects()) }
    var activeProjectId by remember {
        mutableStateOf(preferences.getString("active_project_id", null) ?: projects.firstOrNull()?.id.orEmpty())
    }
    var projectMenu by remember { mutableStateOf(false) }
    var editingJournalId by remember { mutableStateOf<String?>(null) }
    val activeProject = projects.firstOrNull { it.id == activeProjectId } ?: projects.firstOrNull()
    val snackbarHostState = remember { SnackbarHostState() }
    val appScope = rememberCoroutineScope()

    BackHandler(enabled = selected != "Home") {
        selected = "Home"
        editingJournalId = null
    }
    LaunchedEffect(projects) {
        if (projects.isNotEmpty() && projects.none { it.id == activeProjectId }) {
            activeProjectId = projects.first().id
            preferences.edit().putString("active_project_id", activeProjectId).apply()
        }
    }
    fun refreshProjects() { projects = db.projects() }
    fun selectProject(id: String) {
        activeProjectId = id
        preferences.edit().putString("active_project_id", id).apply()
    }

    val rootView = LocalView.current
    val hostWindow = (rootView.context as? Activity)?.window
    SiteDiaryTheme(darkTheme = darkTheme, highVisibility = highVisibility) {
        SideEffect {
            hostWindow?.let { window ->
                WindowCompat.getInsetsController(window, rootView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
        val destinations = remember {
            listOf(
                NavDestination("Home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
                NavDestination("Diary", "Journal", Icons.Filled.EditNote, Icons.Outlined.EditNote),
                NavDestination("Resources", "Resources", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
                NavDestination("Reports", "Weekly", Icons.Filled.BarChart, Icons.Outlined.BarChart),
                NavDestination("More", "More", Icons.Filled.MoreHoriz, Icons.Outlined.MoreHoriz)
            )
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isExpandedLayout = maxWidth >= 600.dp
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column(Modifier.fillMaxWidth()) {
                        TopAppBar(
                            navigationIcon = {
                                Box(Modifier.padding(start = 12.dp, end = 4.dp)) {
                                    IconBadge(
                                        icon = Icons.Filled.Construction,
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        size = 38.dp,
                                        iconSize = 20.dp,
                                        contentDescription = null
                                    )
                                }
                            },
                            title = {
                                Box {
                                    TextButton(
                                        onClick = { projectMenu = true },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("project_selector_button")
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            Text(
                                                "Site Diary",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Outlined.Business,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    activeProject?.name ?: "Select project",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    Icons.Outlined.ExpandMore,
                                                    contentDescription = "Switch project",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    DropdownMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }) {
                                        projects.forEach { project ->
                                            DropdownMenuItem(
                                                text = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                leadingIcon = {
                                                    Icon(
                                                        if (project.id == activeProjectId) Icons.Filled.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
                                                        null,
                                                        tint = if (project.id == activeProjectId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                onClick = { selectProject(project.id); projectMenu = false }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Manage projects") },
                                            leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                            onClick = { selected = "More"; projectMenu = false }
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { selected = "Search" },
                                    modifier = Modifier.testTag("topbar_search_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.Search,
                                        contentDescription = "Search journals and resources",
                                        tint = if (selected == "Search") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                },
                bottomBar = {
                    if (!isExpandedLayout) {
                        Column(Modifier.fillMaxWidth()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                tonalElevation = 0.dp,
                                windowInsets = NavigationBarDefaults.windowInsets
                            ) {
                                destinations.forEach { dest ->
                                    val isSelected = selected == dest.route
                                    NavigationBarItem(
                                        selected = isSelected,
                                        onClick = { selected = dest.route; editingJournalId = null },
                                        icon = {
                                            Icon(
                                                if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label, maxLines = 1) },
                                        alwaysShowLabel = true,
                                        modifier = Modifier.testTag("nav_${dest.label.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding)) {
                    if (isExpandedLayout) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                            Spacer(Modifier.height(12.dp))
                            destinations.forEach { dest ->
                                val isSelected = selected == dest.route
                                NavigationRailItem(
                                    selected = isSelected,
                                    onClick = { selected = dest.route; editingJournalId = null },
                                    icon = {
                                        Icon(
                                            if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    alwaysShowLabel = true,
                                    modifier = Modifier.testTag("rail_${dest.label.lowercase()}")
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box((if (isExpandedLayout) Modifier.widthIn(max = 1200.dp) else Modifier).fillMaxSize()) {
                            Crossfade(
                                targetState = selected,
                                animationSpec = tween(durationMillis = 180),
                                label = "screen_crossfade"
                            ) { screen ->
                                when (screen) {
                                    "Home" -> HomeScreen(
                                        db = db,
                                        projectId = activeProjectId,
                                        projectName = activeProject?.name ?: "Project",
                                        modifier = Modifier,
                                        onJournal = { editingJournalId = null; selected = "Journal" },
                                        onEditJournal = { editingJournalId = it; selected = "Journal" },
                                        onAi = { selected = "Search" }
                                    )
                                    "Journal" -> JournalScreen(
                                        db = db,
                                        projects = projects,
                                        activeProjectId = activeProjectId,
                                        editingJournalId = editingJournalId,
                                        onProjectSelected = { selectProject(it) },
                                        onSaved = { editingJournalId = null; selected = "Home" },
                                        onDeleted = { deletedId ->
                                            editingJournalId = null
                                            refreshProjects()
                                            selected = "Home"
                                            appScope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    "Journal deleted",
                                                    actionLabel = "UNDO",
                                                    withDismissAction = true,
                                                    duration = SnackbarDuration.Long
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    db.restoreDeletedEntry(deletedId)
                                                    refreshProjects()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                    )
                                    "Resources" -> ReportsScreen(
                                        db = db,
                                        projectId = activeProjectId,
                                        modifier = Modifier,
                                        onEditJournal = { editingJournalId = it; selected = "Journal" },
                                        showResources = true
                                    )
                                    "Weekly" -> ReportsScreen(
                                        db = db,
                                        projectId = activeProjectId,
                                        modifier = Modifier,
                                        onEditJournal = { editingJournalId = it; selected = "Journal" },
                                        showResources = false
                                    )
                                    "Search" -> IntelligentSearchScreen(
                                        db = db,
                                        projectId = activeProjectId,
                                        modifier = Modifier,
                                        onEditJournal = { editingJournalId = it; selected = "Journal" }
                                    )
                                    else -> SettingsScreen(
                                        db = db,
                                        preferences = preferences,
                                        projectId = activeProjectId,
                                        modifier = Modifier,
                                        themeMode = themeMode,
                                        onThemeModeChanged = { mode -> themeMode = mode; preferences.edit().putString("theme_mode", mode).apply() },
                                        highVisibility = highVisibility,
                                        onHighVisibilityChanged = { enabled -> highVisibility = enabled; preferences.edit().putBoolean("high_visibility", enabled).apply() },
                                        onProjectsChanged = { refreshProjects() },
                                        onEditJournal = { editingJournalId = it; selected = "Journal" }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
