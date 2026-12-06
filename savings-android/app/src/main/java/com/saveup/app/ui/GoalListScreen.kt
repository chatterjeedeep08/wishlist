package com.saveup.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saveup.app.data.Goal
import com.saveup.app.data.Money
import com.saveup.app.data.SavingsData
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalListScreen(
    data: SavingsData,
    loaded: Boolean,
    canPinWidget: Boolean,
    onOpen: (String) -> Unit,
    onCreate: (String, Long, Long?, Boolean) -> Unit,
    onPinWidget: () -> Unit,
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    val goals = data.ordered
    val topId = data.topGoal?.id

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SaveUp") },
                actions = {
                    if (canPinWidget && goals.isNotEmpty()) {
                        IconButton(onClick = onPinWidget) {
                            Icon(Icons.Outlined.Widgets, contentDescription = "Add widget to home screen")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New purchase") },
            )
        },
    ) { padding ->
        if (loaded && goals.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("What are you saving for?", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Add a purchase with its price, then log money as you put it aside. " +
                            "Your top purchase shows up on the home-screen widget.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(goals, key = { it.id }) { goal ->
                    GoalCard(goal, isTop = goal.id == topId, onClick = { onOpen(goal.id) })
                }
                if (goals.size > 1) {
                    item {
                        Text(
                            "Open a purchase and tap the star to make it your top one.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (creating) {
        GoalEditorDialog(
            initial = null,
            showMakeTop = goals.isNotEmpty(),
            onDismiss = { creating = false },
            onSave = { name, target, deadline, makeTop ->
                onCreate(name, target, deadline, makeTop)
                creating = false
            },
        )
    }
}

@Composable
private fun GoalCard(goal: Goal, isTop: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (isTop) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (isTop) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp), tint = ReachedColor)
                    Spacer(Modifier.width(4.dp))
                    Text("TOP PURCHASE · ON YOUR WIDGET", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(6.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    goal.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${(goal.progress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (goal.isReached) ReachedColor else MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(10.dp))
            GoalProgressBar(goal)
            Spacer(Modifier.height(8.dp))
            Row {
                Text(
                    "${Money.format(goal.savedMinor)} of ${Money.format(goal.targetMinor)}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (goal.isReached) "Ready to buy" else "${Money.format(goal.remainingMinor)} to go",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
