package com.sitediary.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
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
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.ui.components.DashboardMetric
import com.sitediary.app.ui.components.EmptyState
import com.sitediary.app.ui.components.formatQuantity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
    val money = remember {
        NumberFormat.getCurrencyInstance(Locale.Builder().setLanguage("en").setRegion("IN").build()).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 0
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Daily overview", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.LocationOn, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                Text(projectName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { selectedDate = (selectedDate.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) } },
                    modifier = Modifier.testTag("prev_day_button")
                ) {
                    Icon(Icons.Default.ChevronLeft, "Previous day")
                }
                TextButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f).testTag("date_selector_button"),
                    contentPadding = PaddingValues(vertical = 10.dp)
                ) {
                    Icon(Icons.Default.CalendarMonth, null)
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (isToday) "Today" else SimpleDateFormat("EEEE", Locale.getDefault()).format(selectedDate.time),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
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
                    Icon(Icons.Default.ChevronRight, "Next day")
                }
            }
            if (!isToday) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { selectedDate = Calendar.getInstance() }, modifier = Modifier.testTag("back_to_today_button")) {
                        Icon(Icons.Default.Today, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Back to today")
                    }
                }
            }
        }

        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("TOTAL RECORDED EXPENSE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(money.format(purchaseTotal), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(
                    if (isToday) "Recorded today" else "Recorded on ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(selectedDate.time)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardMetric("Journals", journals.size.toString(), Icons.Default.EditNote, Modifier.weight(1f))
            DashboardMetric("Resource lines", resourceLineCount.toString(), Icons.Default.Inventory2, Modifier.weight(1f))
            DashboardMetric("Resource types", dayTotals.size.toString(), Icons.Default.Category, Modifier.weight(1f))
        }

        Button(
            onClick = onJournal,
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("new_journal_button"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("New journal", style = MaterialTheme.typography.titleMedium)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Journal entries", style = MaterialTheme.typography.titleLarge)
                Text(prettyDate, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onAi, modifier = Modifier.testTag("home_search_button")) {
                Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Search")
            }
        }
        if (journals.isEmpty()) {
            EmptyState("No journals for this date", "Choose another date or create the first site record.")
        } else {
            journals.forEach { entry ->
                Card(
                    onClick = { onEditJournal(entry.id) },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.testTag("journal_item_card")
                ) {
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
                Card(
                    onClick = { selectedResource = name.substringBefore(" · ").trim() },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    ListItem(
                        headlineContent = { Text(name, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("Tap to view source journals") },
                        leadingContent = { Icon(Icons.Default.Inventory2, null, tint = MaterialTheme.colorScheme.secondary) },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(formatQuantity(total), fontWeight = FontWeight.SemiBold)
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
                    pickerState.selectedDateMillis?.let { millis ->
                        selectedDate = Calendar.getInstance().apply { timeInMillis = millis }
                    }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}
