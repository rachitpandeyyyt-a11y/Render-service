package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.ToolCategoryId
import com.example.ui.components.FileShareHelper
import com.example.ui.components.RojCard
import com.example.ui.components.RojOutlinedPillButton
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatTealFg
import com.example.ui.theme.RojGold
import com.example.ui.theme.RojPurple
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.pow
import kotlin.math.sqrt

@Composable
fun FinanceToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    val tabs = listOf("EMI Loan", "SIP & Growth", "Split Bill", "Discount", "Base & Roman")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        ToolSuiteTopBar(
            title = ToolCategoryId.FINANCE.title,
            subtitle = "5 Offline Tools • Instant Math",
            accentColor = CatTealFg,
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
            0 -> EmiCalculatorTab()
            1 -> SipCalculatorTab()
            2 -> SplitBillTab()
            3 -> DiscountProfitTab()
            4 -> BaseAndRomanTab()
        }
    }
}

private fun formatMoney(value: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale.US)
    nf.maximumFractionDigits = 0
    return nf.format(value.coerceAtLeast(0.0))
}

@Composable
private fun SplitProgressBar(primaryRatio: Float, primaryColor: Color, secondaryColor: Color) {
    val clamped = primaryRatio.coerceIn(0.02f, 0.98f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(50))
            .background(secondaryColor)
    ) {
        Box(
            modifier = Modifier
                .weight(clamped)
                .fillMaxHeight()
                .background(primaryColor)
        )
        Box(
            modifier = Modifier
                .weight(1f - clamped)
                .fillMaxHeight()
                .background(secondaryColor)
        )
    }
}

