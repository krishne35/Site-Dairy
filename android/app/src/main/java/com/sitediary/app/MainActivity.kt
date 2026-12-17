package com.sitediary.app

import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalConfiguration
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import android.content.SharedPreferences
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.ResourceAggregate
import com.sitediary.app.data.LocalBackupManager
import com.sitediary.app.ui.theme.SiteDiaryTheme
import com.sitediary.app.sync.SyncScheduler
import com.sitediary.app.sync.SyncClient
import com.sitediary.app.sync.SyncCredentialStore
import com.sitediary.app.data.SiteProject
import com.sitediary.app.data.SiteResource
import com.sitediary.app.data.SiteResourceDraft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
    // Theme preference is persistent: system follows Android, light/dark are explicit overrides.
    var themeMode by remember { mutableStateOf(preferences.getString("theme_mode", if (preferences.getBoolean("dark_theme", false)) "dark" else "system") ?: "system") }
    var highVisibility by remember { mutableStateOf(preferences.getBoolean("high_visibility", false)) }
    val darkTheme = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val isExpandedLayout = LocalConfiguration.current.screenWidthDp >= 600
    var projects by remember { mutableStateOf(db.projects()) }
    var activeProjectId by remember { mutableStateOf(preferences.getString("active_project_id", null) ?: projects.firstOrNull()?.id.orEmpty()) }
    var projectMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var editingJournalId by remember { mutableStateOf<String?>(null) }
    val activeProject = projects.firstOrNull { it.id == activeProjectId } ?: projects.firstOrNull()
    val snackbarHostState = remember { SnackbarHostState() }
    val appScope = rememberCoroutineScope()
    BackHandler(enabled = selected != "Home") { selected = "Home"; editingJournalId = null }
    LaunchedEffect(projects) { if (projects.isNotEmpty() && projects.none { it.id == activeProjectId }) { activeProjectId = projects.first().id; preferences.edit().putString("active_project_id", activeProjectId).apply() } }
    fun refreshProjects() { projects = db.projects() }
    fun selectProject(id: String) { activeProjectId = id; preferences.edit().putString("active_project_id", id).apply() }
    val rootView = LocalView.current
    val hostWindow = (rootView.context as? Activity)?.window
    SiteDiaryTheme(darkTheme = darkTheme, highVisibility = highVisibility) {
        val colors = MaterialTheme.colorScheme
        SideEffect {
            hostWindow?.let { window ->
                window.statusBarColor = colors.surface.toArgb()
                window.navigationBarColor = colors.surface.toArgb()
                WindowCompat.getInsetsController(window, rootView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        Box {
                            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Default.Menu, contentDescription = "More menu") }
                            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                DropdownMenuItem(text = { Text("More & Settings") }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { selected = "More"; moreMenu = false })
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
                                    modifier = Modifier.heightIn(min = 32.dp)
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
                                            leadingIcon = { Icon(if (project.id == activeProjectId) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked, null) },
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
                        IconButton(onClick = { selected = "Search" }) {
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
                        listOf(
                            "Home" to Icons.Default.Home,
                            "Diary" to Icons.Default.EditNote,
                            "Resources" to Icons.Default.Inventory2,
                            "Reports" to Icons.Default.BarChart,
                            "More" to Icons.Default.MoreHoriz
                        ).forEach { (label, icon) ->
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
                                alwaysShowLabel = true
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
                        listOf(
                            "Home" to Icons.Default.Home,
                            "Diary" to Icons.Default.EditNote,
                            "Resources" to Icons.Default.Inventory2,
                            "Reports" to Icons.Default.BarChart,
                            "More" to Icons.Default.MoreHoriz
                        ).forEach { (label, icon) ->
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
                                alwaysShowLabel = true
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
                            "Home" -> HomeScreen(db, activeProjectId, activeProject?.name ?: "Project", Modifier, onJournal = { editingJournalId = null; selected = "Journal" }, onEditJournal = { editingJournalId = it; selected = "Journal" }, onAi = { selected = "Search" })
                            "Journal" -> JournalScreen(db, projects, activeProjectId, editingJournalId, onProjectSelected = { selectProject(it) }, onSaved = { editingJournalId = null; selected = "Home" }, onDeleted = { deletedId -> editingJournalId = null; refreshProjects(); selected = "Home"; appScope.launch { val result = snackbarHostState.showSnackbar("Journal deleted", actionLabel = "UNDO", withDismissAction = true, duration = SnackbarDuration.Long); if (result == SnackbarResult.ActionPerformed) { db.restoreDeletedEntry(deletedId); refreshProjects() } } }, modifier = Modifier)
                            "Resources" -> ReportsScreen(db, activeProjectId, Modifier, onEditJournal = { editingJournalId = it; selected = "Journal" }, showResources = true)
                            "Weekly" -> ReportsScreen(db, activeProjectId, Modifier, onEditJournal = { editingJournalId = it; selected = "Journal" }, showResources = false)
                            "Search" -> IntelligentSearchScreen(db, activeProjectId, Modifier, onEditJournal = { editingJournalId = it; selected = "Journal" })
                            else -> SettingsScreen(
                                db, preferences, activeProjectId, Modifier,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    db: SiteDatabase,
    projectId: String,
    projectName: String,
    modifier: Modifier,
    onJournal: () -> Unit,
    onEditJournal: (String) -> Unit,
    onAi: () -> Unit
) {
    var selectedDate by remember(projectId) { mutableStateOf(java.util.Calendar.getInstance()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedResource by remember { mutableStateOf<String?>(null) }
    val matchingJournals = selectedResource?.let { db.journalsForResource(projectId, it) }.orEmpty()
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedDate.time)
    val prettyDate = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(selectedDate.time)
    val dayTotals = db.totalsForDate(projectId, date)
    val journals = db.journalsForDate(projectId, date)
    val purchaseTotal = db.purchaseTotalForDate(projectId, date)
    val isToday = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) == date
    val resourceLineCount = journals.sumOf { it.resourceCount }
    val money = java.text.NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 0
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Project context remains visible, while the global app bar owns project switching.
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Daily overview", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.LocationOn, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                Text(projectName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }

        // Date navigation is intentionally a large, easy-to-hit control.
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedDate = (selectedDate.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, -1) } }) {
                    Icon(Icons.Default.ChevronLeft, "Previous day")
                }
                TextButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp)) {
                    Icon(Icons.Default.CalendarMonth, null)
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (isToday) "Today" else SimpleDateFormat("EEEE", Locale.getDefault()).format(selectedDate.time), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(selectedDate.time), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                IconButton(onClick = { selectedDate = (selectedDate.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, 1) } }) {
                    Icon(Icons.Default.ChevronRight, "Next day")
                }
            }
            if (!isToday) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { selectedDate = java.util.Calendar.getInstance() }) {
                        Icon(Icons.Default.Today, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Back to today")
                    }
                }
            }
        }

        // Main metric: actual recorded purchase amount, not quantity totals.
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("TOTAL RECORDED EXPENSE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(money.format(purchaseTotal), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(if (isToday) "Recorded today" else "Recorded on ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(selectedDate.time)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardMetric("Journals", journals.size.toString(), Icons.Default.EditNote, Modifier.weight(1f))
            DashboardMetric("Resource lines", resourceLineCount.toString(), Icons.Default.Inventory2, Modifier.weight(1f))
            DashboardMetric("Resource types", dayTotals.size.toString(), Icons.Default.Category, Modifier.weight(1f))
        }

        // Primary task is always visually dominant and reachable after the overview.
        Button(onClick = onJournal, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("New journal", style = MaterialTheme.typography.titleMedium)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Journal entries", style = MaterialTheme.typography.titleLarge)
                Text(prettyDate, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onAi) {
                Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Search")
            }
        }
        if (journals.isEmpty()) {
            EmptyState("No journals for this date", "Choose another date or create the first site record.")
        } else {
            journals.forEach { entry ->
                Card(onClick = { onEditJournal(entry.id) }, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    ListItem(
                        headlineContent = { Text(entry.description.ifBlank { "Daily site journal" }, maxLines = 2, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text("${entry.resourceCount} resource line(s) · Open journal") },
                        leadingContent = { Icon(Icons.Default.Description, null, tint = MaterialTheme.colorScheme.primary) },
                        trailingContent = { Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
        }

        if (dayTotals.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Resource totals", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("${dayTotals.size} types", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            dayTotals.forEach { (name, total) ->
                Card(onClick = { selectedResource = name.substringBefore(" · ").trim() }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    ListItem(
                        headlineContent = { Text(name, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("Tap to view source journals") },
                        leadingContent = { Icon(Icons.Default.Inventory2, null, tint = MaterialTheme.colorScheme.secondary) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${formatQuantity(total)}", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ChevronRight, null)
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (selectedResource != null) {
        AlertDialog(
            onDismissRequest = { selectedResource = null },
            title = { Text("Journals · $selectedResource") },
            text = {
                if (matchingJournals.isEmpty()) Text("No journals found for this resource.")
                else LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matchingJournals, key = { it.id }) { entry ->
                        Card(onClick = { selectedResource = null; onEditJournal(entry.id) }) {
                            ListItem(
                                headlineContent = { Text(entry.description.ifBlank { "Daily site journal" }, maxLines = 2) },
                                supportingContent = { Text("${entry.date} · ${entry.resourceCount} resource line(s)") },
                                trailingContent = { Icon(Icons.Default.ChevronRight, null) }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedResource = null }) { Text("Close") } }
        )
    }
    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDate.timeInMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis -> selectedDate = java.util.Calendar.getInstance().apply { timeInMillis = millis } }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun DashboardMetric(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

private fun formatQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.getDefault(), "%.2f", value).trimEnd('0').trimEnd('.')

@Composable
private fun MetricCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.secondary)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Safely evaluates basic arithmetic typed into an amount field. */
private fun evaluateBasicMath(expression: String): Double? {
    if (expression.isBlank()) return null
    return runCatching {
        class Parser(private val input: String) {
            private var index = 0
            private fun spaces() { while (index < input.length && input[index].isWhitespace()) index++ }
            private fun consume(c: Char): Boolean {
                spaces()
                if (index < input.length && input[index] == c) { index++; return true }
                return false
            }
            fun parse(): Double {
                val result = sum()
                spaces()
                require(index == input.length) { "Unexpected character" }
                require(result.isFinite()) { "Invalid result" }
                return result
            }
            private fun sum(): Double {
                var value = product()
                while (true) {
                    value = when {
                        consume('+') -> value + product()
                        consume('-') -> value - product()
                        else -> return value
                    }
                }
            }
            private fun product(): Double {
                var value = atom()
                while (true) {
                    value = when {
                        consume('*') || consume('×') -> value * atom()
                        consume('/') || consume('÷') -> {
                            val divisor = atom()
                            require(divisor != 0.0) { "Division by zero" }
                            value / divisor
                        }
                        else -> return value
                    }
                }
            }
            private fun atom(): Double {
                spaces()
                if (consume('+')) return atom()
                if (consume('-')) return -atom()
                if (consume('(')) {
                    val value = sum()
                    require(consume(')')) { "Missing closing parenthesis" }
                    return value
                }
                spaces()
                val start = index
                var dotSeen = false
                while (index < input.length) {
                    val c = input[index]
                    if (c.isDigit()) index++
                    else if (c == '.' && !dotSeen) { dotSeen = true; index++ }
                    else break
                }
                require(index > start && input.substring(start, index) != ".") { "Number expected" }
                return input.substring(start, index).toDouble()
            }
        }
        Parser(expression).parse()
    }.getOrNull()
}

private data class DraftResource(
    val category: String,
    val resource: String,
    val quantity: String,
    val unit: String,
    val supplier: String,
    val amount: String,
    val receiptUri: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalScreen(
    db: SiteDatabase,
    projects: List<SiteProject>,
    activeProjectId: String,
    editingJournalId: String?,
    onProjectSelected: (String) -> Unit,
    onSaved: () -> Unit,
    onDeleted: (String) -> Unit,
    modifier: Modifier
) {
    var showDeleteJournalConfirm by remember(editingJournalId) { mutableStateOf(false) }
    var showExitConfirm by remember(editingJournalId) { mutableStateOf(false) }
    var journalProjectId by remember(activeProjectId, editingJournalId) { mutableStateOf(db.journal(editingJournalId ?: "")?.projectId ?: activeProjectId) }
    var showProjectPicker by remember { mutableStateOf(false) }
    var showJournalDatePicker by remember { mutableStateOf(false) }
    var showCopyResourcesConfirm by remember { mutableStateOf(false) }
    var showIncompleteResourceConfirm by remember { mutableStateOf(false) }
    var date by remember(editingJournalId) { mutableStateOf(db.journal(editingJournalId ?: "")?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var notes by remember(editingJournalId) { mutableStateOf(db.journal(editingJournalId ?: "")?.description ?: "") }
    var category by remember { mutableStateOf("") }
    var resource by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var resourceReceiptUri by remember { mutableStateOf<String?>(null) }
    var categoryQuery by remember { mutableStateOf("") }
    var resourceQuery by remember { mutableStateOf("") }
    var supplierQuery by remember { mutableStateOf("") }
    var drafts by remember(editingJournalId) { mutableStateOf(db.resourcesForEntry(editingJournalId ?: "").map { DraftResource(it.category,it.name,it.quantity.toString(),it.unit,it.supplier,it.amount?.toString() ?: "",it.receiptUri) }) }
    var expandedDraft by remember { mutableIntStateOf(-1) }
    var status by remember { mutableStateOf("") }
    var removedResourceUndo by remember { mutableStateOf<Pair<Int, DraftResource>?>(null) }
    val context = LocalContext.current
    var attachments by remember(editingJournalId) { mutableStateOf(db.attachmentsForEntry(editingJournalId ?: "").map { JournalAttachmentDraft(it.id,it.displayName,it.mimeType,it.uri) }) }
    var removedAttachmentIds by remember(editingJournalId) { mutableStateOf(emptySet<String>()) }
    var previewAttachment by remember { mutableStateOf<JournalAttachmentDraft?>(null) }
    val draftPrefs = remember(context) { context.getSharedPreferences("site_diary_journal_drafts", Context.MODE_PRIVATE) }
    val draftKey = remember(journalProjectId, editingJournalId) { if (editingJournalId == null) "new:$journalProjectId" else "edit:$editingJournalId" }
    var showDraftRecovery by remember(draftKey) { mutableStateOf(draftPrefs.contains(draftKey)) }
    var replacingAttachment by remember { mutableStateOf<JournalAttachmentDraft?>(null) }
    val replaceAttachmentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val old = replacingAttachment
        replacingAttachment = null
        if (uri != null && old != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            old.id?.let { removedAttachmentIds = removedAttachmentIds + it }
            val replacement = JournalAttachmentDraft(null, queryDisplayName(context, uri) ?: old.name,
                context.contentResolver.getType(uri) ?: old.mime, uri.toString())
            val index = attachments.indexOf(old)
            attachments = attachments.toMutableList().also { if (index >= 0) it[index] = replacement }
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = queryDisplayName(context, uri) ?: "Photo attachment"
            val mime = context.contentResolver.getType(uri) ?: "image/*"
            attachments = attachments + JournalAttachmentDraft(null,name,mime,uri.toString())
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            attachments = attachments + JournalAttachmentDraft(null,queryDisplayName(context,it) ?: "Document.pdf",context.contentResolver.getType(it) ?: "application/pdf",it.toString())
        }
    }
    var pendingJournalPhoto by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingJournalPhoto
        pendingJournalPhoto = null
        if (success && file != null && file.exists() && file.length() > 0L) {
            attachments = attachments + JournalAttachmentDraft(null, file.name, "image/jpeg", file.absolutePath)
        } else file?.delete()
    }
    fun launchFullResolutionJournalCamera() {
        val file = File(context.filesDir, "journal_${System.currentTimeMillis()}.jpg")
        pendingJournalPhoto = file
        val output = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraLauncher.launch(output)
    }
    val resourceGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { runCatching { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }; resourceReceiptUri = it.toString() }
    }
    val resourcePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { runCatching { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }; resourceReceiptUri = it.toString() }
    }
    var pendingResourcePhoto by remember { mutableStateOf<File?>(null) }
    val resourceCameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingResourcePhoto
        pendingResourcePhoto = null
        if (success && file != null && file.exists() && file.length() > 0L) resourceReceiptUri = file.absolutePath
        else file?.delete()
    }
    fun launchFullResolutionResourceCamera() {
        val file = File(context.filesDir, "resource_${System.currentTimeMillis()}.jpg")
        pendingResourcePhoto = file
        val output = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        resourceCameraLauncher.launch(output)
    }

    val selectedProject = projects.firstOrNull { it.id == journalProjectId }
    val previousResourceJournal = remember(journalProjectId, date) {
        runCatching {
            val selectedDate = java.time.LocalDate.parse(date)
            val from = selectedDate.minusDays(30).toString()
            val to = selectedDate.minusDays(1).toString()
            db.journalsForDateRange(journalProjectId, from, to).lastOrNull { it.resourceCount > 0 }
        }.getOrNull()
    }
    val categoryMatches = db.categories(journalProjectId, categoryQuery)
    val resourceMatches = db.resourceCatalog(journalProjectId, resourceQuery)
    val supplierMatches = db.supplierSuggestions(supplierQuery)

    fun resetResourceForm() {
        category = ""; resource = ""; quantity = "1"; unit = ""; supplier = ""; amount = ""; resourceReceiptUri = null
        categoryQuery = ""; resourceQuery = ""; supplierQuery = ""
    }
    fun loadDraft(index: Int) {
        val item = drafts[index]
        category = item.category; resource = item.resource; quantity = item.quantity; unit = item.unit
        supplier = item.supplier; amount = item.amount; resourceReceiptUri = item.receiptUri
        categoryQuery = item.category; resourceQuery = item.resource; supplierQuery = item.supplier
        expandedDraft = index
    }
    fun currentDraft() = DraftResource(category.trim(), resource.trim(), quantity.trim(), unit.trim(),
        supplier.trim(), amount.trim(), resourceReceiptUri)

    fun saveJournal(): Boolean {
        val validDate = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(date) }.getOrNull()
        if (selectedProject == null) { status = "Choose a project first."; return false }
        if (validDate == null) { status = "Enter a valid date in yyyy-MM-dd format."; return false }
        if (expandedDraft >= 0) { status = "Update or cancel the resource currently being edited."; return false }
        if (drafts.any { it.quantity.toDoubleOrNull() == null || it.quantity.toDouble() < 0 }) { status = "Enter valid quantities. Decimal values are supported."; return false }
        val entryId = editingJournalId ?: db.saveEntry(journalProjectId, date, notes.ifBlank { "Daily site journal" })
        if (editingJournalId != null) db.updateEntry(entryId, journalProjectId, date, notes.ifBlank { "Daily site journal" })
        drafts.forEach { item -> db.ensureCategory(journalProjectId, item.category); db.ensureResource(journalProjectId, item.resource, item.unit) }
        db.replaceResources(entryId, drafts.map { SiteResourceDraft(it.category,it.resource,it.quantity.toDouble(),it.unit,it.supplier,it.amount.takeIf { value -> value.isNotBlank() }?.let(::evaluateBasicMath),it.receiptUri) })
        removedAttachmentIds.forEach { db.deleteAttachment(it) }
        attachments.filter { it.id == null }.forEach { db.addAttachment(entryId,it.name,it.mime,it.uri) }
        status = "Journal saved under ${selectedProject.name} with ${drafts.size} resource record(s)."
        draftPrefs.edit().remove(draftKey).apply()
        onSaved()
        return true
    }

    fun requestSaveJournal() {
        val hasUnfinishedResource = expandedDraft < 0 &&
            (category.isNotBlank() || resource.isNotBlank() || unit.isNotBlank() || supplier.isNotBlank() || amount.isNotBlank() || resourceReceiptUri != null)
        if (hasUnfinishedResource) showIncompleteResourceConfirm = true else saveJournal()
    }

    LaunchedEffect(date, notes, drafts, attachments, removedAttachmentIds, draftKey, category, resource, quantity, unit, supplier, amount, resourceReceiptUri, expandedDraft, showDraftRecovery) {
        delay(450)
        if (showDraftRecovery) return@LaunchedEffect
        val root = JSONObject().put("date", date).put("notes", notes).put("category",category).put("resource",resource).put("quantity",quantity).put("unit",unit).put("supplier",supplier).put("amount",amount).put("resourceReceiptUri",resourceReceiptUri ?: "").put("expandedDraft",expandedDraft)
        val resourceArray = JSONArray()
        drafts.forEach { item -> resourceArray.put(JSONObject().put("category",item.category).put("resource",item.resource).put("quantity",item.quantity).put("unit",item.unit).put("supplier",item.supplier).put("amount",item.amount).put("receiptUri",item.receiptUri ?: "")) }
        val attachmentArray = JSONArray()
        attachments.forEach { item -> attachmentArray.put(JSONObject().put("id",item.id ?: "").put("name",item.name).put("mime",item.mime).put("uri",item.uri)) }
        root.put("resources",resourceArray).put("attachments",attachmentArray).put("removed",JSONArray(removedAttachmentIds.toList()))
        draftPrefs.edit().putString(draftKey,root.toString()).apply()
    }

    if (showDraftRecovery) {
        AlertDialog(onDismissRequest = { showDraftRecovery = false }, title = { Text("Recover unfinished journal?") },
            text = { Text("An automatically saved draft is available. Restore it or discard the saved draft and continue with the current journal data.") },
            confirmButton = { TextButton(onClick = {
                val raw = draftPrefs.getString(draftKey,null)
                runCatching {
                    val root = JSONObject(raw ?: "{}")
                    date = root.optString("date",date); notes = root.optString("notes",notes)
                    category = root.optString("category",category); resource = root.optString("resource",resource); quantity = root.optString("quantity",quantity); unit = root.optString("unit",unit); supplier = root.optString("supplier",supplier); amount = root.optString("amount",amount); resourceReceiptUri = root.optString("resourceReceiptUri").takeIf { it.isNotBlank() }; expandedDraft = root.optInt("expandedDraft",-1)
                    categoryQuery = category; resourceQuery = resource; supplierQuery = supplier
                    val rs = root.optJSONArray("resources") ?: JSONArray()
                    drafts = (0 until rs.length()).map { i -> val o=rs.getJSONObject(i); DraftResource(o.optString("category"),o.optString("resource"),o.optString("quantity","1"),o.optString("unit"),o.optString("supplier"),o.optString("amount"),o.optString("receiptUri").takeIf { it.isNotBlank() }) }
                    val ats = root.optJSONArray("attachments") ?: JSONArray()
                    attachments = (0 until ats.length()).map { i -> val o=ats.getJSONObject(i); JournalAttachmentDraft(o.optString("id").takeIf { it.isNotBlank() },o.optString("name"),o.optString("mime"),o.optString("uri")) }
                    val removed = root.optJSONArray("removed") ?: JSONArray()
                    removedAttachmentIds = (0 until removed.length()).map { removed.getString(it) }.toSet()
                }
                showDraftRecovery = false
            }) { Text("Restore draft") } }, dismissButton = { TextButton(onClick = { draftPrefs.edit().remove(draftKey).apply(); showDraftRecovery = false }) { Text("Discard draft") } })
    }

    BackHandler { showExitConfirm = true }

    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (editingJournalId == null) "Daily Journal" else "Edit Journal", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (editingJournalId != null) {
                IconButton(onClick = {
                    val copyId = db.duplicateEntry(editingJournalId)
                    status = "Journal duplicated. Open the copy from the journal list to edit it."
                    onSaved()
                }) { Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate journal") }
            }
        }
        Card(
            onClick = { showJournalDatePicker = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            ListItem(
                headlineContent = { Text(runCatching { SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!) }.getOrDefault("Choose journal date"), fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("Journal date · Tap to choose from calendar") },
                leadingContent = { Icon(Icons.Default.CalendarMonth, "Choose journal date", tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { Icon(Icons.Default.CalendarToday, "Change date") },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
        Card(onClick = { showProjectPicker = true }, shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            ListItem(
                headlineContent = { Text(selectedProject?.name ?: "Choose project", fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("Project for this journal · Tap to change") },
                leadingContent = { Icon(Icons.Default.Business, null) },
                trailingContent = { Icon(Icons.Default.ExpandMore, "Choose project") }
            )
        }
        OutlinedTextField(notes, { notes = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Notes / daily activities") }, minLines = 3)

        Text("Site attachments", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text("General site photos, progress images or PDF documents. These are separate from resource receipts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { launchFullResolutionJournalCamera() }) { Icon(Icons.Default.PhotoCamera, "Take full-resolution site photo") }
            IconButton(onClick = { galleryLauncher.launch(arrayOf("image/*")) }) { Icon(Icons.Default.PhotoLibrary, "Choose site photos") }
            IconButton(onClick = { pdfLauncher.launch(arrayOf("application/pdf")) }) { Icon(Icons.Default.PictureAsPdf, "Attach PDF") }
            if (attachments.isNotEmpty()) Text("${attachments.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        attachments.forEach { attachment ->
            Card {
                ListItem(
                    headlineContent = { Icon(if (attachment.mime == "application/pdf") Icons.Default.PictureAsPdf else Icons.Default.Image, null) },
                    supportingContent = {},
                    leadingContent = { Icon(if (attachment.mime == "application/pdf") Icons.Default.PictureAsPdf else Icons.Default.Image, null) },
                    trailingContent = { Row {
                        IconButton(onClick = {
                            previewAttachment = attachment
                        }) { Icon(Icons.Default.Visibility, "View attachment") }
                        IconButton(onClick = { replacingAttachment = attachment; replaceAttachmentLauncher.launch(arrayOf("image/*", "application/pdf")) }) {
                            Icon(Icons.Default.SwapHoriz, "Replace attachment")
                        }
                        IconButton(onClick = {
                            attachment.id?.let { removedAttachmentIds = removedAttachmentIds + it }
                            attachments = attachments.filterNot { it == attachment }
                        }) { Icon(Icons.Default.DeleteOutline,"Remove attachment") }
                    } }
                )
            }
        }

        removedResourceUndo?.let { (oldIndex, oldItem) ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Resource removed", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { drafts = drafts.toMutableList().also { it.add(oldIndex.coerceIn(0, it.size), oldItem) }; removedResourceUndo = null }) { Text("Undo") }
                    IconButton(onClick = { removedResourceUndo = null }) { Icon(Icons.Default.Close, "Dismiss undo") }
                }
            }
        }

        // Resource entries: completed records stay compact; one composer is shown at a time.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Resources", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Completed entries collapse automatically. Tap one to edit it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text("${drafts.size} added", modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                if (previousResourceJournal != null && drafts.isEmpty() && editingJournalId == null) {
                    TextButton(onClick = { showCopyResourcesConfirm = true }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy previous", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        drafts.forEachIndexed { index, item ->
            val isExpanded = expandedDraft == index
            Card(
                modifier = Modifier.fillMaxWidth().clickable { if (!isExpanded) loadDraft(index) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isExpanded) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                            Text("${index + 1}", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.resource.ifBlank { "Unnamed resource" }, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold)
                            Text(item.category, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (item.amount.isNotBlank()) {
                            Text("₹${item.amount}", style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { if (isExpanded) { expandedDraft = -1; resetResourceForm() } else loadDraft(index) }) {
                            Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.Edit,
                                contentDescription = if (isExpanded) "Close editor" else "Edit resource")
                        }
                        IconButton(onClick = {
                            drafts = drafts.toMutableList().also { it.add(index + 1, item.copy()) }
                            status = "Resource duplicated. Edit the new copy as needed."
                        }) { Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate resource") }
                        IconButton(onClick = {
                            removedResourceUndo = index to item
                            drafts = drafts.toMutableList().also { it.removeAt(index) }
                            if (expandedDraft == index) { expandedDraft = -1; resetResourceForm() }
                            else if (expandedDraft > index) expandedDraft--
                        }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Remove resource", tint = MaterialTheme.colorScheme.error) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp))
                        Text("${item.quantity} ${item.unit}", style = MaterialTheme.typography.bodyMedium)
                        Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(item.supplier.ifBlank { "No supplier" }, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        if (!item.receiptUri.isNullOrBlank()) {
                            IconButton(onClick = { previewAttachment = JournalAttachmentDraft(null, item.receiptUri.substringAfterLast('/').ifBlank { "Resource attachment" },
                                if (item.receiptUri.endsWith(".pdf", true)) "application/pdf" else "image/*", item.receiptUri) }) {
                                Icon(Icons.Default.AttachFile, contentDescription = "Open resource attachment")
                            }
                        }
                    }
                    if (isExpanded) {
                        Text("Edit this entry", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (isExpanded) {
        Card(
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (expandedDraft >= 0) Icons.Default.Edit else Icons.Default.AddCircle,
                        contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (expandedDraft >= 0) "Edit resource" else "Add a resource",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (expandedDraft >= 0) "Update the selected entry" else "Enter the next material or site resource",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (expandedDraft >= 0) TextButton(onClick = { expandedDraft = -1; resetResourceForm() }) { Text("Cancel") }
                }

                OutlinedTextField(
                    value = categoryQuery,
                    onValueChange = { categoryQuery = it; category = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Category") },
                    supportingText = { Text("Choose a suggestion or enter a new category") },
                    leadingIcon = { Icon(Icons.Default.Category, null) }, singleLine = true
                )
                categoryMatches.filter { it.contains(categoryQuery, true) && categoryQuery.isNotBlank() }.take(5).forEach { name ->
                    SuggestionRow(name, "Existing category") {
                        category = name; categoryQuery = name; resource = ""; resourceQuery = ""; unit = ""
                    }
                }

                OutlinedTextField(
                    value = resourceQuery,
                    onValueChange = { resourceQuery = it; resource = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Resource name") },
                    leadingIcon = { Icon(Icons.Default.Inventory2, null) }, singleLine = true,
                    enabled = categoryQuery.isNotBlank()
                )
                resourceMatches.filter { it.first.contains(resourceQuery, true) && resourceQuery.isNotBlank() }.take(5).forEach { (name, suggestedUnit) ->
                    SuggestionRow(name, if (suggestedUnit.isBlank()) "Previously used resource" else "Previously used · Unit: $suggestedUnit") {
                        resource = name; resourceQuery = name
                        unit = suggestedUnit // Restore the project's previously used unit.
                    }
                }
                if (resourceQuery.isNotBlank() && resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }) {
                    Text("New resource: ${resourceQuery.trim()}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity, onValueChange = { quantity = it }, modifier = Modifier.weight(1f),
                        label = { Text("Quantity") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, modifier = Modifier.weight(1f),
                        label = { Text("Unit") }, singleLine = true)
                }
                val standardUnits = listOf("Nos", "Pieces", "Bags", "kg", "Tonnes", "Litres", "m³", "ft³", "CFT", "m", "Running ft", "sq ft", "m²", "Hours", "Days", "Loads", "Rolls")
                val isNewResource = resourceQuery.isBlank() || resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }
                if (isNewResource) {
                    val unitSuggestions = standardUnits.filter { it.contains(unit, ignoreCase = true) }.take(6)
                    if (unitSuggestions.isNotEmpty()) FlowRowCompat(unitSuggestions, unit, onSelect = { unit = it })
                }

                OutlinedTextField(
                    value = supplierQuery,
                    onValueChange = { supplierQuery = it; supplier = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Supplier (optional)") },
                    leadingIcon = { Icon(Icons.Default.Store, null) }, singleLine = true
                )
                supplierMatches.filter { it.contains(supplierQuery, true) && supplierQuery.isNotBlank() }.take(5).forEach { name ->
                    SuggestionRow(name, "Previous supplier") { supplier = name; supplierQuery = name }
                }
                OutlinedTextField(amount, { amount = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Purchase amount (₹) · Optional") }, singleLine = true,
                    supportingText = {
                        val calculated = amount.takeIf { it.isNotBlank() }?.let(::evaluateBasicMath)
                        Text(when {
                            amount.isBlank() -> "Enter an amount or expression, e.g. 2*2, 2+2, 2-2 or 2/2"
                            calculated == null -> "Check the expression. Use +, −, ×, ÷ and parentheses."
                            else -> "Calculated amount: ₹${String.format(Locale.getDefault(), "%,.2f", calculated)}"
                        })
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { launchFullResolutionResourceCamera() }) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = "Take photo")
                    }
                    IconButton(onClick = { resourceGalleryLauncher.launch(arrayOf("image/*")) }) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Choose photos")
                    }
                    IconButton(onClick = { resourcePdfLauncher.launch(arrayOf("application/pdf")) }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Attach PDF")
                    }
                }
                resourceReceiptUri?.let { receiptUri ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AttachFile, null)
                            Text(if (receiptUri.endsWith(".pdf", true)) "PDF attached" else "Photo attached",
                                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            IconButton(onClick = { openAttachment(context, receiptUri,
                                if (receiptUri.endsWith(".pdf", true)) "application/pdf" else "image/*") }) {
                                Icon(Icons.Default.Visibility, "Preview attachment")
                            }
                            IconButton(onClick = { resourceReceiptUri = null }) { Icon(Icons.Default.Close, "Remove attachment") }
                        }
                    }
                }

                Button(
                    onClick = {
                        val item = currentDraft()
                        val q = item.quantity.toDoubleOrNull()
                        if (item.category.isBlank()) status = "Enter a category."
                        else if (item.resource.isBlank() || q == null || q < 0 || item.unit.isBlank()) status = "Enter a resource, a valid quantity and a unit."
                        else if (item.amount.isNotBlank() && (evaluateBasicMath(item.amount) == null || evaluateBasicMath(item.amount)!! < 0)) status = "Enter a valid purchase amount or math expression."
                        else {
                            val wasEditing = expandedDraft >= 0
                            if (wasEditing) drafts = drafts.toMutableList().also { it[expandedDraft] = item }
                            else drafts = drafts + item
                            expandedDraft = -1
                            resetResourceForm()
                            status = if (wasEditing) "Resource updated." else "Resource added. Add the next entry when ready."
                        }
                    }, modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(if (expandedDraft >= 0) Icons.Default.Check else Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (expandedDraft >= 0) "Update resource" else "Add resource to journal")
                }
            }
        }
            }
        }

        if (expandedDraft < 0) {
        Card(
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (expandedDraft >= 0) Icons.Default.Edit else Icons.Default.AddCircle,
                        contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (expandedDraft >= 0) "Edit resource" else "Add a resource",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (expandedDraft >= 0) "Update the selected entry" else "Enter the next material or site resource",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (expandedDraft >= 0) TextButton(onClick = { expandedDraft = -1; resetResourceForm() }) { Text("Cancel") }
                }

                OutlinedTextField(
                    value = categoryQuery,
                    onValueChange = { categoryQuery = it; category = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Category") },
                    supportingText = { Text("Choose a suggestion or enter a new category") },
                    leadingIcon = { Icon(Icons.Default.Category, null) }, singleLine = true
                )
                categoryMatches.filter { it.contains(categoryQuery, true) && categoryQuery.isNotBlank() }.take(5).forEach { name ->
                    SuggestionRow(name, "Existing category") {
                        category = name; categoryQuery = name; resource = ""; resourceQuery = ""; unit = ""
                    }
                }

                OutlinedTextField(
                    value = resourceQuery,
                    onValueChange = { resourceQuery = it; resource = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Resource name") },
                    leadingIcon = { Icon(Icons.Default.Inventory2, null) }, singleLine = true,
                    enabled = categoryQuery.isNotBlank()
                )
                resourceMatches.filter { it.first.contains(resourceQuery, true) && resourceQuery.isNotBlank() }.take(5).forEach { (name, suggestedUnit) ->
                    SuggestionRow(name, if (suggestedUnit.isBlank()) "Previously used resource" else "Previously used · Unit: $suggestedUnit") {
                        resource = name; resourceQuery = name
                        unit = suggestedUnit // Restore the project's previously used unit.
                    }
                }
                if (resourceQuery.isNotBlank() && resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }) {
                    Text("New resource: ${resourceQuery.trim()}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity, onValueChange = { quantity = it }, modifier = Modifier.weight(1f),
                        label = { Text("Quantity") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, modifier = Modifier.weight(1f),
                        label = { Text("Unit") }, singleLine = true)
                }
                val standardUnits = listOf("Nos", "Pieces", "Bags", "kg", "Tonnes", "Litres", "m³", "ft³", "CFT", "m", "Running ft", "sq ft", "m²", "Hours", "Days", "Loads", "Rolls")
                val isNewResource = resourceQuery.isBlank() || resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }
                if (isNewResource) {
                    val unitSuggestions = standardUnits.filter { it.contains(unit, ignoreCase = true) }.take(6)
                    if (unitSuggestions.isNotEmpty()) FlowRowCompat(unitSuggestions, unit, onSelect = { unit = it })
                }

                OutlinedTextField(
                    value = supplierQuery,
                    onValueChange = { supplierQuery = it; supplier = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Supplier (optional)") },
                    leadingIcon = { Icon(Icons.Default.Store, null) }, singleLine = true
                )
                supplierMatches.filter { it.contains(supplierQuery, true) && supplierQuery.isNotBlank() }.take(5).forEach { name ->
                    SuggestionRow(name, "Previous supplier") { supplier = name; supplierQuery = name }
                }
                OutlinedTextField(amount, { amount = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Purchase amount (₹) · Optional") }, singleLine = true,
                    supportingText = {
                        val calculated = amount.takeIf { it.isNotBlank() }?.let(::evaluateBasicMath)
                        Text(when {
                            amount.isBlank() -> "Enter an amount or expression, e.g. 2*2, 2+2, 2-2 or 2/2"
                            calculated == null -> "Check the expression. Use +, −, ×, ÷ and parentheses."
                            else -> "Calculated amount: ₹${String.format(Locale.getDefault(), "%,.2f", calculated)}"
                        })
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { launchFullResolutionResourceCamera() }) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = "Take photo")
                    }
                    IconButton(onClick = { resourceGalleryLauncher.launch(arrayOf("image/*")) }) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Choose photos")
                    }
                    IconButton(onClick = { resourcePdfLauncher.launch(arrayOf("application/pdf")) }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Attach PDF")
                    }
                }
                resourceReceiptUri?.let { receiptUri ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AttachFile, null)
                            Text(if (receiptUri.endsWith(".pdf", true)) "PDF attached" else "Photo attached",
                                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            IconButton(onClick = { openAttachment(context, receiptUri,
                                if (receiptUri.endsWith(".pdf", true)) "application/pdf" else "image/*") }) {
                                Icon(Icons.Default.Visibility, "Preview attachment")
                            }
                            IconButton(onClick = { resourceReceiptUri = null }) { Icon(Icons.Default.Close, "Remove attachment") }
                        }
                    }
                }

                Button(
                    onClick = {
                        val item = currentDraft()
                        val q = item.quantity.toDoubleOrNull()
                        if (item.category.isBlank()) status = "Enter a category."
                        else if (item.resource.isBlank() || q == null || q < 0 || item.unit.isBlank()) status = "Enter a resource, a valid quantity and a unit."
                        else if (item.amount.isNotBlank() && (evaluateBasicMath(item.amount) == null || evaluateBasicMath(item.amount)!! < 0)) status = "Enter a valid purchase amount or math expression."
                        else {
                            val wasEditing = expandedDraft >= 0
                            if (wasEditing) drafts = drafts.toMutableList().also { it[expandedDraft] = item }
                            else drafts = drafts + item
                            expandedDraft = -1
                            resetResourceForm()
                            status = if (wasEditing) "Resource updated." else "Resource added. Add the next entry when ready."
                        }
                    }, modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(if (expandedDraft >= 0) Icons.Default.Check else Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (expandedDraft >= 0) "Update resource" else "Add resource to journal")
                }
            }
        }
        }

        val journalTotal = drafts.sumOf { it.amount.takeIf(String::isNotBlank)?.let(::evaluateBasicMath) ?: 0.0 }
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Journal resource total", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${drafts.size} completed resource entries", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("₹${String.format(Locale.getDefault(), "%,.2f", journalTotal)}",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
            }
        }

        if (editingJournalId != null) {
            OutlinedButton(onClick = { showDeleteJournalConfirm = true }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Default.DeleteOutline, null); Spacer(Modifier.width(8.dp)); Text("Delete journal")
            }
        }

        Button(onClick = { requestSaveJournal() }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Save, null); Spacer(Modifier.width(8.dp)); Text(if (editingJournalId == null) "Save journal" else "Save changes")
        }
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
        Text("Categories, resources and suppliers are suggested from previous entries in this project. New names are added automatically when the journal is saved.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }


    if (showCopyResourcesConfirm && previousResourceJournal != null) {
        val sourceResources = remember(previousResourceJournal.id) { db.resourcesForEntry(previousResourceJournal.id) }
        AlertDialog(
            onDismissRequest = { showCopyResourcesConfirm = false },
            title = { Text("Copy previous resources?") },
            text = { Text("Copy ${sourceResources.size} resource line(s) from ${previousResourceJournal.date}. Category, resource, unit and supplier will be carried over; quantity resets to 1, and amounts and receipts are left blank for today's entry.") },
            confirmButton = {
                TextButton(onClick = {
                    drafts = drafts + sourceResources.map { item ->
                        DraftResource(item.category, item.name, "1", item.unit, item.supplier, "", null)
                    }
                    showCopyResourcesConfirm = false
                    status = "${sourceResources.size} resource line(s) copied. Update quantities and amounts for this date."
                }) { Text("Copy resources") }
            },
            dismissButton = { TextButton(onClick = { showCopyResourcesConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showIncompleteResourceConfirm) {
        AlertDialog(
            onDismissRequest = { showIncompleteResourceConfirm = false },
            title = { Text("Unfinished resource entry") },
            text = { Text("You have started entering a resource but haven't added it to the journal. Save the journal without this incomplete resource? The incomplete resource fields will be discarded when the journal is saved.") },
            confirmButton = {
                TextButton(onClick = { showIncompleteResourceConfirm = false; saveJournal() }) { Text("Save without resource") }
            },
            dismissButton = { TextButton(onClick = { showIncompleteResourceConfirm = false }) { Text("Continue editing") } }
        )
    }

    previewAttachment?.let { attachment ->
        AttachmentPreviewDialog(
            context = context,
            attachment = attachment,
            onDismiss = { previewAttachment = null }
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("Save journal before leaving?") },
            text = { Text("Your changes have not been saved. You can save this journal or leave without saving.") },
            confirmButton = {
                TextButton(onClick = { requestSaveJournal() }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { draftPrefs.edit().remove(draftKey).apply(); showExitConfirm = false; onSaved() }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Discard") }
                    TextButton(onClick = { showExitConfirm = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showDeleteJournalConfirm && editingJournalId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteJournalConfirm = false },
            title = { Text("Delete this journal?") },
            text = { Text("The journal and its resource records will be moved to a temporary undo area. You can restore it from the Undo action immediately after deletion.") },
            confirmButton = { TextButton(onClick = { val deletedId = editingJournalId; db.deleteEntry(deletedId); showDeleteJournalConfirm = false; onDeleted(deletedId) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { showDeleteJournalConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showJournalDatePicker) {
        val initialDateMillis = runCatching {
            val localDate = java.time.LocalDate.parse(date)
            localDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrDefault(java.time.LocalDate.now().atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli())
        val journalDatePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)
        DatePickerDialog(
            onDismissRequest = { showJournalDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    journalDatePickerState.selectedDateMillis?.let { millis ->
                        date = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showJournalDatePicker = false
                }) { Text("Select date") }
            },
            dismissButton = { TextButton(onClick = { showJournalDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = journalDatePickerState, showModeToggle = true)
        }
    }

    if (showProjectPicker) {
        AlertDialog(
            onDismissRequest = { showProjectPicker = false },
            title = { Text("Choose project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("This journal and all its resource records will belong to the selected project.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    projects.filterNot { it.archived }.forEach { project ->
                        Row(Modifier.fillMaxWidth().clickable {
                            journalProjectId = project.id; onProjectSelected(project.id); showProjectPicker = false
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = journalProjectId == project.id, onClick = {
                                journalProjectId = project.id; onProjectSelected(project.id); showProjectPicker = false
                            })
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(project.name, fontWeight = FontWeight.Medium)
                                if (project.location.isNotBlank()) Text(project.location,
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showProjectPicker = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun FlowRowCompat(items: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { item -> FilterChip(selected = selected == item, onClick = { onSelect(item) }, label = { Text(item) }) }
            }
        }
    }
}

@Composable
private fun SuggestionRow(name: String, detail: String, onClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text(name, fontWeight = FontWeight.Medium); Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Icon(Icons.Default.AddCircleOutline, null, tint = MaterialTheme.colorScheme.secondary)
        }
    }
}

private data class JournalAttachmentDraft(val id: String?, val name: String, val mime: String, val uri: String)

@Composable
private fun AttachmentPreviewDialog(context: android.content.Context, attachment: JournalAttachmentDraft, onDismiss: () -> Unit) {
    val uri = attachment.uri
    val isPdf = attachment.mime.equals("application/pdf", true) || uri.endsWith(".pdf", true)
    var imageScale by remember(uri) { mutableFloatStateOf(1f) }
    var imageOffsetX by remember(uri) { mutableFloatStateOf(0f) }
    var imageOffsetY by remember(uri) { mutableFloatStateOf(0f) }
    val bitmap = remember(uri, isPdf) {
        if (isPdf) null else runCatching {
            val input = if (uri.startsWith("/")) File(uri).inputStream() else context.contentResolver.openInputStream(Uri.parse(uri))
            input?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
    val pdfPages by produceState<List<android.graphics.Bitmap>>(initialValue = emptyList(), key1 = uri, key2 = isPdf) {
        if (isPdf) value = withContext(Dispatchers.IO) {
            runCatching {
                val file = if (uri.startsWith("/")) File(uri) else File(context.cacheDir, "preview_${System.currentTimeMillis()}.pdf").also { target ->
                    val input = context.contentResolver.openInputStream(Uri.parse(uri))
                        ?: throw IllegalStateException("Attachment is no longer available")
                    input.use { source -> target.outputStream().use { source.copyTo(it) } }
                }
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                try { (0 until renderer.pageCount).map { index -> renderer.openPage(index).use { page ->
                    val width = (page.width * 1.5f).toInt().coerceAtLeast(1); val height = (page.height * 1.5f).toInt().coerceAtLeast(1)
                    android.graphics.Bitmap.createBitmap(width,height,android.graphics.Bitmap.Config.ARGB_8888).also { page.render(it,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
                } } } finally { renderer.close(); pfd.close() }
            }.getOrDefault(emptyList())
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                if (isPdf) {
                    if (pdfPages.isEmpty()) Text("Unable to preview this PDF", color = Color.White, modifier = Modifier.align(Alignment.Center))
                    else LazyColumn(Modifier.fillMaxSize().padding(top = 52.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        items(pdfPages) { page -> Image(page.asImageBitmap(), contentDescription = "PDF page", modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentScale = androidx.compose.ui.layout.ContentScale.FillWidth) }
                    }
                } else if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = "Full-screen attachment preview with pinch zoom", modifier = Modifier.fillMaxSize().pointerInput(uri) { detectTransformGestures { _, pan, zoom, _ -> imageScale = (imageScale * zoom).coerceIn(1f, 5f); imageOffsetX += pan.x; imageOffsetY += pan.y } }.graphicsLayer { scaleX = imageScale; scaleY = imageScale; translationX = imageOffsetX; translationY = imageOffsetY }, contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                else Text("Unable to preview this image", color = Color.White, modifier = Modifier.align(Alignment.Center))
                Text(attachment.name, color = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(16.dp))
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White) }
            }
        }
    }
}

private fun openAttachment(context: android.content.Context, rawUri: String, mime: String) {
    runCatching {
        val viewUri = if (rawUri.startsWith("/")) {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(rawUri)
            )
        } else Uri.parse(rawUri)
        val resolvedMime = mime.takeIf { it.isNotBlank() && it != "image/*" }
            ?: if (rawUri.endsWith(".pdf", true)) "application/pdf" else "image/*"
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(viewUri, resolvedMime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Open attachment"))
    }.onFailure {
        android.widget.Toast.makeText(context, "No app found to open this attachment", android.widget.Toast.LENGTH_LONG).show()
    }
}

private fun createAndShareExport(context: Context, fileName: String, mimeType: String, writer: (Uri) -> Unit) {
    val exportDir = File(context.cacheDir, "shared_exports").apply { mkdirs() }
    val outputFile = File(exportDir, fileName)
    if (outputFile.exists()) outputFile.delete()
    val outputUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outputFile)
    writer(outputUri)
    val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outputFile)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, shareUri)
        clipData = android.content.ClipData.newUri(context.contentResolver, fileName, shareUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share $fileName"))
}

@Composable
private fun ReportsScreen(db: SiteDatabase, projectId: String, modifier: Modifier, onEditJournal: (String) -> Unit, showResources: Boolean) {
    val context = LocalContext.current
    var weekOffset by remember(projectId) { mutableIntStateOf(0) }
    var showWeekPicker by remember { mutableStateOf(false) }
    var showExportRangeDialog by remember { mutableStateOf(false) }
    var showExportStartPicker by remember { mutableStateOf(false) }
    var showExportEndPicker by remember { mutableStateOf(false) }
    var exportFormat by remember { mutableStateOf("pdf") }
    var exportStartMillis by remember { mutableLongStateOf(0L) }
    var exportEndMillis by remember { mutableLongStateOf(0L) }
    var selectedResource by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectedBreakdown by remember { mutableStateOf<Pair<String, String>?>(null) } // type, value
    var resourceQuery by remember(projectId) { mutableStateOf("") }
    var resourceSort by remember(projectId) { mutableStateOf("Name") }
    var resourceStartDate by remember(projectId) { mutableStateOf("") }
    var resourceEndDate by remember(projectId) { mutableStateOf("") }
    var appliedResourceStart by remember(projectId) { mutableStateOf("") }
    var appliedResourceEnd by remember(projectId) { mutableStateOf("") }
    val matchingJournals = selectedResource?.let { db.journalsForResource(projectId, it.first, it.second) }.orEmpty()
    val breakdownJournals = selectedBreakdown?.let { (type, value) -> if (type == "category") db.journalsForCategory(projectId, value) else db.journalsForSupplier(projectId, value) }.orEmpty()
    val selectedResourceSuppliers = selectedResource?.let { db.resourceSuppliers(projectId, it.first, it.second) }.orEmpty()
    val selectedResourceTrend = selectedResource?.let { db.resourceTrend(projectId, it.first, it.second, appliedResourceStart, appliedResourceEnd) }.orEmpty()
    val resourceAggregates = db.resourceAggregates(projectId, appliedResourceStart, appliedResourceEnd)
    val supplierRankings = db.supplierAggregates(projectId, appliedResourceStart, appliedResourceEnd)
    val supplierMaterials = db.supplierMaterialAggregates(projectId, appliedResourceStart, appliedResourceEnd)
    val visibleResourceAggregates = remember(resourceAggregates, resourceQuery, resourceSort) {
        val filtered = resourceAggregates.filter { item ->
            resourceQuery.isBlank() || item.name.contains(resourceQuery.trim(), true) || item.unit.contains(resourceQuery.trim(), true)
        }
        when (resourceSort) {
            "Quantity" -> filtered.sortedByDescending { it.quantity }
            "Amount" -> filtered.sortedByDescending { it.amount }
            "Recent" -> filtered.sortedByDescending { it.lastUsed }
            else -> filtered.sortedWith(compareBy<ResourceAggregate, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.unit })
        }
    }
    val allTimeSpend = resourceAggregates.sumOf { it.amount }
    val moneyFormat = remember { java.text.NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply { maximumFractionDigits = 0 } }
    val calendar = java.util.Calendar.getInstance().apply { firstDayOfWeek = java.util.Calendar.MONDAY; set(java.util.Calendar.DAY_OF_WEEK,java.util.Calendar.MONDAY); add(java.util.Calendar.WEEK_OF_YEAR,weekOffset) }
    val weekStartDate = calendar.time
    val start = SimpleDateFormat("yyyy-MM-dd",Locale.US).format(weekStartDate)
    calendar.add(java.util.Calendar.DAY_OF_YEAR,6)
    val end = SimpleDateFormat("yyyy-MM-dd",Locale.US).format(calendar.time)
    val weeklyTotals = db.totalsForDateRange(projectId,start,end)
    val weeklySpend = db.purchaseTotalForDateRange(projectId, start, end)
    val weekLabel = "${SimpleDateFormat("dd MMM",Locale.getDefault()).format(weekStartDate)} – ${SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(calendar.time)}"
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(if (showResources) "Resources" else "Weekly report",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.SemiBold)
        if (showResources) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (appliedResourceStart.isBlank()) "ALL-TIME PURCHASE VALUE" else "PURCHASE VALUE IN SELECTED PERIOD", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(moneyFormat.format(allTimeSpend), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${resourceAggregates.size} resource and unit combinations · ${resourceAggregates.sumOf { it.recordCount }} records", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Date range", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(resourceStartDate, { resourceStartDate = it }, modifier = Modifier.weight(1f), label = { Text("From") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
            OutlinedTextField(resourceEndDate, { resourceEndDate = it }, modifier = Modifier.weight(1f), label = { Text("To") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (resourceStartDate.isBlank() && resourceEndDate.isBlank()) { appliedResourceStart = ""; appliedResourceEnd = "" }
                else if (resourceStartDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && resourceEndDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && resourceStartDate <= resourceEndDate) { appliedResourceStart = resourceStartDate; appliedResourceEnd = resourceEndDate }
            }) { Text("Apply range") }
            TextButton(onClick = { resourceStartDate = ""; resourceEndDate = ""; appliedResourceStart = ""; appliedResourceEnd = "" }) { Text("All time") }
            TextButton(onClick = {
                val endCal = java.util.Calendar.getInstance(); val startCal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -29) }
                resourceStartDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(startCal.time)
                resourceEndDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(endCal.time)
                appliedResourceStart = resourceStartDate; appliedResourceEnd = resourceEndDate
            }) { Text("Last 30 days") }
        }
        if ((appliedResourceStart.isNotBlank() && appliedResourceEnd.isNotBlank())) Text("Showing $appliedResourceStart to $appliedResourceEnd", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val categoryAggregates = db.categoryAggregates(projectId, appliedResourceStart, appliedResourceEnd)
        if (categoryAggregates.isNotEmpty()) {
            Text("Category breakdown", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            categoryAggregates.forEach { categoryItem ->
                Card(onClick = { selectedBreakdown = "category" to categoryItem.category }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(categoryItem.category, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("${categoryItem.recordCount} records · ${String.format(Locale.getDefault(), "%,.2f", categoryItem.quantity)} total quantity", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(moneyFormat.format(categoryItem.amount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (supplierRankings.isNotEmpty()) {
            Text("Supplier summary", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            supplierRankings.forEach { supplier ->
                val suppliedItems = supplierMaterials.filter { it.supplier == supplier.supplier }
                Card(onClick = { selectedBreakdown = "supplier" to supplier.supplier }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(supplier.supplier, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                Text("${supplier.resourceCount} materials · ${supplier.recordCount} supply records · Last ${supplier.lastUsed}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        suppliedItems.forEach { material ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(material.resourceName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("${String.format(Locale.getDefault(), "%,.2f", material.quantity)} ${material.unit} · ${material.recordCount} record(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (material.amountRecordCount > 0 && material.amount != null) {
                                    Text(moneyFormat.format(material.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Resource overview", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = resourceQuery, onValueChange = { resourceQuery = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Search resource or unit") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (resourceQuery.isNotEmpty()) IconButton(onClick = { resourceQuery = "" }) { Icon(Icons.Default.Close, "Clear search") } }
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Sort", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf("Name", "Quantity", "Amount", "Recent").forEach { option ->
                FilterChip(selected = resourceSort == option, onClick = { resourceSort = option }, label = { Text(option) })
            }
        }
        if (resourceAggregates.isEmpty()) {
            EmptyState("No resources recorded yet", "Add materials to a journal and their project totals will appear here.")
        } else {
            if (visibleResourceAggregates.isEmpty()) {
                EmptyState("No matching resources", "Try another resource name or unit.")
            }
            visibleResourceAggregates.forEach { item ->
                Card(onClick = { selectedResource = item.name to item.unit }, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${item.quantity} ${item.unit} · ${item.recordCount} records", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(moneyFormat.format(item.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Last recorded ${item.lastUsed}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        } else {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            IconButton(onClick={weekOffset--}) { Icon(Icons.Default.ChevronLeft,"Previous week") }
            OutlinedButton(onClick={showWeekPicker=true},modifier=Modifier.weight(1f)) { Icon(Icons.Default.CalendarMonth,null); Spacer(Modifier.width(8.dp)); Text(weekLabel) }
            IconButton(onClick={weekOffset++}) { Icon(Icons.Default.ChevronRight,"Next week") }
        }
        Text("Monday – Sunday · $start to $end",color=MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("WEEKLY PURCHASES", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(moneyFormat.format(weeklySpend), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Icon(Icons.Default.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { exportFormat = "pdf"; exportStartMillis = weekStartDate.time; exportEndMillis = calendar.timeInMillis; showExportRangeDialog = true }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PictureAsPdf,null); Spacer(Modifier.width(6.dp)); Text("Export PDF") }
            OutlinedButton(onClick = { exportFormat = "xlsx"; exportStartMillis = weekStartDate.time; exportEndMillis = calendar.timeInMillis; showExportRangeDialog = true }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.TableChart,null); Spacer(Modifier.width(6.dp)); Text("Export Excel") }
        }
        Text("Excel creates a native .xlsx workbook with one row per resource entry.", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
        if (weeklyTotals.isEmpty()) EmptyState("No resource records this week","Add daily journal entries during this week to build the report.")
        else {
            Text("Resource totals this week",style=MaterialTheme.typography.titleLarge)
            weeklyTotals.forEach { (name,total) ->
                Card(onClick = { val parts = name.split(" · ", limit = 2); selectedResource = parts.first().trim() to parts.getOrElse(1) { "" }.trim() }, shape = RoundedCornerShape(14.dp)) {
                    ListItem(headlineContent={Text(name)},supportingContent={Text("Tap to view every journal mentioning this resource")},trailingContent={
                        Row(verticalAlignment = Alignment.CenterVertically) { Text(total.toString(),fontWeight=FontWeight.Bold); Spacer(Modifier.width(6.dp)); Icon(Icons.Default.ChevronRight,null) }
                    })
                }
            }
        }
        }
    }
    if (selectedBreakdown != null) {
        val (kind, value) = selectedBreakdown!!
        AlertDialog(
            onDismissRequest = { selectedBreakdown = null },
            title = { Text(if (kind == "category") "Journals · $value" else "Supplier · $value") },
            text = {
                if (breakdownJournals.isEmpty()) {
                    Text("No matching journal entries found.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(breakdownJournals, key = { it.id }) { entry ->
                            val matchingLines = db.resourcesForEntry(entry.id).filter {
                                if (kind == "category") it.category.equals(value, true) else it.supplier.equals(value, true)
                            }
                            Card(onClick = { selectedBreakdown = null; onEditJournal(entry.id) }) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.description.ifBlank { "Daily site journal" }, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                            Text(entry.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Default.ChevronRight, null)
                                    }
                                    matchingLines.forEach { line ->
                                        Text(
                                            "• ${line.name}: ${String.format(Locale.getDefault(), "%,.2f", line.quantity)} ${line.unit}" +
                                                (if (line.amount != null) " · ${moneyFormat.format(line.amount)}" else ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedBreakdown = null }) { Text("Close") } }
        )
    }
    if (selectedResource != null) {
        AlertDialog(
            onDismissRequest = { selectedResource = null },
            title = { Text("Journals · ${selectedResource?.first} (${selectedResource?.second})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CONSUMPTION TREND · MONTHLY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (selectedResourceTrend.isEmpty()) Text("No monthly history available.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        val maxQuantity = selectedResourceTrend.maxOf { it.quantity }.coerceAtLeast(0.0001)
                        selectedResourceTrend.forEach { trend ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(trend.period, style = MaterialTheme.typography.bodySmall)
                                    Text("${String.format(Locale.getDefault(), "%.2f", trend.quantity)} ${selectedResource?.second.orEmpty()} · ${moneyFormat.format(trend.amount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                }
                                LinearProgressIndicator(progress = { (trend.quantity / maxQuantity).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("SUPPLIER BREAKDOWN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (selectedResourceSuppliers.isEmpty()) Text("No supplier history recorded.", style = MaterialTheme.typography.bodySmall)
                    else selectedResourceSuppliers.forEach { supplierItem ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(supplierItem.supplier, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("${supplierItem.quantity} ${selectedResource?.second.orEmpty()} · ${supplierItem.recordCount} records", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(moneyFormat.format(supplierItem.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    HorizontalDivider()
                    Text("JOURNAL HISTORY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (matchingJournals.isEmpty()) Text("No journals found for this resource.")
                    else LazyColumn(Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(matchingJournals, key = { it.id }) { entry ->
                            Card(onClick = { selectedResource = null; onEditJournal(entry.id) }) {
                                ListItem(
                                    headlineContent = { Text(entry.description.ifBlank { "Daily site journal" }, maxLines = 2) },
                                    supportingContent = { Text("${entry.date} · ${entry.resourceCount} resource record(s)") },
                                    trailingContent = { Icon(Icons.Default.ChevronRight, null) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedResource = null }) { Text("Close") } }
        )
    }
    if (showExportRangeDialog) {
        AlertDialog(
            onDismissRequest = { showExportRangeDialog = false },
            title = { Text("Choose export date range") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { showExportStartPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp))
                        Text("From · ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(exportStartMillis))}")
                    }
                    OutlinedButton(onClick = { showExportEndPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp))
                        Text("To · ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(exportEndMillis))}")
                    }
                    if (exportStartMillis > exportEndMillis) Text("Start date must be on or before end date.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = exportStartMillis <= exportEndMillis, onClick = {
                    val exportStart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(exportStartMillis))
                    val exportEnd = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(exportEndMillis))
                    val journals = db.journalsForDateRange(projectId, exportStart, exportEnd)
                    val payload = ExportPayload("Site Diary Report", exportStart, exportEnd, journals.map { j ->
                        ExportJournal(j.date, j.description,
                            db.attachmentsForEntry(j.id).filter { it.mimeType.startsWith("image/") }.map { ExportPhoto(it.displayName, it.mimeType, it.uri) },
                            db.resourcesForEntry(j.id).map { r ->
                                ExportResource(r.category, r.name, r.quantity.toString(), r.unit, r.supplier, r.amount?.toString() ?: "")
                            })
                    })
                    showExportRangeDialog = false
                    if (exportFormat == "pdf") createAndShareExport(context, "site-diary-$exportStart-to-$exportEnd.pdf", "application/pdf") { writePdfReport(context, it, payload) }
                    else createAndShareExport(context, "site-diary-$exportStart-to-$exportEnd.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") { writeReportXlsx(context, it, payload) }
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showExportRangeDialog = false }) { Text("Cancel") } }
        )
    }
    if (showExportStartPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = exportStartMillis)
        DatePickerDialog(onDismissRequest = { showExportStartPicker = false }, confirmButton = {
            TextButton(onClick = { pickerState.selectedDateMillis?.let { exportStartMillis = it }; showExportStartPicker = false }) { Text("Select") }
        }, dismissButton = { TextButton(onClick = { showExportStartPicker = false }) { Text("Cancel") } }) { DatePicker(state = pickerState) }
    }
    if (showExportEndPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = exportEndMillis)
        DatePickerDialog(onDismissRequest = { showExportEndPicker = false }, confirmButton = {
            TextButton(onClick = { pickerState.selectedDateMillis?.let { exportEndMillis = it }; showExportEndPicker = false }) { Text("Select") }
        }, dismissButton = { TextButton(onClick = { showExportEndPicker = false }) { Text("Cancel") } }) { DatePicker(state = pickerState) }
    }
    if (showWeekPicker) {
        val pickerState=rememberDatePickerState(initialSelectedDateMillis=weekStartDate.time)
        DatePickerDialog(onDismissRequest={showWeekPicker=false},confirmButton={TextButton(onClick={pickerState.selectedDateMillis?.let { millis ->
            val chosen=java.util.Calendar.getInstance().apply { timeInMillis=millis; firstDayOfWeek=java.util.Calendar.MONDAY; set(java.util.Calendar.DAY_OF_WEEK,java.util.Calendar.MONDAY) }
            val current=java.util.Calendar.getInstance().apply { firstDayOfWeek=java.util.Calendar.MONDAY; set(java.util.Calendar.DAY_OF_WEEK,java.util.Calendar.MONDAY) }
            weekOffset=((chosen.timeInMillis-current.timeInMillis)/(7L*24*60*60*1000)).toInt()
        }; showWeekPicker=false}) {Text("Select week") }},dismissButton={TextButton(onClick={showWeekPicker=false}){Text("Cancel")}}) { DatePicker(state=pickerState) }
    }
}

private data class ExportResource(val category: String, val name: String, val quantity: String, val unit: String, val supplier: String, val amount: String)
private data class ExportPhoto(val name: String, val mimeType: String, val uri: String)
private data class ExportJournal(val date: String, val notes: String, val photos: List<ExportPhoto>, val resources: List<ExportResource>)
private data class ExportPayload(val title: String, val start: String, val end: String, val journals: List<ExportJournal>)
private data class PdfResourceSummary(val category: String, val name: String, val unit: String, val quantity: Double, val records: Int, val amount: Double)

private fun resourceSummary(items: List<ExportResource>): List<PdfResourceSummary> = items
    // Resource identity is name + unit; category is a property of an individual entry, never the resource.
    .groupBy { it.name.trim().lowercase(Locale.ROOT) to it.unit.trim().lowercase(Locale.ROOT) }
    .map { (_, rows) -> PdfResourceSummary(
        "All categories", rows.first().name.trim(), rows.first().unit.trim(),
        rows.sumOf { it.quantity.toDoubleOrNull() ?: 0.0 }, rows.size,
        rows.sumOf { it.amount.toDoubleOrNull() ?: 0.0 }
    ) }
    .sortedWith(compareBy<PdfResourceSummary, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.unit })

private fun queryDisplayName(context: Context, uri: Uri): String? = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
    if (c.moveToFirst()) c.getString(0) else null
}

private fun writeReportXlsx(context: Context, uri: Uri, payload: ExportPayload) {
    val rows = buildString {
        append("<row r=\"1\">")
        listOf("Date", "Journal Notes", "Category", "Resource", "Quantity", "Unit", "Supplier", "Amount").forEachIndexed { i, value -> append(cell(i, 1, value, true)) }
        append("</row>")
        var rowNumber = 2
        payload.journals.forEach { journal ->
            if (journal.resources.isEmpty()) {
                append("<row r=\"$rowNumber\">")
                listOf(journal.date, journal.notes, "", "", "", "", "", "").forEachIndexed { i, value -> append(cell(i, rowNumber, value, false)) }
                append("</row>"); rowNumber++
            }
            journal.resources.forEach { resource ->
                append("<row r=\"$rowNumber\">")
                listOf(journal.date, journal.notes, resource.category, resource.name, resource.quantity, resource.unit, resource.supplier, resource.amount).forEachIndexed { i, value -> append(cell(i, rowNumber, value, false)) }
                append("</row>"); rowNumber++
            }
        }
    }
    fun entry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
    }
    val types = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/></Types>"
    val sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols><col min=\"1\" max=\"1\" width=\"16\"/><col min=\"2\" max=\"3\" width=\"28\"/><col min=\"4\" max=\"6\" width=\"16\"/><col min=\"7\" max=\"7\" width=\"24\"/><col min=\"8\" max=\"8\" width=\"18\"/></cols><sheetData>$rows</sheetData><autoFilter ref=\"A1:H${payload.journals.sumOf { maxOf(1, it.resources.size) } + 1}\"/></worksheet>"
    context.contentResolver.openOutputStream(uri)?.use { output -> ZipOutputStream(output).use { zip ->
        entry(zip, "[Content_Types].xml", types)
        entry(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        entry(zip, "xl/workbook.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Site Diary Report\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")
        entry(zip, "xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
        entry(zip, "xl/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF465C79\"/><bgColor indexed=\"64\"/></patternFill></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf xfId=\"0\"/><xf xfId=\"0\" fontId=\"1\" fillId=\"1\" applyFont=\"1\" applyFill=\"1\"/></cellXfs></styleSheet>")
        entry(zip, "xl/worksheets/sheet1.xml", sheet)
    } } ?: error("Cannot open Excel destination")
}

private fun writeCsvReport(context: Context, uri: Uri, payload: ExportPayload) {
    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { out ->
        out.write("Date,Journal Notes,Category,Resource,Quantity,Unit,Supplier,Amount\\r\\n")
        payload.journals.forEach { journal ->
            if (journal.resources.isEmpty()) {
                out.write(csv(journal.date) + "," + csv(journal.notes) + ",,,,,,\\r\\n")
            }
            journal.resources.forEach { resource ->
                val values = listOf(
                    journal.date, journal.notes, resource.category, resource.name,
                    resource.quantity, resource.unit, resource.supplier, resource.amount
                )
                out.write(values.joinToString(",") { value -> csv(value) } + "\\r\\n")
            }
        }
    }
}
private fun csv(value: String) = "\"" + value.replace("\"", "\"\"") + "\""

private fun moneyForReport(amount: Double): String = "₹${String.format(Locale.getDefault(), "%,.2f", amount)}"

private fun writePdfReport(context: Context, uri: Uri, payload: ExportPayload) {
    // Match the warm, editorial diary styling used by Intelligent Search PDF exports.
    val pageWidth = 595
    val pageHeight = 842
    val left = 40f
    val right = 555f
    val contentWidth = right - left
    val paperColor = android.graphics.Color.rgb(250, 247, 237)
    val ink = android.graphics.Color.rgb(55, 52, 47)
    val mutedInk = android.graphics.Color.rgb(112, 104, 91)
    val rule = android.graphics.Color.rgb(190, 178, 153)
    val document = PdfDocument()
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textSize = 9.5f
        typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
    }
    var pageNumber = 0
    lateinit var page: PdfDocument.Page
    lateinit var canvas: AndroidCanvas
    var y = 0f

    fun drawHeader() {
        canvas.drawColor(paperColor)
        val masthead = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = 15f
            isFakeBoldText = true
            letterSpacing = 1.5f
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
        }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 8.5f
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
        }
        canvas.drawText("SITE DIARY", left, 31f, masthead)
        val generatedDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        canvas.drawText(generatedDate, right - datePaint.measureText(generatedDate), 30f, datePaint)
        canvas.drawLine(left, 43f, right, 43f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = rule
            strokeWidth = 0.8f
        })
    }

    fun beginPage() {
        pageNumber++
        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        canvas = page.canvas
        drawHeader()
        y = 76f
    }

    fun finishPage() {
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 8f
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
        }
        canvas.drawLine(left, 805f, right, 805f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = rule
            strokeWidth = 0.7f
        })
        val label = "—  $pageNumber  —"
        canvas.drawText(label, (pageWidth - footer.measureText(label)) / 2f, 822f, footer)
        document.finishPage(page)
    }

    fun ensureSpace(height: Float) {
        if (y + height > 785f) {
            finishPage()
            beginPage()
        }
    }

    fun drawWrapped(text: String, x: Float = left, size: Float = 9.5f,
                    bold: Boolean = false, color: Int = ink, lineGap: Float = 4f) {
        val p = Paint(body).apply {
            textSize = size
            isFakeBoldText = bold
            this.color = color
        }
        val available = right - x
        val words = text.replace("\n", " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        words.forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (p.measureText(candidate) <= available) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines += current.toString()
                var remainder = word
                while (p.measureText(remainder) > available && remainder.isNotEmpty()) {
                    var cut = 1
                    while (cut < remainder.length && p.measureText(remainder.substring(0, cut + 1)) <= available) cut++
                    lines += remainder.substring(0, cut)
                    remainder = remainder.substring(cut)
                }
                current = StringBuilder(remainder)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        val lineHeight = size + lineGap
        lines.forEach { line ->
            ensureSpace(lineHeight)
            canvas.drawText(line, x, y, p)
            y += lineHeight
        }
    }


    try {
        beginPage()
        val titlePaint = Paint(body).apply {
            textSize = 16f
            isFakeBoldText = true
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
        }
        canvas.drawText("FIELD RECORDS / WEEKLY REPORT", left, y, titlePaint)
        y += 27f
        drawWrapped("Period: ${payload.start} to ${payload.end}", size = 9f, color = mutedInk)
        drawWrapped("Generated: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())}", size = 9f, color = mutedInk)
        y += 10f

        val allResources = payload.journals.flatMap { it.resources }
        val resourceCount = allResources.size
        drawWrapped("${payload.journals.size} journal entries   ·   $resourceCount resource records", size = 9f, color = mutedInk)
        y += 8f
        drawWrapped("RESOURCE SUMMARY", size = 10f, bold = true, color = ink)
        val summary = resourceSummary(allResources)
        if (summary.isEmpty()) drawWrapped("No resource records in the selected period.", size = 9f, color = mutedInk)
        else summary.forEach { item ->
            val amountLabel = if (item.amount > 0.0) "  ·  ₹${String.format(Locale.getDefault(), "%,.2f", item.amount)}" else ""
            drawWrapped("${item.name}  ·  ${String.format(Locale.getDefault(), "%,.2f", item.quantity)} ${item.unit}  ·  ${item.records} records$amountLabel", x = left + 8f, size = 8.8f, lineGap = 3f)
        }
        y += 12f
        val supplierSummary = allResources.groupBy { it.supplier.trim().ifBlank { "Unspecified supplier" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        if (supplierSummary.isNotEmpty()) {
            drawWrapped("SUPPLIER SUMMARY", size = 10f, bold = true, color = ink)
            supplierSummary.forEach { (name, entries) ->
                drawWrapped(name, x = left + 8f, size = 9f, bold = true, color = ink, lineGap = 2f)
                val materials = entries.groupBy { it.name.trim().lowercase(Locale.ROOT) to it.unit.trim().lowercase(Locale.ROOT) }
                materials.values.forEach { rows ->
                    val first = rows.first()
                    val quantity = rows.sumOf { it.quantity.toDoubleOrNull() ?: 0.0 }
                    val suppliedAmountRows = rows.filter { it.amount.toDoubleOrNull() != null }
                    val amountLabel = if (suppliedAmountRows.isNotEmpty()) "  ·  ${moneyForReport(suppliedAmountRows.sumOf { it.amount.toDoubleOrNull() ?: 0.0 })}" else ""
                    drawWrapped("${first.name}  ·  ${String.format(Locale.getDefault(), "%,.2f", quantity)} ${first.unit}$amountLabel", x = left + 18f, size = 8.5f, lineGap = 2f)
                }
            }
            y += 10f
        }
        val categorySummary = allResources.groupBy { it.category.trim().ifBlank { "Uncategorised" } }
            .map { (name, entries) -> name to entries.sumOf { it.amount.toDoubleOrNull() ?: 0.0 } }
            .sortedByDescending { it.second }
        if (categorySummary.isNotEmpty()) {
            drawWrapped("CATEGORY EXPENDITURE", size = 10f, bold = true, color = ink)
            categorySummary.forEach { (name, amount) -> drawWrapped("$name  ·  ${moneyForReport(amount)}", x = left + 8f, size = 8.8f, lineGap = 3f) }
            y += 10f
        }

        if (payload.journals.isEmpty()) {
            drawWrapped("No journal entries were recorded during this period.", size = 10f, color = mutedInk)
        } else {
            payload.journals.forEachIndexed { index, journal ->
                ensureSpace(34f)
                // A light ruled divider gives each dated entry the same printed-diary feel.
                canvas.drawLine(left, y, right, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = rule
                    strokeWidth = 0.55f
                })
                y += 17f
                drawWrapped("${journal.date}   ·   ENTRY ${index + 1}", size = 9f, bold = true, color = mutedInk, lineGap = 3f)
                if (journal.notes.isNotBlank()) {
                    drawWrapped(journal.notes, x = left, size = 10f, bold = true, lineGap = 4f)
                } else {
                    drawWrapped("No journal notes", x = left, size = 9f, color = mutedInk)
                }
                if (journal.resources.isEmpty()) {
                    drawWrapped("No resource entries", x = left + 10f, size = 9f, color = mutedInk)
                } else {
                    journal.resources.forEach { resource ->
                        val details = buildString {
                            append("${resource.category}  ·  ${resource.name}  ·  ${resource.quantity} ${resource.unit}")
                            if (resource.supplier.isNotBlank()) append("  ·  ${resource.supplier}")
                            if (resource.amount.isNotBlank()) append("  ·  ₹${resource.amount}")
                        }
                        drawWrapped(details, x = left + 10f, size = 9f, lineGap = 4f)
                    }
                }
                y += 12f
            }
        }
        finishPage()
        context.contentResolver.openOutputStream(uri)?.use { document.writeTo(it) }
            ?: error("Cannot open PDF destination")
    } finally {
        document.close()
    }
}

private fun exportSearchResultsPdf(context: Context, db: SiteDatabase, uri: Uri, results: List<com.sitediary.app.data.SiteSearchResult>) {
    val document = PdfDocument()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f }
    var pageNumber = 1
    var page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
    var canvas = page.canvas
    var y = 74f
    val paper = Paint().apply { color = android.graphics.Color.rgb(250, 247, 237) }
    val ink = android.graphics.Color.rgb(55, 52, 47)
    fun drawDiaryHeader() {
        canvas.drawColor(android.graphics.Color.rgb(250, 247, 237))
        val top = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 9f; typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL) }
        val dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        canvas.drawText(dateLabel, 455f, 30f, top)
        canvas.drawText("SITE DIARY", 40f, 31f, Paint(top).apply { textSize = 15f; isFakeBoldText = true; letterSpacing = 1.5f })
        canvas.drawLine(40f, 43f, 555f, 43f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(190, 178, 153); strokeWidth = 0.8f })
    }
    drawDiaryHeader()
    fun newPage() {
        document.finishPage(page); pageNumber++
        page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
        canvas = page.canvas; y = 74f
        paint.textSize = 10f
        drawDiaryHeader()
    }
    fun line(text: String, indent: Float = 40f, size: Float = 10f) {
        paint.textSize = size
        val max = 105
        text.chunked(max).forEach { part ->
            if (y > 790f) newPage()
            canvas.drawText(part, indent, y, paint); y += size + 5f
        }
    }
    canvas.drawText("FIELD RECORDS / SEARCH REPORT", 40f, y, Paint(paint).apply { textSize = 14f; isFakeBoldText = true; typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD); color = ink }); y += 28f
    canvas.drawText("Generated: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())}", 40f, y, paint); y += 24f
    canvas.drawText("Matching resource records: ${results.size}", 40f, y, paint); y += 22f
    val projectGroups = results.groupBy { it.projectId to it.projectName }.toSortedMap(compareBy<Pair<String, String>> { it.second.lowercase(Locale.getDefault()) })
    line("PROJECT-WISE RESOURCE SUMMARY", size = 11f)
    if (projectGroups.isEmpty()) line("No resource records in the selected data.", 48f, 9f)
    projectGroups.forEach { (project, projectRows) ->
        if (y > 745f) newPage()
        line("PROJECT: ${project.second}", size = 11f)
        val summary = projectRows.groupBy { it.resourceName.trim().lowercase(Locale.ROOT) to it.unit.trim().lowercase(Locale.ROOT) }
            .map { (_, rows) -> PdfResourceSummary("All categories", rows.first().resourceName.trim(), rows.first().unit.trim(), rows.sumOf { it.quantity }, rows.size, rows.sumOf { it.amount ?: 0.0 }) }
            .sortedWith(compareBy<PdfResourceSummary, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.unit })
        summary.forEach { item ->
            val amountLabel = if (item.amount > 0.0) "  ·  ₹${String.format(Locale.getDefault(), "%,.2f", item.amount)}" else ""
            line("${item.name}  ·  ${String.format(Locale.getDefault(), "%,.2f", item.quantity)} ${item.unit}  ·  ${item.records} records$amountLabel", 48f, 9f)
        }
        y += 8f
    }
    projectGroups.forEach { (project, projectRows) ->
        if (y > 700f) newPage()
        line("PROJECT: ${project.second} – DETAILED ENTRIES", size = 11f)
        projectRows.forEachIndexed { index, r ->
            if (y > 700f) newPage()
            line("${index + 1}. ${r.resourceName}  ·  ${r.date}", size = 12f)
            line("Category: ${r.category}    Quantity: ${r.quantity} ${r.unit}", 52f)
            if (r.supplier.isNotBlank()) line("Supplier: ${r.supplier}", 52f)
            r.amount?.let { line("Purchase amount: ${String.format(Locale.getDefault(), "%.2f", it)}", 52f) }
            if (r.description.isNotBlank()) line("Journal notes: ${r.description}", 52f)
            y += 12f
        }
    }
    canvas.drawText("—  $pageNumber  —", 275f, 820f, Paint(paint).apply { textSize = 9f; color = ink; typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL) })
    document.finishPage(page)
    try { context.contentResolver.openOutputStream(uri)?.use { document.writeTo(it) } ?: error("Cannot open PDF destination") } finally { document.close() }
}

private fun xmlEscape(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

/** Creates a genuine OOXML .xlsx workbook containing search data only (no photos). */
private fun exportSearchResultsXlsx(context: Context, uri: Uri, results: List<com.sitediary.app.data.SiteSearchResult>) {
    val rows = buildString {
        append("<row r=\"1\">")
        val headers = listOf("Project", "Date", "Material", "Category", "Quantity", "Unit", "Supplier", "Purchase Amount", "Journal Notes")
        headers.forEachIndexed { i, v -> append(cell(i, 1, v, true)) }
        append("</row>")
        var row = 2
        results.groupBy { it.projectId to it.projectName }.toSortedMap(compareBy<Pair<String, String>> { it.second.lowercase(Locale.getDefault()) }).forEach { (project, projectRows) ->
            append("<row r=\"$row\">")
            append(cell(0, row, "PROJECT: ${project.second}", true)); append("</row>"); row++
            projectRows.forEach { item ->
                append("<row r=\"$row\">")
                val values = listOf(item.projectName, item.date, item.resourceName, item.category, item.quantity.toString(), item.unit, item.supplier, item.amount?.toString().orEmpty(), item.description)
                values.forEachIndexed { col, value -> append(cell(col, row, value, false)) }
                append("</row>"); row++
            }
        }
    }
    fun zipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
    }
    val contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/></Types>"
    val sheetXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols><col min=\"1\" max=\"1\" width=\"24\"/><col min=\"2\" max=\"2\" width=\"16\"/><col min=\"3\" max=\"4\" width=\"22\"/><col min=\"5\" max=\"6\" width=\"13\"/><col min=\"7\" max=\"7\" width=\"24\"/><col min=\"8\" max=\"8\" width=\"18\"/><col min=\"9\" max=\"9\" width=\"42\"/></cols><sheetData>$rows</sheetData><autoFilter ref=\"A1:I${results.size + results.map { it.projectId }.distinct().size + 1}\"/></worksheet>"
    try {
        context.contentResolver.openOutputStream(uri)?.use { output -> ZipOutputStream(output).use { z ->
            zipEntry(z, "[Content_Types].xml", contentTypes)
            zipEntry(z, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            zipEntry(z, "xl/workbook.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Search Results\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")
            zipEntry(z, "xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            zipEntry(z, "xl/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF625B71\"/><bgColor indexed=\"64\"/></patternFill></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf xfId=\"0\"/><xf xfId=\"0\" fontId=\"1\" fillId=\"1\" applyFont=\"1\" applyFill=\"1\"/></cellXfs></styleSheet>")
            zipEntry(z, "xl/worksheets/sheet1.xml", sheetXml)
        } } ?: error("Cannot open Excel destination")
    } catch (e: Exception) { throw e }
}

private fun cell(col: Int, row: Int, value: String, header: Boolean): String {
    val ref = buildString { var n=col+1; while(n>0){ val r=(n-1)%26; insert(0,('A'.code+r).toChar()); n=(n-1)/26 }; append(row) }
    val style = if (header) " s=\"1\"" else ""
    return "<c r=\"$ref\" t=\"inlineStr\"$style><is><t xml:space=\"preserve\">${xmlEscape(value)}</t></is></c>"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntelligentSearchScreen(db: SiteDatabase, projectId: String, modifier: Modifier, onEditJournal: (String) -> Unit) {
    var query by remember(projectId) { mutableStateOf("") }
    var selectedSearchProjectIds by remember(projectId) { mutableStateOf(if (projectId == "*") setOf("*") else setOf(projectId)) }
    var projectMenuExpanded by remember { mutableStateOf(false) }
    val availableSearchProjects = remember { db.projects(includeArchived = false) }
    val searchProjectId = when {
        "*" in selectedSearchProjectIds || selectedSearchProjectIds.isEmpty() -> "*"
        else -> selectedSearchProjectIds.joinToString("|")
    }
    val selectedSearchProjectName = when {
        "*" in selectedSearchProjectIds || selectedSearchProjectIds.isEmpty() -> "All projects"
        selectedSearchProjectIds.size == 1 -> availableSearchProjects.firstOrNull { it.id == selectedSearchProjectIds.first() }?.name ?: "Selected project"
        else -> "${selectedSearchProjectIds.size} projects selected"
    }
    var filter by remember(projectId) { mutableStateOf("All") }
    var results by remember(projectId) { mutableStateOf(emptyList<com.sitediary.app.data.SiteSearchResult>()) }
    var searched by remember(projectId) { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf("") }
    val suggestions = remember(searchProjectId, query, filter) { db.searchSuggestions(searchProjectId, query, filter) }
    val resultsListState = rememberLazyListState()
    val context = LocalContext.current
    val detectedDate = remember(query) {
        val range = Regex("(?i)(\\d{2}-\\d{2}-\\d{2})\\s+to\\s+(\\d{2}-\\d{2}-\\d{2})").find(query)
        fun formatDate(raw: String) = runCatching { SimpleDateFormat("dd-MM-yy", Locale.US).apply { isLenient = false }.parse(raw) }
            .getOrNull()?.let { SimpleDateFormat("dd MMM yyyy", Locale.US).format(it) }
        if (range != null) {
            val from = formatDate(range.groupValues[1]); val to = formatDate(range.groupValues[2])
            if (from != null && to != null) "From $from to $to" else null
        } else Regex("(?i)(?:after\\s*)?(\\d{2}-\\d{2}-\\d{2})").find(query)?.groupValues?.get(1)?.let(::formatDate)?.let { "From $it onwards" }
    }
    fun runSearch() {
        results = if (query.isBlank()) emptyList()
            else db.intelligentSearch(searchProjectId, query.trim(), filter)
        searched = true
        exportMessage = ""
    }
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        // Keep only the search field pinned. All other search controls and results
        // live in the scrolling list and move out of the way as the user scrolls.
        OutlinedTextField(
            value = query, onValueChange = { query = it; searched = false; results = emptyList(); exportMessage = "" },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Material, supplier, note or date") }, placeholder = { Text("e.g. cement or 01-11-26 to 15-11-26 cement") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = ""; results = emptyList(); searched = false; exportMessage = "" }) { Icon(Icons.Default.Close, "Clear search") } }
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(state = resultsListState, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Search records", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Text("Choose multiple projects, or search across all projects.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    Box {
                        OutlinedButton(onClick = { projectMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.FolderOpen, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Search in: $selectedSearchProjectName", modifier = Modifier.weight(1f), maxLines = 1)
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(
                            expanded = projectMenuExpanded,
                            onDismissRequest = { projectMenuExpanded = false },
                            modifier = Modifier.heightIn(max = 420.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("All projects") },
                                leadingIcon = { Checkbox(checked = "*" in selectedSearchProjectIds, onCheckedChange = null) },
                                onClick = {
                                    selectedSearchProjectIds = setOf("*")
                                    searched = false; results = emptyList(); exportMessage = ""
                                }
                            )
                            HorizontalDivider()
                            availableSearchProjects.forEach { project ->
                                DropdownMenuItem(
                                    text = { Text(project.name, maxLines = 1) },
                                    leadingIcon = { Checkbox(checked = project.id in selectedSearchProjectIds, onCheckedChange = null) },
                                    onClick = {
                                        val current = if ("*" in selectedSearchProjectIds) emptySet() else selectedSearchProjectIds
                                        val updated = if (project.id in current) current - project.id else current + project.id
                                        selectedSearchProjectIds = if (updated.isEmpty()) setOf("*") else updated
                                        searched = false; results = emptyList(); exportMessage = ""
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Done", fontWeight = FontWeight.SemiBold) },
                                onClick = { projectMenuExpanded = false }
                            )
                        }
                    }
                }
            }
            if (query.isNotBlank() && !searched && suggestions.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Suggestions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            suggestions.forEach { (value, kind) ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { query = value; runSearch() }.padding(vertical = 7.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                    Text(kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text("Date format: dd-MM-yy · Use 01-11-26 to 15-11-26 for a date range, or a single date for onwards.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (detectedDate != null) {
                item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CalendarMonth, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(Modifier.width(8.dp))
                            Text("Date filter · $detectedDate", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("All", "Supplier", "Material", "Notes").forEachIndexed { index, value ->
                        SegmentedButton(selected = filter == value, onClick = { filter = value; if (searched) runSearch() }, shape = SegmentedButtonDefaults.itemShape(index, 4)) { Text(value) }
                    }
                }
            }
            item {
                Button(onClick = { runSearch() }, enabled = query.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Search records")
                }
            }
            if (searched) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${results.size} matching records", fontWeight = FontWeight.SemiBold)
                            Text("${filter} · $selectedSearchProjectName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { exportMessage = runCatching {
                                createAndShareExport(context, "site-diary-search-${System.currentTimeMillis()}.pdf", "application/pdf") { exportSearchResultsPdf(context, db, it, results) }
                                "Sharing ${results.size} matching records as PDF."
                            }.getOrElse { "PDF export failed: ${it.message ?: "Unknown error"}" } }, enabled = results.isNotEmpty()) { Icon(Icons.Default.PictureAsPdf, "Export PDF") }
                            IconButton(onClick = { exportMessage = runCatching {
                                createAndShareExport(context, "site-diary-search-${System.currentTimeMillis()}.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") { exportSearchResultsXlsx(context, it, results) }
                                "Sharing ${results.size} matching records as Excel. Photos are not included."
                            }.getOrElse { "Excel export failed: ${it.message ?: "Unknown error"}" } }, enabled = results.isNotEmpty()) { Icon(Icons.Default.FileDownload, "Export Excel") }
                        }
                    }
                }
                if (exportMessage.isNotBlank()) item { Text(exportMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                if (results.isEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.SearchOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                                Text("No matching records", style = MaterialTheme.typography.titleMedium)
                                Text("Try another material, supplier or date, or change the project scope.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    items(results, key = { it.resourceId }) { item ->
                        ElevatedCard(onClick = { onEditJournal(item.journalId) }, colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.resourceName.ifBlank { "Journal note match" }, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                    Text(item.date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                if (item.resourceName.isNotBlank()) Text("${item.quantity} ${item.unit} · ${item.category}", style = MaterialTheme.typography.bodyMedium)
                                if (item.supplier.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Store, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(6.dp)); Text(item.supplier, style = MaterialTheme.typography.bodySmall) }
                                if (item.amount != null) Text("Purchase amount  ₹${String.format(Locale.getDefault(), "%,.2f", item.amount)}", style = MaterialTheme.typography.labelLarge)
                                if (item.description.isNotBlank()) Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Open original journal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Search examples", fontWeight = FontWeight.SemiBold)
                            Text("• ABC Traders — see materials supplied and delivery dates.")
                            Text("• Cement — compare suppliers, quantities and amounts.")
                            Text("• 01-11-26 cement — find cement records from 1 November onwards.")
                            Text("• A phrase from a site note — find its original journal.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun SettingsScreen(
    db: SiteDatabase,
    preferences: SharedPreferences,
    projectId: String,
    modifier: Modifier,
    themeMode: String,
    onThemeModeChanged: (String) -> Unit,
    highVisibility: Boolean,
    onHighVisibilityChanged: (Boolean) -> Unit,
    onProjectsChanged: () -> Unit,
    onEditJournal: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    var backupMessage by remember { mutableStateOf("") }
    var backupBusy by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    var showSupplierDirectory by remember { mutableStateOf(false) }
    var showSupplierEditor by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<String?>(null) }
    var supplierName by remember { mutableStateOf("") }
    var supplierPhone by remember { mutableStateOf("") }
    var supplierNotes by remember { mutableStateOf("") }
    var deleteSupplier by remember { mutableStateOf<String?>(null) }
    var supplierRefresh by remember { mutableIntStateOf(0) }
    var settingsPage by remember { mutableStateOf("Overview") }
    BackHandler(enabled = settingsPage != "Overview") { settingsPage = "Overview" }
    var supplierDirectoryQuery by remember(projectId) { mutableStateOf("") }
    var supplierDetailName by remember { mutableStateOf<String?>(null) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            backupBusy = true
            backupMessage = try {
                val count = withContext(Dispatchers.IO) { LocalBackupManager(context, db).createBackup(uri) }
                "Backup created successfully. $count attachment(s) included."
            } catch (e: Exception) { "Backup failed: ${e.message ?: "Unknown error"}" }
            backupBusy = false
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            backupBusy = true
            backupMessage = try {
                val count = withContext(Dispatchers.IO) { LocalBackupManager(context, db).restoreBackup(uri) }
                "Restore completed. $count attachment(s) restored. Restarting app…"
            } catch (e: Exception) { "Restore failed: ${e.message ?: "Unknown error"}" }
            backupBusy = false
            if (backupMessage.startsWith("Restore completed")) activity?.recreate()
        }
    }
    var showCreate by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var projectName by remember { mutableStateOf("") }
    var projectDescription by remember { mutableStateOf("") }
    var projectLocation by remember { mutableStateOf("") }
    var editProject by remember { mutableStateOf<SiteProject?>(null) }
    var showDeleteProjectConfirm by remember { mutableStateOf(false) }
    val activeProjects = db.projects()
    val archivedProjects = db.projects(includeArchived = true).filter { it.archived }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (settingsPage == "Overview") "More & Settings" else settingsPage, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        if (settingsPage == "Overview") {
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Choose how Site Diary looks on this device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                listOf("system" to "Adaptive (follow device)", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onThemeModeChanged(value) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = themeMode == value, onClick = { onThemeModeChanged(value) })
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("High visibility", style = MaterialTheme.typography.titleSmall)
                        Text("Stronger contrast for bright outdoor conditions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = highVisibility, onCheckedChange = onHighVisibilityChanged, enabled = themeMode != "dark")
                }
                if (themeMode == "dark" && highVisibility) {
                    Text("High visibility is available in light and adaptive-light mode.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Card(onClick = { showCreate = true }) {
            ListItem(headlineContent = { Text("Project management") }, supportingContent = { Text("${activeProjects.size} active projects · Create, edit and archive sites") }, leadingContent = { Icon(Icons.Default.Business, null) }, trailingContent = { Icon(Icons.Default.Add, null) })
        }
        activeProjects.forEach { project ->
            Card {
                ListItem(
                    headlineContent = { Text(project.name) },
                    supportingContent = { Text(listOf(project.location, project.description).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No project details" }) },
                    leadingContent = { Icon(Icons.Default.Construction, null) },
                    trailingContent = { Row { IconButton(onClick = { editProject = project; projectName = project.name; projectDescription = project.description; projectLocation = project.location }) { Icon(Icons.Default.Edit, "Edit project") }; IconButton(onClick = { if (activeProjects.size > 1) { db.archiveProject(project.id); onProjectsChanged() } }) { Icon(Icons.Default.Archive, "Archive project") } } }
                )
            }
        }
        TextButton(onClick = { showArchived = !showArchived }) { Text(if (showArchived) "Hide archived projects" else "Show archived projects (${archivedProjects.size})") }
        if (showArchived) archivedProjects.forEach { project -> ListItem(headlineContent = { Text(project.name) }, supportingContent = { Text("Archived project") }, trailingContent = { TextButton(onClick = { db.restoreProject(project.id); onProjectsChanged() }) { Text("Restore") } }) }
        Card(onClick = { settingsPage = "Sync" }) {
            ListItem(
                headlineContent = { Text("Synchronization") },
                supportingContent = { Text("Server connection, sync status and conflict handling") },
                leadingContent = { Icon(Icons.Default.CloudSync, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { Icon(Icons.Default.ChevronRight, null) }
            )
        }
        Card(onClick = { settingsPage = "Local Backup" }) {
            ListItem(
                headlineContent = { Text("Local backup") },
                supportingContent = { Text("Backup folder, schedule, retention and restore") },
                leadingContent = { Icon(Icons.Default.FolderZip, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { Icon(Icons.Default.ChevronRight, null) }
            )
        }
        Card(onClick = { showSupplierDirectory = true }) {
            ListItem(headlineContent = { Text("Supplier directory") }, supportingContent = { Text("Manage supplier contacts and see materials supplied to this project") }, leadingContent = { Icon(Icons.Default.Store, null) }, trailingContent = { Icon(Icons.Default.ChevronRight, null) })
        }
        Text("Project data is isolated locally. Switching projects changes the journal, resource totals, reports and search results.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { settingsPage = "Overview" }) { Icon(Icons.Default.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("Settings") }
            }
            SyncHubSettingsCard(
                db = db,
                context = context,
                page = settingsPage,
                onManualBackup = { backupLauncher.launch("site-diary-backup-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())}.zip") },
                onRestore = { confirmRestore = true },
                backupBusy = backupBusy,
                backupMessage = backupMessage
            )
        }
    }
    if (showSupplierDirectory) {
        val suppliers = remember(projectId, supplierRefresh) { db.supplierDirectory(projectId) }
        AlertDialog(
            onDismissRequest = { showSupplierDirectory = false },
            title = { Text("Supplier directory") },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = ""; showSupplierEditor = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add supplier") }
                    OutlinedTextField(supplierDirectoryQuery, { supplierDirectoryQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Find supplier") }, leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = { if (supplierDirectoryQuery.isNotBlank()) IconButton(onClick = { supplierDirectoryQuery = "" }) { Icon(Icons.Default.Close, "Clear") } })
                    val visibleSuppliers = suppliers.filter { it.name.contains(supplierDirectoryQuery, true) || it.phone.contains(supplierDirectoryQuery, true) || it.materials.contains(supplierDirectoryQuery, true) }
                    if (visibleSuppliers.isEmpty()) Text(if (suppliers.isEmpty()) "No suppliers recorded yet. Add one here or enter a supplier while creating a resource." else "No suppliers match this search.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleSuppliers, key = { it.name }) { item ->
                            Card(onClick = { supplierDetailName = item.name }) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.name, fontWeight = FontWeight.SemiBold)
                                            if (item.phone.isNotBlank()) Text(item.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { editingSupplier = item.name; supplierName = item.name; supplierPhone = item.phone; supplierNotes = item.notes; showSupplierEditor = true }) { Icon(Icons.Default.Edit, "Edit supplier") }
                                        IconButton(onClick = { deleteSupplier = item.name }) { Icon(Icons.Default.DeleteOutline, "Remove supplier contact") }
                                    }
                                    Text(if (item.materialCount > 0) "${item.materialCount} supply record(s) · Last supplied ${item.lastUsed}" else "No deliveries recorded in this project", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (item.materials.isNotBlank()) Text("Materials: ${item.materials}", style = MaterialTheme.typography.bodySmall)
                                    Text("View supply history →", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSupplierDirectory = false }) { Text("Done") } }
        )
    }
    supplierDetailName?.let { selectedSupplier ->
        val history = remember(projectId, selectedSupplier, supplierRefresh) { db.intelligentSearch(projectId, selectedSupplier, "Supplier") }
        val totalSpend = history.sumOf { it.amount ?: 0.0 }
        AlertDialog(
            onDismissRequest = { supplierDetailName = null },
            title = { Text(selectedSupplier) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 500.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Supply history · ${history.size} record(s)", style = MaterialTheme.typography.titleSmall)
                    Text("Recorded purchase value  ₹${String.format(Locale.getDefault(), "%,.2f", totalSpend)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    if (history.isEmpty()) Text("No supply records are linked to this supplier in the active project.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(history, key = { it.resourceId }) { record ->
                            Card(onClick = { supplierDetailName = null; showSupplierDirectory = false; onEditJournal(record.journalId) }) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(record.resourceName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                        Text(record.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Text("${record.quantity} ${record.unit} · ${record.category}", style = MaterialTheme.typography.bodySmall)
                                    if (record.amount != null) Text("₹${String.format(Locale.getDefault(), "%,.2f", record.amount)}", style = MaterialTheme.typography.labelMedium)
                                    if (record.description.isNotBlank()) Text(record.description, maxLines = 2, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { supplierDetailName = null }) { Text("Done") } }
        )
    }
    if (showSupplierEditor) {
        AlertDialog(onDismissRequest = { showSupplierEditor = false; editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = "" },
            title = { Text(if (editingSupplier == null) "Add supplier" else "Edit supplier") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(supplierName, { supplierName = it }, label = { Text("Supplier name *") }, singleLine = true)
                OutlinedTextField(supplierPhone, { supplierPhone = it }, label = { Text("Phone number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(supplierNotes, { supplierNotes = it }, label = { Text("Notes") }, minLines = 2)
            } },
            confirmButton = { TextButton(onClick = { if (supplierName.isNotBlank()) { db.saveSupplierContact(supplierName, supplierPhone, supplierNotes); supplierRefresh++; showSupplierEditor = false; editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = "" } }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showSupplierEditor = false; editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = "" }) { Text("Cancel") } })
    }
    if (deleteSupplier != null) AlertDialog(onDismissRequest = { deleteSupplier = null }, title = { Text("Remove supplier contact?") }, text = { Text("This removes the saved contact details for ${deleteSupplier}. Historical resource records remain unchanged.") }, confirmButton = { TextButton(onClick = { db.deleteSupplierContact(deleteSupplier!!); deleteSupplier = null; supplierRefresh++ }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Remove") } }, dismissButton = { TextButton(onClick = { deleteSupplier = null }) { Text("Cancel") } })
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore a Site Diary backup?") },
            text = { Text("Choose a Site Diary ZIP backup. Restoring replaces all current projects, journals, resources and attachments on this device. Back up your current data first if you may need it.") },
            confirmButton = { TextButton(onClick = { confirmRestore = false; restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Choose backup") } },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } }
        )
    }
    if (showCreate || editProject != null) {
        val editing = editProject
        AlertDialog(
            onDismissRequest = { showCreate = false; editProject = null },
            title = { Text(if (editing == null) "Create project" else "Edit project") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(projectName, { projectName = it }, label = { Text("Project name *") }, singleLine = true)
                OutlinedTextField(projectLocation, { projectLocation = it }, label = { Text("Location / address") }, singleLine = true)
                OutlinedTextField(projectDescription, { projectDescription = it }, label = { Text("Description") }, minLines = 2)
            } },
            confirmButton = { TextButton(onClick = {
                if (projectName.isNotBlank()) {
                    if (editing == null) db.createProject(projectName, projectDescription, projectLocation)
                    else db.updateProject(editing.id, projectName, projectDescription, projectLocation)
                    onProjectsChanged(); showCreate = false; editProject = null
                    projectName = ""; projectDescription = ""; projectLocation = ""
                }
            }) { Text("Save") } },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (editing != null && activeProjects.size > 1) TextButton(onClick = { showDeleteProjectConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
                    TextButton(onClick = { showCreate = false; editProject = null }) { Text("Cancel") }
                }
            }
        )
    }
    if (showDeleteProjectConfirm && editProject != null) {
        val deleting = editProject!!
        AlertDialog(
            onDismissRequest = { showDeleteProjectConfirm = false },
            title = { Text("Delete ${deleting.name}?") },
            text = { Text("This permanently deletes this project, all its journals and all resource records. This cannot be undone.") },
            confirmButton = { TextButton(onClick = {
                db.deleteProject(deleting.id)
                showDeleteProjectConfirm = false; editProject = null
                onProjectsChanged()
            }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete project") } },
            dismissButton = { TextButton(onClick = { showDeleteProjectConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SyncHubSettingsCard(
    db: SiteDatabase,
    context: Context,
    page: String,
    onManualBackup: () -> Unit,
    onRestore: () -> Unit,
    backupBusy: Boolean,
    backupMessage: String
) {
    val initial = remember { runCatching { SyncCredentialStore.read(context) }.getOrDefault(com.sitediary.app.sync.SyncCredentials("", "", "")) }
    var serverUrl by remember { mutableStateOf(initial.serverUrl) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var busy by remember { mutableStateOf(false) }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Offline-first mode · Sync runs when a network is available.") }
    var conflictCount by remember { mutableIntStateOf(runCatching { SyncClient(context, db).pendingConflictCount() }.getOrDefault(0)) }
    val syncPrefs = remember { context.getSharedPreferences("site_diary_sync", Context.MODE_PRIVATE) }
    var lastSyncAt by remember { mutableLongStateOf(syncPrefs.getLong("last_sync_at", 0L)) }
    var lastPushed by remember { mutableIntStateOf(syncPrefs.getInt("last_pushed", 0)) }
    var lastPulled by remember { mutableIntStateOf(syncPrefs.getInt("last_pulled", 0)) }
    val backupPrefs = remember { context.getSharedPreferences("local_backup_preferences", Context.MODE_PRIVATE) }
    var autoBackup by remember { mutableStateOf(backupPrefs.getBoolean("enabled", false)) }
    var intervalHours by remember { mutableIntStateOf(backupPrefs.getInt("interval_hours", 24)) }
    var keepCount by remember { mutableIntStateOf(backupPrefs.getInt("keep_count", 10)) }
    var backupSettingsMessage by remember { mutableStateOf("") }
    var backupDirectoryUri by remember { mutableStateOf(backupPrefs.getString("directory_uri", null)) }
    val scope = rememberCoroutineScope()
    val directoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                backupPrefs.edit().putString("directory_uri", uri.toString()).apply()
                backupDirectoryUri = uri.toString()
                backupSettingsMessage = "Automatic backups will be saved in the selected folder."
            }.onFailure { backupSettingsMessage = "Could not access selected folder: ${it.message}" }
        }
    }
    val backupFiles = remember(backupSettingsMessage, backupBusy, backupDirectoryUri) {
        if (backupDirectoryUri.isNullOrBlank()) {
            java.io.File(context.filesDir, "local_backups").listFiles { file -> file.isFile && file.name.endsWith(".zip") }
                ?.sortedByDescending { it.lastModified() }.orEmpty()
        } else {
            runCatching {
                androidx.documentfile.provider.DocumentFile.fromTreeUri(context, Uri.parse(backupDirectoryUri))
                    ?.listFiles()?.filter { it.isFile && it.name?.startsWith("site-diary-auto-", true) == true && it.name?.endsWith(".zip", true) == true }
                    .orEmpty()
            }.getOrDefault(emptyList())
        }
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Sync, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (page == "Sync") "Synchronization" else "Local backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(if (page == "Sync") "Server connection, sync status and conflict handling" else "Scheduled device backups, folder selection and restore", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            if (page == "Sync") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (busy) Icons.Default.Sync else if (status.contains("failed", true)) Icons.Default.Warning else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (status.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (busy) "Synchronization in progress" else if (lastSyncAt > 0L) "Last sync completed" else "Waiting for first sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(if (lastSyncAt > 0L) "${SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault()).format(Date(lastSyncAt))}" else "Your data stays available offline on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)).padding(10.dp)) {
                            Text("Uploaded", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(lastPushed.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Column(Modifier.weight(1f).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)).padding(10.dp)) {
                            Text("Downloaded", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(lastPulled.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Column(Modifier.weight(1f).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)).padding(10.dp)) {
                            Text("Conflicts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(conflictCount.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = if (conflictCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            Text("Server synchronization", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(serverUrl, { serverUrl = it }, label = { Text("Server URL") }, placeholder = { Text("https://sync.example.com") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    runCatching { SyncCredentialStore.save(context, serverUrl, username, password); SyncScheduler.schedule(context) }
                        .onSuccess { status = "Connection settings saved securely on this device." }
                        .onFailure { status = "Could not securely save credentials: ${it.message}" }
                }, enabled = !busy) { Text("Save settings") }
                Button(onClick = {
                    if (serverUrl.isBlank() || username.isBlank() || password.isBlank()) status = "Enter the server URL, username and password first."
                    else {
                        busy = true
                        scope.launch {
                            status = try {
                                SyncCredentialStore.save(context, serverUrl, username, password)
                                val result = withContext(Dispatchers.IO) { SyncClient(context, db).sync(serverUrl, username, password) }
                                conflictCount = SyncClient(context, db).pendingConflictCount()
                                lastSyncAt = syncPrefs.getLong("last_sync_at", 0L)
                                lastPushed = syncPrefs.getInt("last_pushed", 0)
                                lastPulled = syncPrefs.getInt("last_pulled", 0)
                                "Synced · ${result.pushed} uploaded · ${result.pulled} downloaded · ${result.conflicts} conflicts"
                            } catch (e: Exception) { "Sync failed: ${e.message ?: "Connection error"}" }
                            busy = false
                        }
                    }
                }, enabled = !busy) { Icon(Icons.Default.Sync, null); Spacer(Modifier.width(6.dp)); Text("Sync now") }
            }
            OutlinedButton(onClick = { showDisconnectConfirm = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Logout, null); Spacer(Modifier.width(8.dp)); Text("Log out of sync server")
            }
            if (showDisconnectConfirm) {
                AlertDialog(
                    onDismissRequest = { showDisconnectConfirm = false },
                    title = { Text("Disconnect sync server?") },
                    text = { Text("This removes the saved server URL and login from this device and stops automatic server sync. Your local projects, journals and backups will remain on this device.") },
                    confirmButton = {
                        TextButton(onClick = {
                            SyncCredentialStore.clear(context)
                            SyncScheduler.stopSync(context)
                            serverUrl = ""; username = ""; password = ""
                            showDisconnectConfirm = false
                            status = "Logged out of sync server. Local data remains on this device."
                        }) { Text("Log out") }
                    },
                    dismissButton = { TextButton(onClick = { showDisconnectConfirm = false }) { Text("Cancel") } }
                )
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (conflictCount > 0) {
                Text("$conflictCount unresolved conflict(s)", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = {
                    val resolved = SyncClient(context, db).resolveAllConflictsKeepLocal()
                    conflictCount = SyncClient(context, db).pendingConflictCount()
                    status = "$resolved conflict(s) marked to keep this device's version. Tap Sync now to retry."
                }, enabled = !busy) { Text("Keep this device's version") }
            }
            Text("Automatic sync is scheduled when connected to a network. Use HTTPS outside your trusted LAN.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (page == "Local Backup") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderZip, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Local backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(if (backupDirectoryUri.isNullOrBlank()) "Choose a folder for scheduled backups" else "Scheduled backups use your selected folder", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = autoBackup, onCheckedChange = { enabled ->
                    autoBackup = enabled
                    backupPrefs.edit().putBoolean("enabled", enabled).apply()
                    SyncScheduler.scheduleLocalBackup(context)
                    backupSettingsMessage = if (enabled) "Scheduled local backup enabled." else "Scheduled local backup paused."
                })
            }
            OutlinedButton(onClick = { directoryPicker.launch(backupDirectoryUri?.let(Uri::parse)) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text(if (backupDirectoryUri.isNullOrBlank()) "Choose backup folder" else "Change backup folder")
            }
            Text(
                if (backupDirectoryUri.isNullOrBlank()) "Current location: app-private storage (choose a folder to save backups somewhere accessible, such as Documents or an SD card)."
                else "Selected folder: ${runCatching { androidx.documentfile.provider.DocumentFile.fromTreeUri(context, Uri.parse(backupDirectoryUri))?.name }.getOrNull() ?: "Unavailable"}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Backup interval", style = MaterialTheme.typography.labelMedium)
                    var intervalMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { intervalMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(if (intervalHours == 1) "Every hour" else "Every $intervalHours hours") }
                        DropdownMenu(expanded = intervalMenu, onDismissRequest = { intervalMenu = false }) {
                            listOf(1, 6, 12, 24).forEach { hours -> DropdownMenuItem(text = { Text(if (hours == 1) "Every hour" else "Every $hours hours") }, onClick = { intervalHours = hours; intervalMenu = false }) }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("Backups to keep", style = MaterialTheme.typography.labelMedium)
                    var keepMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { keepMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("$keepCount copies") }
                        DropdownMenu(expanded = keepMenu, onDismissRequest = { keepMenu = false }) {
                            listOf(3, 5, 10, 15, 20, 30).forEach { count -> DropdownMenuItem(text = { Text("$count backups") }, onClick = { keepCount = count; keepMenu = false }) }
                        }
                    }
                }
            }
            OutlinedButton(onClick = {
                backupPrefs.edit().putInt("interval_hours", intervalHours).putInt("keep_count", keepCount).putBoolean("enabled", autoBackup).apply()
                SyncScheduler.scheduleLocalBackup(context)
                backupSettingsMessage = "Backup schedule saved."
            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Save, null); Spacer(Modifier.width(6.dp)); Text("Save backup schedule") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onManualBackup, enabled = !backupBusy, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Backup, null); Spacer(Modifier.width(6.dp)); Text("Back up now") }
                OutlinedButton(onClick = onRestore, enabled = !backupBusy, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Restore, null); Spacer(Modifier.width(6.dp)); Text("Restore") }
            }
            OutlinedButton(onClick = { SyncScheduler.backupNow(context); backupSettingsMessage = "A local backup has been queued." }, enabled = autoBackup && !backupBusy, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(6.dp)); Text("Run scheduled backup now")
            }
            if (backupBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (backupMessage.isNotBlank()) Text(backupMessage, style = MaterialTheme.typography.bodySmall, color = if (backupMessage.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            if (backupSettingsMessage.isNotBlank()) Text(backupSettingsMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Text("${backupFiles.size} automatic backup(s) in the selected location · Keeping the newest $keepCount. Android remembers folder access across restarts; if access is revoked or the folder is removed, choose it again.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}



@Composable
private fun SettingsRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card { ListItem(headlineContent = { Text(title) }, supportingContent = { Text(subtitle) }, leadingContent = { Icon(icon, null) }, trailingContent = { Icon(Icons.Default.ChevronRight, null) }) }
}

@Composable
private fun EmptyState(title: String, detail: String) {
    Card { Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) { Icon(Icons.Default.Inbox, null, tint = MaterialTheme.colorScheme.secondary); Text(title, fontWeight = FontWeight.SemiBold); Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
}
