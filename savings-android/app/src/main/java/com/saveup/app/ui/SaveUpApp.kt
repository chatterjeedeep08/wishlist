package com.saveup.app.ui

import android.appwidget.AppWidgetManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.saveup.app.data.SavingsRepository
import com.saveup.app.widget.TopGoalWidgetReceiver
import kotlinx.coroutines.launch

@Composable
fun SaveUpApp() {
    val context = LocalContext.current
    val repo = remember { SavingsRepository.get(context) }
    val scope = rememberCoroutineScope()
    val data by repo.data.collectAsState()
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { repo.load(); loaded = true }

    var openGoalId by rememberSaveable { mutableStateOf<String?>(null) }
    val openGoal = data.goals.firstOrNull { it.id == openGoalId }

    val canPinWidget = remember {
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
    }

    if (openGoal != null) {
        BackHandler { openGoalId = null }
        GoalDetailScreen(
            goal = openGoal,
            isTop = data.topGoal?.id == openGoal.id,
            onBack = { openGoalId = null },
            onMakeTop = { scope.launch { repo.makeTop(openGoal.id) } },
            onEdit = { name, target, deadline -> scope.launch { repo.editGoal(openGoal.id, name, target, deadline) } },
            onDelete = {
                openGoalId = null
                scope.launch { repo.deleteGoal(openGoal.id) }
            },
            onAddEntry = { amount, note -> scope.launch { repo.addEntry(openGoal.id, amount, note) } },
            onDeleteEntry = { entryId -> scope.launch { repo.deleteEntry(openGoal.id, entryId) } },
        )
    } else {
        GoalListScreen(
            data = data,
            loaded = loaded,
            canPinWidget = canPinWidget,
            onOpen = { openGoalId = it },
            onCreate = { name, target, deadline, makeTop -> scope.launch { repo.addGoal(name, target, deadline, makeTop) } },
            onPinWidget = {
                scope.launch {
                    GlanceAppWidgetManager(context).requestPinGlanceAppWidget(TopGoalWidgetReceiver::class.java)
                }
            },
        )
    }
}
