package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ApiResult
import com.example.data.CityWeatherResult
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatCyanBg
import com.example.ui.theme.CatCyanFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.softTint
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val QuickCities = listOf("New Delhi", "Mumbai", "London", "New York", "Tokyo", "Dubai")
private val WeatherHeroBrush = Brush.linearGradient(listOf(Color(0xFF0284C7), Color(0xFF0369A1)))

private fun wmoDescription(code: Int): String = when (code) {
    0 -> "Clear Sky"
    1, 2 -> "Partly Cloudy"
    3 -> "Overcast"
    45, 48 -> "Foggy"
    51, 53, 55 -> "Light Drizzle"
    61, 63, 65 -> "Rain"
    71, 73, 75 -> "Snow"
    80, 81, 82 -> "Rain Showers"
    95, 96, 99 -> "Thunderstorm"
    else -> "Fair Weather"
}

private fun aqiCategory(aqi: Int?): Triple<String, Color, Color> = when {
    aqi == null -> Triple("Unavailable", CatCyanFg, CatCyanBg)
    aqi <= 50 -> Triple("Good", CatGreenFg, CatGreenBg)
    aqi <= 100 -> Triple("Moderate", CatOrangeFg, CatOrangeBg)
    aqi <= 150 -> Triple("Sensitive Groups", CatOrangeFg, CatOrangeBg)
    else -> Triple("Unhealthy", CatRedFg, CatRedBg)
}

@Composable
fun WeatherToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onFetchWeather: suspend (String) -> ApiResult<CityWeatherResult>
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var cityInput by remember { mutableStateOf("New Delhi") }
    var loading by remember { mutableStateOf(false) }
    var weatherData by remember { mutableStateOf<CityWeatherResult?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    fun loadCity(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        keyboard?.hide()
        scope.launch {
            loading = true
            errorMsg = null
            when (val res = onFetchWeather(clean)) {
                is ApiResult.Success -> weatherData = res.data
                is ApiResult.Error -> errorMsg = res.message
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (weatherData == null) loadCity("New Delhi")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Weather & Sky",
            subtitle = "Live Open-Meteo forecast & AQI",
            accentColor = CatCyanFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatCyanFg
        ) {
            listOf("City Weather", "Air Quality & Sun").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("weather_tab_$idx"),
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

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "weather_search") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        label = { Text("Search city worldwide") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { loadCity(cityInput) }),
                        trailingIcon = {
                            IconButton(
                                onClick = { loadCity(cityInput) },
                                modifier = Modifier.testTag("weather_search_btn")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search city", tint = CatCyanFg)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CatCyanFg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weather_city_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QuickCities, key = { it }) { city ->
                            FilterChip(
                                selected = weatherData?.cityName.equals(city, ignoreCase = true),
                                onClick = { cityInput = city; loadCity(city) },
                                label = { Text(city) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CatCyanFg,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }

            if (loading && weatherData == null) {
                item(key = "weather_loading") {
                    RojCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = CatCyanFg, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Loading live forecast...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            if (errorMsg != null) {
                item(key = "weather_error") {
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

            val data = weatherData
            if (data != null) {
                if (selectedTab == 0) {
                    item(key = "weather_hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF025480), RoundedCornerShape(22.dp))
                                .padding(bottom = 3.5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(WeatherHeroBrush)
                                    .padding(18.dp)
                            ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = data.cityName,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = listOf(data.region, data.country).filter { it.isNotBlank() }.joinToString(", "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                    IconButton(onClick = { loadCity(data.cityName) }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh weather", tint = Color.White)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = "${data.tempC.roundToInt()}°C",
                                        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.testTag("weather_temp_text")
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = wmoDescription(data.weatherCode),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Feels like ${data.feelsLikeC.roundToInt()}°C",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    WeatherMiniStat("Humidity", "${data.humidity}%")
                                    WeatherMiniStat("Wind", "${data.windKmh.roundToInt()} km/h")
                                    WeatherMiniStat("Sunrise", data.sunrise)
                                    WeatherMiniStat("Sunset", data.sunset)
                                }
                            }
                            }
                        }
                    }

                    item(key = "forecast_header") {
                        Text(
                            text = "5-Day Forecast",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    items(data.forecast, key = { it.dateIso }) { day ->
                        RojCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = day.dayLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.width(64.dp)
                                )
                                Text(
                                    text = wmoDescription(day.weatherCode),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${day.minTempC.roundToInt()}° / ${day.maxTempC.roundToInt()}°C",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = CatCyanFg
                                )
                            }
                        }
                    }
                } else {
                    val (label, fg, bg) = aqiCategory(data.usAqi)
                    item(key = "aqi_main") {
                        RojCard {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${data.cityName} Air Quality",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Surface(shape = RoundedCornerShape(50), color = softTint(fg, bg)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = fg,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = data.usAqi?.let { "US AQI: $it" } ?: "US AQI: --",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = fg
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AqiMetricTile(
                                        label = "PM 2.5",
                                        value = data.pm25?.let { String.format(Locale.US, "%.1f µg/m³", it) } ?: "--",
                                        modifier = Modifier.weight(1f)
                                    )
                                    AqiMetricTile(
                                        label = "PM 10",
                                        value = data.pm10?.let { String.format(Locale.US, "%.1f µg/m³", it) } ?: "--",
                                        modifier = Modifier.weight(1f)
                                    )
                                    AqiMetricTile(
                                        label = "UV Index",
                                        value = data.uvIndex?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "sun_times") {
                        RojCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(AppIcons.LightMode, contentDescription = null, tint = CatOrangeFg, modifier = Modifier.size(24.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text("Sunrise", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(data.sunrise, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(AppIcons.Air, contentDescription = null, tint = CatCyanFg, modifier = Modifier.size(24.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text("Sunset", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(data.sunset, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherMiniStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Color.White.copy(alpha = 0.78f))
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
    }
}

@Composable
private fun AqiMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(3.dp))
            Text(value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
