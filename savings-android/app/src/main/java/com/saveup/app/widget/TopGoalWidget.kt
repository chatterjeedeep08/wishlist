package com.saveup.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.saveup.app.MainActivity
import com.saveup.app.R
import com.saveup.app.data.Goal
import com.saveup.app.data.Money
import com.saveup.app.data.SavingsRepository
import kotlin.math.roundToInt

private val textPrimary = ColorProvider(day = Color(0xFF1F2A24), night = Color(0xFFE8F1EC))
private val textSecondary = ColorProvider(day = Color(0xFF5B6B63), night = Color(0xFFA9BBB2))
private val barColor = ColorProvider(day = Color(0xFF1F7A5C), night = Color(0xFF5FD3A6))
private val barDone = ColorProvider(day = Color(0xFFB8860B), night = Color(0xFFFFD54F))
private val barTrack = ColorProvider(day = Color(0xFFDDEBE4), night = Color(0xFF33413A))

class TopGoalWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = SavingsRepository.get(context)
        repo.load()
        provideContent {
            val data by repo.data.collectAsState()
            WidgetBody(data.topGoal)
        }
    }

    companion object {
        suspend fun refresh(context: Context) = TopGoalWidget().updateAll(context)
    }
}

class TopGoalWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TopGoalWidget()
}

@Composable
private fun WidgetBody(goal: Goal?) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_background))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (goal == null) {
            Text("Nothing to save for yet", style = TextStyle(color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(4.dp))
            Text("Tap to add your first purchase", style = TextStyle(color = textSecondary, fontSize = 12.sp))
            return@Column
        }

        val percent = (goal.progress * 100).roundToInt()
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                goal.name,
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                "$percent%",
                style = TextStyle(color = if (goal.isReached) barDone else barColor, fontSize = 15.sp, fontWeight = FontWeight.Bold),
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        LinearProgressIndicator(
            progress = goal.progress,
            modifier = GlanceModifier.fillMaxWidth().height(10.dp),
            color = if (goal.isReached) barDone else barColor,
            backgroundColor = barTrack,
        )
        Spacer(GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                "${Money.format(goal.savedMinor)} of ${Money.format(goal.targetMinor)}",
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = textSecondary, fontSize = 12.sp),
            )
            Text(
                if (goal.isReached) "Ready to buy!" else "${Money.format(goal.remainingMinor)} to go",
                maxLines = 1,
                style = TextStyle(color = textSecondary, fontSize = 12.sp),
            )
        }
    }
}
