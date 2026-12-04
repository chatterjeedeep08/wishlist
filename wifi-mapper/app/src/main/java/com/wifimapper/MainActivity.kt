package com.wifimapper

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifimapper.analysis.Scoring
import com.wifimapper.data.Spot
import com.wifimapper.ui.MainViewModel
import com.wifimapper.ui.MapScreen
import com.wifimapper.ui.MeasureState
import com.wifimapper.ui.MeasurementStats
import com.wifimapper.ui.PingScreen
import com.wifimapper.ui.RankingScreen
import com.wifimapper.ui.ScoreBadge
import com.wifimapper.ui.VerdictScreen
import com.wifimapper.ui.rankSpots
import com.wifimapper.ui.scoreColor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { App() } }
    }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private enum class Tab(val title: String) { MAP("Map"), RANK("Rankings"), PING("Ping"), VERDICT("Verdict") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val spots by vm.spots.collectAsStateWithLifecycle()

    // Location access is only needed to show the network name and access point; everything else works without it.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    val pickFloorPlan = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setFloorPlan(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Tab.entries[tab].title) },
                actions = {
                    if (tab == Tab.RANK.ordinal && spots.any { it.measurement != null }) {
                        IconButton(onClick = { shareCsv(context, spots) }) {
                            Icon(Icons.Default.Share, contentDescription = "Export results")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Use a floor plan image") },
                                onClick = {
                                    menuOpen = false
                                    pickFloorPlan.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            )
                            DropdownMenuItem(text = { Text("Remove floor plan") }, onClick = { menuOpen = false; vm.clearFloorPlan() })
                            DropdownMenuItem(text = { Text("Delete all spots") }, onClick = { menuOpen = false; confirmClear = true })
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t.ordinal,
                        onClick = { tab = t.ordinal },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.MAP -> Icons.Default.LocationOn
                                    Tab.RANK -> Icons.AutoMirrored.Filled.List
                                    Tab.PING -> Icons.Default.Refresh
                                    Tab.VERDICT -> Icons.Default.Info
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(t.title) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (Tab.entries[tab]) {
                Tab.MAP -> MapScreen(vm)
                Tab.RANK -> RankingScreen(vm)
                Tab.PING -> PingScreen()
                Tab.VERDICT -> VerdictScreen(vm)
            }
        }
    }

    MeasureDialog(vm, spots)

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all spots?") },
            text = { Text("All ${spots.size} spots and their readings will be removed.") },
            confirmButton = { TextButton(onClick = { vm.clearAll(); confirmClear = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MeasureDialog(vm: MainViewModel, spots: List<Spot>) {
    val state by vm.measure.collectAsStateWithLifecycle()
    when (val s = state) {
        MeasureState.Idle -> Unit
        is MeasureState.Running -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Measuring ${s.spotName}") },
            text = {
                Column {
                    Text(s.phase, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(s.detail, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("Stay in place and keep the app open.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = vm::cancelMeasure) { Text("Cancel") } },
        )
        is MeasureState.Done -> {
            val spot = spots.firstOrNull { it.id == s.spotId }
            val score = Scoring.scores(spots)[s.spotId]
            AlertDialog(
                onDismissRequest = vm::dismissMeasure,
                icon = { ScoreBadge(score, big = true) },
                title = { Text("${spot?.name ?: "Spot"}: ${score?.let { "$it/5 ${Scoring.labels[it]}" } ?: ""}", color = scoreColor(score)) },
                text = {
                    Column {
                        s.note?.let { Text(it, color = MaterialTheme.colorScheme.error); Spacer(Modifier.height(8.dp)) }
                        spot?.measurement?.let { MeasurementStats(it) }
                    }
                },
                confirmButton = { Button(onClick = vm::dismissMeasure) { Text("OK") } },
            )
        }
        is MeasureState.Failed -> AlertDialog(
            onDismissRequest = vm::dismissMeasure,
            title = { Text("Couldn't measure") },
            text = { Text(s.message) },
            confirmButton = { Button(onClick = vm::dismissMeasure) { Text("OK") } },
        )
    }
}

private fun shareCsv(context: android.content.Context, spots: List<Spot>) {
    val scores = Scoring.scores(spots)
    val header = "rank,spot,router,score,label,rssi_dbm,rssi_min,rssi_max,band,link_mbps,download_mbps,upload_mbps,ping_ms,jitter_ms,bssid,measured_at"
    val rows = rankSpots(spots, scores).filter { it.measurement != null }.mapIndexed { i, s ->
        val m = s.measurement!!
        val score = scores[s.id]
        listOf(
            i + 1, "\"${s.name.replace("\"", "\"\"")}\"", s.isRouter, score, Scoring.labels[score],
            m.rssiAvg, m.rssiMin, m.rssiMax, m.band, m.linkSpeedMbps,
            m.downloadMbps?.let { "%.1f".format(it) } ?: "", m.uploadMbps?.let { "%.1f".format(it) } ?: "",
            m.latencyMs?.let { "%.0f".format(it) } ?: "", m.jitterMs?.let { "%.0f".format(it) } ?: "",
            m.bssid ?: "", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(m.timestamp)),
        ).joinToString(",")
    }
    val csv = (listOf(header) + rows).joinToString("\n")
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "WiFi survey results")
        putExtra(Intent.EXTRA_TEXT, csv)
    }
    context.startActivity(Intent.createChooser(send, "Export results"))
}
