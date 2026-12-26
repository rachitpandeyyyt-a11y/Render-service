package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ApiResult
import com.example.data.ExchangeRatesResult
import com.example.ui.components.CircleIconButton
import com.example.ui.components.RojCard
import com.example.ui.components.RojOutlinedPillButton
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.CatTealBg
import com.example.ui.theme.CatTealFg
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

private data class CurrencyMeta(val code: String, val name: String, val symbol: String)

private val PopularCurrencyOrder = listOf(
    "USD", "INR", "EUR", "GBP", "AED", "SAR", "JPY", "AUD",
    "CAD", "SGD", "CNY", "CHF", "KRW", "THB", "MYR", "BDT", "PKR", "NPR"
)

private val SymbolOverrides = mapOf(
    "USD" to "$",
    "INR" to "₹",
    "EUR" to "€",
    "GBP" to "£",
    "JPY" to "¥",
    "CNY" to "¥",
    "KRW" to "₩",
    "THB" to "฿",
    "AUD" to "A$",
    "CAD" to "C$",
    "SGD" to "S$"
)

private fun resolveCurrencyMeta(code: String): CurrencyMeta {
    val clean = code.uppercase(Locale.US)
    val sym = SymbolOverrides[clean] ?: runCatching {
        Currency.getInstance(clean).getSymbol(Locale.US)
    }.getOrDefault(clean)
    val displayName = runCatching {
        Currency.getInstance(clean).getDisplayName(Locale.ENGLISH)
    }.getOrDefault("$clean Currency")
    return CurrencyMeta(clean, displayName, sym)
}

private enum class UnitCategory(val label: String, val units: List<Pair<String, Double>>) {
    LENGTH("Length", listOf("Meter (m)" to 1.0, "Kilometer (km)" to 1000.0, "Centimeter (cm)" to 0.01, "Mile (mi)" to 1609.344, "Foot (ft)" to 0.3048, "Inch (in)" to 0.0254)),
    WEIGHT("Weight", listOf("Kilogram (kg)" to 1.0, "Gram (g)" to 0.001, "Pound (lb)" to 0.45359237, "Ounce (oz)" to 0.0283495, "Tonne (t)" to 1000.0)),
    SPEED("Speed", listOf("km/h" to 1.0, "m/s" to 3.6, "mph" to 1.609344, "Knot" to 1.852)),
    DATA("Data", listOf("MB" to 1.0, "KB" to (1.0 / 1024.0), "GB" to 1024.0, "TB" to (1024.0 * 1024.0))),
    AREA("Area", listOf("Sq Meter (m²)" to 1.0, "Sq Foot (ft²)" to 0.092903, "Acre" to 4046.856, "Hectare" to 10000.0)),
    TEMP("Temp", listOf("Celsius (°C)" to 1.0, "Fahrenheit (°F)" to 2.0, "Kelvin (K)" to 3.0))
}

private val CurrencyCardBrush = Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF0F766E)))

@Composable
fun ConverterToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onFetchRates: suspend (String) -> ApiResult<ExchangeRatesResult>
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabTitles = remember { listOf("Currency", "Units", "Age & GST") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSuiteTopBar(
            title = "Converters",
            subtitle = "Live world currencies & calculators",
            accentColor = CatTealFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatTealFg
        ) {
            tabTitles.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("converter_tab_$idx"),
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> CurrencyConverterTab(navBottom = navBottom, onFetchRates = onFetchRates)
            1 -> UnitConverterTab(navBottom = navBottom)
            else -> AgeAndGstTab(navBottom = navBottom)
        }
    }
}

