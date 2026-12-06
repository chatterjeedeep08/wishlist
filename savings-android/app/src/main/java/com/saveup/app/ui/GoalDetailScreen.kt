package com.saveup.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.saveup.app.data.Entry
import com.saveup.app.data.Goal
import com.saveup.app.data.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailScreen(
    goal: Goal,
    isTop: Boolean,
    onBack: () -> Unit,
    onMakeTop: () -> Unit,
    onEdit: (String, Long, Long?) -> Unit,
    onDelete: () -> Unit,
    onAddEntry: (Long, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // null = closed, false = deposit, true = withdrawal
    var amountMode by rememberSaveable { mutableStateOf<Boolean?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(goal.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = onMakeTop, enabled = !isTop) {
                        if (isTop) Icon(Icons.Default.Star, contentDescription = "Top purchase", tint = ReachedColor)
                        else Icon(Icons.Outlined.StarOutline, contentDescription = "Make top purchase")
                    }
                    IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, contentDescription = "Edit") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                },
            )
        },
    ) { padding ->
        val history = goal.entries.sortedByDescending { it.timestamp }
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SummaryCard(goal, isTop) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { amountMode = false }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add savings")
                    }
                    OutlinedButton(
                        onClick = { amountMode = true },
                        enabled = goal.savedMinor > 0,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Withdraw")
                    }
                }
            }
            item {
                Text("History", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            }
            if (history.isEmpty()) {
                item {
                    Text(
                        "Nothing logged yet. Each time you set money aside, add it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(history, key = { it.id }) { entry ->
                EntryRow(entry, onDelete = { onDeleteEntry(entry.id) })
                HorizontalDivider()
            }
        }
    }

    if (editing) {
        GoalEditorDialog(
            initial = goal,
            showMakeTop = false,
            onDismiss = { editing = false },
            onSave = { name, target, deadline, _ ->
                onEdit(name, target, deadline)
                editing = false
            },
        )
    }
    amountMode?.let { withdraw ->
        AmountDialog(
            withdraw = withdraw,
            maxMinor = if (withdraw) goal.savedMinor else null,
            onDismiss = { amountMode = null },
            onSave = { amount, note ->
                onAddEntry(amount, note)
                amountMode = null
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${goal.name}?") },
            text = { Text("Its savings history is deleted too.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SummaryCard(goal: Goal, isTop: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    Money.format(goal.savedMinor),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "of ${Money.format(goal.targetMinor)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp).weight(1f),
                )
                Text(
                    "${(goal.progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (goal.isReached) ReachedColor else MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(12.dp))
            GoalProgressBar(goal, height = 14.dp)
            Spacer(Modifier.height(16.dp))

            if (goal.isReached) {
                Text("You've saved enough. Go buy it.", style = MaterialTheme.typography.bodyLarge, color = ReachedColor)
            } else {
                Stat("Still needed", Money.format(goal.remainingMinor))
            }
            goal.deadline?.let { d ->
                val today = LocalDate.now()
                val days = ChronoUnit.DAYS.between(today, d)
                Stat(
                    "Buy-by date",
                    d.format(dateFormat) + when {
                        days > 1 -> " ($days days left)"
                        days == 1L -> " (tomorrow)"
                        days == 0L -> " (today)"
                        else -> " (passed)"
                    },
                )
                if (!goal.isReached && days > 0) {
                    goal.perWeekNeeded(today)?.let { Stat("Save per week", Money.format(it)) }
                    goal.perMonthNeeded(today)?.let { Stat("Save per month", Money.format(it)) }
                }
            }
            if (isTop) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "This is your top purchase, so it's the one on the home-screen widget.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EntryRow(entry: Entry, onDelete: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    val date = Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                (if (entry.amountMinor >= 0) "+" else "−") + Money.format(kotlin.math.abs(entry.amountMinor)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (entry.amountMinor >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Text(
                listOf(date.format(dateFormat), entry.note).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { confirm = true }) {
            Icon(Icons.Outlined.Close, contentDescription = "Remove entry")
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Remove this entry?") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
