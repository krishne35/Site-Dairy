package com.sitediary.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.sitediary.app.ui.components.IconBadge
import com.sitediary.app.ui.components.SectionHeader
import com.sitediary.app.ui.components.formatCurrency
import com.sitediary.app.ui.components.formatQuantity
import com.sitediary.app.ui.components.isoDateToUtcMillis
import com.sitediary.app.ui.components.utcMillisToIsoDate
import com.sitediary.app.ui.theme.subtleBorder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
    var resourceSort by remember(projectId) { mutableStateOf("Amount") }
    var appliedResourceStart by remember(projectId) { mutableStateOf("") }
    var appliedResourceEnd by remember(projectId) { mutableStateOf("") }
    var activePreset by remember(projectId) { mutableStateOf("All time") }
    var showResourceStartPicker by remember { mutableStateOf(false) }
    var showResourceEndPicker by remember { mutableStateOf(false) }

    val matchingJournals = selectedResource?.let { db.journalsForResource(projectId, it.first, it.second) }.orEmpty()
    val breakdownJournals = selectedBreakdown?.let { (type, value) ->
        if (type == "category") db.journalsForCategory(projectId, value) else db.journalsForSupplier(projectId, value)
    }.orEmpty()
    val selectedResourceSuppliers = selectedResource?.let { db.resourceSuppliers(projectId, it.first, it.second) }.orEmpty()
    val selectedResourceTrend = selectedResource?.let { db.resourceTrend(projectId, it.first, it.second, appliedResourceStart, appliedResourceEnd) }.orEmpty()
    val resourceAggregates = db.resourceAggregates(projectId, appliedResourceStart, appliedResourceEnd)
    val supplierRankings = db.supplierAggregates(projectId, appliedResourceStart, appliedResourceEnd)
    val supplierMaterials = db.supplierMaterialAggregates(projectId, appliedResourceStart, appliedResourceEnd)
    val categoryAggregates = if (showResources) db.categoryAggregates(projectId, appliedResourceStart, appliedResourceEnd) else emptyList()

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
    val totalRecords = resourceAggregates.sumOf { it.recordCount }
    val maxCategorySpend = categoryAggregates.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
    val maxResourceSpend = visibleResourceAggregates.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0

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

    val primaryColor = MaterialTheme.colorScheme.primary

    fun formatDisplayDate(iso: String): String = runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)!!
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(parsed)
    }.getOrDefault(iso)

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (showResources) "Resources" else "Weekly report",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                if (showResources) "Track category spend, suppliers, and material usage."
                else "Review weekly site activity and export formatted reports.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (showResources) {
            // Gradient summary hero card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(primaryColor, primaryColor.copy(alpha = 0.86f))))
                    .drawBehind {
                        val lineColor = Color.White.copy(alpha = 0.08f)
                        val step = 34.dp.toPx()
                        var x = -size.height
                        while (x < size.width + size.height) {
                            drawLine(lineColor, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 1.dp.toPx())
                            x += step
                        }
                    }
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (appliedResourceStart.isBlank()) "ALL-TIME PURCHASE VALUE" else "PERIOD PURCHASE VALUE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        )
                        Spacer(Modifier.weight(1f))
                        Icon(
                            Icons.Outlined.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        formatCurrency(allTimeSpend),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "${resourceAggregates.size} items",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "$totalRecords records",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Quick date range filter card (replaces raw YYYY-MM-DD text fields!)
            Card(
                shape = RoundedCornerShape(18.dp),
                border = subtleBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("All time", "Last 7 days", "Last 30 days", "Custom").forEach { preset ->
                            FilterChip(
                                selected = activePreset == preset,
                                onClick = {
                                    activePreset = preset
                                    when (preset) {
                                        "All time" -> { appliedResourceStart = ""; appliedResourceEnd = "" }
                                        "Last 7 days" -> {
                                            val endCal = Calendar.getInstance()
                                            val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
                                            appliedResourceStart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(startCal.time)
                                            appliedResourceEnd = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(endCal.time)
                                        }
                                        "Last 30 days" -> {
                                            val endCal = Calendar.getInstance()
                                            val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -29) }
                                            appliedResourceStart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(startCal.time)
                                            appliedResourceEnd = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(endCal.time)
                                        }
                                        "Custom" -> {
                                            if (appliedResourceStart.isBlank()) {
                                                val endCal = Calendar.getInstance()
                                                val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -29) }
                                                appliedResourceStart = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(startCal.time)
                                                appliedResourceEnd = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(endCal.time)
                                            }
                                        }
                                    }
                                },
                                label = { Text(preset) }
                            )
                        }
                    }
                    if (activePreset == "Custom" || appliedResourceStart.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showResourceStartPicker = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (appliedResourceStart.isNotBlank()) formatDisplayDate(appliedResourceStart) else "Start date",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = { showResourceEndPicker = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (appliedResourceEnd.isNotBlank()) formatDisplayDate(appliedResourceEnd) else "End date",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // Category breakdown with visual bars
            if (categoryAggregates.isNotEmpty()) {
                SectionHeader("Category breakdown", subtitle = "${categoryAggregates.size} active categories")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    categoryAggregates.forEach { categoryItem ->
                        val ratio = (categoryItem.amount / maxCategorySpend).toFloat().coerceIn(0f, 1f)
                        Card(
                            onClick = { selectedBreakdown = "category" to categoryItem.category },
                            shape = RoundedCornerShape(16.dp),
                            border = subtleBorder(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    IconBadge(
                                        icon = Icons.Outlined.Category,
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                                        contentColor = MaterialTheme.colorScheme.tertiary,
                                        size = 36.dp,
                                        iconSize = 18.dp
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(categoryItem.category, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${categoryItem.recordCount} records · ${formatQuantity(categoryItem.quantity)} qty",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(formatCurrency(categoryItem.amount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (allTimeSpend > 0.0) {
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Supplier summary
            if (supplierRankings.isNotEmpty()) {
                SectionHeader("Supplier summary", subtitle = "${supplierRankings.size} suppliers")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    supplierRankings.forEach { supplier ->
                        val suppliedItems = supplierMaterials.filter { it.supplier == supplier.supplier }
                        Card(
                            onClick = { selectedBreakdown = "supplier" to supplier.supplier },
                            shape = RoundedCornerShape(16.dp),
                            border = subtleBorder(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    IconBadge(
                                        icon = Icons.Outlined.Store,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        size = 38.dp,
                                        iconSize = 19.dp
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(supplier.supplier, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${supplier.resourceCount} materials · ${supplier.recordCount} records · Last ${supplier.lastUsed}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (suppliedItems.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    suppliedItems.forEach { material ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                Text(material.resourceName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${formatQuantity(material.quantity)} ${material.unit} · ${material.recordCount} record(s)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (material.amountRecordCount > 0 && material.amount != null) {
                                                Text(formatCurrency(material.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Resource overview list
            SectionHeader("Resource overview", subtitle = "Tap any item for monthly trend & history")
            OutlinedTextField(
                value = resourceQuery,
                onValueChange = { resourceQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("resource_filter_input"),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                placeholder = { Text("Filter by resource or unit") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (resourceQuery.isNotEmpty()) {
                        IconButton(onClick = { resourceQuery = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") }
                    }
                }
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sort:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf("Amount", "Quantity", "Recent", "Name").forEach { option ->
                    FilterChip(
                        selected = resourceSort == option,
                        onClick = { resourceSort = option },
                        label = { Text(option) }
                    )
                }
            }
            if (resourceAggregates.isEmpty()) {
                EmptyState(
                    title = "No resources recorded yet",
                    detail = "Add materials to a daily journal and their project totals will appear here.",
                    icon = Icons.Outlined.Inventory2
                )
            } else {
                if (visibleResourceAggregates.isEmpty()) {
                    EmptyState(
                        title = "No matching resources",
                        detail = "Try another resource name or unit.",
                        icon = Icons.Outlined.Search
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleResourceAggregates.forEach { item ->
                        val ratio = (item.amount / maxResourceSpend).toFloat().coerceIn(0f, 1f)
                        Card(
                            onClick = { selectedResource = item.name to item.unit },
                            shape = RoundedCornerShape(16.dp),
                            border = subtleBorder(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${formatQuantity(item.quantity)} ${item.unit} · ${item.recordCount} records · Last ${item.lastUsed}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(formatCurrency(item.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (item.amount > 0.0) {
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Weekly Report mode
            Card(
                shape = RoundedCornerShape(18.dp),
                border = subtleBorder(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { weekOffset-- }) { Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous week") }
                    TextButton(
                        onClick = { showWeekPicker = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (weekOffset == 0) "This week" else "Mon – Sun",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(weekLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        }
                    }
                    IconButton(onClick = { weekOffset++ }) { Icon(Icons.Outlined.ChevronRight, contentDescription = "Next week") }
                }
                if (weekOffset != 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { weekOffset = 0 }) {
                            Icon(Icons.Outlined.Today, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Back to this week")
                        }
                    }
                }
            }

            // Weekly hero card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(primaryColor, primaryColor.copy(alpha = 0.86f))))
                    .drawBehind {
                        val lineColor = Color.White.copy(alpha = 0.08f)
                        val step = 34.dp.toPx()
                        var x = -size.height
                        while (x < size.width + size.height) {
                            drawLine(lineColor, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 1.dp.toPx())
                            x += step
                        }
                    }
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "WEEKLY PURCHASES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        )
                        Text(
                            formatCurrency(weeklySpend),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            "${weeklyTotals.size} resource type(s) · $start to $end",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        Icons.Outlined.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = { exportFormat = "pdf"; exportStartMillis = weekStartDate.time; exportEndMillis = calendar.timeInMillis; showExportRangeDialog = true },
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("export_pdf_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export PDF")
                }
                OutlinedButton(
                    onClick = { exportFormat = "xlsx"; exportStartMillis = weekStartDate.time; exportEndMillis = calendar.timeInMillis; showExportRangeDialog = true },
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("export_xlsx_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export Excel")
                }
            }
            Text(
                "PDF includes site photos. Excel creates a native .xlsx workbook with one row per resource entry.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (weeklyTotals.isEmpty()) {
                EmptyState(
                    title = "No resource records this week",
                    detail = "Add daily journal entries during this week to build the weekly summary.",
                    icon = Icons.Outlined.Inventory2
                )
            } else {
                SectionHeader("Resource totals this week", subtitle = "${weeklyTotals.size} types recorded")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    weeklyTotals.forEach { (name, total) ->
                        val parts = name.split(" · ", limit = 2)
                        val rName = parts.first().trim()
                        val rUnit = parts.getOrElse(1) { "" }.trim()
                        Card(
                            onClick = { selectedResource = rName to rUnit },
                            shape = RoundedCornerShape(16.dp),
                            border = subtleBorder(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconBadge(
                                    icon = Icons.Outlined.Inventory2,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    size = 38.dp,
                                    iconSize = 19.dp
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(rName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (rUnit.isNotBlank()) "Unit: $rUnit · Tap for journals" else "Tap for journals",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        formatQuantity(total),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showResourceStartPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = if (appliedResourceStart.isNotBlank()) isoDateToUtcMillis(appliedResourceStart) else System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showResourceStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val picked = utcMillisToIsoDate(millis)
                        appliedResourceStart = picked
                        if (appliedResourceEnd.isBlank() || appliedResourceEnd < picked) appliedResourceEnd = picked
                        activePreset = "Custom"
                    }
                    showResourceStartPicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showResourceStartPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    if (showResourceEndPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = if (appliedResourceEnd.isNotBlank()) isoDateToUtcMillis(appliedResourceEnd) else System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showResourceEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val picked = utcMillisToIsoDate(millis)
                        appliedResourceEnd = picked
                        if (appliedResourceStart.isBlank() || appliedResourceStart > picked) appliedResourceStart = picked
                        activePreset = "Custom"
                    }
                    showResourceEndPicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showResourceEndPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    if (selectedBreakdown != null) {
        val (kind, value) = selectedBreakdown!!
        AlertDialog(
            onDismissRequest = { selectedBreakdown = null },
            title = { Text(if (kind == "category") "Category · $value" else "Supplier · $value") },
            text = {
                if (breakdownJournals.isEmpty()) {
                    Text("No matching journal entries found.")
                } else {
                    LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(breakdownJournals, key = { it.id }) { entry ->
                            val matchingLines = db.resourcesForEntry(entry.id).filter {
                                if (kind == "category") it.category.equals(value, true) else it.supplier.equals(value, true)
                            }
                            Card(
                                onClick = { selectedBreakdown = null; onEditJournal(entry.id) },
                                shape = RoundedCornerShape(14.dp),
                                border = subtleBorder(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.description.ifBlank { "Daily site journal" }, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(entry.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                                    }
                                    matchingLines.forEach { line ->
                                        Text(
                                            "• ${line.name}: ${formatQuantity(line.quantity)} ${line.unit}" +
                                                (if (line.amount != null) " · ${formatCurrency(line.amount)}" else ""),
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
            title = { Text("${selectedResource?.first} (${selectedResource?.second})") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("MONTHLY TREND", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (selectedResourceTrend.isEmpty()) {
                        Text("No monthly history available.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val maxQuantity = selectedResourceTrend.maxOf { it.quantity }.coerceAtLeast(0.0001)
                        selectedResourceTrend.forEach { trend ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(trend.period, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "${formatQuantity(trend.quantity)} ${selectedResource?.second.orEmpty()} · ${formatCurrency(trend.amount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (trend.quantity / maxQuantity).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text("SUPPLIERS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (selectedResourceSuppliers.isEmpty()) {
                        Text("No supplier history recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        selectedResourceSuppliers.forEach { supplierItem ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(supplierItem.supplier, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${formatQuantity(supplierItem.quantity)} ${selectedResource?.second.orEmpty()} · ${supplierItem.recordCount} records",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(formatCurrency(supplierItem.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text("JOURNAL HISTORY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (matchingJournals.isEmpty()) {
                        Text("No journals found for this resource.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            matchingJournals.forEach { entry ->
                                Card(
                                    onClick = { selectedResource = null; onEditJournal(entry.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = subtleBorder(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.description.ifBlank { "Daily site journal" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text("${entry.date} · ${entry.resourceCount} record(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                                    }
                                }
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
            title = { Text("Export ${if (exportFormat == "pdf") "PDF" else "Excel"} date range") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { showExportStartPicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("From · ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(exportStartMillis))}")
                    }
                    OutlinedButton(onClick = { showExportEndPicker = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("To · ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(exportEndMillis))}")
                    }
                    if (exportStartMillis > exportEndMillis) {
                        Text("Start date must be on or before end date.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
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
                }) { Text("Export") }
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
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
                        val chosen = Calendar.getInstance().apply {
                            clear()
                            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
                            firstDayOfWeek = Calendar.MONDAY
                            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                        }
                        val current = Calendar.getInstance().apply {
                            firstDayOfWeek = Calendar.MONDAY
                            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                        }
                        weekOffset = Math.round((chosen.timeInMillis - current.timeInMillis).toDouble() / (7.0 * 24 * 60 * 60 * 1000)).toInt()
                    }
                    showWeekPicker = false
                }) { Text("Select week") }
            },
            dismissButton = { TextButton(onClick = { showWeekPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}