@Composable
private fun CurrencyConverterTab(
    navBottom: androidx.compose.ui.unit.Dp,
    onFetchRates: suspend (String) -> ApiResult<ExchangeRatesResult>
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var amountText by remember { mutableStateOf("100") }
    var fromCode by remember { mutableStateOf("USD") }
    var toCode by remember { mutableStateOf("INR") }
    var loading by remember { mutableStateOf(false) }
    val ratesCache = remember { mutableStateMapOf<String, ExchangeRatesResult>() }
    var activeRequestSeq by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var pickerMode by remember { mutableStateOf<String?>(null) } // "from" or "to"
    var pickerQuery by remember { mutableStateOf("") }

    // Always prefer exact base table, or fall back to any cached base to avoid flashing wrong numbers
    val ratesResult = ratesCache[fromCode] ?: ratesCache["USD"] ?: ratesCache.values.firstOrNull()

    fun resolveCrossRate(from: String, to: String): Pair<Double, ExchangeRatesResult>? {
        if (from == to) {
            val meta = ratesResult ?: return null
            return 1.0 to meta
        }
        ratesCache[from]?.let { exact ->
            val r = exact.rates[to]
            if (r != null && r > 0.0 && r.isFinite()) return r to exact
        }
        // Compute mathematically exact cross rate via any cached base table
        for (table in ratesCache.values) {
            val rFrom = if (table.base == from) 1.0 else table.rates[from]
            val rTo = if (table.base == to) 1.0 else table.rates[to]
            if (rFrom != null && rTo != null && rFrom > 0.0 && rTo > 0.0 && rFrom.isFinite() && rTo.isFinite()) {
                return (rTo / rFrom) to table
            }
        }
        return null
    }

    fun loadRates(base: String, force: Boolean = false) {
        if (!force && ratesCache.containsKey(base)) {
            errorMsg = null
            return
        }
        val reqSeq = ++activeRequestSeq
        scope.launch {
            loading = true
            errorMsg = null
            when (val res = onFetchRates(base)) {
                is ApiResult.Success -> {
                    ratesCache[base] = res.data
                    if (reqSeq == activeRequestSeq) errorMsg = null
                }
                is ApiResult.Error -> {
                    if (reqSeq == activeRequestSeq && resolveCrossRate(fromCode, toCode) == null) {
                        errorMsg = res.message
                    }
                }
            }
            if (reqSeq == activeRequestSeq) loading = false
        }
    }

    LaunchedEffect(fromCode) {
        if (!ratesCache.containsKey(fromCode) && resolveCrossRate(fromCode, toCode) == null) {
            loadRates(fromCode)
        } else if (!ratesCache.containsKey(fromCode)) {
            // Silently refresh exact base table in background without flashing stale errors
            loadRates(fromCode)
        }
    }

    val allWorldCurrencies = remember(ratesResult) {
        val apiCodes = ratesResult?.rates?.keys ?: emptySet()
        val orderedCodes = (PopularCurrencyOrder + apiCodes.sorted()).distinct()
        orderedCodes.map { resolveCurrencyMeta(it) }
    }

    val quickFromCurrencies = remember(fromCode, allWorldCurrencies) {
        val baseSet = PopularCurrencyOrder.take(12).toMutableList()
        if (fromCode !in baseSet) baseSet.add(0, fromCode)
        baseSet.map { code -> allWorldCurrencies.firstOrNull { it.code == code } ?: resolveCurrencyMeta(code) }
    }

    val quickToCurrencies = remember(toCode, allWorldCurrencies) {
        val baseSet = PopularCurrencyOrder.take(12).toMutableList()
        if (toCode !in baseSet) baseSet.add(0, toCode)
        baseSet.map { code -> allWorldCurrencies.firstOrNull { it.code == code } ?: resolveCurrencyMeta(code) }
    }

    if (pickerMode != null) {
        val filteredCurrencies = remember(pickerQuery, allWorldCurrencies) {
            val q = pickerQuery.trim().lowercase(Locale.US)
            if (q.isEmpty()) allWorldCurrencies
            else allWorldCurrencies.filter {
                it.code.lowercase(Locale.US).contains(q) ||
                    it.name.lowercase(Locale.US).contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { pickerMode = null; pickerQuery = "" },
            title = {
                Text(
                    text = if (pickerMode == "from") "Select Base Currency (${allWorldCurrencies.size})" else "Select Target Currency (${allWorldCurrencies.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text("Search USD, INR, Dirham, Yen...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (pickerQuery.isNotEmpty()) {
                                IconButton(onClick = { pickerQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("currency_picker_search")
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredCurrencies, key = { it.code }) { item ->
                            val isSelected = if (pickerMode == "from") item.code == fromCode else item.code == toCode
                            val liveRate = resolveCrossRate(fromCode, item.code)?.first
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) softTint(CatTealFg, CatTealBg) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = if (isSelected) BorderStroke(1.dp, CatTealFg) else null,
                                onClick = {
                                    if (pickerMode == "from") fromCode = item.code else toCode = item.code
                                    copied = false
                                    pickerMode = null
                                    pickerQuery = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = softTint(CatTealFg, CatTealBg)
                                    ) {
                                        Text(
                                            text = item.code,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = CatTealFg,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Symbol: ${item.symbol}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (liveRate != null) {
                                        Text(
                                            text = formatSmartNumber(liveRate),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = CatTealFg
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerMode = null; pickerQuery = "" }) {
                    Text("Close")
                }
            }
        )
    }

    val parsedAmount = amountText.replace(",", "").toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val resolvedPair = if (fromCode == toCode) {
        1.0 to (ratesResult ?: ExchangeRatesResult(fromCode, "Live", emptyMap(), "Live"))
    } else {
        resolveCrossRate(fromCode, toCode)
    }
    val unitRate = resolvedPair?.first
    val rateMeta = resolvedPair?.second
    val converted = if (unitRate != null) parsedAmount * unitRate else null
    val toMeta = remember(toCode) { resolveCurrencyMeta(toCode) }
    val fromMeta = remember(fromCode) { resolveCurrencyMeta(fromCode) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "curr_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF095751), RoundedCornerShape(22.dp))
                    .padding(bottom = 3.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(CurrencyCardBrush)
                        .padding(18.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.18f)) {
                                Text(
                                    text = ratesResult?.let { "LIVE • ${it.rates.size} CURRENCIES" } ?: "LIVE EXCHANGE RATES",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(
                                onClick = { loadRates(fromCode, force = true) },
                                modifier = Modifier.testTag("currency_refresh_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh rates", tint = Color.White)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (loading && converted == null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Fetching live rates...", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else if (converted != null && unitRate != null) {
                            val prefix = if (toMeta.symbol == toCode) "" else "${toMeta.symbol} "
                            val displayConverted = formatCurrencyAmount(converted)
                            Text(
                                text = "$prefix$displayConverted $toCode",
                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("currency_result_text")
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "1 $fromCode = ${formatSmartNumber(unitRate)} $toCode • ${rateMeta?.lastUpdated ?: "Live"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.2f),
                                onClick = {
                                    val text = "$displayConverted $toCode"
                                    clipboard.setText(AnnotatedString(text))
                                    copied = true
                                },
                                modifier = Modifier.testTag("currency_copy_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (copied) Icons.Rounded.Check else AppIcons.ContentCopy,
                                        contentDescription = "Copy result",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (copied) "Copied" else "Copy Result",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = errorMsg ?: "Enter amount and choose currencies",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        if (errorMsg != null) {
            item(key = "curr_err") {
                RojCard(containerColor = softTint(CatRedFg, CatRedBg)) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = CatRedFg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        item(key = "curr_amount") {
            RojCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val clean = sanitizeDecimalInput(raw, maxLen = 14)
                            if (clean != null) {
                                amountText = clean
                                copied = false
                            }
                        },
                        label = { Text("Amount ($fromCode — ${fromMeta.name})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CatTealFg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("currency_amount_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("1", "10", "100", "500", "1000", "5000")) { preset ->
                            FilterChip(
                                selected = amountText == preset,
                                onClick = { amountText = preset; copied = false },
                                label = { Text(preset) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CatTealFg,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        item(key = "curr_selectors") {
            RojCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RojOutlinedPillButton(
                            text = "From: $fromCode",
                            accentColor = CatTealFg,
                            cornerRadius = 14.dp,
                            testTag = "currency_from_all_btn",
                            modifier = Modifier.weight(1f),
                            onClick = { pickerMode = "from" }
                        )
                        CircleIconButton(
                            icon = AppIcons.SwapHoriz,
                            contentDescription = "Swap currencies",
                            iconTint = CatTealFg,
                            testTag = "currency_swap_btn",
                            onClick = {
                                val oldFrom = fromCode
                                fromCode = toCode
                                toCode = oldFrom
                                copied = false
                            }
                        )
                        RojOutlinedPillButton(
                            text = "To: $toCode",
                            accentColor = CatTealFg,
                            cornerRadius = 14.dp,
                            testTag = "currency_to_all_btn",
                            modifier = Modifier.weight(1f),
                            onClick = { pickerMode = "to" }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Base Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "All ${allWorldCurrencies.size} >",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CatTealFg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { pickerMode = "from" }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickFromCurrencies, key = { "from_${it.code}" }) { c ->
                            FilterChip(
                                selected = fromCode == c.code,
                                onClick = { fromCode = c.code; copied = false },
                                label = { Text(if (c.symbol == c.code) c.code else "${c.code} (${c.symbol.trim()})") },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CatTealFg,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Target Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "All ${allWorldCurrencies.size} >",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = RojPurple,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { pickerMode = "to" }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickToCurrencies, key = { "to_${it.code}" }) { c ->
                            FilterChip(
                                selected = toCode == c.code,
                                onClick = { toCode = c.code; copied = false },
                                label = { Text(if (c.symbol == c.code) c.code else "${c.code} (${c.symbol.trim()})") },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RojPurple,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitConverterTab(navBottom: androidx.compose.ui.unit.Dp) {
    var category by remember { mutableStateOf(UnitCategory.LENGTH) }
    var fromIdx by remember { mutableIntStateOf(1) }
    var toIdx by remember { mutableIntStateOf(3) }
    var inputStr by remember { mutableStateOf("10") }

    val units = category.units
    val safeFrom = fromIdx.coerceIn(0, units.lastIndex)
    val safeTo = toIdx.coerceIn(0, units.lastIndex)
    val value = inputStr.toDoubleOrNull() ?: 0.0

    fun convertValue(v: Double, fromI: Int, toI: Int): Double {
        if (category == UnitCategory.TEMP) {
            val celsius = when (fromI) {
                0 -> v
                1 -> (v - 32.0) * 5.0 / 9.0
                else -> v - 273.15
            }
            return when (toI) {
                0 -> celsius
                1 -> (celsius * 9.0 / 5.0) + 32.0
                else -> celsius + 273.15
            }
        }
        val baseVal = v * units[fromI].second
        return baseVal / units[toI].second
    }

    val result = convertValue(value, safeFrom, safeTo)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "unit_cats") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(UnitCategory.entries, key = { it.name }) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = {
                            category = cat
                            fromIdx = 0
                            toIdx = if (cat.units.size > 1) 1 else 0
                        },
                        label = { Text(cat.label) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CatTealFg,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        item(key = "unit_input") {
            RojCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = inputStr,
                        onValueChange = { raw ->
                            val clean = sanitizeDecimalInput(raw, maxLen = 14, allowNegative = category == UnitCategory.TEMP)
                            if (clean != null) inputStr = clean
                        },
                        label = { Text("Value in ${units[safeFrom].first}") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unit_amount_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Result", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${formatSmartNumber(result)} ${units[safeTo].first}",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = CatTealFg
                            )
                        }
                        IconButton(
                            onClick = {
                                val old = safeFrom
                                fromIdx = safeTo
                                toIdx = old
                            },
                            modifier = Modifier.testTag("unit_swap_btn")
                        ) {
                            Icon(AppIcons.SwapHoriz, contentDescription = "Swap units", tint = CatTealFg)
                        }
                    }
                    Text("From", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(units.indices.toList()) { idx ->
                            FilterChip(
                                selected = safeFrom == idx,
                                onClick = { fromIdx = idx },
                                label = { Text(units[idx].first) },
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                    Text("To", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(units.indices.toList()) { idx ->
                            FilterChip(
                                selected = safeTo == idx,
                                onClick = { toIdx = idx },
                                label = { Text(units[idx].first) },
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                }
            }
        }

        item(key = "unit_all_header") {
            Text(
                text = "All ${category.label} Equivalents (Offline)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(units.indices.toList(), key = { "${category.name}_$it" }) { idx ->
            val convertedItem = convertValue(value, safeFrom, idx)
            RojCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { toIdx = idx }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(units[idx].first, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = formatSmartNumber(convertedItem),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (idx == safeTo) CatTealFg else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun AgeAndGstTab(navBottom: androidx.compose.ui.unit.Dp) {
    // Age state
    var birthYear by remember { mutableStateOf("2000") }
    var birthMonth by remember { mutableStateOf("1") }
    var birthDay by remember { mutableStateOf("1") }

    // GST / Discount state
    var priceStr by remember { mutableStateOf("1000") }
    var discountPct by remember { mutableIntStateOf(10) }
    var gstPct by remember { mutableIntStateOf(18) }

    val ageSummary = remember(birthYear, birthMonth, birthDay) {
        val y = birthYear.toIntOrNull()
        val m = birthMonth.toIntOrNull()
        val d = birthDay.toIntOrNull()
        if (y == null || m == null || d == null || y !in 1900..2100 || m !in 1..12 || d !in 1..31) {
            null
        } else {
            val today = Calendar.getInstance()
            val dob = Calendar.getInstance().apply {
                isLenient = false
                clear()
                set(Calendar.YEAR, y)
                set(Calendar.MONTH, m - 1)
                set(Calendar.DAY_OF_MONTH, d)
            }
            val validDate = runCatching { dob.timeInMillis }.isSuccess
            if (!validDate || dob.after(today)) null else {
                var years = today.get(Calendar.YEAR) - dob.get(Calendar.YEAR)
                var months = today.get(Calendar.MONTH) - dob.get(Calendar.MONTH)
                var days = today.get(Calendar.DAY_OF_MONTH) - dob.get(Calendar.DAY_OF_MONTH)
                if (days < 0) {
                    months -= 1
                    val prev = (today.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
                    days += prev.getActualMaximum(Calendar.DAY_OF_MONTH)
                }
                if (months < 0) {
                    years -= 1
                    months += 12
                }
                val totalDays = abs((today.timeInMillis - dob.timeInMillis) / 86_400_000L)
                Triple("$years yrs, $months mos, $days days", "$totalDays total days", "Offline verified")
            }
        }
    }

    val basePrice = priceStr.toDoubleOrNull() ?: 0.0
    val discountAmount = basePrice * (discountPct / 100.0)
    val discountedPrice = (basePrice - discountAmount).coerceAtLeast(0.0)
    val gstAmount = discountedPrice * (gstPct / 100.0)
    val finalTotal = discountedPrice + gstAmount

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "age_card") {
            RojCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Age Calculator (Offline)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = CatTealFg
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = birthDay,
                            onValueChange = { if (it.length <= 2) birthDay = it.filter(Char::isDigit) },
                            label = { Text("Day") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = birthMonth,
                            onValueChange = { if (it.length <= 2) birthMonth = it.filter(Char::isDigit) },
                            label = { Text("Month") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = birthYear,
                            onValueChange = { if (it.length <= 4) birthYear = it.filter(Char::isDigit) },
                            label = { Text("Year") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = softTint(CatTealFg, CatTealBg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = ageSummary?.first ?: "Enter a valid past birth date",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = CatTealFg
                            )
                            if (ageSummary != null) {
                                Text(
                                    text = "${ageSummary.second} lived so far",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "gst_card") {
            RojCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "GST & Discount Calculator (Offline)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = RojPurple
                    )
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { raw ->
                            val clean = sanitizeDecimalInput(raw, maxLen = 10)
                            if (clean != null) priceStr = clean
                        },
                        label = { Text("Original Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Discount %", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(0, 5, 10, 15, 20, 25, 50)) { pct ->
                            FilterChip(
                                selected = discountPct == pct,
                                onClick = { discountPct = pct },
                                label = { Text("$pct%") },
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                    Text("GST / Tax %", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(0, 5, 12, 18, 28)) { tax ->
                            FilterChip(
                                selected = gstPct == tax,
                                onClick = { gstPct = tax },
                                label = { Text("$tax%") },
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SummaryLine("Discount Saved ($discountPct%)", "-${String.format(Locale.US, "%,.2f", discountAmount)}")
                            SummaryLine("GST Added ($gstPct%)", "+${String.format(Locale.US, "%,.2f", gstAmount)}")
                            SummaryLine("Final Payable", String.format(Locale.US, "%,.2f", finalTotal), bold = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (bold) RojPurple else MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun sanitizeDecimalInput(raw: String, maxLen: Int, allowNegative: Boolean = false): String? {
    if (raw.length > maxLen) return null
    val filtered = buildString {
        var seenDot = false
        raw.forEachIndexed { idx, ch ->
            when {
                ch.isDigit() -> append(ch)
                ch == '.' && !seenDot -> {
                    seenDot = true
                    append(ch)
                }
                ch == '-' && allowNegative && idx == 0 -> append(ch)
            }
        }
    }
    return filtered
}

private fun formatCurrencyAmount(v: Double): String {
    if (!v.isFinite() || v == 0.0) return "0.00"
    val absVal = abs(v)
    return when {
        absVal >= 0.01 -> String.format(Locale.US, "%,.2f", v)
        absVal >= 0.0001 -> String.format(Locale.US, "%.4f", v)
        else -> String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }
}

private fun formatSmartNumber(v: Double): String {
    if (!v.isFinite() || v == 0.0) return "0"
    val absVal = abs(v)
    return when {
        absVal >= 1000.0 -> String.format(Locale.US, "%,.2f", v)
        absVal >= 1.0 -> String.format(Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
        else -> String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }
}
