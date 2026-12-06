package com.saveup.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saveup.app.data.Goal
import com.saveup.app.data.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

val dateFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

@Composable
fun GoalProgressBar(goal: Goal, height: Dp = 10.dp) {
    LinearProgressIndicator(
        progress = { goal.progress },
        modifier = Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)),
        color = if (goal.isReached) ReachedColor else MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

/** Dialog for creating or editing a goal. [initial] is null when creating. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalEditorDialog(
    initial: Goal?,
    showMakeTop: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, targetMinor: Long, deadlineEpochDay: Long?, makeTop: Boolean) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var price by rememberSaveable { mutableStateOf(initial?.targetMinor?.let(Money::toInput) ?: "") }
    var deadline by rememberSaveable { mutableStateOf(initial?.deadlineEpochDay) }
    var makeTop by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }

    val parsedPrice = Money.parse(price)
    val valid = name.isNotBlank() && parsedPrice != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New purchase" else "Edit purchase") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("What are you buying?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("Price") },
                    prefix = { Text(Money.symbol) },
                    singleLine = true,
                    isError = price.isNotEmpty() && parsedPrice == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { pickingDate = true }) {
                        Icon(Icons.Default.Event, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(deadline?.let { "Buy by ${LocalDate.ofEpochDay(it).format(dateFormat)}" } ?: "Set a buy-by date (optional)")
                    }
                    if (deadline != null) {
                        TextButton(onClick = { deadline = null }) { Text("Clear") }
                    }
                }
                if (showMakeTop) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = makeTop, onCheckedChange = { makeTop = it })
                        Text("Make this my top purchase")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(name, parsedPrice!!, deadline, makeTop) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (pickingDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (deadline ?: LocalDate.now().plusMonths(3).toEpochDay()) * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        deadline = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

/** Dialog for a deposit or a withdrawal. Withdrawals are capped at what has been saved. */
@Composable
fun AmountDialog(
    withdraw: Boolean,
    maxMinor: Long?,
    onDismiss: () -> Unit,
    onSave: (amountMinor: Long, note: String) -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val parsed = Money.parse(amount)
    val tooMuch = parsed != null && maxMinor != null && parsed > maxMinor
    val valid = parsed != null && !tooMuch

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (withdraw) "Take money out" else "Add savings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount") },
                    prefix = { Text(Money.symbol) },
                    singleLine = true,
                    isError = amount.isNotEmpty() && !valid,
                    supportingText = if (tooMuch) {
                        { Text("Only ${Money.format(maxMinor!!)} saved") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(if (withdraw) -parsed!! else parsed!!, note) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
