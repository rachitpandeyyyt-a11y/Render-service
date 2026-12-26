package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.components.RojCard
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import com.example.util.CalcEngine
import com.example.util.ExtraCalcEngine
import com.example.util.ExtraCalcType
import java.util.Calendar
import java.util.Locale

private fun cleanDecimal(raw: String, allowNegative: Boolean = false, maxLen: Int = 12): String {
    val sb = StringBuilder()
    var hasDot = false
    for ((idx, c) in raw.withIndex()) {
        when {
            c.isDigit() -> sb.append(c)
            c == '.' && !hasDot -> {
                if (sb.isEmpty() || (sb.length == 1 && sb[0] == '-')) sb.append('0')
                sb.append('.')
                hasDot = true
            }
            allowNegative && c == '-' && idx == 0 && sb.isEmpty() -> sb.append('-')
        }
        if (sb.length >= maxLen) break
    }
    return sb.toString()
}

@Composable
fun ExtraCalculatorsTab(initialCalcIndex: Int = 0) {
    var selectedType by remember(initialCalcIndex) {
        mutableStateOf(
            ExtraCalcType.entries.getOrElse(initialCalcIndex.coerceIn(0, ExtraCalcType.entries.lastIndex)) {
                ExtraCalcType.PERCENTAGE
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("extra_calculators_list"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "selector") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Choose Calculator (${ExtraCalcType.entries.size} Offline Tools)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ExtraCalcType.entries, key = { it.id }) { type ->
                        val selected = type == selectedType
                        FilterChip(
                            selected = selected,
                            onClick = { selectedType = type },
                            label = {
                                Text(
                                    type.title,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RojPurple,
                                selectedLabelColor = Color.White
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("chip_${type.id}")
                        )
                    }
                }
            }
        }

        item(key = selectedType.id) {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        selectedType.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = CatBlueFg
                    )
                    Text(
                        selectedType.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    when (selectedType) {
                        ExtraCalcType.PERCENTAGE -> PercentageCalculatorBody()
                        ExtraCalcType.CGPA -> CgpaCalculatorBody()
                        ExtraCalcType.BITWISE -> BitwiseCalculatorBody()
                        ExtraCalcType.FUEL -> FuelCalculatorBody()
                        ExtraCalcType.GOLD -> GoldCalculatorBody()
                        ExtraCalcType.SDT -> SdtCalculatorBody()
                        ExtraCalcType.DATEDIFF -> DateDiffCalculatorBody()
                        ExtraCalcType.RATIO -> RatioCalculatorBody()
                        ExtraCalcType.QUADRATIC -> QuadraticCalculatorBody()
                        ExtraCalcType.OHMS -> OhmsCalculatorBody()
                        ExtraCalcType.BREAKEVEN -> BreakEvenCalculatorBody()
                        ExtraCalcType.NUMTHEORY -> NumberTheoryCalculatorBody()
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultBox(lines: List<Pair<String, String>>) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = softTint(CatBlueFg, CatBlueBg),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            lines.forEach { (k, v) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(v, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = CatBlueFg)
                }
            }
        }
    }
}

