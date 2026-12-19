package com.sitediary.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.SiteSearchResult
import com.sitediary.app.export.createAndShareExport
import com.sitediary.app.export.exportSearchResultsPdf
import com.sitediary.app.export.exportSearchResultsXlsx
import com.sitediary.app.ui.components.EmptyState
import com.sitediary.app.ui.components.formatCurrency
import com.sitediary.app.ui.components.formatQuantity
import com.sitediary.app.ui.theme.subtleBorder
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IntelligentSearchScreen(
    db: SiteDatabase,
    projectId: String,
    modifier: Modifier,
    onEditJournal: (String) -> Unit
) {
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
        else -> "${selectedSearchProjectIds.size} projects"
    }
    var filter by remember(projectId) { mutableStateOf("All") }
    var results by remember(projectId) { mutableStateOf(emptyList<SiteSearchResult>()) }
    var searched by remember(projectId) { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf("") }
    val suggestions = remember(searchProjectId, query, filter) { db.searchSuggestions(searchProjectId, query, filter) }
    val resultsListState = rememberLazyListState()
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val detectedDate = remember(query) {
        val range = Regex("(?i)(\\d{2}-\\d{2}-\\d{2})\\s+to\\s+(\\d{2}-\\d{2}-\\d{2})").find(query)
        fun formatDate(raw: String) = runCatching { SimpleDateFormat("dd-MM-yy", Locale.US).apply { isLenient = false }.parse(raw) }
            .getOrNull()?.let { SimpleDateFormat("dd MMM yyyy", Locale.US).format(it) }
        if (range != null) {
            val from = formatDate(range.groupValues[1])
            val to = formatDate(range.groupValues[2])
            if (from != null && to != null) "From $from to $to" else null
        } else Regex("(?i)(?:after\\s*)?(\\d{2}-\\d{2}-\\d{2})").find(query)?.groupValues?.get(1)?.let(::formatDate)?.let { "From $it onwards" }
    }

    fun runSearch() {
        keyboardController?.hide()
        results = if (query.isBlank()) emptyList() else db.intelligentSearch(searchProjectId, query.trim(), filter)
        searched = true
        exportMessage = ""
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Search records", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Find materials, suppliers, site notes, or date ranges across projects.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it; searched = false; results = emptyList(); exportMessage = "" },
            modifier = Modifier.fillMaxWidth().testTag("search_query_input"),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            label = { Text("Material, supplier, note or date") },
            placeholder = { Text("e.g. cement or 01-11-26 to 15-11-26") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = ""; results = emptyList(); searched = false; exportMessage = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) runSearch() })
        )

        LazyColumn(
            state = resultsListState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { projectMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                selectedSearchProjectName,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = projectMenuExpanded,
                            onDismissRequest = { projectMenuExpanded = false },
                            modifier = Modifier.heightIn(max = 420.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("All projects") },
                                leadingIcon = { Checkbox(checked = "*" in selectedSearchProjectIds, onCheckedChange = null) },
                                onClick = { selectedSearchProjectIds = setOf("*"); searched = false; results = emptyList(); exportMessage = "" }
                            )
                            HorizontalDivider()
                            availableSearchProjects.forEach { project ->
                                DropdownMenuItem(
                                    text = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                    Button(
                        onClick = { runSearch() },
                        enabled = query.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("search_records_button")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Search")
                    }
                }
            }

            if (query.isNotBlank() && !searched && suggestions.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        border = subtleBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(
                                "Suggestions",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                            suggestions.forEach { (value, kind) ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { query = value; runSearch() }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (detectedDate != null) {
                item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Detected date filter · $detectedDate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("All", "Supplier", "Material", "Notes").forEachIndexed { index, value ->
                        SegmentedButton(
                            selected = filter == value,
                            onClick = { filter = value; if (searched) runSearch() },
                            shape = SegmentedButtonDefaults.itemShape(index, 4)
                        ) { Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }

            if (searched) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        border = subtleBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${results.size} matching record(s)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        "$filter · $selectedSearchProjectName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (results.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            exportMessage = runCatching {
                                                createAndShareExport(context, "site-diary-search-${System.currentTimeMillis()}.pdf", "application/pdf") {
                                                    exportSearchResultsPdf(context, db, it, results)
                                                }
                                                "Sharing ${results.size} matching records as PDF."
                                            }.getOrElse { "PDF export failed: ${it.message ?: "Unknown error"}" }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export PDF")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            exportMessage = runCatching {
                                                createAndShareExport(context, "site-diary-search-${System.currentTimeMillis()}.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") {
                                                    exportSearchResultsXlsx(context, it, results)
                                                }
                                                "Sharing ${results.size} matching records as Excel (without photos)."
                                            }.getOrElse { "Excel export failed: ${it.message ?: "Unknown error"}" }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export Excel")
                                    }
                                }
                            }
                        }
                    }
                }
                if (exportMessage.isNotBlank()) {
                    item {
                        Text(
                            exportMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (exportMessage.contains("failed", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (results.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No matching records",
                            detail = "Try another material, supplier or date range, or widen the project scope.",
                            icon = Icons.Outlined.SearchOff
                        )
                    }
                } else {
                    items(results, key = { it.resourceId }) { item ->
                        Card(
                            onClick = { onEditJournal(item.journalId) },
                            shape = RoundedCornerShape(16.dp),
                            border = subtleBorder(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        item.resourceName.ifBlank { "Journal note match" },
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            item.date,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                if (item.resourceName.isNotBlank()) {
                                    Text(
                                        "${formatQuantity(item.quantity)} ${item.unit} · ${item.category}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (item.supplier.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Outlined.Store, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(item.supplier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (item.description.isNotBlank()) {
                                    Text(
                                        item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (item.amount != null) {
                                        Text(
                                            formatCurrency(item.amount, decimals = 2),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text("Open journal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        border = subtleBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Quick search tips", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Use dd-MM-yy for date filtering — e.g. \"01-11-26 to 15-11-26\" for a range, or a single date for onwards.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Cement", "TMT", "Labour", "Shree Cement").forEach { sample ->
                                    AssistChip(
                                        onClick = { query = sample; runSearch() },
                                        label = { Text(sample) },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
