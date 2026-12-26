package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.CalorieLogEntity
import com.example.data.UserPreferences
import com.example.data.WaterLogEntity
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatPinkBg
import com.example.ui.theme.CatPinkFg
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.softTint
import com.example.ui.theme.AppIcons
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthToolsScreen(
    initialTab: Int,
    prefs: UserPreferences,
    waterLogs: List<WaterLogEntity>,
    calorieLogs: List<CalorieLogEntity>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddWater: (Int) -> Unit,
    onResetWater: () -> Unit,
    onAddManualSteps: (Int) -> Unit,
    onResetManualSteps: () -> Unit,
    onAddCalorie: (String, Int, String) -> Unit,
    onDeleteCalorie: (Int) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 3)) }

    // BMI State
    var heightCm by remember { mutableStateOf("170") }
    var weightKg by remember { mutableStateOf("68") }
    val bmiValue = remember(heightCm, weightKg) {
        val h = (heightCm.toFloatOrNull() ?: 0f) / 100f
        val w = weightKg.toFloatOrNull() ?: 0f
        if (h > 0.4f && w > 10f) w / (h * h) else null
    }

    // Real Step Counter Sensor State
    var stepBaseline by remember { mutableStateOf<Float?>(null) }
    var sensorSteps by remember { mutableIntStateOf(0) }
    var hasSensor by remember { mutableStateOf(true) }
    var hasActivityPerm by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 29 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasActivityPerm = granted
    }
    DisposableEffect(selectedTab, hasActivityPerm) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose {}
        val stepSensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        hasSensor = stepSensor != null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val raw = event.values.firstOrNull() ?: return
                val base = stepBaseline ?: raw.also { stepBaseline = it }
                sensorSteps = (raw - base).toInt().coerceAtLeast(0)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (selectedTab == 2 && hasActivityPerm && stepSensor != null) {
            sm.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sm.unregisterListener(listener) }
    }

    // Calorie Inputs
    var foodName by remember { mutableStateOf("") }
    var foodKcal by remember { mutableStateOf("") }
    var mealType by remember { mutableStateOf("Lunch") }

    val waterTotal = waterLogs.sumOf { it.amountMl }
    val calorieTotal = calorieLogs.sumOf { it.calories }
    val totalSteps = sensorSteps + prefs.manualStepsToday

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Health Tools",
            subtitle = "Track & Care • Local Offline",
            accentColor = CatPinkFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatPinkFg
        ) {
            listOf("BMI", "Water", "Steps", "Calories").forEachIndexed { idx, label ->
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
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("BMI Calculator", style = MaterialTheme.typography.titleLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = heightCm,
                                        onValueChange = { heightCm = sanitizeDecimalInput(it) },
                                        label = { Text("Height (cm)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = weightKg,
                                        onValueChange = { weightKg = sanitizeDecimalInput(it) },
                                        label = { Text("Weight (kg)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (bmiValue != null) {
                                    val (label, color) = when {
                                        bmiValue < 18.5f -> "Underweight" to WarningAmber
                                        bmiValue < 25f -> "Healthy Weight" to CatGreenFg
                                        bmiValue < 30f -> "Overweight" to CatOrangeFg
                                        else -> "Obese" to CatPinkFg
                                    }
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(18.dp),
                                        color = softTint(CatPinkFg, CatPinkBg)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(18.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(String.format(Locale.US, "%.1f", bmiValue), style = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp), color = color)
                                            Text(label, style = MaterialTheme.typography.titleMedium, color = color)
                                            Spacer(Modifier.height(8.dp))
                                            LinearProgressIndicator(
                                                progress = { ((bmiValue - 12f) / 28f).coerceIn(0f, 1f) },
                                                color = color,
                                                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(AppIcons.WaterDrop, contentDescription = null, tint = CatPinkFg, modifier = Modifier.size(40.dp))
                                Text("$waterTotal / ${prefs.waterGoalMl} ml", style = MaterialTheme.typography.headlineMedium, color = CatPinkFg)
                                LinearProgressIndicator(
                                    progress = { (waterTotal.toFloat() / prefs.waterGoalMl.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                    color = CatPinkFg,
                                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50))
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    listOf(200, 250, 500).forEach { ml ->
                                        Button(
                                            onClick = { onAddWater(ml) },
                                            colors = ButtonDefaults.buttonColors(containerColor = CatPinkFg),
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                                        ) { Text("+${ml}ml", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                                OutlinedButton(onClick = onResetWater) { Text("Reset Today") }
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(AppIcons.DirectionsWalk, contentDescription = null, tint = CatPinkFg, modifier = Modifier.size(40.dp))
                                Text("$totalSteps steps", style = MaterialTheme.typography.displaySmall, color = CatPinkFg)
                                Text("Goal: ${prefs.stepGoal} steps • ~${(totalSteps * 0.04).toInt()} kcal burned", style = MaterialTheme.typography.bodySmall)
                                LinearProgressIndicator(
                                    progress = { (totalSteps.toFloat() / prefs.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                    color = CatPinkFg,
                                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(50))
                                )
                                if (!hasActivityPerm && Build.VERSION.SDK_INT >= 29) {
                                    GradientPillButton(
                                        text = "Enable Step Sensor",
                                        onClick = { permLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
                                    )
                                } else if (!hasSensor) {
                                    Text(
                                        "No hardware step sensor on this device — use quick add below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    listOf(250, 500, 1000).forEach { add ->
                                        OutlinedButton(
                                            onClick = { onAddManualSteps(add) },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                                        ) { Text("+$add", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                                OutlinedButton(onClick = onResetManualSteps) { Text("Reset Manual Steps") }
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(AppIcons.LocalFireDepartment, contentDescription = null, tint = CatPinkFg)
                                    Spacer(Modifier.width(8.dp))
                                    Text("$calorieTotal / ${prefs.calorieGoal} kcal", style = MaterialTheme.typography.titleLarge)
                                }
                                LinearProgressIndicator(
                                    progress = { (calorieTotal.toFloat() / prefs.calorieGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                    color = CatPinkFg,
                                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
                                )
                                OutlinedTextField(
                                    value = foodName,
                                    onValueChange = { foodName = it },
                                    label = { Text("Meal / Food item") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = foodKcal,
                                    onValueChange = { foodKcal = it.filter(Char::isDigit) },
                                    label = { Text("Calories (kcal)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf("Breakfast", "Lunch", "Dinner", "Snack").forEach { m ->
                                        FilterChip(selected = mealType == m, onClick = { mealType = m }, label = { Text(m) })
                                    }
                                }
                                GradientPillButton(
                                    text = "Log Meal",
                                    leadingIcon = Icons.Rounded.Add,
                                    enabled = foodName.isNotBlank() && (foodKcal.toIntOrNull() ?: 0) > 0,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        val kcal = foodKcal.toIntOrNull() ?: return@GradientPillButton
                                        onAddCalorie(foodName.trim(), kcal, mealType)
                                        foodName = ""
                                        foodKcal = ""
                                    }
                                )
                            }
                        }
                    }
                    items(calorieLogs, key = { it.id }) { log ->
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.foodName, style = MaterialTheme.typography.titleSmall)
                                    Text(log.mealType, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${log.calories} kcal", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = CatPinkFg)
                                IconButton(onClick = { onDeleteCalorie(log.id) }) {
                                    Icon(AppIcons.DeleteOutline, contentDescription = "Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sanitizeDecimalInput(raw: String): String {
    val sb = StringBuilder()
    var hasDot = false
    for (c in raw) {
        if (c.isDigit()) {
            sb.append(c)
        } else if (c == '.' && !hasDot) {
            hasDot = true
            sb.append(c)
        }
    }
    return sb.toString()
}
