package com.sitediary.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.ui.components.DashboardMetric
import com.sitediary.app.ui.components.EmptyState
import com.sitediary.app.ui.components.IconBadge
import com.sitediary.app.ui.components.SectionHeader
import com.sitediary.app.ui.components.formatCurrency
import com.sitediary.app.ui.components.formatQuantity
import com.sitediary.app.ui.theme.subtleBorder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    db: SiteDatabase,
    projectId: String,
    projectName: String,
    modifier: Modifier,
    onJournal: () -> Unit,
    onEditJournal: (String) -> Unit,
    onAi: () -> Unit
) {
    var selectedDate by remember(projectId) { mutableStateOf(Calendar.getInstance()) }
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

    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Date navigator pill
        Card(
            shape = RoundedCornerShape(18.dp),
            border = subtleBorder(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { selectedDate = (selectedDate.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) } },
                    modifier = Modifier.testTag("prev_day_button")
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous day")
                }
                TextButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f).testTag("date_selector_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (isToday) "Today" else SimpleDateFormat("EEEE", Locale.getDefault()).format(selectedDate.time),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(selectedDate.time),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                IconButton(
                    onClick = { selectedDate = (selectedDate.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) } },
                    modifier = Modifier.testTag("next_day_button")
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Next day")
                }
            }
            if (!isToday) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Viewing past/future date",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { selectedDate = Calendar.getInstance() },
                        modifier = Modifier.testTag("back_to_today_button")
                    ) {
                        Icon(Icons.Outlined.Today, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Jump to today")
                    }
                }
            }
        }

        // Architectural gradient hero card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            primaryColor,
                            primaryColor.copy(alpha = 0.86f)
                        )
                    )
                )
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                projectName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Outlined.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "DAILY RECORDED EXPENSE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                    )
                    Text(
                        formatCurrency(purchaseTotal, decimals = 2),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    if (isToday) "Logged today · $prettyDate" else "Logged on $prettyDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                )
            }
        }

        // KPI metrics row
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardMetric(
                label = "Journals",
                value = journals.size.toString(),
                icon = Icons.Outlined.EditNote,
                modifier = Modifier.weight(1f),
                accentColor = MaterialTheme.colorScheme.primary,
                badgeColor = primaryContainer.copy(alpha = 0.72f)
            )
            DashboardMetric(
                label = "Lines",
                value = resourceLineCount.toString(),
                icon = Icons.Outlined.Inventory2,
                modifier = Modifier.weight(1f),
                accentColor = MaterialTheme.colorScheme.secondary,
                badgeColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
            )
            DashboardMetric(
                label = "Types",
                value = dayTotals.size.toString(),
                icon = Icons.Outlined.Category,
                modifier = Modifier.weight(1f),
                accentColor = MaterialTheme.colorScheme.tertiary,
                badgeColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
            )
        }

        // Primary CTA
        Button(
            onClick = onJournal,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("new_journal_button"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("New daily journal", style = MaterialTheme.typography.titleMedium)
        }

        // Journal entries section
        SectionHeader(
            title = "Journal entries",
            subtitle = prettyDate,
            trailing = {
                TextButton(
                    onClick = onAi,
                    modifier = Modifier.testTag("home_search_button")
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Search")
                }
            }
        )

        if (journals.isEmpty()) {
            EmptyState(
                title = "No journals for this date",
                detail = "Log work progress, materials delivered, and site photos to build today's record.",
                icon = Icons.Outlined.EditNote,
                actionLabel = "Create journal",
                onAction = onJournal
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                journals.forEach { entry ->
                    Card(
                        onClick = { onEditJournal(entry.id) },
                        shape = RoundedCornerShape(16.dp),
                        border = subtleBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        modifier = Modifier.fillMaxWidth().testTag("journal_item_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconBadge(
                                icon = Icons.Outlined.Description,
                                containerColor = primaryContainer.copy(alpha = 0.72f),
                                contentColor = onPrimaryContainer
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    entry.description.ifBlank { "Daily site journal" },
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (entry.resourceCount == 1) "1 resource line · Tap to open"
                                    else "${entry.resourceCount} resource lines · Tap to open",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Outlined.ChevronRight,
                                contentDescription = "Open journal",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Resource totals section
        if (dayTotals.isNotEmpty()) {
            SectionHeader(
                title = "Resource totals",
                subtitle = "${dayTotals.size} distinct resource type(s)"
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dayTotals.forEach { (name, total) ->
                    val labelPart = name.substringBefore(" · ").trim()
                    val unitPart = name.substringAfter(" · ", "").trim()
                    Card(
                        onClick = { selectedResource = labelPart },
                        shape = RoundedCornerShape(16.dp),
                        border = subtleBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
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
                                Text(
                                    labelPart,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (unitPart.isNotBlank()) "Unit: $unitPart · Tap for source journals" else "Tap for source journals",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    formatQuantity(total),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Icon(
                                Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
                else LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matchingJournals, key = { it.id }) { entry ->
                        Card(
                            onClick = { selectedResource = null; onEditJournal(entry.id) },
                            shape = RoundedCornerShape(14.dp),
                            border = subtleBorder(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        entry.description.ifBlank { "Daily site journal" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${entry.date} · ${entry.resourceCount} resource line(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedResource = null }) { Text("Close") } }
        )
    }

    if (showDatePicker) {
        val utcInit = remember(selectedDate) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    selectedDate.get(Calendar.YEAR),
                    selectedDate.get(Calendar.MONTH),
                    selectedDate.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = utcInit)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
                        selectedDate = Calendar.getInstance().apply {
                            clear()
                            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
                        }
                    }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}
