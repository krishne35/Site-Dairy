package com.sitediary.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.SiteProject
import com.sitediary.app.data.SiteResourceDraft
import com.sitediary.app.export.queryDisplayName
import com.sitediary.app.ui.components.AttachmentPreviewDialog
import com.sitediary.app.ui.components.FlowRowCompat
import com.sitediary.app.ui.components.IconBadge
import com.sitediary.app.ui.components.JournalAttachmentDraft
import com.sitediary.app.ui.components.LabeledMediaButton
import com.sitediary.app.ui.components.SectionHeader
import com.sitediary.app.ui.components.SuggestionRow
import com.sitediary.app.ui.components.evaluateBasicMath
import com.sitediary.app.ui.components.formatCurrency
import com.sitediary.app.ui.components.formatQuantity
import com.sitediary.app.ui.components.isoDateToUtcMillis
import com.sitediary.app.ui.components.openAttachment
import com.sitediary.app.ui.components.utcMillisToIsoDate
import com.sitediary.app.ui.theme.subtleBorder
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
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
    val initialJournal = remember(editingJournalId) { editingJournalId?.let { db.journal(it) } }
    val initialDate = remember(editingJournalId) {
        initialJournal?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    val initialNotes = remember(editingJournalId) { initialJournal?.description ?: "" }
    val initialDrafts = remember(editingJournalId) {
        db.resourcesForEntry(editingJournalId ?: "").map {
            DraftResource(it.category, it.name, formatQuantity(it.quantity), it.unit, it.supplier, it.amount?.let(::formatQuantity) ?: "", it.receiptUri)
        }
    }
    val initialAttachments = remember(editingJournalId) {
        db.attachmentsForEntry(editingJournalId ?: "").map {
            JournalAttachmentDraft(it.id, it.displayName, it.mimeType, it.uri)
        }
    }

    var showDeleteJournalConfirm by remember(editingJournalId) { mutableStateOf(false) }
    var showExitConfirm by remember(editingJournalId) { mutableStateOf(false) }
    var journalProjectId by remember(activeProjectId, editingJournalId) {
        mutableStateOf(initialJournal?.projectId ?: activeProjectId)
    }
    var showProjectPicker by remember { mutableStateOf(false) }
    var showJournalDatePicker by remember { mutableStateOf(false) }
    var showCopyResourcesConfirm by remember { mutableStateOf(false) }
    var showIncompleteResourceConfirm by remember { mutableStateOf(false) }
    var date by remember(editingJournalId) { mutableStateOf(initialDate) }
    var notes by remember(editingJournalId) { mutableStateOf(initialNotes) }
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
    var drafts by remember(editingJournalId) { mutableStateOf(initialDrafts) }
    var expandedDraft by remember { mutableIntStateOf(-1) }
    var status by remember { mutableStateOf("") }
    var statusIsError by remember { mutableStateOf(false) }
    var removedResourceUndo by remember { mutableStateOf<Pair<Int, DraftResource>?>(null) }
    val context = LocalContext.current
    var attachments by remember(editingJournalId) { mutableStateOf(initialAttachments) }
    var removedAttachmentIds by remember(editingJournalId) { mutableStateOf(emptySet<String>()) }
    var previewAttachment by remember { mutableStateOf<JournalAttachmentDraft?>(null) }
    val draftPrefs = remember(context) { context.getSharedPreferences("site_diary_journal_drafts", Context.MODE_PRIVATE) }
    val draftKey = remember(journalProjectId, editingJournalId) {
        if (editingJournalId == null) "new:$journalProjectId" else "edit:$editingJournalId"
    }
    var showDraftRecovery by remember(draftKey) { mutableStateOf(draftPrefs.contains(draftKey)) }
    var replacingAttachment by remember { mutableStateOf<JournalAttachmentDraft?>(null) }

    val hasComposerText = category.isNotBlank() || resource.isNotBlank() || unit.isNotBlank() || supplier.isNotBlank() || amount.isNotBlank() || resourceReceiptUri != null
    val isDirty = date != initialDate ||
        notes != initialNotes ||
        drafts != initialDrafts ||
        attachments != initialAttachments ||
        removedAttachmentIds.isNotEmpty() ||
        hasComposerText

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

    fun setStatusMsg(msg: String, error: Boolean = false) {
        status = msg
        statusIsError = error
    }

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
        if (selectedProject == null) { setStatusMsg("Choose a project first.", true); return false }
        if (validDate == null) { setStatusMsg("Enter a valid date in yyyy-MM-dd format.", true); return false }
        if (expandedDraft >= 0) { setStatusMsg("Update or cancel the resource currently being edited.", true); return false }
        if (drafts.any { it.quantity.toDoubleOrNull() == null || it.quantity.toDouble() < 0 }) {
            setStatusMsg("Enter valid quantities. Decimal values are supported.", true)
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
        setStatusMsg("Journal saved under ${selectedProject.name}.")
        draftPrefs.edit().remove(draftKey).apply()
        onSaved()
        return true
    }

    fun requestSaveJournal() {
        val hasUnfinishedResource = expandedDraft < 0 && hasComposerText
        if (hasUnfinishedResource) showIncompleteResourceConfirm = true else saveJournal()
    }

    fun submitResourceForm() {
        val item = currentDraft()
        val q = item.quantity.toDoubleOrNull()
        val evalAmount = if (item.amount.isNotBlank()) evaluateBasicMath(item.amount) else null
        when {
            item.category.isBlank() -> setStatusMsg("Enter or select a category.", true)
            item.resource.isBlank() || q == null || q < 0 || item.unit.isBlank() ->
                setStatusMsg("Enter a resource name, valid quantity, and unit.", true)
            item.amount.isNotBlank() && (evalAmount == null || evalAmount < 0) ->
                setStatusMsg("Enter a valid purchase amount or math expression.", true)
            else -> {
                val wasEditing = expandedDraft >= 0
                drafts = if (wasEditing) drafts.toMutableList().also { it[expandedDraft] = item } else drafts + item
                expandedDraft = -1
                resetResourceForm()
                setStatusMsg(if (wasEditing) "Resource updated." else "Resource added to journal.")
            }
        }
    }

    LaunchedEffect(date, notes, drafts, attachments, removedAttachmentIds, draftKey, category, resource, quantity, unit, supplier, amount, resourceReceiptUri, expandedDraft, showDraftRecovery) {
        delay(450)
        if (showDraftRecovery || !isDirty) return@LaunchedEffect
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
            text = { Text("An auto-saved draft is available. Restore it or discard it to start fresh.") },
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
                TextButton(onClick = { draftPrefs.edit().remove(draftKey).apply(); showDraftRecovery = false }) { Text("Discard") }
            }
        )
    }

    // Only prompt before leaving when there are actually unsaved changes!
    BackHandler {
        if (isDirty) showExitConfirm = true else onSaved()
    }

    Column(
        modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Screen header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (editingJournalId == null) "Daily journal" else "Edit journal",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    if (isDirty) "Unsaved changes · Auto-saved locally" else "Record site work, deliveries, and photos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (editingJournalId != null) {
                IconButton(onClick = {
                    db.duplicateEntry(editingJournalId)
                    setStatusMsg("Journal duplicated.")
                    onSaved()
                }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate journal") }
            }
        }

        // Grouped Date + Project metadata card
        Card(
            shape = RoundedCornerShape(18.dp),
            border = subtleBorder(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { showJournalDatePicker = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconBadge(
                        icon = Icons.Outlined.CalendarMonth,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        size = 38.dp,
                        iconSize = 19.dp
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Journal date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            runCatching {
                                SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())
                                    .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!)
                            }.getOrDefault(date),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Change date", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { showProjectPicker = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconBadge(
                        icon = Icons.Outlined.Business,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        size = 38.dp,
                        iconSize = 19.dp
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Project", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            selectedProject?.name ?: "Choose project",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Outlined.ExpandMore, contentDescription = "Choose project", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Site notes
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            modifier = Modifier.fillMaxWidth().testTag("journal_notes_input"),
            shape = RoundedCornerShape(16.dp),
            label = { Text("Notes / daily site activities") },
            placeholder = { Text("Summarize work completed, crew count, weather, or inspections…") },
            minLines = 3
        )

        // Site attachments section
        SectionHeader(
            title = "Site attachments",
            subtitle = "Progress photos or PDF documents (separate from receipts).",
            trailing = if (attachments.isNotEmpty()) {
                {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            "${attachments.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            } else null
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            LabeledMediaButton(Icons.Outlined.PhotoCamera, "Camera", { launchFullResolutionJournalCamera() }, Modifier.weight(1f))
            LabeledMediaButton(Icons.Outlined.PhotoLibrary, "Gallery", { galleryLauncher.launch(arrayOf("image/*")) }, Modifier.weight(1f))
            LabeledMediaButton(Icons.Outlined.PictureAsPdf, "PDF", { pdfLauncher.launch(arrayOf("application/pdf")) }, Modifier.weight(1f))
        }

        if (attachments.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                attachments.forEach { attachment ->
                    val isPdf = attachment.mime.equals("application/pdf", true) || attachment.uri.endsWith(".pdf", true)
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        border = subtleBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconBadge(
                                icon = if (isPdf) Icons.Outlined.PictureAsPdf else Icons.Outlined.Image,
                                containerColor = if (isPdf) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = if (isPdf) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                                size = 36.dp,
                                iconSize = 18.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(attachment.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (isPdf) "PDF document" else "Image", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { previewAttachment = attachment }) {
                                Icon(Icons.Outlined.Visibility, contentDescription = "View attachment")
                            }
                            IconButton(onClick = { replacingAttachment = attachment; replaceAttachmentLauncher.launch(arrayOf("image/*", "application/pdf")) }) {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = "Replace attachment")
                            }
                            IconButton(onClick = {
                                attachment.id?.let { removedAttachmentIds = removedAttachmentIds + it }
                                attachments = attachments.filterNot { it == attachment }
                            }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove attachment", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // Removed resource undo bar
        removedResourceUndo?.let { (oldIndex, oldItem) ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Removed \"${oldItem.resource}\"", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = {
                        drafts = drafts.toMutableList().also { it.add(oldIndex.coerceIn(0, it.size), oldItem) }
                        removedResourceUndo = null
                    }) { Text("Undo") }
                    IconButton(onClick = { removedResourceUndo = null }) { Icon(Icons.Outlined.Close, contentDescription = "Dismiss undo") }
                }
            }
        }

        // Resources section header
        SectionHeader(
            title = "Resources",
            subtitle = "Tap an added line to edit it.",
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (previousResourceJournal != null && drafts.isEmpty() && editingJournalId == null) {
                        TextButton(
                            onClick = { showCopyResourcesConfirm = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy prev")
                        }
                    }
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            "${drafts.size} added",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        )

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

        // Added resources list
        drafts.forEachIndexed { index, item ->
            val isExpanded = expandedDraft == index
            val evalAmt = item.amount.takeIf(String::isNotBlank)?.let(::evaluateBasicMath)
            Card(
                onClick = { if (!isExpanded) loadDraft(index) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = if (isExpanded) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else subtleBorder(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isExpanded) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.surfaceContainerLowest
                )
            ) {
                Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                            Text(
                                "${index + 1}",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                item.resource.ifBlank { "Unnamed resource" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${item.category} · ${item.quantity} ${item.unit}" +
                                    (if (item.supplier.isNotBlank()) " · ${item.supplier}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (evalAmt != null) {
                            Text(
                                formatCurrency(evalAmt, decimals = 2),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        if (!item.receiptUri.isNullOrBlank()) {
                            TextButton(onClick = {
                                previewAttachment = JournalAttachmentDraft(
                                    null,
                                    item.receiptUri.substringAfterLast('/').ifBlank { "Resource receipt" },
                                    if (item.receiptUri.endsWith(".pdf", true)) "application/pdf" else "image/*",
                                    item.receiptUri
                                )
                            }) {
                                Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Receipt")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { if (isExpanded) { expandedDraft = -1; resetResourceForm() } else loadDraft(index) }) {
                            Icon(if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.Edit, contentDescription = if (isExpanded) "Close editor" else "Edit resource")
                        }
                        IconButton(onClick = {
                            drafts = drafts.toMutableList().also { it.add(index + 1, item.copy()) }
                            setStatusMsg("Resource duplicated.")
                        }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate resource") }
                        IconButton(onClick = {
                            removedResourceUndo = index to item
                            drafts = drafts.toMutableList().also { it.removeAt(index) }
                            if (expandedDraft == index) { expandedDraft = -1; resetResourceForm() }
                            else if (expandedDraft > index) expandedDraft--
                        }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove resource", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            if (isExpanded) composer()
        }

        if (expandedDraft < 0) composer()

        // Summary card
        val journalTotal = drafts.sumOf { it.amount.takeIf(String::isNotBlank)?.let(::evaluateBasicMath) ?: 0.0 }
        Card(
            shape = RoundedCornerShape(18.dp),
            border = subtleBorder(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("JOURNAL RESOURCE TOTAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                    Text("${drafts.size} resource line(s) · ${attachments.size} attachment(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                }
                Text(
                    formatCurrency(journalTotal, decimals = 2),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        if (status.isNotBlank()) {
            Surface(
                color = if (statusIsError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    status,
                    color = if (statusIsError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        Button(
            onClick = { requestSaveJournal() },
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("save_journal_button"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (editingJournalId == null) "Save journal" else "Save changes", style = MaterialTheme.typography.titleMedium)
        }

        if (editingJournalId != null) {
            OutlinedButton(
                onClick = { showDeleteJournalConfirm = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_journal_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Delete journal")
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    if (showCopyResourcesConfirm && previousResourceJournal != null) {
        val sourceResources = remember(previousResourceJournal.id) { db.resourcesForEntry(previousResourceJournal.id) }
        AlertDialog(
            onDismissRequest = { showCopyResourcesConfirm = false },
            title = { Text("Copy previous resources?") },
            text = { Text("Copy ${sourceResources.size} line(s) from ${previousResourceJournal.date}. Quantities reset to 1, and amounts/receipts are left blank.") },
            confirmButton = {
                TextButton(onClick = {
                    drafts = drafts + sourceResources.map { item -> DraftResource(item.category, item.name, "1", item.unit, item.supplier, "", null) }
                    showCopyResourcesConfirm = false
                    setStatusMsg("${sourceResources.size} resource line(s) copied.")
                }) { Text("Copy resources") }
            },
            dismissButton = { TextButton(onClick = { showCopyResourcesConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showIncompleteResourceConfirm) {
        AlertDialog(
            onDismissRequest = { showIncompleteResourceConfirm = false },
            title = { Text("Unfinished resource entry") },
            text = { Text("You have started entering a resource that hasn't been added yet. Save the journal without it?") },
            confirmButton = { TextButton(onClick = { showIncompleteResourceConfirm = false; saveJournal() }) { Text("Save anyway") } },
            dismissButton = { TextButton(onClick = { showIncompleteResourceConfirm = false }) { Text("Keep editing") } }
        )
    }

    previewAttachment?.let { attachment ->
        AttachmentPreviewDialog(context = context, attachment = attachment, onDismiss = { previewAttachment = null })
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("Unsaved changes") },
            text = { Text("Do you want to save this journal before leaving?") },
            confirmButton = { TextButton(onClick = { showExitConfirm = false; requestSaveJournal() }) { Text("Save") } },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = { draftPrefs.edit().remove(draftKey).apply(); showExitConfirm = false; onSaved() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Discard") }
                    TextButton(onClick = { showExitConfirm = false }) { Text("Stay") }
                }
            }
        )
    }

    if (showDeleteJournalConfirm && editingJournalId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteJournalConfirm = false },
            title = { Text("Delete this journal?") },
            text = { Text("You can restore it using the Undo banner right after deleting.") },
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
        val journalDatePickerState = rememberDatePickerState(initialSelectedDateMillis = isoDateToUtcMillis(date))
        DatePickerDialog(
            onDismissRequest = { showJournalDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    journalDatePickerState.selectedDateMillis?.let { millis -> date = utcMillisToIsoDate(millis) }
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
                    projects.filterNot { it.archived }.forEach { project ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    journalProjectId = project.id; onProjectSelected(project.id); showProjectPicker = false
                                }
                                .padding(vertical = 4.dp),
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
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBadge(
                    icon = if (isEditing) Icons.Outlined.Edit else Icons.Outlined.AddCircle,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    size = 36.dp,
                    iconSize = 18.dp
                )
                Column(Modifier.weight(1f)) {
                    Text(if (isEditing) "Edit resource" else "Add a resource", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (isEditing) "Update this resource line" else "Log material, labour, or equipment",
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
                shape = RoundedCornerShape(14.dp),
                label = { Text("Category *") },
                placeholder = { Text("e.g. Materials, Labour, Equipment") },
                leadingIcon = { Icon(Icons.Outlined.Category, contentDescription = null) },
                singleLine = true
            )
            // Show quick-pick category chips immediately when blank so users tap instead of typing!
            if (categoryQuery.isBlank() && categoryMatches.isNotEmpty()) {
                FlowRowCompat(categoryMatches.take(8), categoryQuery, onSelect = onSelectCategory)
            } else {
                categoryMatches.filter { it.contains(categoryQuery, true) && !it.equals(categoryQuery.trim(), true) }.take(5).forEach { name ->
                    SuggestionRow(name, "Existing category") { onSelectCategory(name) }
                }
            }

            OutlinedTextField(
                value = resourceQuery,
                onValueChange = onResourceChange,
                modifier = Modifier.fillMaxWidth().testTag("resource_name_input"),
                shape = RoundedCornerShape(14.dp),
                label = { Text("Resource name *") },
                leadingIcon = { Icon(Icons.Outlined.Inventory2, contentDescription = null) },
                singleLine = true,
                enabled = categoryQuery.isNotBlank()
            )
            resourceMatches.filter { it.first.contains(resourceQuery, true) && resourceQuery.isNotBlank() && !it.first.equals(resourceQuery.trim(), true) }.take(5).forEach { (name, suggestedUnit) ->
                SuggestionRow(name, if (suggestedUnit.isBlank()) "Previously used" else "Unit: $suggestedUnit") {
                    onSelectResource(name, suggestedUnit)
                }
            }
            if (resourceQuery.isNotBlank() && resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }) {
                Text("Will create new resource: ${resourceQuery.trim()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = onQuantityChange,
                    modifier = Modifier.weight(1f).testTag("resource_quantity_input"),
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("Quantity *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = onUnitChange,
                    modifier = Modifier.weight(1f).testTag("resource_unit_input"),
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("Unit *") },
                    singleLine = true
                )
            }
            val standardUnits = listOf("Nos", "Pieces", "Bags", "kg", "Tonnes", "Litres", "m³", "ft³", "CFT", "m", "sq ft", "m²", "Hours", "Days", "Loads")
            val isNewResource = resourceQuery.isBlank() || resourceMatches.none { it.first.equals(resourceQuery.trim(), true) }
            if (isNewResource) {
                val unitSuggestions = standardUnits.filter { it.contains(unit, ignoreCase = true) }.take(6)
                if (unitSuggestions.isNotEmpty()) FlowRowCompat(unitSuggestions, unit, onSelect = onUnitChange)
            }

            OutlinedTextField(
                value = supplierQuery,
                onValueChange = onSupplierChange,
                modifier = Modifier.fillMaxWidth().testTag("resource_supplier_input"),
                shape = RoundedCornerShape(14.dp),
                label = { Text("Supplier (optional)") },
                leadingIcon = { Icon(Icons.Outlined.Store, contentDescription = null) },
                singleLine = true
            )
            supplierMatches.filter { it.contains(supplierQuery, true) && supplierQuery.isNotBlank() && !it.equals(supplierQuery.trim(), true) }.take(5).forEach { name ->
                SuggestionRow(name, "Previous supplier") { onSelectSupplier(name) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = onAmountChange,
                    modifier = Modifier.fillMaxWidth().testTag("resource_amount_input"),
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("Purchase amount (₹) · Optional") },
                    singleLine = true,
                    supportingText = {
                        val calculated = amount.takeIf { it.isNotBlank() }?.let(::evaluateBasicMath)
                        Text(
                            when {
                                amount.isBlank() -> "Supports math expressions, e.g. 50*420"
                                calculated == null -> "Check expression. Use +, -, *, / or parentheses."
                                else -> "Total: ${formatCurrency(calculated, decimals = 2)}"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )
                // Quick operator chips so math entry is effortless on numeric/mobile keyboards.
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("+", "-", "*", "/", "(", ")").forEach { op ->
                        AssistChip(
                            onClick = { onAmountChange(amount + op) },
                            label = { Text(op, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Text("Receipt attachment (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                LabeledMediaButton(Icons.Outlined.PhotoCamera, "Camera", onTakePhoto, Modifier.weight(1f))
                LabeledMediaButton(Icons.Outlined.PhotoLibrary, "Gallery", onPickImage, Modifier.weight(1f))
                LabeledMediaButton(Icons.Outlined.PictureAsPdf, "PDF", onPickPdf, Modifier.weight(1f))
            }
            resourceReceiptUri?.let { receiptUri ->
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (receiptUri.endsWith(".pdf", true)) "PDF receipt attached" else "Photo receipt attached",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { onPreviewReceipt(receiptUri) }) { Icon(Icons.Outlined.Visibility, contentDescription = "Preview attachment") }
                        IconButton(onClick = onClearReceipt) { Icon(Icons.Outlined.Close, contentDescription = "Remove attachment") }
                    }
                }
            }

            Button(
                onClick = onSubmit,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("add_resource_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(if (isEditing) Icons.Default.Check else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isEditing) "Update resource" else "Add resource to journal")
            }
        }
    }
}
