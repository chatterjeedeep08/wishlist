package com.wifimapper.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wifimapper.analysis.Answer
import com.wifimapper.analysis.Scoring
import com.wifimapper.analysis.VerdictEngine
import com.wifimapper.data.Spot

/** Spots sorted best to worst. Unmeasured spots go last. */
fun rankSpots(spots: List<Spot>, scores: Map<String, Int>): List<Spot> =
    spots.sortedWith(
        compareByDescending<Spot> { scores[it.id] ?: 0 }
            .thenByDescending { it.measurement?.downloadMbps ?: -1.0 }
            .thenByDescending { it.measurement?.rssiAvg ?: -200 },
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingScreen(vm: MainViewModel) {
    val spots by vm.spots.collectAsStateWithLifecycle()
    val scores = remember(spots) { Scoring.scores(spots) }
    val ranked = remember(spots) { rankSpots(spots, scores) }
    val best = remember(spots) { Scoring.bestDownload(spots) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    if (spots.isEmpty()) {
        EmptyState("No spots yet. Go to the Map tab and tap where you are standing to take your first reading.")
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(ranked, key = { _, s -> s.id }) { index, spot ->
            val score = scores[spot.id]
            val m = spot.measurement
            Card(Modifier.fillMaxWidth().clickable { selectedId = spot.id }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "#${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.width(36.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ScoreBadge(score)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            spot.name + if (spot.isRouter) " (router)" else "",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (m == null) {
                            Text("Not measured", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(
                                "${Scoring.labels[score]} · ${m.rssiAvg} dBm · ${m.band}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scoreColor(score),
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "↓ ${fmtMbps(m.downloadMbps)}  ↑ ${fmtMbps(m.uploadMbps)} Mbps · ping ${m.latencyMs?.let { "%.0f".format(it) } ?: "-"} ms",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (best != null && m.downloadMbps != null && best > 0) {
                                Text(
                                    "${(m.downloadMbps / best * 100).toInt()}% of your fastest spot",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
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
fun VerdictScreen(vm: MainViewModel) {
    val spots by vm.spots.collectAsStateWithLifecycle()
    val verdict = remember(spots) { VerdictEngine.analyze(spots) }
    val scores = remember(spots) { Scoring.scores(spots) }

    val color = when (verdict.answer) {
        Answer.YES -> Color(0xFFEF6C00)
        Answer.NO -> Color(0xFF2E7D32)
        Answer.MAYBE -> Color(0xFF1565C0)
        Answer.NEED_MORE_DATA -> Color(0xFF757575)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Do I need a second router?", style = MaterialTheme.typography.titleMedium)
        Card(colors = CardDefaults.cardColors(containerColor = color)) {
            Text(
                verdict.headline,
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(20.dp),
            )
        }

        if (scores.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                (5 downTo 1).forEach { s ->
                    val n = scores.values.count { it == s }
                    Card(Modifier.weight(1f)) {
                        Column(Modifier.padding(8.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            ScoreBadge(s)
                            Text("$n", style = MaterialTheme.typography.titleMedium)
                            Text(Scoring.labels[s]!!, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }

        verdict.points.forEach { p ->
            Row {
                Text("•  ", style = MaterialTheme.typography.bodyLarge)
                Text(p, style = MaterialTheme.typography.bodyLarge)
            }
        }

        verdict.placementNote?.let {
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text("Where to put it", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(it)
                    Text("Shown as a dashed blue circle on the map.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("How the 1-5 score works", style = MaterialTheme.typography.titleMedium)
        Text(
            "Signal strength (40%): -55 dBm or better is 5, down to 1 below -78 dBm.\n" +
                "Speed (60%): download compared with your fastest spot. 80%+ of it scores 5, under 20% scores 1. " +
                "Anything above 150 Mbps scores 5 regardless, because you would not notice the difference.\n" +
                "Ping above 150 ms costs one point.\n\n" +
                "The speed test measures your whole connection (WiFi plus internet line). If every spot is equally slow, " +
                "the problem is the internet plan or the router, not the WiFi range.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}
