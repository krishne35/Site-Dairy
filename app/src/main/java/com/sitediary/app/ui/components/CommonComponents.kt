package com.sitediary.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun DashboardMetric(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowRowCompat(items: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            FilterChip(
                selected = selected == item,
                onClick = { onSelect(item) },
                label = { Text(item) }
            )
        }
    }
}

@Composable
fun SuggestionRow(name: String, detail: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Medium)
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.AddCircleOutline, null, tint = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
fun EmptyState(title: String, detail: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Default.Inbox, null, tint = MaterialTheme.colorScheme.secondary)
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

fun formatQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString()
    else String.format(Locale.getDefault(), "%.2f", value).trimEnd('0').trimEnd('.')

/** Safely evaluates basic arithmetic typed into an amount field. */
fun evaluateBasicMath(expression: String): Double? {
    if (expression.isBlank()) return null
    return runCatching {
        class Parser(private val input: String) {
            private var index = 0
            private fun spaces() {
                while (index < input.length && input[index].isWhitespace()) index++
            }
            private fun consume(c: Char): Boolean {
                spaces()
                if (index < input.length && input[index] == c) {
                    index++
                    return true
                }
                return false
            }
            fun parse(): Double {
                val result = sum()
                spaces()
                require(index == input.length) { "Unexpected character" }
                require(result.isFinite()) { "Invalid result" }
                return result
            }
            private fun sum(): Double {
                var value = product()
                while (true) {
                    value = when {
                        consume('+') -> value + product()
                        consume('-') -> value - product()
                        else -> return value
                    }
                }
            }
            private fun product(): Double {
                var value = atom()
                while (true) {
                    value = when {
                        consume('*') || consume('×') -> value * atom()
                        consume('/') || consume('÷') -> {
                            val divisor = atom()
                            require(divisor != 0.0) { "Division by zero" }
                            value / divisor
                        }
                        else -> return value
                    }
                }
            }
            private fun atom(): Double {
                spaces()
                if (consume('+')) return atom()
                if (consume('-')) return -atom()
                if (consume('(')) {
                    val value = sum()
                    require(consume(')')) { "Missing closing parenthesis" }
                    return value
                }
                spaces()
                val start = index
                var dotSeen = false
                while (index < input.length) {
                    val c = input[index]
                    if (c.isDigit()) index++
                    else if (c == '.' && !dotSeen) {
                        dotSeen = true
                        index++
                    } else break
                }
                require(index > start && input.substring(start, index) != ".") { "Number expected" }
                return input.substring(start, index).toDouble()
            }
        }
        Parser(expression).parse()
    }.getOrNull()
}
