package com.wifimapper.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wifimapper.analysis.Scoring
import com.wifimapper.analysis.VerdictEngine
import com.wifimapper.data.Spot
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(vm: MainViewModel) {
    val spots by vm.spots.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val floorPlan by vm.floorPlan.collectAsStateWithLifecycle()
    val scores = remember(spots) { Scoring.scores(spots) }
    val placement = remember(spots) { VerdictEngine.analyze(spots).placement }

    var pendingTap by remember { mutableStateOf<Offset?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        LiveSignalCard(live, Modifier.padding(top = 8.dp))
        Text(
            if (spots.isEmpty()) "Stand next to your router and tap its position on the map below."
            else "Walk to a room, tap where you are standing, and hold the phone the way you normally use it.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            FloorCanvas(
                spots = spots,
                scores = scores,
                floorPlan = floorPlan,
                placement = placement,
                onTapEmpty = { pendingTap = it },
                onTapSpot = { selectedId = it },
            )
        }
    }

    pendingTap?.let { tap ->
        AddSpotDialog(
            suggestRouter = spots.none { it.isRouter },
            onDismiss = { pendingTap = null },
            onConfirm = { name, isRouter ->
                vm.addSpotAndMeasure(name, tap.x, tap.y, isRouter)
                pendingTap = null
            },
        )
    }

    val selected = spots.firstOrNull { it.id == selectedId }
    if (selected != null) {
        ModalBottomSheet(onDismissRequest = { selectedId = null }) {
            SpotDetails(
                spot = selected,
                score = scores[selected.id],
                onMeasure = { vm.measure(selected.id); selectedId = null },
                onRouter = { vm.setRouter(selected.id) },
                onDelete = { vm.delete(selected.id); selectedId = null },
            )
        }
    }
}

@Composable
private fun FloorCanvas(
    spots: List<Spot>,
    scores: Map<String, Int>,
    floorPlan: Bitmap?,
    placement: Pair<Float, Float>?,
    onTapEmpty: (Offset) -> Unit,
    onTapSpot: (String) -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val image = remember(floorPlan) { floorPlan?.asImageBitmap() }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
    val labelColor = MaterialTheme.colorScheme.onSurface

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(spots) {
                detectTapGestures { pos ->
                    val hitRadius = 28.dp.toPx()
                    val hit = spots
                        .map { it to hypot(it.x * size.width - pos.x, it.y * size.height - pos.y) }
                        .filter { it.second <= hitRadius }
                        .minByOrNull { it.second }
                    if (hit != null) onTapSpot(hit.first.id)
                    else onTapEmpty(Offset(pos.x / size.width, pos.y / size.height))
                }
            },
    ) {
        if (image != null) {
            val scale = min(size.width / image.width, size.height / image.height)
            val w = (image.width * scale).roundToInt()
            val h = (image.height * scale).roundToInt()
            drawImage(
                image,
                dstOffset = IntOffset(((size.width - w) / 2).roundToInt(), ((size.height - h) / 2).roundToInt()),
                dstSize = IntSize(w, h),
                alpha = 0.8f,
            )
        } else {
            val step = 32.dp.toPx()
            var x = step
            while (x < size.width) { drawLine(gridColor, Offset(x, 0f), Offset(x, size.height)); x += step }
            var y = step
            while (y < size.height) { drawLine(gridColor, Offset(0f, y), Offset(size.width, y)); y += step }
        }

        // Soft heat blobs so the map reads like a coverage heatmap.
        val blob = 90.dp.toPx()
        spots.forEach { s ->
            val score = scores[s.id] ?: return@forEach
            val c = Offset(s.x * size.width, s.y * size.height)
            drawCircle(
                Brush.radialGradient(listOf(scoreColor(score).copy(alpha = 0.45f), Color.Transparent), c, blob),
                radius = blob,
                center = c,
            )
        }

        placement?.let { (px, py) ->
            val c = Offset(px * size.width, py * size.height)
            drawCircle(
                Color(0xFF1565C0),
                radius = 22.dp.toPx(),
                center = c,
                style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
            )
            val t = textMeasurer.measure("2nd router?", TextStyle(fontSize = 11.sp, color = Color(0xFF1565C0), fontWeight = FontWeight.Bold))
            drawText(t, topLeft = Offset(c.x - t.size.width / 2, c.y + 24.dp.toPx()))
        }

        val r = 14.dp.toPx()
        spots.forEach { s ->
            val score = scores[s.id]
            val c = Offset(s.x * size.width, s.y * size.height)
            if (s.isRouter) {
                drawCircle(Color(0xFF1565C0), radius = r + 5.dp.toPx(), center = c, style = Stroke(3.dp.toPx()))
            }
            drawCircle(scoreColor(score), radius = r, center = c)
            drawCircle(Color.White, radius = r, center = c, style = Stroke(2.dp.toPx()))
            val num = textMeasurer.measure(score?.toString() ?: "…", TextStyle(fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold))
            drawText(num, topLeft = Offset(c.x - num.size.width / 2, c.y - num.size.height / 2))
            val label = textMeasurer.measure(
                if (s.isRouter) "${s.name} (router)" else s.name,
                TextStyle(fontSize = 12.sp, color = labelColor, fontWeight = FontWeight.Medium),
            )
            drawText(label, topLeft = Offset(c.x - label.size.width / 2, c.y + r + 6.dp.toPx()))
        }
    }
}

@Composable
private fun AddSpotDialog(suggestRouter: Boolean, onDismiss: () -> Unit, onConfirm: (String, Boolean) -> Unit) {
    var name by remember { mutableStateOf(if (suggestRouter) "Router" else "") }
    var isRouter by remember { mutableStateOf(suggestRouter) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Measure this spot") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Room / spot name") },
                    placeholder = { Text("e.g. Bedroom desk") },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isRouter, onCheckedChange = { isRouter = it })
                    Text("The router is right here")
                }
                Text(
                    "Takes about 25 seconds: signal sampling, then a ping, download and upload test.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim(), isRouter) }) { Text("Start") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SpotDetails(spot: Spot, score: Int?, onMeasure: () -> Unit, onRouter: () -> Unit, onDelete: () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreBadge(score, big = true)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(spot.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    score?.let { "$it/5 · ${Scoring.labels[it]}" } ?: "Not measured yet",
                    color = scoreColor(score),
                    fontWeight = FontWeight.SemiBold,
                )
                if (spot.isRouter) Text("Router location", style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(16.dp))
        spot.measurement?.let { MeasurementStats(it) }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onMeasure) { Text(if (spot.measurement == null) "Measure" else "Re-measure") }
            if (!spot.isRouter) OutlinedButton(onClick = onRouter) { Text("Router is here") }
            TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        }
    }
}
