package com.sitediary.app

import android.app.Activity
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.sync.SyncClient
import com.sitediary.app.sync.SyncScheduler
import com.sitediary.app.ui.screens.HomeScreen
import com.sitediary.app.ui.screens.IntelligentSearchScreen
import com.sitediary.app.ui.screens.JournalScreen
import com.sitediary.app.ui.screens.ReportsScreen
import com.sitediary.app.ui.screens.SettingsScreen
import com.sitediary.app.ui.theme.SiteDiaryTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val database = SiteDatabase(this)
        SyncClient(this, database).initialize()
        SyncScheduler.schedule(this)
        setContent { SiteDiaryApp(database, getSharedPreferences("site_diary_preferences", MODE_PRIVATE)) }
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
    var moreMenu by remember { mutableStateOf(false) }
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
        val destinations = listOf(
            "Home" to Icons.Default.Home,
            "Diary" to Icons.Default.EditNote,
            "Resources" to Icons.Default.Inventory2,
            "Reports" to Icons.Default.BarChart,
            "More" to Icons.Default.MoreHoriz
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isExpandedLayout = maxWidth >= 600.dp
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            Box {
                                IconButton(onClick = { moreMenu = true }) {
                                    Icon(Icons.Default.Menu, contentDescription = "More menu")
                                }
                                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("More & Settings") },
                                        leadingIcon = { Icon(Icons.Default.Settings, null) },
                                        onClick = { selected = "More"; moreMenu = false }
                                    )
                                }
                            }
                        },
                        title = {
                            Column(verticalArrangement = Arrangement.Center) {
                                Text("Site Diary", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Box {
                                    TextButton(
                                        onClick = { projectMenu = true },
                                        contentPadding = PaddingValues(start = 0.dp, end = 8.dp, top = 0.dp, bottom = 0.dp),
                                        modifier = Modifier.heightIn(min = 32.dp).testTag("project_selector_button")
                                    ) {
                                        Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(activeProject?.name ?: "Select project", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                        Icon(Icons.Default.ExpandMore, contentDescription = "Select project")
                                    }
                                    DropdownMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }) {
                                        projects.forEach { project ->
                                            DropdownMenuItem(
                                                text = { Text(project.name, maxLines = 1) },
                                                leadingIcon = {
                                                    Icon(
                                                        if (project.id == activeProjectId) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                                        null
                                                    )
                                                },
                                                onClick = { selectProject(project.id); projectMenu = false }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("Manage projects") },
                                            leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                                            onClick = { selected = "More"; projectMenu = false }
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { selected = "Search" }, modifier = Modifier.testTag("topbar_search_button")) {
                                Icon(Icons.Default.Search, contentDescription = "Search journals and resources")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                },
                bottomBar = {
                    if (!isExpandedLayout) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            windowInsets = NavigationBarDefaults.windowInsets
                        ) {
                            destinations.forEach { (label, icon) ->
                                val destination = when (label) {
                                    "Diary" -> "Journal"
                                    "Reports" -> "Weekly"
                                    else -> label
                                }
                                NavigationBarItem(
                                    selected = selected == destination,
                                    onClick = { selected = destination; editingJournalId = null },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    alwaysShowLabel = true,
                                    modifier = Modifier.testTag("nav_${label.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                Row(Modifier.fillMaxSize().padding(padding)) {
                    if (isExpandedLayout) {
                        NavigationRail {
                            Spacer(Modifier.height(12.dp))
                            destinations.forEach { (label, icon) ->
                                val destination = when (label) {
                                    "Diary" -> "Journal"
                                    "Reports" -> "Weekly"
                                    else -> label
                                }
                                NavigationRailItem(
                                    selected = selected == destination,
                                    onClick = { selected = destination; editingJournalId = null },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    alwaysShowLabel = true,
                                    modifier = Modifier.testTag("rail_${label.lowercase()}")
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box((if (isExpandedLayout) Modifier.widthIn(max = 1200.dp) else Modifier).fillMaxSize()) {
                            when (selected) {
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
