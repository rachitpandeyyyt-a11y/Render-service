package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AlarmEntity
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.softTint
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private data class WorldZoneItem(
    val id: String,
    val city: String,
    val region: String,
    val gmtLabel: String,
    val searchKey: String
)

private val PinnedZoneIds = listOf(
    "Asia/Kolkata",
    "America/New_York",
    "Europe/London",
    "Asia/Dubai",
    "Asia/Tokyo",
    "Asia/Singapore",
    "Australia/Sydney",
    "Europe/Paris"
)

private val WorldRegions = listOf("Pinned", "All", "Asia", "Europe", "Americas", "Africa", "Pacific")

private fun buildAllWorldTimeZones(): List<WorldZoneItem> {
    val validPrefixes = setOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")
    val now = System.currentTimeMillis()
    val items = TimeZone.getAvailableIDs()
        .asSequence()
        .filter { id ->
            val slash = id.indexOf('/')
            slash > 0 && id.substring(0, slash) in validPrefixes
        }
        .distinct()
        .map { id ->
            val region = id.substringBefore('/')
            val city = id.substringAfterLast('/').replace('_', ' ')
            val tz = TimeZone.getTimeZone(id)
            val offsetMin = tz.getOffset(now) / 60_000
            val sign = if (offsetMin >= 0) "+" else "-"
            val absMin = abs(offsetMin)
            val gmt = "GMT$sign%02d:%02d".format(Locale.US, absMin / 60, absMin % 60)
            WorldZoneItem(
                id = id,
                city = if (id == "Asia/Kolkata") "Mumbai / New Delhi" else city,
                region = region,
                gmtLabel = gmt,
                searchKey = "$city $region $id $gmt".lowercase(Locale.US)
            )
        }
        .sortedBy { it.city }
        .toList()
    return items
}

@OptIn(ExperimentalLayoutApi::class)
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

    // World Clock Live Tick + Search State
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var worldSearch by remember { mutableStateOf("") }
    var worldRegion by remember { mutableStateOf("Pinned") }
    val allZones = remember { buildAllWorldTimeZones() }
    val displayedZones = remember(worldSearch, worldRegion, allZones) {
        val q = worldSearch.trim().lowercase(Locale.US)
        when {
            q.isNotEmpty() -> allZones.filter { it.searchKey.contains(q) }
            worldRegion == "Pinned" -> PinnedZoneIds.mapNotNull { pid -> allZones.firstOrNull { it.id == pid } }
            worldRegion == "All" -> allZones
            worldRegion == "Americas" -> allZones.filter { it.region == "America" }
            worldRegion == "Pacific" -> allZones.filter { it.region == "Pacific" || it.region == "Australia" }
            else -> allZones.filter { it.region == worldRegion }
        }
    }
    LaunchedEffect(selectedTab) {
        while (selectedTab == 2) {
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
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = alarmMin,
                            onValueChange = { alarmMin = it.filter(Char::isDigit).take(2) },
                            label = { Text("Minute") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
            .imePadding()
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
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { swRunning = !swRunning },
                                        colors = ButtonDefaults.buttonColors(containerColor = CatOrangeFg),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(if (swRunning) AppIcons.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (swRunning) "Pause" else "Start", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { if (swElapsedMs > 0) laps = listOf(swElapsedMs) + laps },
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(AppIcons.Flag, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Lap", maxLines = 1)
                                    }
                                    IconButton(onClick = { swRunning = false; swElapsedMs = 0; laps = emptyList() }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset")
                                    }
                                }
                            }
                        }
                    }
                    items(laps.size, key = { it }) { idx ->
                        val lapMs = laps.getOrNull(idx) ?: return@items
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Lap ${laps.size - idx}", style = MaterialTheme.typography.titleSmall)
                                Text(formatStopwatch(lapMs), style = MaterialTheme.typography.titleMedium, color = CatOrangeFg)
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
                                    "%02d:%02d".format(Locale.US, mins, secs),
                                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp, fontWeight = FontWeight.Bold),
                                    color = CatOrangeFg
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(60 to "1m", 300 to "5m", 600 to "10m", 1500 to "25m").forEach { (sec, lbl) ->
                                        AssistChip(
                                            onClick = { timerRunning = false; timerTotalSec = sec; timerLeftSec = sec },
                                            label = { Text(lbl) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = {
                                            if (!timerRunning && timerLeftSec <= 0) {
                                                timerLeftSec = timerTotalSec
                                            }
                                            timerRunning = !timerRunning
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CatOrangeFg),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(if (timerRunning) AppIcons.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (timerRunning) "Pause" else "Start", maxLines = 1)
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
                    item(key = "wc_search") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = worldSearch,
                                onValueChange = { worldSearch = it },
                                label = { Text("Search ${allZones.size} world time zones") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = CatOrangeFg) },
                                trailingIcon = {
                                    if (worldSearch.isNotEmpty()) {
                                        IconButton(onClick = { worldSearch = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("world_clock_search_input")
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WorldRegions, key = { it }) { region ->
                                    FilterChip(
                                        selected = worldRegion == region && worldSearch.isBlank(),
                                        onClick = { worldRegion = region; worldSearch = "" },
                                        label = { Text(if (region == "All") "All (${allZones.size})" else region) },
                                        shape = RoundedCornerShape(50),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CatOrangeFg,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }
                    }

                    items(
                        items = displayedZones,
                        key = { "tz_${it.id}" },
                        contentType = { "world_clock" }
                    ) { zone ->
                        val fmt = remember(zone.id) {
                            SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone(zone.id) }
                        }
                        val dayFmt = remember(zone.id) {
                            SimpleDateFormat("EEE, MMM d", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone(zone.id) }
                        }
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = zone.city,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${zone.region} • ${zone.gmtLabel} • ${dayFmt.format(Date(nowMillis))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(shape = RoundedCornerShape(12.dp), color = softTint(CatOrangeFg, CatOrangeBg)) {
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
                            onClick = {
                                alarmHour = "07"
                                alarmMin = "30"
                                alarmLabel = "Morning Routine"
                                showAlarmDialog = true
                            }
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
                                        "%02d:%02d".format(Locale.US, alarm.hour, alarm.minute),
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
                                    Icon(AppIcons.DeleteOutline, contentDescription = "Delete alarm")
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
    return "%02d:%02d.%02d".format(Locale.US, min, sec, cs)
}

private fun vibrateBriefly(context: Context) {
    try {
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
    } catch (_: Exception) {
        // Ignore missing vibrator permission or hardware issues
    }
}
