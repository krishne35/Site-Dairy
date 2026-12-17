package com.sitediary.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sitediary.app.data.ResourceAggregate
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.export.ExportJournal
import com.sitediary.app.export.ExportPayload
import com.sitediary.app.export.ExportPhoto
import com.sitediary.app.export.ExportResource
import com.sitediary.app.export.createAndShareExport
import com.sitediary.app.export.writePdfReport
import com.sitediary.app.export.writeReportXlsx
import com.sitediary.app.ui.components.EmptyState
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    db: SiteDatabase,
    projectId: String,
    modifier: Modifier,
    onEditJournal: (String) -> Unit,
    showResources: Boolean
) {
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
    var selectedBreakdown by remember { mutableStateOf<Pair<String, String>?>(null) }
    var resourceQuery by remember(projectId) { mutableStateOf("") }
    var resourceSort by remember(projectId) { mutableStateOf("Name") }
    var resourceStartDate by remember(projectId) { mutableStateOf("") }
    var resourceEndDate by remember(projectId) { mutableStateOf("") }
    var appliedResourceStart by remember(projectId) { mutableStateOf("") }
    var appliedResourceEnd by remember(projectId) { mutableStateOf("") }

    val matchingJournals = selectedResource?.let { db.journalsForResource(projectId, it.first, it.second) }.orEmpty()
    val breakdownJournals = selectedBreakdown?.let { (type, value) ->
        if (type == "category") db.journalsForCategory(projectId, value) else db.journalsForSupplier(projectId, value)
    }.orEmpty()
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
    val moneyFormat = remember {
        NumberFormat.getCurrencyInstance(Locale.Builder().setLanguage("en").setRegion("IN").build()).apply {
            maximumFractionDigits = 0
        }
    }
    val calendar = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        add(Calendar.WEEK_OF_YEAR, weekOffset)
    }
    val weekStartDate = calendar.time
    val start = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(weekStartDate)
    calendar.add(Calendar.DAY_OF_YEAR, 6)
    val end = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
    val weeklyTotals = db.totalsForDateRange(projectId, start, end)
    val weeklySpend = db.purchaseTotalForDateRange(projectId, start, end)
    val weekLabel = "${SimpleDateFormat("dd MMM", Locale.getDefault()).format(weekStartDate)} – ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(calendar.time)}"

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (showResources) "Resources" else "Weekly report",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold
        )
        if (showResources) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (appliedResourceStart.isBlank()) "ALL-TIME PURCHASE VALUE" else "PURCHASE VALUE IN SELECTED PERIOD",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(moneyFormat.format(allTimeSpend), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${resourceAggregates.size} resource and unit combinations · ${resourceAggregates.sumOf { it.recordCount }} records",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text("Date range", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(resourceStartDate, { resourceStartDate = it }, modifier = Modifier.weight(1f), label = { Text("From") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
                OutlinedTextField(resourceEndDate, { resourceEndDate = it }, modifier = Modifier.weight(1f), label = { Text("To") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (resourceStartDate.isBlank() && resourceEndDate.isBlank()) {
                        appliedResourceStart = ""
                        appliedResourceEnd = ""
                    } else if (resourceStartDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                        resourceEndDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                        resourceStartDate <= resourceEndDate
                    ) {
                        appliedResourceStart = resourceStartDate
                        appliedResourceEnd = resourceEndDate
                    }
                }) { Text("Apply range") }
                TextButton(onClick = {
                    resourceStartDate = ""; resourceEndDate = ""; appliedResourceStart = ""; appliedResourceEnd = ""
                }) { Text("All time") }
                TextButton(onClick = {
                    val endCal = Calendar.getInstance()
                    val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -29) }
                    resourceStartDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(startCal.time)
                    resourceEndDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(endCal.time)
                    appliedResourceStart = resourceStartDate
                    appliedResourceEnd = resourceEndDate
                }) { Text("Last 30 days") }
            }
            if (appliedResourceStart.isNotBlank() && appliedResourceEnd.isNotBlank()) {
                Text("Showing $appliedResourceStart to $appliedResourceEnd", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val categoryAggregates = db.categoryAggregates(projectId, appliedResourceStart, appliedResourceEnd)
            if (categoryAggregates.isNotEmpty()) {
                Text("Category breakdown", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                categoryAggregates.forEach { categoryItem ->
                    Card(
                        onClick = { selectedBreakdown = "category" to categoryItem.category },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(categoryItem.category, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${categoryItem.recordCount} records · ${String.format(Locale.getDefault(), "%,.2f", categoryItem.quantity)} total quantity",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                    Card(
                        onClick = { selectedBreakdown = "supplier" to supplier.supplier },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(supplier.supplier, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${supplier.resourceCount} materials · ${supplier.recordCount} supply records · Last ${supplier.lastUsed}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            suppliedItems.forEach { material ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(material.resourceName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${String.format(Locale.getDefault(), "%,.2f", material.quantity)} ${material.unit} · ${material.recordCount} record(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                value = resourceQuery,
                onValueChange = { resourceQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("resource_filter_input"),
                singleLine = true,
                placeholder = { Text("Search resource or unit") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (resourceQuery.isNotEmpty()) {
                        IconButton(onClick = { resourceQuery = "" }) { Icon(Icons.Default.Close, "Clear search") }
                    }
                }
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                    Card(
                        onClick = { selectedResource = item.name to item.unit },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = { weekOffset-- }) { Icon(Icons.Default.ChevronLeft, "Previous week") }
                OutlinedButton(onClick = { showWeekPicker = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp)); Text(weekLabel)
                }
                IconButton(onClick = { weekOffset++ }) { Icon(Icons.Default.ChevronRight, "Next week") }
            }
            Text("Monday – Sunday · $start to $end", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                OutlinedButton(
                    onClick = { exportFormat = "pdf"; exportStartMillis = weekStartDate.time; exportEndMillis = calendar.timeInMillis; showExportRangeDialog = true },
                    modifier = Modifier.weight(1f).testTag("export_pdf_button")
                ) { Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(6.dp)); Text("Export PDF") }
                OutlinedButton(
                    onClick = { exportFormat = "xlsx"; exportStartMillis = weekStartDate.time; exportEndMillis = calendar.timeInMillis; showExportRangeDialog = true },
                    modifier = Modifier.weight(1f).testTag("export_xlsx_button")
                ) { Icon(Icons.Default.TableChart, null); Spacer(Modifier.width(6.dp)); Text("Export Excel") }
            }
            Text("Excel creates a native .xlsx workbook with one row per resource entry.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (weeklyTotals.isEmpty()) EmptyState("No resource records this week", "Add daily journal entries during this week to build the report.")
            else {
                Text("Resource totals this week", style = MaterialTheme.typography.titleLarge)
                weeklyTotals.forEach { (name, total) ->
                    Card(
                        onClick = {
                            val parts = name.split(" · ", limit = 2)
                            selectedResource = parts.first().trim() to parts.getOrElse(1) { "" }.trim()
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        ListItem(
                            headlineContent = { Text(name) },
                            supportingContent = { Text("Tap to view every journal mentioning this resource") },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(total.toString(), fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Default.ChevronRight, null)
                                }
                            }
                        )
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
                                    Text(
                                        "${String.format(Locale.getDefault(), "%.2f", trend.quantity)} ${selectedResource?.second.orEmpty()} · ${moneyFormat.format(trend.amount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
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
                        ExportJournal(
                            j.date, j.description,
                            db.attachmentsForEntry(j.id).filter { it.mimeType.startsWith("image/") }.map { ExportPhoto(it.displayName, it.mimeType, it.uri) },
                            db.resourcesForEntry(j.id).map { r ->
                                ExportResource(r.category, r.name, r.quantity.toString(), r.unit, r.supplier, r.amount?.toString() ?: "")
                            }
                        )
                    })
                    showExportRangeDialog = false
                    if (exportFormat == "pdf") {
                        createAndShareExport(context, "site-diary-$exportStart-to-$exportEnd.pdf", "application/pdf") { writePdfReport(context, it, payload) }
                    } else {
                        createAndShareExport(context, "site-diary-$exportStart-to-$exportEnd.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") { writeReportXlsx(context, it, payload) }
                    }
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
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = weekStartDate.time)
        DatePickerDialog(
            onDismissRequest = { showWeekPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val chosen = Calendar.getInstance().apply { timeInMillis = millis; firstDayOfWeek = Calendar.MONDAY; set(Calendar.DAY_OF_WEEK, Calendar.MONDAY) }
                        val current = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY; set(Calendar.DAY_OF_WEEK, Calendar.MONDAY) }
                        weekOffset = ((chosen.timeInMillis - current.timeInMillis) / (7L * 24 * 60 * 60 * 1000)).toInt()
                    }
                    showWeekPicker = false
                }) { Text("Select week") }
            },
            dismissButton = { TextButton(onClick = { showWeekPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}
