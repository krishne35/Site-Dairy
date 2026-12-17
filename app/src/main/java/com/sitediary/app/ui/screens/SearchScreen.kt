package com.sitediary.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.SiteSearchResult
import com.sitediary.app.export.createAndShareExport
import com.sitediary.app.export.exportSearchResultsPdf
import com.sitediary.app.export.exportSearchResultsXlsx
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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
        else -> "${selectedSearchProjectIds.size} projects selected"
    }
    var filter by remember(projectId) { mutableStateOf("All") }
    var results by remember(projectId) { mutableStateOf(emptyList<SiteSearchResult>()) }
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
            val from = formatDate(range.groupValues[1])
            val to = formatDate(range.groupValues[2])
            if (from != null && to != null) "From $from to $to" else null
        } else Regex("(?i)(?:after\\s*)?(\\d{2}-\\d{2}-\\d{2})").find(query)?.groupValues?.get(1)?.let(::formatDate)?.let { "From $it onwards" }
    }
    fun runSearch() {
        results = if (query.isBlank()) emptyList() else db.intelligentSearch(searchProjectId, query.trim(), filter)
        searched = true
        exportMessage = ""
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; searched = false; results = emptyList(); exportMessage = "" },
            modifier = Modifier.fillMaxWidth().testTag("search_query_input"),
            singleLine = true,
            label = { Text("Material, supplier, note or date") },
            placeholder = { Text("e.g. cement or 01-11-26 to 15-11-26 cement") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = ""; results = emptyList(); searched = false; exportMessage = "" }) {
                        Icon(Icons.Default.Close, "Clear search")
                    }
                }
            }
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
                                onClick = { selectedSearchProjectIds = setOf("*"); searched = false; results = emptyList(); exportMessage = "" }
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
                            DropdownMenuItem(text = { Text("Done", fontWeight = FontWeight.SemiBold) }, onClick = { projectMenuExpanded = false })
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
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                        .clickable { query = value; runSearch() }
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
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
                Text(
                    "Date format: dd-MM-yy · Use 01-11-26 to 15-11-26 for a date range, or a single date for onwards.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        SegmentedButton(
                            selected = filter == value,
                            onClick = { filter = value; if (searched) runSearch() },
                            shape = SegmentedButtonDefaults.itemShape(index, 4)
                        ) { Text(value) }
                    }
                }
            }
            item {
                Button(
                    onClick = { runSearch() },
                    enabled = query.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("search_records_button")
                ) {
                    Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Search records")
                }
            }
            if (searched) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${results.size} matching records", fontWeight = FontWeight.SemiBold)
                            Text("$filter · $selectedSearchProjectName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    exportMessage = runCatching {
                                        createAndShareExport(context, "site-diary-search-${System.currentTimeMillis()}.pdf", "application/pdf") {
                                            exportSearchResultsPdf(context, db, it, results)
                                        }
                                        "Sharing ${results.size} matching records as PDF."
                                    }.getOrElse { "PDF export failed: ${it.message ?: "Unknown error"}" }
                                },
                                enabled = results.isNotEmpty()
                            ) { Icon(Icons.Default.PictureAsPdf, "Export PDF") }
                            IconButton(
                                onClick = {
                                    exportMessage = runCatching {
                                        createAndShareExport(context, "site-diary-search-${System.currentTimeMillis()}.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") {
                                            exportSearchResultsXlsx(context, it, results)
                                        }
                                        "Sharing ${results.size} matching records as Excel. Photos are not included."
                                    }.getOrElse { "Excel export failed: ${it.message ?: "Unknown error"}" }
                                },
                                enabled = results.isNotEmpty()
                            ) { Icon(Icons.Default.FileDownload, "Export Excel") }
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
                        ElevatedCard(
                            onClick = { onEditJournal(item.journalId) },
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.resourceName.ifBlank { "Journal note match" }, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                    Text(item.date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                if (item.resourceName.isNotBlank()) Text("${item.quantity} ${item.unit} · ${item.category}", style = MaterialTheme.typography.bodyMedium)
                                if (item.supplier.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Store, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(6.dp))
                                        Text(item.supplier, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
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