@Composable
private fun EmiCalculatorTab() {
    var loanStr by remember { mutableStateOf("500000") }
    var rateStr by remember { mutableStateOf("9.5") }
    var years by remember { mutableFloatStateOf(5f) }

    val principal = loanStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val annualRate = rateStr.toDoubleOrNull()?.coerceIn(0.0, 60.0) ?: 0.0
    val months = (years.toInt().coerceAtLeast(1)) * 12
    val monthlyRate = annualRate / 1200.0
    val emi = if (principal <= 0.0) 0.0 else if (monthlyRate == 0.0) {
        principal / months
    } else {
        val factor = (1 + monthlyRate).pow(months)
        principal * monthlyRate * factor / (factor - 1)
    }
    val totalPay = emi * months
    val totalInterest = (totalPay - principal).coerceAtLeast(0.0)
    val principalRatio = if (totalPay > 0) (principal / totalPay).toFloat() else 0.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Monthly EMI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatMoney(emi), style = MaterialTheme.typography.displaySmall, color = CatTealFg, fontWeight = FontWeight.Bold)
                SplitProgressBar(principalRatio, CatTealFg, RojGold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Principal: ${formatMoney(principal)}", style = MaterialTheme.typography.bodySmall, color = CatTealFg, fontWeight = FontWeight.SemiBold)
                    Text("Interest: ${formatMoney(totalInterest)}", style = MaterialTheme.typography.bodySmall, color = RojGold, fontWeight = FontWeight.SemiBold)
                }
                Text("Total Payable: ${formatMoney(totalPay)} over $months months", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        OutlinedTextField(
            value = loanStr,
            onValueChange = { loanStr = sanitizeFinanceDecimal(it, 12) },
            label = { Text("Loan Amount") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = rateStr,
            onValueChange = { rateStr = sanitizeFinanceDecimal(it, 6) },
            label = { Text("Interest Rate (% / year)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Tenure: ${years.toInt()} years", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Slider(
                    value = years,
                    onValueChange = { years = it },
                    valueRange = 1f..30f,
                    colors = SliderDefaults.colors(thumbColor = CatTealFg, activeTrackColor = CatTealFg)
                )
            }
        }
    }
}

@Composable
private fun SipCalculatorTab() {
    var monthlyStr by remember { mutableStateOf("5000") }
    var returnStr by remember { mutableStateOf("12") }
    var years by remember { mutableFloatStateOf(10f) }

    val monthly = monthlyStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val annual = returnStr.toDoubleOrNull()?.coerceIn(0.0, 50.0) ?: 0.0
    val n = years.toInt().coerceAtLeast(1) * 12
    val i = annual / 1200.0
    val invested = monthly * n
    val futureValue = if (monthly <= 0.0) 0.0 else if (i == 0.0) invested else {
        monthly * (((1 + i).pow(n) - 1) / i) * (1 + i)
    }
    val gain = (futureValue - invested).coerceAtLeast(0.0)
    val ratio = if (futureValue > 0) (invested / futureValue).toFloat() else 0.5f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Estimated Value", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatMoney(futureValue), style = MaterialTheme.typography.displaySmall, color = RojPurple, fontWeight = FontWeight.Bold)
                SplitProgressBar(ratio, CatTealFg, RojPurple)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Invested: ${formatMoney(invested)}", style = MaterialTheme.typography.bodySmall, color = CatTealFg, fontWeight = FontWeight.SemiBold)
                    Text("Est. Gain: ${formatMoney(gain)}", style = MaterialTheme.typography.bodySmall, color = RojPurple, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        OutlinedTextField(
            value = monthlyStr,
            onValueChange = { monthlyStr = sanitizeFinanceDecimal(it, 10) },
            label = { Text("Monthly Investment (SIP)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = returnStr,
            onValueChange = { returnStr = sanitizeFinanceDecimal(it, 6) },
            label = { Text("Expected Annual Return (%)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Duration: ${years.toInt()} years", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Slider(
                    value = years,
                    onValueChange = { years = it },
                    valueRange = 1f..35f,
                    colors = SliderDefaults.colors(thumbColor = RojPurple, activeTrackColor = RojPurple)
                )
            }
        }
    }
}

@Composable
private fun SplitBillTab() {
    val context = LocalContext.current
    var billStr by remember { mutableStateOf("2400") }
    var tipPct by remember { mutableFloatStateOf(10f) }
    var people by remember { mutableIntStateOf(4) }

    val bill = billStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val tip = bill * (tipPct / 100.0)
    val total = bill + tip
    val perPerson = total / people.coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Each Person Pays", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(String.format(Locale.US, "%.2f", perPerson), style = MaterialTheme.typography.displaySmall, color = CatTealFg, fontWeight = FontWeight.Bold)
                Text("Total ${String.format(Locale.US, "%.2f", total)}  •  Tip ${String.format(Locale.US, "%.2f", tip)} (${tipPct.toInt()}%)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        OutlinedTextField(
            value = billStr,
            onValueChange = { billStr = sanitizeFinanceDecimal(it, 10) },
            label = { Text("Total Bill Amount") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tip: ${tipPct.toInt()}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Slider(value = tipPct, onValueChange = { tipPct = it }, valueRange = 0f..30f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("People: $people", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RojOutlinedPillButton(
                            text = "−",
                            accentColor = CatTealFg,
                            modifier = Modifier.width(64.dp),
                            onClick = { if (people > 1) people-- }
                        )
                        RojOutlinedPillButton(
                            text = "+",
                            accentColor = CatTealFg,
                            modifier = Modifier.width(64.dp),
                            onClick = { if (people < 50) people++ }
                        )
                    }
                }
            }
        }
        RojOutlinedPillButton(
            text = "Share Split Summary",
            leadingIcon = Icons.Rounded.Share,
            accentColor = CatTealFg,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val summary = "Bill Split Summary\nBill: ${formatMoney(bill)}\nTip (${tipPct.toInt()}%): ${String.format(Locale.US, "%.2f", tip)}\nTotal: ${String.format(Locale.US, "%.2f", total)}\nSplit ($people people): ${String.format(Locale.US, "%.2f", perPerson)} each"
                FileShareHelper.shareText(context, summary, "Share Bill Split")
            }
        )
    }
}

@Composable
private fun DiscountProfitTab() {
    var modeProfit by remember { mutableStateOf(false) }
    var aStr by remember { mutableStateOf("1999") }
    var bStr by remember { mutableStateOf("25") }

    val a = aStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val b = bStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !modeProfit, onClick = { modeProfit = false; aStr = "1999"; bStr = "25" }, label = { Text("Discount %") })
            FilterChip(selected = modeProfit, onClick = { modeProfit = true; aStr = "400"; bStr = "550" }, label = { Text("Profit & Margin") })
        }

        if (!modeProfit) {
            val savings = a * (b.coerceAtMost(100.0) / 100.0)
            val finalPrice = (a - savings).coerceAtLeast(0.0)
            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Final Price", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(String.format(Locale.US, "%.2f", finalPrice), style = MaterialTheme.typography.displaySmall, color = CatTealFg, fontWeight = FontWeight.Bold)
                    Text("You save ${String.format(Locale.US, "%.2f", savings)}", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF16A34A), fontWeight = FontWeight.SemiBold)
                }
            }
            OutlinedTextField(value = aStr, onValueChange = { aStr = sanitizeFinanceDecimal(it, 10) }, label = { Text("Original Price") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = bStr, onValueChange = { bStr = sanitizeFinanceDecimal(it, 6) }, label = { Text("Discount (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
        } else {
            val profit = b - a
            val margin = if (b > 0) (profit / b) * 100.0 else 0.0
            val markup = if (a > 0) (profit / a) * 100.0 else 0.0
            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (profit >= 0) "Net Profit" else "Net Loss", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(String.format(Locale.US, "%.2f", profit), style = MaterialTheme.typography.displaySmall, color = if (profit >= 0) Color(0xFF16A34A) else Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    Text("Margin: ${String.format(Locale.US, "%.1f", margin)}%  •  Markup: ${String.format(Locale.US, "%.1f", markup)}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OutlinedTextField(value = aStr, onValueChange = { aStr = sanitizeFinanceDecimal(it, 10) }, label = { Text("Cost Price") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = bStr, onValueChange = { bStr = sanitizeFinanceDecimal(it, 10) }, label = { Text("Selling Price") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun sanitizeFinanceDecimal(raw: String, maxLen: Int): String {
    val sb = StringBuilder()
    var hasDot = false
    for (c in raw) {
        if (c.isDigit()) {
            sb.append(c)
        } else if (c == '.' && !hasDot) {
            if (sb.isEmpty()) sb.append('0')
            sb.append('.')
            hasDot = true
        }
        if (sb.length >= maxLen) break
    }
    return sb.toString()
}

private fun toRoman(num: Int): String {
    if (num !in 1..3999) return "Range 1–3999"
    val table = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
    )
    var rem = num
    return buildString {
        for ((v, sym) in table) {
            while (rem >= v) {
                append(sym)
                rem -= v
            }
        }
    }
}

private fun isPrimeNumber(n: Long): Boolean {
    if (n < 2) return false
    if (n == 2L || n == 3L) return true
    if (n % 2L == 0L || n % 3L == 0L) return false
    val limit = sqrt(n.toDouble()).toLong()
    var i = 5L
    while (i <= limit) {
        if (n % i == 0L || n % (i + 2) == 0L) return false
        i += 6L
    }
    return true
}

@Composable
private fun BaseAndRomanTab() {
    var input by remember { mutableStateOf("2026") }
    val num = input.trim().toLongOrNull()?.coerceIn(0L, 999_999_999L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = { if (it.length <= 9) input = it.filter { c -> c.isDigit() } },
            label = { Text("Enter positive integer") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (num != null) {
            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BaseOutputRow("Binary (2)", num.toString(2))
                    BaseOutputRow("Octal (8)", num.toString(8))
                    BaseOutputRow("Hex (16)", num.toString(16).uppercase())
                    BaseOutputRow("Roman", toRoman(num.toInt()))
                    BaseOutputRow("Prime Check", if (isPrimeNumber(num)) "YES • Prime Number" else "Composite / Not Prime")
                }
            }
        }
    }
}

@Composable
private fun BaseOutputRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = RojPurple)
    }
}