@Composable
private fun PercentageCalculatorBody() {
    var xStr by remember { mutableStateOf("25") }
    var yStr by remember { mutableStateOf("800") }
    val x = xStr.toDoubleOrNull() ?: 0.0
    val y = yStr.toDoubleOrNull() ?: 0.0
    val res = remember(x, y) { ExtraCalcEngine.calcPercentage(x, y) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = xStr,
            onValueChange = { xStr = cleanDecimal(it, allowNegative = true) },
            label = { Text("Value X") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = yStr,
            onValueChange = { yStr = cleanDecimal(it, allowNegative = true) },
            label = { Text("Value Y") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
    ResultBox(
        listOf(
            "${xStr.ifBlank { "0" }}% of ${yStr.ifBlank { "0" }}" to CalcEngine.formatNumber(res.xPercentOfY),
            "$x is what % of $y" to "${CalcEngine.formatNumber(res.xIsPercentOfY)}%",
            "% Change ($x → $y)" to "${if (res.changePercent >= 0) "+" else ""}${CalcEngine.formatNumber(res.changePercent)}%"
        )
    )
}

@Composable
private fun CgpaCalculatorBody() {
    var cgpaStr by remember { mutableStateOf("8.4") }
    var scale by remember { mutableIntStateOf(10) }
    val cgpa = cgpaStr.toDoubleOrNull() ?: 0.0
    val res = remember(cgpa, scale) { ExtraCalcEngine.calcCgpa(cgpa, scale.toDouble()) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = scale == 10, onClick = { scale = 10 }, label = { Text("10-Point Scale") })
        FilterChip(selected = scale == 4, onClick = { scale = 4 }, label = { Text("4.0 GPA Scale") })
    }
    OutlinedTextField(
        value = cgpaStr,
        onValueChange = { cgpaStr = cleanDecimal(it, maxLen = 5) },
        label = { Text("Enter CGPA (0 - $scale)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    ResultBox(
        listOf(
            "Equivalent %" to String.format(Locale.US, "%.2f%%", res.percentage),
            "4.0 GPA Scale" to String.format(Locale.US, "%.2f / 4.00", res.gpa4Scale),
            "Division" to res.classification
        )
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BitwiseCalculatorBody() {
    var aStr by remember { mutableStateOf("42") }
    var bStr by remember { mutableStateOf("15") }
    var op by remember { mutableStateOf("AND") }
    val a = aStr.toLongOrNull() ?: 0L
    val b = bStr.toLongOrNull() ?: 0L
    val result = remember(a, b, op) {
        when (op) {
            "AND" -> a and b
            "OR" -> a or b
            "XOR" -> a xor b
            "<<" -> a shl (b.toInt().coerceIn(0, 31))
            ">>" -> a shr (b.toInt().coerceIn(0, 31))
            else -> a.inv()
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = aStr,
            onValueChange = { aStr = it.filter { c -> c.isDigit() }.take(12) },
            label = { Text("Integer A") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = bStr,
            onValueChange = { bStr = it.filter { c -> c.isDigit() }.take(12) },
            label = { Text("Integer B / Shift") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("AND", "OR", "XOR", "NOT A", "<<", ">>").forEach { m ->
            FilterChip(selected = op == m, onClick = { op = m }, label = { Text(m) })
        }
    }
    ResultBox(
        listOf(
            "Result (DEC)" to result.toString(),
            "HEX" to "0x${java.lang.Long.toHexString(result).uppercase(Locale.US)}",
            "OCT" to "0${java.lang.Long.toOctalString(result)}",
            "BIN" to java.lang.Long.toBinaryString(result).takeLast(32)
        )
    )
}

@Composable
private fun FuelCalculatorBody() {
    var distStr by remember { mutableStateOf("240") }
    var mileageStr by remember { mutableStateOf("18") }
    var priceStr by remember { mutableStateOf("104") }
    var ridersStr by remember { mutableStateOf("2") }
    val res = remember(distStr, mileageStr, priceStr, ridersStr) {
        ExtraCalcEngine.calcFuel(
            distStr.toDoubleOrNull() ?: 0.0,
            mileageStr.toDoubleOrNull() ?: 0.0,
            priceStr.toDoubleOrNull() ?: 0.0,
            ridersStr.toIntOrNull() ?: 1
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(distStr, { distStr = cleanDecimal(it) }, label = { Text("Distance (km)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(mileageStr, { mileageStr = cleanDecimal(it) }, label = { Text("Mileage (km/L)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(priceStr, { priceStr = cleanDecimal(it) }, label = { Text("Fuel Price / L") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(ridersStr, { ridersStr = it.filter(Char::isDigit).take(3) }, label = { Text("Split Riders") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
    }
    if (res != null) {
        ResultBox(
            listOf(
                "Fuel Needed" to String.format(Locale.US, "%.2f L", res.litresNeeded),
                "Total Trip Cost" to String.format(Locale.US, "%,.2f", res.totalCost),
                "Per Person" to String.format(Locale.US, "%,.2f", res.costPerRider),
                "Cost / km" to String.format(Locale.US, "%.2f", res.costPerKm)
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoldCalculatorBody() {
    var weightStr by remember { mutableStateOf("10") }
    var rateStr by remember { mutableStateOf("78000") }
    var makingStr by remember { mutableStateOf("8") }
    var karat by remember { mutableIntStateOf(22) }
    val res = remember(weightStr, rateStr, makingStr, karat) {
        ExtraCalcEngine.calcGold(
            weightStr.toDoubleOrNull() ?: 0.0,
            karat,
            rateStr.toDoubleOrNull() ?: 0.0,
            makingStr.toDoubleOrNull() ?: 0.0
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(24, 22, 18, 14).forEach { k ->
            FilterChip(selected = karat == k, onClick = { karat = k }, label = { Text("${k}K (${(k * 100 / 24.0).toInt()}%)") })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(weightStr, { weightStr = cleanDecimal(it) }, label = { Text("Weight (grams)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(rateStr, { rateStr = cleanDecimal(it) }, label = { Text("24K Rate / 10g") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
    }
    OutlinedTextField(makingStr, { makingStr = cleanDecimal(it) }, label = { Text("Making Charges (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
    ResultBox(
        listOf(
            "Pure Gold Value" to String.format(Locale.US, "%,.2f", res.goldValue),
            "Making (${makingStr.ifBlank { "0" }}%)" to String.format(Locale.US, "%,.2f", res.makingCharge),
            "GST (3%)" to String.format(Locale.US, "%,.2f", res.gst3),
            "Final Bill" to String.format(Locale.US, "%,.2f", res.grandTotal)
        )
    )
}

@Composable
private fun SdtCalculatorBody() {
    var solveFor by remember { mutableStateOf("Time") }
    var speedStr by remember { mutableStateOf("60") }
    var distStr by remember { mutableStateOf("180") }
    var timeStr by remember { mutableStateOf("3") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Speed", "Distance", "Time").forEach { target ->
            FilterChip(selected = solveFor == target, onClick = { solveFor = target }, label = { Text("Find $target") })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (solveFor != "Speed") {
            OutlinedTextField(speedStr, { speedStr = cleanDecimal(it) }, label = { Text("Speed (km/h)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        if (solveFor != "Distance") {
            OutlinedTextField(distStr, { distStr = cleanDecimal(it) }, label = { Text("Distance (km)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        if (solveFor != "Time") {
            OutlinedTextField(timeStr, { timeStr = cleanDecimal(it) }, label = { Text("Time (hrs)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
    }
    val res = remember(solveFor, speedStr, distStr, timeStr) {
        ExtraCalcEngine.solveSdt(
            speed = if (solveFor == "Speed") null else speedStr.toDoubleOrNull(),
            distance = if (solveFor == "Distance") null else distStr.toDoubleOrNull(),
            time = if (solveFor == "Time") null else timeStr.toDoubleOrNull()
        )
    }
    if (res != null) {
        ResultBox(
            listOf(
                "Speed" to String.format(Locale.US, "%.2f km/h (%.2f m/s)", res.speedKmh, res.speedKmh / 3.6),
                "Distance" to String.format(Locale.US, "%.2f km", res.distanceKm),
                "Time" to String.format(Locale.US, "%.2f hrs (%d min)", res.timeHours, (res.timeHours * 60).toInt())
            )
        )
    } else {
        Text("Enter positive non-zero values to calculate.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun DateDiffCalculatorBody() {
    val cal = remember { Calendar.getInstance() }
    var sy by remember { mutableStateOf("2025") }
    var sm by remember { mutableStateOf("1") }
    var sd by remember { mutableStateOf("1") }
    var ey by remember { mutableStateOf(cal.get(Calendar.YEAR).toString()) }
    var em by remember { mutableStateOf((cal.get(Calendar.MONTH) + 1).toString()) }
    var ed by remember { mutableStateOf(cal.get(Calendar.DAY_OF_MONTH).toString()) }
    var addDays by remember { mutableStateOf("90") }

    val res = remember(sy, sm, sd, ey, em, ed, addDays) {
        ExtraCalcEngine.calcDateDiff(
            sy.toIntOrNull() ?: 0, sm.toIntOrNull() ?: 0, sd.toIntOrNull() ?: 0,
            ey.toIntOrNull() ?: 0, em.toIntOrNull() ?: 0, ed.toIntOrNull() ?: 0,
            addDays.toIntOrNull() ?: 0
        )
    }
    Text("Start Date (Y / M / D)", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(sy, { sy = it.filter(Char::isDigit).take(4) }, label = { Text("YYYY") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1.3f))
        OutlinedTextField(sm, { sm = it.filter(Char::isDigit).take(2) }, label = { Text("MM") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(sd, { sd = it.filter(Char::isDigit).take(2) }, label = { Text("DD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
    }
    Text("End Date (Y / M / D)", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(ey, { ey = it.filter(Char::isDigit).take(4) }, label = { Text("YYYY") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1.3f))
        OutlinedTextField(em, { em = it.filter(Char::isDigit).take(2) }, label = { Text("MM") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(ed, { ed = it.filter(Char::isDigit).take(2) }, label = { Text("DD") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
    }
    OutlinedTextField(addDays, { addDays = it.filter(Char::isDigit).take(5) }, label = { Text("Days to add to Start Date") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
    if (res != null) {
        ResultBox(
            listOf(
                "Exact Span" to res.ymdLabel,
                "Total Days" to "${res.totalDays} days (${res.weeks}w ${res.remDays}d)",
                "Business Workdays" to "${res.workdays} Mon–Fri days",
                "Start + ${addDays.ifBlank { "0" }} days" to res.targetPlusDays
            )
        )
    } else {
        Text("Enter valid calendar dates (1900–2200).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun RatioCalculatorBody() {
    var aStr by remember { mutableStateOf("1920") }
    var bStr by remember { mutableStateOf("1080") }
    var cStr by remember { mutableStateOf("1280") }
    val res = remember(aStr, bStr, cStr) {
        ExtraCalcEngine.calcRatio(aStr.toLongOrNull() ?: 0L, bStr.toLongOrNull() ?: 0L, cStr.toDoubleOrNull())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(aStr, { aStr = it.filter(Char::isDigit).take(10) }, label = { Text("A") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(bStr, { bStr = it.filter(Char::isDigit).take(10) }, label = { Text("B") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(cStr, { cStr = cleanDecimal(it) }, label = { Text("C (Scale)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
    }
    ResultBox(
        listOf(
            "Simplified A : B" to "${res.simpA} : ${res.simpB}",
            "Proportion ($aStr : $bStr = $cStr : ?)" to (res.missingD?.let { CalcEngine.formatNumber(it) } ?: "—")
        )
    )
}

@Composable
private fun QuadraticCalculatorBody() {
    var aStr by remember { mutableStateOf("1") }
    var bStr by remember { mutableStateOf("-5") }
    var cStr by remember { mutableStateOf("6") }
    val res = remember(aStr, bStr, cStr) {
        ExtraCalcEngine.solveQuadratic(
            aStr.toDoubleOrNull() ?: 0.0,
            bStr.toDoubleOrNull() ?: 0.0,
            cStr.toDoubleOrNull() ?: 0.0
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(aStr, { aStr = cleanDecimal(it, allowNegative = true) }, label = { Text("a (x²)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(bStr, { bStr = cleanDecimal(it, allowNegative = true) }, label = { Text("b (x)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(cStr, { cStr = cleanDecimal(it, allowNegative = true) }, label = { Text("c") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
    }
    if (res != null) {
        ResultBox(
            listOf(
                "Nature (Δ=${CalcEngine.formatNumber(res.discriminant)})" to res.summary,
                "Root x₁" to res.root1,
                "Root x₂" to res.root2,
                "Vertex (h, k)" to "(${CalcEngine.formatNumber(res.vertexX)}, ${CalcEngine.formatNumber(res.vertexY)})"
            )
        )
    } else {
        Text("Coefficient 'a' must be non-zero.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun OhmsCalculatorBody() {
    var vStr by remember { mutableStateOf("12") }
    var iStr by remember { mutableStateOf("2") }
    var rStr by remember { mutableStateOf("") }
    var pStr by remember { mutableStateOf("") }
    Text("Enter any TWO values and leave the other two blank:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(vStr, { vStr = cleanDecimal(it) }, label = { Text("Voltage (V)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(iStr, { iStr = cleanDecimal(it) }, label = { Text("Current (A)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(rStr, { rStr = cleanDecimal(it) }, label = { Text("Resistance (Ω)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(pStr, { pStr = cleanDecimal(it) }, label = { Text("Power (W)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
    }
    val res = remember(vStr, iStr, rStr, pStr) {
        ExtraCalcEngine.solveOhms(
            v = vStr.toDoubleOrNull(),
            i = iStr.toDoubleOrNull(),
            r = rStr.toDoubleOrNull(),
            p = pStr.toDoubleOrNull()
        )
    }
    if (res != null) {
        ResultBox(
            listOf(
                "Voltage" to "${CalcEngine.formatNumber(res.voltage)} V",
                "Current" to "${CalcEngine.formatNumber(res.current)} A",
                "Resistance" to "${CalcEngine.formatNumber(res.resistance)} Ω",
                "Power" to "${CalcEngine.formatNumber(res.power)} W"
            )
        )
    } else {
        Text("Keep exactly 2 non-zero boxes filled.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BreakEvenCalculatorBody() {
    var fixedStr by remember { mutableStateOf("50000") }
    var varStr by remember { mutableStateOf("120") }
    var sellStr by remember { mutableStateOf("250") }
    val res = remember(fixedStr, varStr, sellStr) {
        ExtraCalcEngine.calcBreakEven(
            fixedStr.toDoubleOrNull() ?: 0.0,
            varStr.toDoubleOrNull() ?: 0.0,
            sellStr.toDoubleOrNull() ?: 0.0
        )
    }
    OutlinedTextField(fixedStr, { fixedStr = cleanDecimal(it) }, label = { Text("Fixed Monthly Cost") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(varStr, { varStr = cleanDecimal(it) }, label = { Text("Cost / Unit") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(sellStr, { sellStr = cleanDecimal(it) }, label = { Text("Selling Price / Unit") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
    }
    if (res != null) {
        ResultBox(
            listOf(
                "Unit Profit Margin" to "${CalcEngine.formatNumber(res.contributionMargin)} (${String.format(Locale.US, "%.1f%%", res.marginPct)})",
                "Break-Even Units" to "${kotlin.math.ceil(res.breakEvenUnits).toLong()} units",
                "Break-Even Sales" to String.format(Locale.US, "%,.2f", res.breakEvenRevenue)
            )
        )
    } else {
        Text("Selling price must be greater than variable cost per unit.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun NumberTheoryCalculatorBody() {
    var n1Str by remember { mutableStateOf("36") }
    var n2Str by remember { mutableStateOf("48") }
    val a = n1Str.toLongOrNull() ?: 0L
    val b = n2Str.toLongOrNull() ?: 0L
    val factors = remember(a) { ExtraCalcEngine.primeFactors(a) }
    val fact = remember(a) { ExtraCalcEngine.factorialSafe(a.coerceAtMost(99).toInt()) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(n1Str, { n1Str = it.filter(Char::isDigit).take(10) }, label = { Text("Number A") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(n2Str, { n2Str = it.filter(Char::isDigit).take(10) }, label = { Text("Number B") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
    }
    ResultBox(
        listOf(
            "GCD / HCF (A, B)" to ExtraCalcEngine.gcd(a, b).toString(),
            "LCM (A, B)" to ExtraCalcEngine.lcm(a, b).toString(),
            "Prime Factors of A" to if (factors.isEmpty()) "None" else factors.joinToString(" × "),
            "Factorial A!" to fact
        )
    )
}
