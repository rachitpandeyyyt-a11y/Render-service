package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AlarmEntity
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun TimeToolsScreen(
    initialTab: Int,
    alarms: List<AlarmEntity>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddAlarm: (Int, Int, String) -> Unit,
    onToggleAlarm: (AlarmEntity) -> Unit,
    onDeleteAlarm: (Int) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 3)) }

    // Stopwatch State
    var swRunning by remember { mutableStateOf(false) }
    var swElapsedMs by remember { mutableLongStateOf(0L) }
    var laps by remember { mutableStateOf<List<Long>>(emptyList()) }

    LaunchedEffect(swRunning) {
        val start = System.currentTimeMillis() - swElapsedMs
        while (swRunning) {
            swElapsedMs = System.currentTimeMillis() - start
            delay(40)
        }
    }

    // Countdown Timer State
    var timerTotalSec by remember { mutableIntStateOf(300) }
    var timerLeftSec by remember { mutableIntStateOf(300) }
    var timerRunning by remember { mutableStateOf(false) }

    LaunchedEffect(timerRunning) {
        while (timerRunning && timerLeftSec > 0) {
            delay(1000)
            timerLeftSec -= 1
        }
        if (timerRunning && timerLeftSec == 0) {
            timerRunning = false
            vibrateBriefly(context)
        }
    }

    // World Clock Live Tick
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000)
        }
    }

    // Add Alarm Dialog
    var showAlarmDialog by remember { mutableStateOf(false) }
    var alarmHour by remember { mutableStateOf("07") }
    var alarmMin by remember { mutableStateOf("30") }
    var alarmLabel by remember { mutableStateOf("Morning Routine") }

    if (showAlarmDialog) {
        AlertDialog(
            onDismissRequest = { showAlarmDialog = false },
            title = { Text("New Alarm") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = alarmHour,
                            onValueChange = { alarmHour = it.filter(Char::isDigit).take(2) },
                            label = { Text("Hour (0-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = alarmMin,
                            onValueChange = { alarmMin = it.filter(Char::isDigit).take(2) },
                            label = { Text("Minute") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = alarmLabel,
                        onValueChange = { alarmLabel = it },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val h = (alarmHour.toIntOrNull() ?: 7).coerceIn(0, 23)
                    val m = (alarmMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                    onAddAlarm(h, m, alarmLabel.ifBlank { "Alarm" })
                    showAlarmDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAlarmDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        ToolSuiteTopBar(
            title = "Time Tools",
            subtitle = "Clock & Timer • Offline",
            accentColor = CatOrangeFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatOrangeFg
        ) {
            listOf("Stopwatch", "Timer", "World Clock", "Alarms").forEachIndexed { idx, label ->
                Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    formatStopwatch(swElapsedMs),
                                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp, fontWeight = FontWeight.Bold),
                                    color = CatOrangeFg
                                )
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { swRunning = !swRunning },
                                        colors = ButtonDefaults.buttonColors(containerColor = CatOrangeFg),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(if (swRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (swRunning) "Pause" else "Start")
                                    }
                                    OutlinedButton(
                                        onClick = { if (swElapsedMs > 0) laps = listOf(swElapsedMs) + laps },
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(Icons.Rounded.Flag, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Lap")
                                    }
                                    IconButton(onClick = { swRunning = false; swElapsedMs = 0; laps = emptyList() }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset")
                                    }
                                }
                            }
                        }
                    }
                    items(laps.indices.toList()) { idx ->
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Lap ${laps.size - idx}", style = MaterialTheme.typography.titleSmall)
                                Text(formatStopwatch(laps[idx]), style = MaterialTheme.typography.titleMedium, color = CatOrangeFg)
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                val mins = timerLeftSec / 60
                                val secs = timerLeftSec % 60
                                Text(
                                    "%02d:%02d".format(mins, secs),
                                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp, fontWeight = FontWeight.Bold),
                                    color = CatOrangeFg
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(60 to "1m", 300 to "5m", 600 to "10m", 1500 to "25m").forEach { (sec, lbl) ->
                                        AssistChip(
                                            onClick = { timerRunning = false; timerTotalSec = sec; timerLeftSec = sec },
                                            label = { Text(lbl) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { timerRunning = !timerRunning },
                                        colors = ButtonDefaults.buttonColors(containerColor = CatOrangeFg),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(if (timerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (timerRunning) "Pause" else "Start")
                                    }
                                    OutlinedButton(
                                        onClick = { timerRunning = false; timerLeftSec = timerTotalSec },
                                        shape = RoundedCornerShape(50)
                                    ) { Text("Reset") }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val cities = listOf(
                        "New York" to "America/New_York",
                        "London" to "Europe/London",
                        "Mumbai" to "Asia/Kolkata",
                        "Tokyo" to "Asia/Tokyo",
                        "Dubai" to "Asia/Dubai",
                        "Sydney" to "Australia/Sydney"
                    )
                    items(cities) { (city, zoneId) ->
                        val fmt = remember(zoneId) {
                            SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone(zoneId) }
                        }
                        val dayFmt = remember(zoneId) {
                            SimpleDateFormat("EEE, MMM d", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone(zoneId) }
                        }
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(city, style = MaterialTheme.typography.titleMedium)
                                    Text(dayFmt.format(Date(nowMillis)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Surface(shape = RoundedCornerShape(12.dp), color = CatOrangeBg) {
                                    Text(
                                        fmt.format(Date(nowMillis)),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = CatOrangeFg,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        GradientPillButton(
                            text = "Add Alarm",
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showAlarmDialog = true }
                        )
                    }
                    if (alarms.isEmpty()) {
                        item {
                            RojCard(modifier = Modifier.fillMaxWidth()) {
                                Box(Modifier.padding(22.dp)) {
                                    Text("No alarms saved yet. Tap Add Alarm to create one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    items(alarms, key = { it.id }) { alarm ->
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "%02d:%02d".format(alarm.hour, alarm.minute),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (alarm.enabled) CatOrangeFg else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(alarm.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = alarm.enabled,
                                    onCheckedChange = { onToggleAlarm(alarm) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = CatOrangeFg)
                                )
                                IconButton(onClick = { onDeleteAlarm(alarm.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete alarm")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatStopwatch(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    val cs = (ms % 1000) / 10
    return "%02d:%02d.%02d".format(min, sec, cs)
}

private fun vibrateBriefly(context: Context) {
    val vib = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    if (Build.VERSION.SDK_INT >= 26) {
        vib?.vibrate(VibrationEffect.createOneShot(450, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vib?.vibrate(450)
    }
}
