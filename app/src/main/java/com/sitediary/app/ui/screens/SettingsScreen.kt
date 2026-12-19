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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.sitediary.app.data.LocalBackupManager
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.SiteProject
import com.sitediary.app.sync.SyncClient
import com.sitediary.app.sync.SyncCredentialStore
import com.sitediary.app.sync.SyncCredentials
import com.sitediary.app.sync.SyncScheduler
import com.sitediary.app.ui.components.IconBadge
import com.sitediary.app.ui.components.SectionHeader
import com.sitediary.app.ui.components.formatCurrency
import com.sitediary.app.ui.components.formatQuantity
import com.sitediary.app.ui.theme.subtleBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (settingsPage == "Overview") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("More & Settings", style = MaterialTheme.typography.headlineMedium)
                Text("Customize appearance, manage sites, backups, and sync.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Appearance group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APPEARANCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
                Card(
                    shape = RoundedCornerShape(18.dp),
                    border = subtleBorder(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconBadge(Icons.Outlined.Palette, size = 38.dp, iconSize = 19.dp)
                            Column(Modifier.weight(1f)) {
                                Text("Theme", style = MaterialTheme.typography.titleMedium)
                                Text("Choose light, dark, or match device", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEachIndexed { index, (value, label) ->
                                SegmentedButton(
                                    selected = themeMode == value,
                                    onClick = { onThemeModeChanged(value) },
                                    shape = SegmentedButtonDefaults.itemShape(index, 3)
                                ) { Text(label) }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("High visibility", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (themeMode == "dark") "Available in System or Light mode"
                                    else "Stronger contrast for bright sunlight",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = highVisibility,
                                onCheckedChange = onHighVisibilityChanged,
                                enabled = themeMode != "dark"
                            )
                        }
                    }
                }
            }

            // Projects group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Projects",
                    subtitle = "${activeProjects.size} active site(s)",
                    trailing = {
                        TextButton(onClick = { showCreate = true }, modifier = Modifier.testTag("create_project_card")) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New project")
                        }
                    }
                )
                Card(
                    shape = RoundedCornerShape(18.dp),
                    border = subtleBorder(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Column {
                        activeProjects.forEachIndexed { index, project ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconBadge(
                                    icon = Icons.Outlined.Construction,
                                    containerColor = if (project.id == projectId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = if (project.id == projectId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
                                    size = 38.dp,
                                    iconSize = 19.dp
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(project.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (project.id == projectId) {
                                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                                                Text(
                                                    "Active",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        listOf(project.location, project.description).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No project details" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = {
                                    editProject = project; projectName = project.name
                                    projectDescription = project.description; projectLocation = project.location
                                }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit project") }
                                IconButton(
                                    onClick = { db.archiveProject(project.id); onProjectsChanged() },
                                    enabled = activeProjects.size > 1
                                ) {
                                    Icon(
                                        Icons.Outlined.Archive,
                                        contentDescription = "Archive project",
                                        tint = if (activeProjects.size > 1) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    )
                                }
                            }
                        }
                    }
                }
                if (archivedProjects.isNotEmpty() || showArchived) {
                    TextButton(onClick = { showArchived = !showArchived }) {
                        Text(if (showArchived) "Hide archived projects" else "Show archived projects (${archivedProjects.size})")
                    }
                    if (showArchived) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            border = subtleBorder(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column {
                                archivedProjects.forEachIndexed { index, project ->
                                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(project.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text("Archived", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { db.restoreProject(project.id); onProjectsChanged() }) { Text("Restore") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Data & Sync group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DATA & DIRECTORY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
                Card(
                    shape = RoundedCornerShape(18.dp),
                    border = subtleBorder(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    Column {
                        SettingsRowItem(
                            icon = Icons.Outlined.CloudSync,
                            title = "Synchronization",
                            subtitle = "Server connection, sync status & conflicts",
                            modifier = Modifier.testTag("sync_settings_card"),
                            onClick = { settingsPage = "Sync" }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 14.dp))
                        SettingsRowItem(
                            icon = Icons.Outlined.FolderZip,
                            title = "Local backup",
                            subtitle = "Backup folder, schedule, retention & restore",
                            modifier = Modifier.testTag("backup_settings_card"),
                            onClick = { settingsPage = "Local Backup" }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 14.dp))
                        SettingsRowItem(
                            icon = Icons.Outlined.Store,
                            title = "Supplier directory",
                            subtitle = "Contacts & material delivery history",
                            modifier = Modifier.testTag("supplier_directory_card"),
                            onClick = { showSupplierDirectory = true }
                        )
                    }
                }
            }

            Text(
                "Project data is stored locally and isolated per site. Switching projects updates journals, totals, reports, and search.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { settingsPage = "Overview" }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settings")
                }
            }
            Text(settingsPage, style = MaterialTheme.typography.headlineMedium)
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
        Spacer(Modifier.height(8.dp))
    }

    if (showSupplierDirectory) {
        val suppliers = remember(projectId, supplierRefresh) { db.supplierDirectory(projectId) }
        AlertDialog(
            onDismissRequest = { showSupplierDirectory = false },
            title = { Text("Supplier directory") },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 500.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { editingSupplier = null; supplierName = ""; supplierPhone = ""; supplierNotes = ""; showSupplierEditor = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add supplier")
                    }
                    OutlinedTextField(
                        supplierDirectoryQuery, { supplierDirectoryQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        label = { Text("Find supplier") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (supplierDirectoryQuery.isNotBlank()) {
                                IconButton(onClick = { supplierDirectoryQuery = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Clear") }
                            }
                        }
                    )
                    val visibleSuppliers = suppliers.filter {
                        it.name.contains(supplierDirectoryQuery, true) || it.phone.contains(supplierDirectoryQuery, true) || it.materials.contains(supplierDirectoryQuery, true)
                    }
                    if (visibleSuppliers.isEmpty()) {
                        Text(
                            if (suppliers.isEmpty()) "No suppliers recorded yet. Add one here or while creating a resource."
                            else "No suppliers match this search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleSuppliers, key = { it.name }) { item ->
                            Card(
                                onClick = { supplierDetailName = item.name },
                                shape = RoundedCornerShape(14.dp),
                                border = subtleBorder(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (item.phone.isNotBlank()) Text(item.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = {
                                            editingSupplier = item.name; supplierName = item.name
                                            supplierPhone = item.phone; supplierNotes = item.notes; showSupplierEditor = true
                                        }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit supplier") }
                                        IconButton(onClick = { deleteSupplier = item.name }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove supplier contact", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    Text(
                                        if (item.materialCount > 0) "${item.materialCount} supply record(s) · Last ${item.lastUsed}"
                                        else "No deliveries recorded in this project",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.materials.isNotBlank()) {
                                        Text("Materials: ${item.materials}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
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
                Column(Modifier.fillMaxWidth().heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${history.size} delivery record(s) · ${formatCurrency(totalSpend, decimals = 2)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (history.isEmpty()) Text("No supply records linked to this supplier in the active project.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(history, key = { it.resourceId }) { record ->
                            Card(
                                onClick = { supplierDetailName = null; showSupplierDirectory = false; onEditJournal(record.journalId) },
                                shape = RoundedCornerShape(12.dp),
                                border = subtleBorder(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(record.resourceName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(record.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Text("${formatQuantity(record.quantity)} ${record.unit} · ${record.category}", style = MaterialTheme.typography.bodySmall)
                                    if (record.amount != null) Text(formatCurrency(record.amount, decimals = 2), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
                    OutlinedTextField(supplierName, { supplierName = it }, label = { Text("Supplier name *") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(supplierPhone, { supplierPhone = it }, label = { Text("Phone number") }, singleLine = true, shape = RoundedCornerShape(12.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(supplierNotes, { supplierNotes = it }, label = { Text("Notes") }, minLines = 2, shape = RoundedCornerShape(12.dp))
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
            text = { Text("Removes saved contact details for $deleteSupplier. Historical resource records remain intact.") },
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
            title = { Text("Restore a backup?") },
            text = { Text("Restoring replaces all current projects, journals, resources, and attachments on this device.") },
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
                    OutlinedTextField(projectName, { projectName = it }, label = { Text("Project name *") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(projectLocation, { projectLocation = it }, label = { Text("Location / address") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(projectDescription, { projectDescription = it }, label = { Text("Description") }, minLines = 2, shape = RoundedCornerShape(12.dp))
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
            text = { Text("Permanently deletes this project, all its journals, and resource records. This cannot be undone.") },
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
private fun SettingsRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconBadge(icon = icon, size = 38.dp, iconSize = 19.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
    var passwordVisible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Offline-first mode · Sync runs when connected.") }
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (page == "Sync") {
            // Sync status card
            Card(
                shape = RoundedCornerShape(18.dp),
                border = subtleBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(
                            icon = if (busy) Icons.Outlined.Sync else if (status.contains("failed", true)) Icons.Outlined.Warning else Icons.Outlined.CheckCircle,
                            containerColor = if (status.contains("failed", true)) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (status.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (busy) "Syncing…" else if (lastSyncAt > 0L) "Last sync completed" else "Waiting for first sync",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                if (lastSyncAt > 0L) SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault()).format(Date(lastSyncAt))
                                else "Data stays offline on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SyncStatTile("Uploaded", lastPushed.toString(), false, Modifier.weight(1f))
                        SyncStatTile("Downloaded", lastPulled.toString(), false, Modifier.weight(1f))
                        SyncStatTile("Conflicts", conflictCount.toString(), conflictCount > 0, Modifier.weight(1f))
                    }
                }
            }

            // Server credentials card
            Card(
                shape = RoundedCornerShape(18.dp),
                border = subtleBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Server connection", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(serverUrl, { serverUrl = it }, label = { Text("Server URL") }, placeholder = { Text("https://sync.example.com") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                runCatching { SyncCredentialStore.save(context, serverUrl, username, password); SyncScheduler.schedule(context) }
                                    .onSuccess { status = "Connection settings saved securely." }
                                    .onFailure { status = "Could not save credentials: ${it.message}" }
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Save") }
                        Button(
                            onClick = {
                                if (serverUrl.isBlank() || username.isBlank() || password.isBlank()) status = "Enter server URL, username, and password first."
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
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sync_now_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync now")
                        }
                    }
                    OutlinedButton(
                        onClick = { showDisconnectConfirm = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Log out of sync server")
                    }
                    Text(status, style = MaterialTheme.typography.bodySmall, color = if (status.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    if (conflictCount > 0) {
                        OutlinedButton(onClick = {
                            val resolved = SyncClient(context, db).resolveAllConflictsKeepLocal()
                            conflictCount = SyncClient(context, db).pendingConflictCount()
                            status = "$resolved conflict(s) marked to keep local version."
                        }, enabled = !busy, shape = RoundedCornerShape(12.dp)) { Text("Keep local version ($conflictCount)") }
                    }
                }
            }
            if (showDisconnectConfirm) {
                AlertDialog(
                    onDismissRequest = { showDisconnectConfirm = false },
                    title = { Text("Disconnect sync server?") },
                    text = { Text("Removes saved server login and stops automatic sync. Local data stays safe on this device.") },
                    confirmButton = {
                        TextButton(onClick = {
                            SyncCredentialStore.clear(context); SyncScheduler.stopSync(context)
                            serverUrl = ""; username = ""; password = ""; showDisconnectConfirm = false
                            status = "Logged out of sync server."
                        }) { Text("Log out") }
                    },
                    dismissButton = { TextButton(onClick = { showDisconnectConfirm = false }) { Text("Cancel") } }
                )
            }
        }

        if (page == "Local Backup") {
            Card(
                shape = RoundedCornerShape(18.dp),
                border = subtleBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(Icons.Outlined.FolderZip, size = 38.dp, iconSize = 19.dp)
                        Column(Modifier.weight(1f)) {
                            Text("Scheduled backup", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (autoBackup) "Automatic ZIP backups active" else "Paused — enable for routine snapshots",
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
                    OutlinedButton(
                        onClick = { directoryPicker.launch(backupDirectoryUri?.let(Uri::parse)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (backupDirectoryUri.isNullOrBlank()) "Choose backup folder" else "Change backup folder")
                    }
                    Text(
                        if (backupDirectoryUri.isNullOrBlank()) "Location: app-private storage"
                        else "Folder: ${runCatching { DocumentFile.fromTreeUri(context, Uri.parse(backupDirectoryUri))?.name }.getOrNull() ?: "Unavailable"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Interval", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            var intervalMenu by remember { mutableStateOf(false) }
                            OutlinedButton(onClick = { intervalMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                                Text(if (intervalHours == 1) "Every hour" else "Every ${intervalHours}h")
                            }
                            DropdownMenu(expanded = intervalMenu, onDismissRequest = { intervalMenu = false }) {
                                listOf(1, 6, 12, 24).forEach { hours ->
                                    DropdownMenuItem(text = { Text(if (hours == 1) "Every hour" else "Every $hours hours") }, onClick = { intervalHours = hours; intervalMenu = false })
                                }
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Retention", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            var keepMenu by remember { mutableStateOf(false) }
                            OutlinedButton(onClick = { keepMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                                Text("$keepCount copies")
                            }
                            DropdownMenu(expanded = keepMenu, onDismissRequest = { keepMenu = false }) {
                                listOf(3, 5, 10, 15, 20, 30).forEach { count ->
                                    DropdownMenuItem(text = { Text("$count backups") }, onClick = { keepCount = count; keepMenu = false })
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            backupPrefs.edit().putInt("interval_hours", intervalHours).putInt("keep_count", keepCount).putBoolean("enabled", autoBackup).apply()
                            SyncScheduler.scheduleLocalBackup(context)
                            backupSettingsMessage = "Backup schedule saved."
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save schedule")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onManualBackup,
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_now_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Back up")
                        }
                        OutlinedButton(
                            onClick = onRestore,
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("restore_backup_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore")
                        }
                    }
                    OutlinedButton(
                        onClick = { SyncScheduler.backupNow(context); backupSettingsMessage = "A local backup has been queued." },
                        enabled = autoBackup && !backupBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run scheduled backup now")
                    }
                    if (backupBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (backupMessage.isNotBlank()) {
                        Text(
                            backupMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (backupMessage.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (backupSettingsMessage.isNotBlank()) {
                        Text(backupSettingsMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "${backupFiles.size} automatic backup(s) stored · Keeping newest $keepCount.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncStatTile(label: String, value: String, isError: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}
