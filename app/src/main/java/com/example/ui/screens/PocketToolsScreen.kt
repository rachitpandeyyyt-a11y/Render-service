package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ToolCategoryId
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PocketToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    val tabs = listOf("Bubble Level", "Compass", "Flashlight", "Breathe", "Habit Tally")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        ToolSuiteTopBar(
            title = ToolCategoryId.POCKET.title,
            subtitle = "5 Offline Tools • Live Sensors",
            accentColor = CatOrangeFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        SecondaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = Color.Transparent,
            divider = {}
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            label,
                            maxLines = 1,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> BubbleLevelTab()
            1 -> CompassTab()
            2 -> FlashlightTab()
            3 -> BreathingFocusTab()
            4 -> HabitTallyTab()
        }
    }
}

@Composable
private fun BubbleLevelTab() {
    val context = LocalContext.current
    var rawX by remember { mutableFloatStateOf(0f) }
    var rawY by remember { mutableFloatStateOf(0f) }
    var zeroX by remember { mutableFloatStateOf(0f) }
    var zeroY by remember { mutableFloatStateOf(0f) }
    var sensorAvailable by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) {
            sensorAvailable = false
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val vals = event?.values ?: return
                rawX = rawX * 0.8f + vals[0] * 0.2f
                rawY = rawY * 0.8f + vals[1] * 0.2f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val x = rawX - zeroX
    val y = rawY - zeroY
    val isLevel = abs(x) < 0.35f && abs(y) < 0.35f
    val degX = (x / 9.81f * 90f).coerceIn(-90f, 90f)
    val degY = (y / 9.81f * 90f).coerceIn(-90f, 90f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (!sensorAvailable) "Accelerometer unavailable" else if (isLevel) "PERFECT LEVEL" else "TILTED",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (isLevel) SuccessGreen else CatOrangeFg
                )
                Spacer(Modifier.height(14.dp))
                Canvas(modifier = Modifier.size(210.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f - 8f
                    drawCircle(
                        color = if (isLevel) SuccessGreen.copy(alpha = 0.14f) else RojPurple.copy(alpha = 0.10f),
                        radius = radius,
                        center = c
                    )
                    drawCircle(color = RojPurple.copy(alpha = 0.35f), radius = radius, center = c, style = Stroke(4f))
                    drawCircle(color = RojPurple.copy(alpha = 0.25f), radius = radius * 0.5f, center = c, style = Stroke(2f))
                    drawLine(RojPurple.copy(alpha = 0.3f), Offset(c.x - radius, c.y), Offset(c.x + radius, c.y), 2f)
                    drawLine(RojPurple.copy(alpha = 0.3f), Offset(c.x, c.y - radius), Offset(c.x, c.y + radius), 2f)
                    val bubbleOffset = Offset(
                        x = c.x + ((-x / 9.81f).coerceIn(-0.8f, 0.8f) * radius),
                        y = c.y + ((y / 9.81f).coerceIn(-0.8f, 0.8f) * radius)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = if (isLevel) listOf(Color(0xFF86EFAC), SuccessGreen) else listOf(Color(0xFFC4B5FD), RojPurple),
                            center = bubbleOffset - Offset(6f, 6f),
                            radius = 38f
                        ),
                        radius = 28f,
                        center = bubbleOffset
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = String.format(Locale.US, "X: %.1f°   •   Y: %.1f°", degX, degY),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { zeroX = rawX; zeroY = rawY }, modifier = Modifier.weight(1f)) {
                Text("Calibrate Zero")
            }
            OutlinedButton(onClick = { zeroX = 0f; zeroY = 0f }, modifier = Modifier.weight(1f)) {
                Text("Reset")
            }
        }
    }
}

