package com.sitediary.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.SiteProject
import com.sitediary.app.data.SiteResourceDraft
import com.sitediary.app.export.queryDisplayName
import com.sitediary.app.ui.components.AttachmentPreviewDialog
import com.sitediary.app.ui.components.FlowRowCompat
import com.sitediary.app.ui.components.JournalAttachmentDraft
import com.sitediary.app.ui.components.SuggestionRow
import com.sitediary.app.ui.components.evaluateBasicMath
import com.sitediary.app.ui.components.openAttachment
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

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
fun JournalScreen(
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
    var journalProjectId by remember(activeProjectId, editingJournalId) {
        mutableStateOf(db.journal(editingJournalId ?: "")?.projectId ?: activeProjectId)
    }
    var showProjectPicker by remember { mutableStateOf(false) }
    var showJournalDatePicker by remember { mutableStateOf(false) }
    var showCopyResourcesConfirm by remember { mutableStateOf(false) }
    var showIncompleteResourceConfirm by remember { mutableStateOf(false) }
    var date by remember(editingJournalId) {
        mutableStateOf(db.journal(editingJournalId ?: "")?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
    }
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
    var drafts by remember(editingJournalId) {
        mutableStateOf(db.resourcesForEntry(editingJournalId ?: "").map {
            DraftResource(it.category, it.name, it.quantity.toString(), it.unit, it.supplier, it.amount?.toString() ?: "", it.receiptUri)
        })
    }
    var expandedDraft by remember { mutableIntStateOf(-1) }
    var status by remember { mutableStateOf("") }
    var removedResourceUndo by remember { mutableStateOf<Pair<Int, DraftResource>?>(null) }
    val context = LocalContext.current
    var attachments by remember(editingJournalId) {
        mutableStateOf(db.attachmentsForEntry(editingJournalId ?: "").map {
            JournalAttachmentDraft(it.id, it.displayName, it.mimeType, it.uri)
        })
    }
    var removedAttachmentIds by remember(editingJournalId) { mutableStateOf(emptySet<String>()) }
    var previewAttachment by remember { mutableStateOf<JournalAttachmentDraft?>(null) }
    val draftPrefs = remember(context) { context.getSharedPreferences("site_diary_journal_drafts", Context.MODE_PRIVATE) }
    val draftKey = remember(journalProjectId, editingJournalId) {
        if (editingJournalId == null) "new:$journalProjectId" else "edit:$editingJournalId"
    }
    var showDraftRecovery by remember(draftKey) { mutableStateOf(draftPrefs.contains(draftKey)) }
    var replacingAttachment by remember { mutableStateOf<JournalAttachmentDraft?>(null) }

    val replaceAttachmentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val old = replacingAttachment
        replacingAttachment = null
        if (uri != null && old != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            old.id?.let { removedAttachmentIds = removedAttachmentIds + it }
            val replacement = JournalAttachmentDraft(
                null,
                queryDisplayName(context, uri) ?: old.name,
                context.contentResolver.getType(uri) ?: old.mime,
                uri.toString()
            )
            val index = attachments.indexOf(old)
            attachments = attachments.toMutableList().also { if (index >= 0) it[index] = replacement }
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = queryDisplayName(context, uri) ?: "Photo attachment"
            val mime = context.contentResolver.getType(uri) ?: "image/*"
            attachments = attachments + JournalAttachmentDraft(null, name, mime, uri.toString())
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            attachments = attachments + JournalAttachmentDraft(
                null,
                queryDisplayName(context, it) ?: "Document.pdf",
                context.contentResolver.getType(it) ?: "application/pdf",
                it.toString()
            )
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
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            resourceReceiptUri = it.toString()
        }
    }
    val resourcePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            resourceReceiptUri = it.toString()
        }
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
            val selectedDate = LocalDate.parse(date)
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
    fun currentDraft() = DraftResource(
        category.trim(), resource.trim(), quantity.trim(), unit.trim(),
        supplier.trim(), amount.trim(), resourceReceiptUri
    )

    fun saveJournal(): Boolean {
        val validDate = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(date) }.getOrNull()
        if (selectedProject == null) { status = "Choose a project first."; return false }
        if (validDate == null) { status = "Enter a valid date in yyyy-MM-dd format."; return false }
        if (expandedDraft >= 0) { status = "Update or cancel the resource currently being edited."; return false }
        if (drafts.any { it.quantity.toDoubleOrNull() == null || it.quantity.toDouble() < 0 }) {
            status = "Enter valid quantities. Decimal values are supported."
            return false
        }
        val entryId = editingJournalId ?: db.saveEntry(journalProjectId, date, notes.ifBlank { "Daily site journal" })
        if (editingJournalId != null) db.updateEntry(entryId, journalProjectId, date, notes.ifBlank { "Daily site journal" })
        drafts.forEach { item -> db.ensureCategory(journalProjectId, item.category); db.ensureResource(journalProjectId, item.resource, item.unit) }
        db.replaceResources(entryId, drafts.map {
            SiteResourceDraft(
                it.category, it.resource, it.quantity.toDouble(), it.unit, it.supplier,
                it.amount.takeIf { value -> value.isNotBlank() }?.let(::evaluateBasicMath), it.receiptUri
            )
        })
        removedAttachmentIds.forEach { db.deleteAttachment(it) }
        attachments.filter { it.id == null }.forEach { db.addAttachment(entryId, it.name, it.mime, it.uri) }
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

    fun submitResourceForm() {
        val item = currentDraft()
        val q = item.quantity.toDoubleOrNull()
        val evalAmount = if (item.amount.isNotBlank()) evaluateBasicMath(item.amount) else null
        if (item.category.isBlank()) status = "Enter a category."
        else if (item.resource.isBlank() || q == null || q < 0 || item.unit.isBlank()) status = "Enter a resource, a valid quantity and a unit."
        else if (item.amount.isNotBlank() && (evalAmount == null || evalAmount < 0)) status = "Enter a valid purchase amount or math expression."
        else {
            val wasEditing = expandedDraft >= 0
            drafts = if (wasEditing) drafts.toMutableList().also { it[expandedDraft] = item } else drafts + item
            expandedDraft = -1
            resetResourceForm()
            status = if (wasEditing) "Resource updated." else "Resource added. Add the next entry when ready."
        }
    }

    LaunchedEffect(date, notes, drafts, attachments, removedAttachmentIds, draftKey, category, resource, quantity, unit, supplier, amount, resourceReceiptUri, expandedDraft, showDraftRecovery) {
        delay(450)
        if (showDraftRecovery) return@LaunchedEffect
        val root = JSONObject().put("date", date).put("notes", notes).put("category", category).put("resource", resource)
            .put("quantity", quantity).put("unit", unit).put("supplier", supplier).put("amount", amount)
            .put("resourceReceiptUri", resourceReceiptUri ?: "").put("expandedDraft", expandedDraft)
        val resourceArray = JSONArray()
        drafts.forEach { item ->
            resourceArray.put(JSONObject().put("category", item.category).put("resource", item.resource)
                .put("quantity", item.quantity).put("unit", item.unit).put("supplier", item.supplier)
                .put("amount", item.amount).put("receiptUri", item.receiptUri ?: ""))
        }
        val attachmentArray = JSONArray()
        attachments.forEach { item ->
            attachmentArray.put(JSONObject().put("id", item.id ?: "").put("name", item.name).put("mime", item.mime).put("uri", item.uri))
        }
        root.put("resources", resourceArray).put("attachments", attachmentArray).put("removed", JSONArray(removedAttachmentIds.toList()))
        draftPrefs.edit().putString(draftKey, root.toString()).apply()
    }

    if (showDraftRecovery) {
        AlertDialog(
            onDismissRequest = { showDraftRecovery = false },
            title = { Text("Recover unfinished journal?") },
            text = { Text("An automatically saved draft is available. Restore it or discard the saved draft and continue with the current journal data.") },
            confirmButton = {
                TextButton(onClick = {
                    val raw = draftPrefs.getString(draftKey, null)
                    runCatching {
                        val root = JSONObject(raw ?: "{}")
                        date = root.optString("date", date); notes = root.optString("notes", notes)
                        category = root.optString("category", category); resource = root.optString("resource", resource)
                        quantity = root.optString("quantity", quantity); unit = root.optString("unit", unit)
                        supplier = root.optString("supplier", supplier); amount = root.optString("amount", amount)
                        resourceReceiptUri = root.optString("resourceReceiptUri").takeIf { it.isNotBlank() }
                        expandedDraft = root.optInt("expandedDraft", -1)
                        categoryQuery = category; resourceQuery = resource; supplierQuery = supplier
                        val rs = root.optJSONArray("resources") ?: JSONArray()
                        drafts = (0 until rs.length()).map { i ->
                            val o = rs.getJSONObject(i)
                            DraftResource(o.optString("category"), o.optString("resource"), o.optString("quantity", "1"), o.optString("unit"), o.optString("supplier"), o.optString("amount"), o.optString("receiptUri").takeIf { it.isNotBlank() })
                        }
                        val ats = root.optJSONArray("attachments") ?: JSONArray()
                        attachments = (0 until ats.length()).map { i ->
                            val o = ats.getJSONObject(i)
                            JournalAttachmentDraft(o.optString("id").takeIf { it.isNotBlank() }, o.optString("name"), o.optString("mime"), o.optString("uri"))
                        }
                        val removed = root.optJSONArray("removed") ?: JSONArray()
                        removedAttachmentIds = (0 until removed.length()).map { removed.getString(it) }.toSet()
                    }
                    showDraftRecovery = false
                }) { Text("Restore draft") }
            },
            dismissButton = {
                TextButton(onClick = { draftPrefs.edit().remove(draftKey).apply(); showDraftRecovery = false }) { Text("Discard draft") }
            }
        )
    }

    BackHandler { showExitConfirm = true }

    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (editingJournalId == null) "Daily Journal" else "Edit Journal",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (editingJournalId != null) {
                IconButton(onClick = {
                    db.duplicateEntry(editingJournalId)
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
                headlineContent = {
                    Text(
                        runCatching {
                            SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())
                                .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!)
                        }.getOrDefault("Choose journal date"),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                supportingContent = { Text("Journal date · Tap to choose from calendar") },
                leadingContent = { Icon(Icons.Default.CalendarMonth, "Choose journal date", tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { Icon(Icons.Default.CalendarToday, "Change date") },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
        Card(
            onClick = { showProjectPicker = true },
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            ListItem(
                headlineContent = { Text(selectedProject?.name ?: "Choose project", fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("Project for this journal · Tap to change") },
                leadingContent = { Icon(Icons.Default.Business, null) },
                trailingContent = { Icon(Icons.Default.ExpandMore, "Choose project") }
            )
        }
        OutlinedTextField(
            notes, { notes = it },
            modifier = Modifier.fillMaxWidth().testTag("journal_notes_input"),
            label = { Text("Notes / daily activities") },
            minLines = 3
        )

        Text("Site attachments", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            "General site photos, progress images or PDF documents. These are separate from resource receipts.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { launchFullResolutionJournalCamera() }) { Icon(Icons.Default.PhotoCamera, "Take full-resolution site photo") }
            IconButton(onClick = { galleryLauncher.launch(arrayOf("image/*")) }) { Icon(Icons.Default.PhotoLibrary, "Choose site photos") }
            IconButton(onClick = { pdfLauncher.launch(arrayOf("application/pdf")) }) { Icon(Icons.Default.PictureAsPdf, "Attach PDF") }
            if (attachments.isNotEmpty()) Text("${attachments.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        attachments.forEach { attachment ->
            Card {
                ListItem(
                    headlineContent = { Text(attachment.name, maxLines = 1) },
                    supportingContent = { Text(attachment.mime, style = MaterialTheme.typography.labelSmall) },
                    leadingContent = { Icon(if (attachment.mime == "application/pdf") Icons.Default.PictureAsPdf else Icons.Default.Image, null) },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { previewAttachment = attachment }) { Icon(Icons.Default.Visibility, "View attachment") }
                            IconButton(onClick = { replacingAttachment = attachment; replaceAttachmentLauncher.launch(arrayOf("image/*", "application/pdf")) }) {
                                Icon(Icons.Default.SwapHoriz, "Replace attachment")
                            }
                            IconButton(onClick = {
                                attachment.id?.let { removedAttachmentIds = removedAttachmentIds + it }
                                attachments = attachments.filterNot { it == attachment }
                            }) { Icon(Icons.Default.DeleteOutline, "Remove attachment") }
                        }
                    }
                )
            }
        }

        removedResourceUndo?.let { (oldIndex, oldItem) ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Resource removed", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        drafts = drafts.toMutableList().also { it.add(oldIndex.coerceIn(0, it.size), oldItem) }
                        removedResourceUndo = null
                    }) { Text("Undo") }
                    IconButton(onClick = { removedResourceUndo = null }) { Icon(Icons.Default.Close, "Dismiss undo") }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Resources", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Completed entries collapse automatically. Tap one to edit it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        "${drafts.size} added",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (previousResourceJournal != null && drafts.isEmpty() && editingJournalId == null) {
                    TextButton(
                        onClick = { showCopyResourcesConfirm = true },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy previous", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        val composer: @Composable () -> Unit = {
            ResourceComposerCard(
                isEditing = expandedDraft >= 0,
                categoryQuery = categoryQuery,
                onCategoryChange = { categoryQuery = it; category = it },
                categoryMatches = categoryMatches,
                onSelectCategory = { name -> category = name; categoryQuery = name; resource = ""; resourceQuery = ""; unit = "" },
                resourceQuery = resourceQuery,
                onResourceChange = { resourceQuery = it; resource = it },
                resourceMatches = resourceMatches,
                onSelectResource = { name, suggestedUnit -> resource = name; resourceQuery = name; unit = suggestedUnit },
                quantity = quantity,
                onQuantityChange = { quantity = it },
                unit = unit,
                onUnitChange = { unit = it },
                supplierQuery = supplierQuery,
                onSupplierChange = { supplierQuery = it; supplier = it },
                supplierMatches = supplierMatches,
                onSelectSupplier = { name -> supplier = name; supplierQuery = name },
                amount = amount,
                onAmountChange = { amount = it },
                resourceReceiptUri = resourceReceiptUri,
                onTakePhoto = { launchFullResolutionResourceCamera() },
                onPickImage = { resourceGalleryLauncher.launch(arrayOf("image/*")) },
                onPickPdf = { resourcePdfLauncher.launch(arrayOf("application/pdf")) },
                onPreviewReceipt = { uri -> openAttachment(context, uri, if (uri.endsWith(".pdf", true)) "application/pdf" else "image/*") },
                onClearReceipt = { resourceReceiptUri = null },
                onCancelEdit = { expandedDraft = -1; resetResourceForm() },
                onSubmit = { submitResourceForm() }
            )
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
                            Text("${index + 1}", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.resource.ifBlank { "Unnamed resource" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(item.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (item.amount.isNotBlank()) {
                            Text("₹${item.amount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { if (isExpanded) { expandedDraft = -1; resetResourceForm() } else loadDraft(index) }) {
                            Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.Edit, contentDescription = if (isExpanded) "Close editor" else "Edit resource")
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
                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                        Text("${item.quantity} ${item.unit}", style = MaterialTheme.typography.bodyMedium)
                        Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(item.supplier.ifBlank { "No supplier" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        if (!item.receiptUri.isNullOrBlank()) {
                            IconButton(onClick = {
                                previewAttachment = JournalAttachmentDraft(
                                    null,
                                    item.receiptUri.substringAfterLast('/').ifBlank { "Resource attachment" },
                                    if (item.receiptUri.endsWith(".pdf", true)) "application/pdf" else "image/*",
                                    item.receiptUri
                                )
                            }) { Icon(Icons.Default.AttachFile, contentDescription = "Open resource attachment") }
                        }
                    }
                    if (isExpanded) Text("Edit this entry", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (isExpanded) composer()
        }

        if (expandedDraft < 0) composer()

        val journalTotal = drafts.sumOf { it.amount.takeIf(String::isNotBlank)?.let(::evaluateBasicMath) ?: 0.0 }
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Journal resource total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${drafts.size} completed resource entries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "₹${String.format(Locale.getDefault(), "%,.2f", journalTotal)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (editingJournalId != null) {
            OutlinedButton(
                onClick = { showDeleteJournalConfirm = true },
                modifier = Modifier.fillMaxWidth().testTag("delete_journal_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.DeleteOutline, null)
                Spacer(Modifier.width(8.dp))
                Text("Delete journal")
            }
        }

        Button(
            onClick = { requestSaveJournal() },
            modifier = Modifier.fillMaxWidth().testTag("save_journal_button")
        ) {
            Icon(Icons.Default.Save, null)
            Spacer(Modifier.width(8.dp))
            Text(if (editingJournalId == null) "Save journal" else "Save changes")
        }
        if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
        Text(
            "Categories, resources and suppliers are suggested from previous entries in this project. New names are added automatically when the journal is saved.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showCopyResourcesConfirm && previousResourceJournal != null) {
        val sourceResources = remember(previousResourceJournal.id) { db.resourcesForEntry(previousResourceJournal.id) }
        AlertDialog(
            onDismissRequest = { showCopyResourcesConfirm = false },
            title = { Text("Copy previous resources?") },
            text = { Text("Copy ${sourceResources.size} resource line(s) from ${previousResourceJournal.date}. Category, resource, unit and supplier will be carried over; quantity resets to 1, and amounts and receipts are left blank for today's entry.") },
            confirmButton = {
                TextButton(onClick = {
                    drafts = drafts + sourceResources.map { item -> DraftResource(item.category, item.name, "1", item.unit, item.supplier, "", null) }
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
            confirmButton = { TextButton(onClick = { showIncompleteResourceConfirm = false; saveJournal() }) { Text("Save without resource") } },
            dismissButton = { TextButton(onClick = { showIncompleteResourceConfirm = false }) { Text("Continue editing") } }
        )
    }

    previewAttachment?.let { attachment ->
        AttachmentPreviewDialog(context = context, attachment = attachment, onDismiss = { previewAttachment = null })
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("Save journal before leaving?") },
            text = { Text("Your changes have not been saved. You can save this journal or leave without saving.") },
            confirmButton = { TextButton(onClick = { requestSaveJournal() }) { Text("Save") } },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = { draftPrefs.edit().remove(draftKey).apply(); showExitConfirm = false; onSaved() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Discard") }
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
            confirmButton = {
                TextButton(
                    onClick = { val deletedId = editingJournalId; db.deleteEntry(deletedId); showDeleteJournalConfirm = false; onDeleted(deletedId) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteJournalConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showJournalDatePicker) {
        val initialDateMillis = runCatching {
            LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrDefault(LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        val journalDatePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)
        DatePickerDialog(
            onDismissRequest = { showJournalDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    journalDatePickerState.selectedDateMillis?.let { millis ->
                        date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showJournalDatePicker = false
                }) { Text("Select date") }
            },
            dismissButton = { TextButton(onClick = { showJournalDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = journalDatePickerState, showModeToggle = true) }
    }

    if (showProjectPicker) {
        AlertDialog(
            onDismissRequest = { showProjectPicker = false },
            title = { Text("Choose project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "This journal and all its resource records will belong to the selected project.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    projects.filterNot { it.archived }.forEach { project ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                journalProjectId = project.id; onProjectSelected(project.id); showProjectPicker = false
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = journalProjectId == project.id,
                                onClick = { journalProjectId = project.id; onProjectSelected(project.id); showProjectPicker = false }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(project.name, fontWeight = FontWeight.Medium)
                                if (project.location.isNotBlank()) {
                                    Text(project.location, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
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
private fun ResourceComposerCard(
    isEditing: Boolean,
    categoryQuery: String,
    onCategoryChange: (String) -> Unit,
    categoryMatches: List<String>,
    onSelectCategory: (String) -> Unit,
    resourceQuery: String,
    onResourceChange: (String) -> Unit,
    resourceMatches: List<Pair<String, String>>,
    onSelectResource: (String, String) -> Unit,
    quantity: String,
    onQuantityChange: (String) -> Unit,
    unit: String,
    onUnitChange: (String) -> Unit,
    supplierQuery: String,
    onSupplierChange: (String) -> Unit,
    supplierMatches: List<String>,
    onSelectSupplier: (String) -> Unit,
    amount: String,
    onAmountChange: (String) -> Unit,
    resourceReceiptUri: String?,
    onTakePhoto: () -> Unit,
    onPickImage: () -> Unit,
    onPickPdf: () -> Unit,
    onPreviewReceipt: (String) -> Unit,
    onClearReceipt: () -> Unit,
    onCancelEdit: () -> Unit,
    onSubmit: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (isEditing) Icons.Default.Edit else Icons.Default.AddCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (isEditing) "Edit resource" else "Add a resource", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (isEditing) "Update the selected entry" else "Enter the next material or site resource",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isEditing) TextButton(onClick = onCancelEdit) { Text("Cancel") }
            }

            OutlinedTextField(
                value = categoryQuery,
                onValueChange = onCategoryChange,
                modifier = Modifier.fillMaxWidth().testTag("resource_category_input"),
                label = { Text("Category") },
                supportingText = { Text("Choose a suggestion or enter a new category") },
                leadingIcon = { Icon(Icons.Default.Category, null) },
                singleLine = true
            )
            categoryMatches.filter { it.contains(categoryQuery, true) && categoryQuery.isNotBlank() }.take(5).forEach { name ->
                SuggestionRow(name, "Existing category") { onSelectCategory(name) }
            }

            OutlinedTextField(
                value = resourceQuery,
                onValueChange = onResourceChange,
                modifier = Modifier.fillMaxWidth().testTag("resource_name_input"),
                label = { Text("Resource name") },
                leadingIcon = { Icon(Icons.Default.Inventory2, null) },
                singleLine = true,
                enabled = categoryQuery.isNotBlank()
            )
            resourceMatches.filter { it.first.contains(resourceQuery, true) && resourceQuery.isNotBlank() }.take(5).forEach { (name, suggestedUnit) ->
                SuggestionRow(name, if (suggestedUnit.isBlank()) "Previously used resource" else "Previously used · Unit: $suggestedUnit") {
                    onSelectResource(name, suggestedUnit)
                }
            }
            if (resourceQuery.isNotBlank() && resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }) {
                Text("New resource: ${resourceQuery.trim()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = onQuantityChange,
                    modifier = Modifier.weight(1f).testTag("resource_quantity_input"),
                    label = { Text("Quantity") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = onUnitChange,
                    modifier = Modifier.weight(1f).testTag("resource_unit_input"),
                    label = { Text("Unit") },
                    singleLine = true
                )
            }
            val standardUnits = listOf("Nos", "Pieces", "Bags", "kg", "Tonnes", "Litres", "m³", "ft³", "CFT", "m", "Running ft", "sq ft", "m²", "Hours", "Days", "Loads", "Rolls")
            val isNewResource = resourceQuery.isBlank() || resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }
            if (isNewResource) {
                val unitSuggestions = standardUnits.filter { it.contains(unit, ignoreCase = true) }.take(6)
                if (unitSuggestions.isNotEmpty()) FlowRowCompat(unitSuggestions, unit, onSelect = onUnitChange)
            }

            OutlinedTextField(
                value = supplierQuery,
                onValueChange = onSupplierChange,
                modifier = Modifier.fillMaxWidth().testTag("resource_supplier_input"),
                label = { Text("Supplier (optional)") },
                leadingIcon = { Icon(Icons.Default.Store, null) },
                singleLine = true
            )
            supplierMatches.filter { it.contains(supplierQuery, true) && supplierQuery.isNotBlank() }.take(5).forEach { name ->
                SuggestionRow(name, "Previous supplier") { onSelectSupplier(name) }
            }
            OutlinedTextField(
                value = amount,
                onValueChange = onAmountChange,
                modifier = Modifier.fillMaxWidth().testTag("resource_amount_input"),
                label = { Text("Purchase amount (₹) · Optional") },
                singleLine = true,
                supportingText = {
                    val calculated = amount.takeIf { it.isNotBlank() }?.let(::evaluateBasicMath)
                    Text(
                        when {
                            amount.isBlank() -> "Enter an amount or expression, e.g. 2*2, 2+2, 2-2 or 2/2"
                            calculated == null -> "Check the expression. Use +, −, ×, ÷ and parentheses."
                            else -> "Calculated amount: ₹${String.format(Locale.getDefault(), "%,.2f", calculated)}"
                        }
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )

            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onTakePhoto) { Icon(Icons.Default.PhotoCamera, contentDescription = "Take photo") }
                IconButton(onClick = onPickImage) { Icon(Icons.Default.PhotoLibrary, contentDescription = "Choose photos") }
                IconButton(onClick = onPickPdf) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Attach PDF") }
            }
            resourceReceiptUri?.let { receiptUri ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AttachFile, null)
                        Text(
                            if (receiptUri.endsWith(".pdf", true)) "PDF attached" else "Photo attached",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        IconButton(onClick = { onPreviewReceipt(receiptUri) }) { Icon(Icons.Default.Visibility, "Preview attachment") }
                        IconButton(onClick = onClearReceipt) { Icon(Icons.Default.Close, "Remove attachment") }
                    }
                }
            }

            Button(
                onClick = onSubmit,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("add_resource_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(if (isEditing) Icons.Default.Check else Icons.Default.Add, null)
                Spacer(Modifier.width(8.dp))
                Text(if (isEditing) "Update resource" else "Add resource to journal")
            }
        }
    }
}
