package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CalcHistoryEntity
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import com.example.util.CalcEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CalculatorScreen(
    initialTab: Int,
    history: List<CalcHistoryEntity>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSaveHistory: (String, String) -> Unit,
    onClearHistory: () -> Unit
) {
    // Tabs: 0=Basic, 1=Scientific, 2=12+ Tools, 3=History (sub-tabs >=100 jump straight to a specific extra calc!)
    val initialTabIndex = if (initialTab >= 100) 2 else initialTab.coerceIn(0, 3)
    val initialExtraCalcIndex = if (initialTab >= 100) (initialTab - 100).coerceAtLeast(0) else 0

    var selectedTab by remember { mutableIntStateOf(initialTabIndex) }
    var expression by remember { mutableStateOf("") }
    var livePreview by remember { mutableStateOf("0") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var useDegrees by remember { mutableStateOf(true) }

    fun recompute(expr: String, deg: Boolean = useDegrees) {
        expression = expr
        errorMsg = null
        if (expr.isBlank()) {
            livePreview = "0"
            return
        }
        val evaluated = CalcEngine.evaluateExpression(expr, useDegrees = deg)
        livePreview = when {
            evaluated != null && evaluated.isFinite() -> CalcEngine.formatNumber(evaluated)
            evaluated != null && !evaluated.isFinite() -> "∞"
            else -> "" // Clear stale preview while operator is trailing/incomplete
        }
    }

    fun submit() {
        if (expression.isBlank()) return
        val evaluated = CalcEngine.evaluateExpression(expression, useDegrees = useDegrees)
        when {
            evaluated != null && evaluated.isFinite() -> {
                val formatted = CalcEngine.formatNumber(evaluated)
                onSaveHistory(expression, formatted)
                expression = formatted
                livePreview = formatted
                errorMsg = null
            }
            evaluated != null && !evaluated.isFinite() -> {
                livePreview = ""
                errorMsg = "Cannot divide by 0"
            }
            else -> {
                livePreview = ""
                errorMsg = "Invalid expression"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Calculator",
            subtitle = "Quick, Scientific & 12+ Calculators",
            accentColor = CatBlueFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatBlueFg,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            listOf("Basic", "Scientific", "12+ Tools", "History").forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                    modifier = Modifier.testTag("calc_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            2 -> ExtraCalculatorsTab(initialCalcIndex = initialExtraCalcIndex)
            3 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Recent Calculations (${history.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (history.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Icon(AppIcons.DeleteOutline, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (history.isEmpty()) {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No calculations yet. Tap = on Basic or Scientific mode to save here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    } else {
                        val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(history, key = { it.id }) { item ->
                                RojCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        recompute(item.result)
                                        selectedTab = 0
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                item.expression,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "= ${item.result}",
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = CatBlueFg
                                            )
                                        }
                                        Text(
                                            fmt.format(Date(item.timestamp)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Display Card
                    RojCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .heightIn(min = 84.dp),
                        cornerRadius = 24.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.End
                        ) {
                            if (selectedTab == 1) {
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        val nextDeg = !useDegrees
                                        useDegrees = nextDeg
                                        recompute(expression, nextDeg)
                                    },
                                    label = { Text(if (useDegrees) "DEG" else "RAD", fontWeight = FontWeight.Bold) },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.align(Alignment.Start)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = expression.ifEmpty { "0" },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = errorMsg ?: livePreview.ifEmpty { "…" },
                                style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp),
                                color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("calc_display_result")
                            )
                        }
                    }

                    // Scientific Extra Rows
                    if (selectedTab == 1) {
                        val sciRow1 = listOf("sin(" to "sin", "cos(" to "cos", "tan(" to "tan", "√(" to "√", "ln(" to "ln")
                        val sciRow2 = listOf("log(" to "log", "(" to "(", ")" to ")", "^2" to "x²", "π" to "π", "e" to "e")
                        listOf(sciRow1, sciRow2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { (token, label) ->
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { recompute(expression + token) },
                                        color = softTint(CatBlueFg, CatBlueBg),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = CatBlueFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Standard Keypad
                    val keys = listOf(
                        listOf("C", "DEL", "%", "÷"),
                        listOf("7", "8", "9", "×"),
                        listOf("4", "5", "6", "−"),
                        listOf("1", "2", "3", "+"),
                        listOf("00", "0", ".", "=")
                    )
                    keys.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { key ->
                                val isEq = key == "="
                                val isOp = key in listOf("÷", "×", "−", "+", "%")
                                val isClear = key == "C" || key == "DEL"
                                val bg = when {
                                    isEq -> RojPurple
                                    isOp -> softTint(CatBlueFg, CatBlueBg)
                                    isClear -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                }
                                val fg = when {
                                    isEq -> Color.White
                                    isOp -> CatBlueFg
                                    isClear -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp, max = 58.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            when (key) {
                                                "C" -> recompute("")
                                                "DEL" -> if (expression.isNotEmpty()) recompute(expression.dropLast(1))
                                                "=" -> submit()
                                                "." -> if (CalcEngine.canAppendDecimal(expression)) {
                                                    val prefix = if (expression.isEmpty() || !expression.last().isDigit()) "0." else "."
                                                    recompute(expression + prefix)
                                                }
                                                else -> recompute(expression + key)
                                            }
                                        }
                                        .testTag("calc_key_$key"),
                                    shape = RoundedCornerShape(18.dp),
                                    color = bg,
                                    tonalElevation = 2.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (key == "DEL") {
                                            Icon(AppIcons.Backspace, contentDescription = "Backspace", tint = fg)
                                        } else {
                                            Text(
                                                text = key,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                color = fg,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