@Composable
private fun CompassTab() {
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    var available by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rot = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sm == null || rot == null) {
            available = false
            return@DisposableEffect onDispose {}
        }
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val matrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val vals = event?.values ?: return
                SensorManager.getRotationMatrixFromVector(matrix, vals)
                val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
                val (axisX, axisY) = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(matrix, axisX, axisY, remappedMatrix)
                SensorManager.getOrientation(remappedMatrix, orientation)
                val deg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                azimuth = deg
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, rot, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    val cardinal = remember(azimuth) {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        dirs[((azimuth + 22.5f) / 45f).toInt() % 8]
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!available) {
                    Text("Magnetic compass sensor is not available on this device.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("${azimuth.toInt()}° $cardinal", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = RojPurple)
                    Spacer(Modifier.height(14.dp))
                    Canvas(modifier = Modifier.size(220.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension / 2f - 10f
                        drawCircle(color = RojPurple.copy(alpha = 0.08f), radius = r, center = c)
                        drawCircle(color = RojPurple.copy(alpha = 0.4f), radius = r, center = c, style = Stroke(5f))
                        for (i in 0 until 36) {
                            val angleRad = (i * 10f - azimuth - 90f) * PI / 180.0
                            val inner = if (i % 9 == 0) r - 22f else r - 11f
                            val p1 = Offset(c.x + (cos(angleRad) * inner).toFloat(), c.y + (sin(angleRad) * inner).toFloat())
                            val p2 = Offset(c.x + (cos(angleRad) * r).toFloat(), c.y + (sin(angleRad) * r).toFloat())
                            drawLine(
                                color = if (i == 0) Color(0xFFEF4444) else RojPurple.copy(alpha = if (i % 9 == 0) 0.8f else 0.3f),
                                start = p1,
                                end = p2,
                                strokeWidth = if (i % 9 == 0) 5f else 2f
                            )
                        }
                        val northRad = (-azimuth - 90f) * PI / 180.0
                        val southRad = northRad + PI
                        val tipN = Offset(c.x + (cos(northRad) * (r - 28f)).toFloat(), c.y + (sin(northRad) * (r - 28f)).toFloat())
                        val tipS = Offset(c.x + (cos(southRad) * (r - 40f)).toFloat(), c.y + (sin(southRad) * (r - 40f)).toFloat())
                        drawLine(Color(0xFFEF4444), c, tipN, strokeWidth = 10f, cap = StrokeCap.Round)
                        drawLine(Color(0xFF94A3B8), c, tipS, strokeWidth = 8f, cap = StrokeCap.Round)
                        drawCircle(Color.White, radius = 12f, center = c)
                        drawCircle(RojPurple, radius = 7f, center = c)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Red needle points North", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FlashlightTab() {
    val context = LocalContext.current
    var torchOn by remember { mutableStateOf(false) }
    var sosMode by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Ready") }

    val cameraManager = remember(context) {
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    }
    val torchCameraId = remember(cameraManager) {
        runCatching {
            cameraManager?.cameraIdList?.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    fun setHardwareTorch(on: Boolean) {
        val id = torchCameraId
        if (cameraManager == null || id == null) {
            statusText = "No camera flash detected on this device"
            torchOn = false
            sosMode = false
            return
        }
        runCatching {
            cameraManager.setTorchMode(id, on)
            torchOn = on
            statusText = if (on) "Torch ON" else "Torch OFF"
        }.onFailure {
            statusText = "Flash is currently busy"
            torchOn = false
            sosMode = false
        }
    }

    LaunchedEffect(sosMode) {
        if (!sosMode) return@LaunchedEffect
        val pattern = listOf(180L, 180L, 180L, 180L, 180L, 380L, 520L, 180L, 520L, 180L, 520L, 650L)
        var i = 0
        while (sosMode) {
            val on = i % 2 == 0
            setHardwareTorch(on)
            delay(pattern[i % pattern.size])
            i++
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val id = torchCameraId
            if (cameraManager != null && id != null) {
                runCatching { cameraManager.setTorchMode(id, false) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Surface(
            modifier = Modifier
                .size(168.dp)
                .clip(CircleShape)
                .clickable {
                    sosMode = false
                    setHardwareTorch(!torchOn)
                },
            shape = CircleShape,
            color = if (torchOn) Color(0xFFFDE047) else MaterialTheme.colorScheme.surface,
            shadowElevation = if (torchOn) 12.dp else 4.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (torchOn) AppIcons.FlashlightOn else AppIcons.FlashlightOff,
                    contentDescription = "Toggle flashlight",
                    tint = if (torchOn) Color(0xFF854D0E) else RojPurple,
                    modifier = Modifier.size(68.dp)
                )
            }
        }
        Text(statusText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        GradientPillButton(
            text = if (sosMode) "Stop SOS Signal" else "Start SOS Blink",
            onClick = {
                if (sosMode) {
                    sosMode = false
                    setHardwareTorch(false)
                } else {
                    sosMode = true
                }
            }
        )
    }
}

@Composable
private fun BreathingFocusTab() {
    val haptics = LocalHapticFeedback.current
    var running by remember { mutableStateOf(false) }
    var boxMode by remember { mutableStateOf(true) }
    var phaseLabel by remember { mutableStateOf("Tap Start to relax") }
    var targetScale by remember { mutableFloatStateOf(0.62f) }
    var secondsLeft by remember { mutableIntStateOf(0) }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        label = "breath_scale"
    )

    LaunchedEffect(running, boxMode) {
        if (!running) {
            phaseLabel = "Tap Start to relax"
            targetScale = 0.62f
            secondsLeft = 0
            return@LaunchedEffect
        }
        val phases = if (boxMode) {
            listOf(Triple("Inhale", 4, 1.0f), Triple("Hold", 4, 1.0f), Triple("Exhale", 4, 0.56f), Triple("Hold", 4, 0.56f))
        } else {
            listOf(Triple("Inhale", 4, 1.0f), Triple("Hold", 7, 1.0f), Triple("Exhale", 8, 0.56f))
        }
        var idx = 0
        while (running) {
            val (label, secs, tgt) = phases[idx % phases.size]
            phaseLabel = label
            targetScale = tgt
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            for (s in secs downTo 1) {
                if (!running) break
                secondsLeft = s
                delay(1000L)
            }
            idx++
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = boxMode, onClick = { boxMode = true }, label = { Text("Box (4-4-4-4)") })
            FilterChip(selected = !boxMode, onClick = { boxMode = false }, label = { Text("Calm (4-7-8)") })
        }
        Box(
            modifier = Modifier
                .size(220.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                drawCircle(RojPurple.copy(alpha = 0.12f), radius = maxR * scale * 1.05f, center = c)
                drawCircle(
                    brush = Brush.radialGradient(listOf(RojPurple, RojIndigo), center = c, radius = maxR * scale),
                    radius = maxR * scale * 0.85f,
                    center = c
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(phaseLabel, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (secondsLeft > 0) {
                    Text("$secondsLeft", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        GradientPillButton(
            text = if (running) "Pause Session" else "Start Breathing",
            onClick = { running = !running }
        )
    }
}

@Composable
private fun HabitTallyTab() {
    val haptics = LocalHapticFeedback.current
    var count by remember { mutableIntStateOf(0) }
    var target by remember { mutableIntStateOf(33) }
    val progress = (count.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(33, 50, 100, 108).forEach { goal ->
                FilterChip(selected = target == goal, onClick = { target = goal }, label = { Text("Goal $goal") })
            }
        }
        Box(
            modifier = Modifier
                .size(210.dp)
                .clip(CircleShape)
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    count++
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 18f
                drawArc(
                    color = RojPurple.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = if (count >= target) SuccessGreen else RojPurple,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$count", fontSize = 54.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text("of $target • Tap to count", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { if (count > 0) count-- }, modifier = Modifier.weight(1f)) { Text("−1") }
            OutlinedButton(onClick = { count += 5 }, modifier = Modifier.weight(1f)) { Text("+5") }
            OutlinedButton(onClick = { count += 10 }, modifier = Modifier.weight(1f)) { Text("+10") }
            OutlinedButton(onClick = { count = 0 }, modifier = Modifier.weight(1f)) { Text("Reset") }
        }
    }
}
