package com.sitediary.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.sitediary.app.data.LocalBackupManager
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.SiteProject
import com.sitediary.app.sync.SyncClient
import com.sitediary.app.sync.SyncCredentialStore
import com.sitediary.app.sync.SyncCredentials
import com.sitediary.app.sync.SyncScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    db: SiteDatabase,
    @Suppress("UNUSED_PARAMETER") preferences: SharedPreferences,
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

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (settingsPage == "Overview") "More & Settings" else settingsPage,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold
        )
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
            Card(onClick = { showCreate = true }, modifier = Modifier.testTag("create_project_card")) {
                ListItem(
                    headlineContent = { Text("Project management") },
                    supportingContent = { Text("${activeProjects.size} active projects · Create, edit and archive sites") },
                    leadingContent = { Icon(Icons.Default.Business, null) },
                    trailingContent = { Icon(Icons.Default.Add, null) }
                )
            }
            activeProjects.forEach { project ->
                Card {
                    ListItem(
                        headlineContent = { Text(project.name) },
                        supportingContent = { Text(listOf(project.location, project.description).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No project details" }) },
                        leadingContent = { Icon(Icons.Default.Construction, null) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = {
                                    editProject = project; projectName = project.name
                                    projectDescription = project.description; projectLocation = project.location
                                }) { Icon(Icons.Default.Edit, "Edit project") }
                                IconButton(onClick = {
                                    if (activeProjects.size > 1) { db.archiveProject(project.id); onProjectsChanged() }
                                }) { Icon(Icons.Default.Archive, "Archive project") }
                            }
                        }
                    )
                }
            }
            TextButton(onClick = { showArchived = !showArchived }) {
                Text(if (showArchived) "Hide archived projects" else "Show archived projects (${archivedProjects.size})")
            }
            if (showArchived) archivedProjects.forEach { project ->
                ListItem(
                    headlineContent = { Text(project.name) },
                    supportingContent = { Text("Archived project") },
                    trailingContent = { TextButton(onClick = { db.restoreProject(project.id); onProjectsChanged() }) { Text("Restore") } }
                )
            }
            Card(onClick = { settingsPage = "Sync" }, modifier = Modifier.testTag("sync_settings_card")) {
                ListItem(
                    headlineContent = { Text("Synchronization") },
                    supportingContent = { Text("Server connection, sync status and conflict handling") },
                    leadingContent = { Icon(Icons.Default.CloudSync, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Icon(Icons.Default.ChevronRight, null) }
                )
            }
            Card(onClick = { settingsPage = "Local Backup" }, modifier = Modifier.testTag("backup_settings_card")) {
                ListItem(
                    headlineContent = { Text("Local backup") },
                    supportingContent = { Text("Backup folder, schedule, retention and restore") },
                    leadingContent = { Icon(Icons.Default.FolderZip, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { Icon(Icons.Default.ChevronRight, null) }
                )
            }
            Card(onClick = { showSupplierDirectory = true }, modifier = Modifier.testTag("supplier_directory_card")) {
                ListItem(
                    headlineContent = { Text("Supplier directory") },
                    supportingContent = { Text("Manage supplier contacts and see materials supplied to this project") },
                    leadingContent = { Icon(Icons.Default.Store, null) },
                    trailingContent = { Icon(Icons.Default.ChevronRight, null) }
                )
            }
            Text(
                "Project data is isolated locally. Switching projects changes the journal, resource totals, reports and search results.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { settingsPage = "Overview" }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("Settings")
                }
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
                    Button(onClick = { editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = ""; showSupplierEditor = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add supplier")
                    }
                    OutlinedTextField(
                        supplierDirectoryQuery, { supplierDirectoryQuery = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Find supplier") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (supplierDirectoryQuery.isNotBlank()) {
                                IconButton(onClick = { supplierDirectoryQuery = "" }) { Icon(Icons.Default.Close, "Clear") }
                            }
                        }
                    )
                    val visibleSuppliers = suppliers.filter {
                        it.name.contains(supplierDirectoryQuery, true) || it.phone.contains(supplierDirectoryQuery, true) || it.materials.contains(supplierDirectoryQuery, true)
                    }
                    if (visibleSuppliers.isEmpty()) {
                        Text(
                            if (suppliers.isEmpty()) "No suppliers recorded yet. Add one here or enter a supplier while creating a resource."
                            else "No suppliers match this search.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleSuppliers, key = { it.name }) { item ->
                            Card(onClick = { supplierDetailName = item.name }) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.name, fontWeight = FontWeight.SemiBold)
                                            if (item.phone.isNotBlank()) Text(item.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = {
                                            editingSupplier = item.name; supplierName = item.name
                                            supplierPhone = item.phone; supplierNotes = item.notes; showSupplierEditor = true
                                        }) { Icon(Icons.Default.Edit, "Edit supplier") }
                                        IconButton(onClick = { deleteSupplier = item.name }) { Icon(Icons.Default.DeleteOutline, "Remove supplier contact") }
                                    }
                                    Text(
                                        if (item.materialCount > 0) "${item.materialCount} supply record(s) · Last supplied ${item.lastUsed}"
                                        else "No deliveries recorded in this project",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
        AlertDialog(
            onDismissRequest = { showSupplierEditor = false; editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = "" },
            title = { Text(if (editingSupplier == null) "Add supplier" else "Edit supplier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(supplierName, { supplierName = it }, label = { Text("Supplier name *") }, singleLine = true)
                    OutlinedTextField(supplierPhone, { supplierPhone = it }, label = { Text("Phone number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(supplierNotes, { supplierNotes = it }, label = { Text("Notes") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (supplierName.isNotBlank()) {
                        db.saveSupplierContact(supplierName, supplierPhone, supplierNotes)
                        supplierRefresh++; showSupplierEditor = false; editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = ""
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSupplierEditor = false; editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = "" }) { Text("Cancel") }
            }
        )
    }

    if (deleteSupplier != null) {
        AlertDialog(
            onDismissRequest = { deleteSupplier = null },
            title = { Text("Remove supplier contact?") },
            text = { Text("This removes the saved contact details for $deleteSupplier. Historical resource records remain unchanged.") },
            confirmButton = {
                TextButton(
                    onClick = { db.deleteSupplierContact(deleteSupplier!!); deleteSupplier = null; supplierRefresh++ },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { deleteSupplier = null }) { Text("Cancel") } }
        )
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore a Site Diary backup?") },
            text = { Text("Choose a Site Diary ZIP backup. Restoring replaces all current projects, journals, resources and attachments on this device. Back up your current data first if you may need it.") },
            confirmButton = {
                TextButton(
                    onClick = { confirmRestore = false; restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Choose backup") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } }
        )
    }

    if (showCreate || editProject != null) {
        val editing = editProject
        AlertDialog(
            onDismissRequest = { showCreate = false; editProject = null },
            title = { Text(if (editing == null) "Create project" else "Edit project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(projectName, { projectName = it }, label = { Text("Project name *") }, singleLine = true)
                    OutlinedTextField(projectLocation, { projectLocation = it }, label = { Text("Location / address") }, singleLine = true)
                    OutlinedTextField(projectDescription, { projectDescription = it }, label = { Text("Description") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (projectName.isNotBlank()) {
                        if (editing == null) db.createProject(projectName, projectDescription, projectLocation)
                        else db.updateProject(editing.id, projectName, projectDescription, projectLocation)
                        onProjectsChanged(); showCreate = false; editProject = null
                        projectName = ""; projectDescription = ""; projectLocation = ""
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (editing != null && activeProjects.size > 1) {
                        TextButton(onClick = { showDeleteProjectConfirm = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                            Text("Delete")
                        }
                    }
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
            confirmButton = {
                TextButton(
                    onClick = { db.deleteProject(deleting.id); showDeleteProjectConfirm = false; editProject = null; onProjectsChanged() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete project") }
            },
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
    val initial = remember { runCatching { SyncCredentialStore.read(context) }.getOrDefault(SyncCredentials("", "", "")) }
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
            File(context.filesDir, "local_backups").listFiles { file -> file.isFile && file.name.endsWith(".zip") }
                ?.sortedByDescending { it.lastModified() }.orEmpty()
        } else {
            runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(backupDirectoryUri))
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
                    Text(
                        if (page == "Sync") "Server connection, sync status and conflict handling" else "Scheduled device backups, folder selection and restore",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            if (page == "Sync") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (busy) Icons.Default.Sync else if (status.contains("failed", true)) Icons.Default.Warning else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (status.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (busy) "Synchronization in progress" else if (lastSyncAt > 0L) "Last sync completed" else "Waiting for first sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (lastSyncAt > 0L) SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault()).format(Date(lastSyncAt))
                                    else "Your data stays available offline on this device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                                Text(
                                    conflictCount.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (conflictCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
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
                    }, enabled = !busy, modifier = Modifier.testTag("sync_now_button")) {
                        Icon(Icons.Default.Sync, null); Spacer(Modifier.width(6.dp)); Text("Sync now")
                    }
                }
                OutlinedButton(onClick = { showDisconnectConfirm = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null); Spacer(Modifier.width(8.dp)); Text("Log out of sync server")
                }
                if (showDisconnectConfirm) {
                    AlertDialog(
                        onDismissRequest = { showDisconnectConfirm = false },
                        title = { Text("Disconnect sync server?") },
                        text = { Text("This removes the saved server URL and login from this device and stops automatic server sync. Your local projects, journals and backups will remain on this device.") },
                        confirmButton = {
                            TextButton(onClick = {
                                SyncCredentialStore.clear(context); SyncScheduler.stopSync(context)
                                serverUrl = ""; username = ""; password = ""; showDisconnectConfirm = false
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
                        Text(
                            if (backupDirectoryUri.isNullOrBlank()) "Choose a folder for scheduled backups" else "Scheduled backups use your selected folder",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoBackup, onCheckedChange = { enabled ->
                        autoBackup = enabled
                        backupPrefs.edit().putBoolean("enabled", enabled).apply()
                        SyncScheduler.scheduleLocalBackup(context)
                        backupSettingsMessage = if (enabled) "Scheduled local backup enabled." else "Scheduled local backup paused."
                    })
                }
                OutlinedButton(onClick = { directoryPicker.launch(backupDirectoryUri?.let(Uri::parse)) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(6.dp))
                    Text(if (backupDirectoryUri.isNullOrBlank()) "Choose backup folder" else "Change backup folder")
                }
                Text(
                    if (backupDirectoryUri.isNullOrBlank()) "Current location: app-private storage (choose a folder to save backups somewhere accessible, such as Documents or an SD card)."
                    else "Selected folder: ${runCatching { DocumentFile.fromTreeUri(context, Uri.parse(backupDirectoryUri))?.name }.getOrNull() ?: "Unavailable"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Backup interval", style = MaterialTheme.typography.labelMedium)
                        var intervalMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { intervalMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (intervalHours == 1) "Every hour" else "Every $intervalHours hours")
                            }
                            DropdownMenu(expanded = intervalMenu, onDismissRequest = { intervalMenu = false }) {
                                listOf(1, 6, 12, 24).forEach { hours ->
                                    DropdownMenuItem(text = { Text(if (hours == 1) "Every hour" else "Every $hours hours") }, onClick = { intervalHours = hours; intervalMenu = false })
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Backups to keep", style = MaterialTheme.typography.labelMedium)
                        var keepMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { keepMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("$keepCount copies") }
                            DropdownMenu(expanded = keepMenu, onDismissRequest = { keepMenu = false }) {
                                listOf(3, 5, 10, 15, 20, 30).forEach { count ->
                                    DropdownMenuItem(text = { Text("$count backups") }, onClick = { keepCount = count; keepMenu = false })
                                }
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
                    Button(onClick = onManualBackup, enabled = !backupBusy, modifier = Modifier.weight(1f).testTag("backup_now_button")) {
                        Icon(Icons.Default.Backup, null); Spacer(Modifier.width(6.dp)); Text("Back up now")
                    }
                    OutlinedButton(onClick = onRestore, enabled = !backupBusy, modifier = Modifier.weight(1f).testTag("restore_backup_button")) {
                        Icon(Icons.Default.Restore, null); Spacer(Modifier.width(6.dp)); Text("Restore")
                    }
                }
                OutlinedButton(onClick = { SyncScheduler.backupNow(context); backupSettingsMessage = "A local backup has been queued." }, enabled = autoBackup && !backupBusy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(6.dp)); Text("Run scheduled backup now")
                }
                if (backupBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (backupMessage.isNotBlank()) Text(backupMessage, style = MaterialTheme.typography.bodySmall, color = if (backupMessage.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                if (backupSettingsMessage.isNotBlank()) Text(backupSettingsMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    "${backupFiles.size} automatic backup(s) in the selected location · Keeping the newest $keepCount. Android remembers folder access across restarts; if access is revoked or the folder is removed, choose it again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
