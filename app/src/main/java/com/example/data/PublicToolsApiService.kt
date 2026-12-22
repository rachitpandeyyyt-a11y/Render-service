package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ExchangeRatesResult(
    val base: String,
    val lastUpdated: String,
    val rates: Map<String, Double>,
    val sourceName: String
)

data class DailyForecastItem(
    val dateIso: String,
    val dayLabel: String,
    val weatherCode: Int,
    val maxTempC: Double,
    val minTempC: Double
)

data class CityWeatherResult(
    val cityName: String,
    val region: String,
    val country: String,
    val tempC: Double,
    val feelsLikeC: Double,
    val humidity: Int,
    val windKmh: Double,
    val weatherCode: Int,
    val sunrise: String,
    val sunset: String,
    val usAqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val uvIndex: Double?,
    val forecast: List<DailyForecastItem>
)

data class WikiSummaryResult(
    val title: String,
    val subtitle: String,
    val extract: String,
    val articleUrl: String
)

data class TriviaQuestion(
    val category: String,
    val difficulty: String,
    val question: String,
    val correctAnswer: String,
    val options: List<String>,
    val isLive: Boolean = true
)

data class FactResult(
    val text: String,
    val isLive: Boolean
)

/**
 * 100% keyless public API client for online utilities:
 * - Currency: open.er-api.com + api.frankfurter.dev fallback
 * - Weather & AQI: Open-Meteo Geocoding + Forecast + Air Quality
 * - Wikipedia: MediaWiki OpenSearch & REST Summary
 * - Trivia & Facts: OpenTDB + UselessFacts (with offline fallback bank)
 */
class PublicToolsApiService {
    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 10, readSec = 14)
    }

    suspend fun fetchExchangeRates(baseCurrency: String): ApiResult<ExchangeRatesResult> = withContext(Dispatchers.IO) {
        val cleanBase = baseCurrency.trim().uppercase(Locale.US).ifBlank { "USD" }
        var hadNetworkError = false

        // 1. Primary: ExchangeRate-API Open Access (supports 160+ currencies including INR, AED, SAR)
        try {
            val req = Request.Builder()
                .url("https://open.er-api.com/v6/latest/$cleanBase")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    if (json.optString("result") == "success") {
                        val ratesObj = json.optJSONObject("rates")
                        if (ratesObj != null) {
                            val map = LinkedHashMap<String, Double>()
                            val keys = ratesObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val v = ratesObj.optDouble(k, Double.NaN)
                                if (!v.isNaN() && v > 0.0) map[k] = v
                            }
                            map[cleanBase] = 1.0
                            val updated = json.optString("time_last_update_utc", "")
                                .replace(" +0000", "")
                                .take(22)
                                .ifBlank { "Live" }
                            return@withContext ApiResult.Success(
                                ExchangeRatesResult(
                                    base = cleanBase,
                                    lastUpdated = updated,
                                    rates = map,
                                    sourceName = "Live Market Feed"
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: IOException) {
            hadNetworkError = true
        } catch (_: Exception) {
            // Try fallback
        }

        // 2. Fallback: Frankfurter ECB feed
        try {
            val req = Request.Builder()
                .url("https://api.frankfurter.dev/v1/latest?base=$cleanBase")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val ratesObj = json.optJSONObject("rates")
                    if (ratesObj != null) {
                        val map = LinkedHashMap<String, Double>()
                        val keys = ratesObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = ratesObj.optDouble(k, Double.NaN)
                            if (!v.isNaN() && v > 0.0) map[k] = v
                        }
                        map[cleanBase] = 1.0
                        val dateStr = json.optString("date", "Live")
                        return@withContext ApiResult.Success(
                            ExchangeRatesResult(
                                base = cleanBase,
                                lastUpdated = dateStr,
                                rates = map,
                                sourceName = "ECB Reference"
                            )
                        )
                    }
                }
            }
        } catch (_: IOException) {
            hadNetworkError = true
        } catch (_: Exception) {
            // Handled below
        }

        if (hadNetworkError) {
            ApiResult.Error("No internet connection. Unable to fetch live currency rates.")
        } else {
            ApiResult.Error("Could not load rates for $cleanBase right now. Please try again.")
        }
    }

    suspend fun fetchWeatherAndAqi(cityQuery: String): ApiResult<CityWeatherResult> = withContext(Dispatchers.IO) {
        val clean = cityQuery.trim()
        if (clean.length < 2) {
            return@withContext ApiResult.Error("Please enter a city name to search.")
        }
        try {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
            val geoReq = Request.Builder().url(geoUrl).header("Accept", "application/json").build()

            var lat = 0.0
            var lon = 0.0
            var cityName = clean
            var region = ""
            var country = ""

            client.newCall(geoReq).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext ApiResult.Error("Location search failed (HTTP ${res.code}).")
                }
                val json = JSONObject(res.body?.string().orEmpty())
                val results = json.optJSONArray("results")
                if (results == null || results.length() == 0) {
                    return@withContext ApiResult.Error("No city found matching \"$clean\".")
                }
                val first = results.getJSONObject(0)
                lat = first.getDouble("latitude")
                lon = first.getDouble("longitude")
                cityName = first.optString("name", clean)
                region = first.optString("admin1", "")
                country = first.optString("country", "")
            }

            coroutineScope {
                val weatherDeferred = async {
                    val wUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset" +
                        "&timezone=auto&forecast_days=5"
                    val req = Request.Builder().url(wUrl).header("Accept", "application/json").build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) null else JSONObject(res.body?.string().orEmpty())
                    }
                }
                val aqiDeferred = async {
                    val aUrl = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon" +
                        "&current=us_aqi,pm10,pm2_5,uv_index&timezone=auto"
                    val req = Request.Builder().url(aUrl).header("Accept", "application/json").build()
                    try {
                        client.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) null else JSONObject(res.body?.string().orEmpty())
                        }
                    } catch (_: Exception) {
                        null
                    }
                }

                val wJson = weatherDeferred.await()
                    ?: return@coroutineScope ApiResult.Error("Weather data is temporarily unavailable.")
                val aJson = aqiDeferred.await()

                val current = wJson.optJSONObject("current")
                    ?: return@coroutineScope ApiResult.Error("Incomplete weather response.")

                val tempC = current.optDouble("temperature_2m", 0.0)
                val feelsLikeC = current.optDouble("apparent_temperature", tempC)
                val humidity = current.optInt("relative_humidity_2m", 0)
                val windKmh = current.optDouble("wind_speed_10m", 0.0)
                val wCode = current.optInt("weather_code", 0)

                val daily = wJson.optJSONObject("daily")
                val datesArr = daily?.optJSONArray("time")
                val codesArr = daily?.optJSONArray("weather_code")
                val maxArr = daily?.optJSONArray("temperature_2m_max")
                val minArr = daily?.optJSONArray("temperature_2m_min")
                val sunriseArr = daily?.optJSONArray("sunrise")
                val sunsetArr = daily?.optJSONArray("sunset")

                val sunrise = extractClockTime(sunriseArr?.optString(0).orEmpty())
                val sunset = extractClockTime(sunsetArr?.optString(0).orEmpty())

                val forecast = mutableListOf<DailyForecastItem>()
                if (datesArr != null) {
                    for (i in 0 until datesArr.length()) {
                        val dateIso = datesArr.optString(i, "")
                        forecast.add(
                            DailyForecastItem(
                                dateIso = dateIso,
                                dayLabel = if (i == 0) "Today" else formatDayShort(dateIso),
                                weatherCode = codesArr?.optInt(i, 0) ?: 0,
                                maxTempC = maxArr?.optDouble(i, tempC) ?: tempC,
                                minTempC = minArr?.optDouble(i, tempC) ?: tempC
                            )
                        )
                    }
                }

                val aqiCurrent = aJson?.optJSONObject("current")
                val usAqi = aqiCurrent?.let { if (it.has("us_aqi") && !it.isNull("us_aqi")) it.optInt("us_aqi") else null }
                val pm25 = aqiCurrent?.let { if (it.has("pm2_5") && !it.isNull("pm2_5")) it.optDouble("pm2_5") else null }
                val pm10 = aqiCurrent?.let { if (it.has("pm10") && !it.isNull("pm10")) it.optDouble("pm10") else null }
                val uv = aqiCurrent?.let { if (it.has("uv_index") && !it.isNull("uv_index")) it.optDouble("uv_index") else null }

                ApiResult.Success(
                    CityWeatherResult(
                        cityName = cityName,
                        region = region,
                        country = country,
                        tempC = tempC,
                        feelsLikeC = feelsLikeC,
                        humidity = humidity,
                        windKmh = windKmh,
                        weatherCode = wCode,
                        sunrise = sunrise,
                        sunset = sunset,
                        usAqi = usAqi,
                        pm25 = pm25,
                        pm10 = pm10,
                        uvIndex = uv,
                        forecast = forecast
                    )
                )
            }
        } catch (_: IOException) {
            ApiResult.Error("No internet connection. Please check your network and try again.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Failed to load weather data.")
        }
    }

    suspend fun searchWikipedia(query: String): ApiResult<List<String>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext ApiResult.Success(emptyList())
        try {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=6&namespace=0&format=json"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "RojKitApp/1.0 (Android utility suite)")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext ApiResult.Error("Wikipedia search error (HTTP ${res.code}).")
                }
                val arr = JSONArray(res.body?.string().orEmpty())
                val titles = arr.optJSONArray(1) ?: return@withContext ApiResult.Success(emptyList())
                val list = mutableListOf<String>()
                for (i in 0 until titles.length()) {
                    titles.optString(i).trim().takeIf { it.isNotEmpty() }?.let(list::add)
                }
                ApiResult.Success(list)
            }
        } catch (_: IOException) {
            ApiResult.Error("No internet connection. Unable to reach Wikipedia.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Wikipedia search failed.")
        }
    }

    suspend fun fetchWikiSummary(title: String): ApiResult<WikiSummaryResult> = withContext(Dispatchers.IO) {
        val clean = title.trim()
        if (clean.isEmpty()) return@withContext ApiResult.Error("Enter a topic to read its summary.")
        try {
            val slug = URLEncoder.encode(clean.replace(" ", "_"), "UTF-8").replace("+", "%20")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "RojKitApp/1.0 (Android utility suite)")
                .build()
            client.newCall(req).execute().use { res ->
                if (res.code == 404) {
                    return@withContext ApiResult.Error("No Wikipedia article found for \"$clean\".")
                }
                if (!res.isSuccessful) {
                    return@withContext ApiResult.Error("Could not load article (HTTP ${res.code}).")
                }
                val json = JSONObject(res.body?.string().orEmpty())
                val displayTitle = json.optString("title", clean)
                val subtitle = json.optString("description", "").trim()
                val extract = json.optString("extract", "").trim()
                val pageUrl = json.optJSONObject("content_urls")
                    ?.optJSONObject("mobile")
                    ?.optString("page")
                    .orEmpty()
                    .ifBlank { "https://en.wikipedia.org/wiki/$slug" }

                if (extract.isBlank()) {
                    return@withContext ApiResult.Error("Summary is empty for \"$displayTitle\". Try a more specific title.")
                }
                ApiResult.Success(
                    WikiSummaryResult(
                        title = displayTitle,
                        subtitle = subtitle,
                        extract = extract,
                        articleUrl = pageUrl
                    )
                )
            }
        } catch (_: IOException) {
            ApiResult.Error("No internet connection. Please check your network and try again.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Failed to load Wikipedia summary.")
        }
    }

    suspend fun fetchTriviaQuestion(
        difficulty: String = "",
        categoryId: Int? = null
    ): ApiResult<TriviaQuestion> = withContext(Dispatchers.IO) {
        try {
            val diffParam = if (difficulty in listOf("easy", "medium", "hard")) "&difficulty=$difficulty" else ""
            val catParam = if (categoryId != null) "&category=$categoryId" else ""
            val url = "https://opentdb.com/api.php?amount=1&type=multiple&encode=url3986$diffParam$catParam"
            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val results = json.optJSONArray("results")
                    if (results != null && results.length() > 0) {
                        val item = results.getJSONObject(0)
                        val cat = URLDecoder.decode(item.optString("category", "General Knowledge"), "UTF-8")
                        val diff = URLDecoder.decode(item.optString("difficulty", "medium"), "UTF-8")
                            .replaceFirstChar { it.uppercase() }
                        val q = URLDecoder.decode(item.optString("question", ""), "UTF-8")
                        val correct = URLDecoder.decode(item.optString("correct_answer", ""), "UTF-8")
                        val wrongArr = item.optJSONArray("incorrect_answers")
                        val options = mutableListOf(correct)
                        if (wrongArr != null) {
                            for (i in 0 until wrongArr.length()) {
                                options.add(URLDecoder.decode(wrongArr.optString(i, ""), "UTF-8"))
                            }
                        }
                        if (q.isNotBlank() && correct.isNotBlank() && options.size >= 2) {
                            return@withContext ApiResult.Success(
                                TriviaQuestion(
                                    category = cat,
                                    difficulty = diff,
                                    question = q,
                                    correctAnswer = correct,
                                    options = options.shuffled(),
                                    isLive = true
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to offline trivia bank
        }
        val expectedCat = when (categoryId) {
            9 -> "General Knowledge"
            17 -> "Science & Nature"
            18 -> "Technology"
            21 -> "Sports"
            22 -> "Geography"
            23 -> "History"
            else -> null
        }
        val pool = offlineTriviaBank.filter { q ->
            (expectedCat == null || q.category == expectedCat) &&
                (difficulty.isBlank() || q.difficulty.equals(difficulty, ignoreCase = true))
        }.ifEmpty {
            offlineTriviaBank.filter { expectedCat == null || it.category == expectedCat }
        }.ifEmpty { offlineTriviaBank }
        val fallback = pool.random()
        ApiResult.Success(fallback.copy(options = fallback.options.shuffled()))
    }

    suspend fun fetchRandomFact(): FactResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://uselessfacts.jsph.pl/api/v2/facts/random?language=en")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val json = JSONObject(res.body?.string().orEmpty())
                    val text = json.optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        return@withContext FactResult(text = text, isLive = true)
                    }
                }
            }
        } catch (_: Exception) {
            // Use offline fun fact bank
        }
        FactResult(text = offlineFactsBank.random(), isLive = false)
    }

    private fun extractClockTime(iso: String): String {
        val idx = iso.indexOf('T')
        return if (idx >= 0 && iso.length >= idx + 6) iso.substring(idx + 1, idx + 6) else "--:--"
    }

    private fun formatDayShort(iso: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = parser.parse(iso) ?: return iso
            SimpleDateFormat("EEE", Locale.US).format(date)
        } catch (_: Exception) {
            iso
        }
    }

    private val offlineTriviaBank = listOf(
        TriviaQuestion("Science & Nature", "Easy", "Which planet in our solar system has the most confirmed moons?", "Saturn", listOf("Saturn", "Jupiter", "Uranus", "Neptune"), false),
        TriviaQuestion("Science & Nature", "Easy", "What gas do plants primarily absorb from the atmosphere for photosynthesis?", "Carbon Dioxide", listOf("Carbon Dioxide", "Oxygen", "Nitrogen", "Hydrogen"), false),
        TriviaQuestion("Science & Nature", "Medium", "What is the hardest naturally occurring mineral on Earth?", "Diamond", listOf("Diamond", "Quartz", "Topaz", "Corundum"), false),
        TriviaQuestion("Science & Nature", "Medium", "Which blood type is known as the universal red-cell donor?", "O Negative", listOf("O Negative", "AB Positive", "A Positive", "B Negative"), false),
        TriviaQuestion("Science & Nature", "Hard", "What subatomic particle carries no electric charge inside an atomic nucleus?", "Neutron", listOf("Neutron", "Proton", "Electron", "Positron"), false),
        TriviaQuestion("Science & Nature", "Easy", "At what temperature in Celsius does pure water boil at standard sea-level pressure?", "100°C", listOf("100°C", "90°C", "110°C", "212°C"), false),
        TriviaQuestion("Science & Nature", "Medium", "Which organ in the human body produces insulin?", "Pancreas", listOf("Pancreas", "Liver", "Kidney", "Spleen"), false),

        TriviaQuestion("Technology", "Easy", "What does HTTP stand for on the World Wide Web?", "HyperText Transfer Protocol", listOf("HyperText Transfer Protocol", "High Transmission Text Process", "Hybrid Terminal Transport Path", "Host Transfer Tracking Protocol"), false),
        TriviaQuestion("Technology", "Easy", "How many bits make up one byte?", "8", listOf("8", "4", "16", "32"), false),
        TriviaQuestion("Technology", "Medium", "Which programming language was created by James Gosling in 1995?", "Java", listOf("Java", "Python", "Kotlin", "Ruby"), false),
        TriviaQuestion("Technology", "Medium", "What does 'GPU' stand for in computing hardware?", "Graphics Processing Unit", listOf("Graphics Processing Unit", "General Power Utility", "Grid Packet Unit", "Global Processing Unit"), false),
        TriviaQuestion("Technology", "Hard", "Who is widely credited as the world's first computer programmer?", "Ada Lovelace", listOf("Ada Lovelace", "Grace Hopper", "Alan Turing", "Charles Babbage"), false),
        TriviaQuestion("Technology", "Easy", "What company originally created the Android mobile operating system before Google acquired it?", "Android Inc.", listOf("Android Inc.", "Symbian Ltd.", "Sun Microsystems", "Palm Inc."), false),
        TriviaQuestion("Technology", "Medium", "Which protocol secures standard web traffic with encryption (HTTPS)?", "TLS / SSL", listOf("TLS / SSL", "FTP", "SMTP", "DHCP"), false),

        TriviaQuestion("Geography", "Medium", "Which river flows through the most countries in the world?", "Danube", listOf("Danube", "Nile", "Amazon", "Mekong"), false),
        TriviaQuestion("Geography", "Easy", "Which is the smallest independent country in the world by area?", "Vatican City", listOf("Vatican City", "Monaco", "San Marino", "Malta"), false),
        TriviaQuestion("Geography", "Easy", "Which desert is the largest hot desert on Earth?", "Sahara", listOf("Sahara", "Gobi", "Kalahari", "Thar"), false),
        TriviaQuestion("Geography", "Medium", "What is the capital city of Australia?", "Canberra", listOf("Canberra", "Sydney", "Melbourne", "Brisbane"), false),
        TriviaQuestion("Geography", "Hard", "Which mountain range separates Europe from Asia along Russia?", "Ural Mountains", listOf("Ural Mountains", "Alps", "Caucasus", "Carpathians"), false),
        TriviaQuestion("Geography", "Easy", "Which ocean is the deepest and largest on Earth?", "Pacific Ocean", listOf("Pacific Ocean", "Atlantic Ocean", "Indian Ocean", "Arctic Ocean"), false),
        TriviaQuestion("Geography", "Medium", "In which country would you find the ancient city of Petra carved into rose cliffs?", "Jordan", listOf("Jordan", "Egypt", "Morocco", "Oman"), false),

        TriviaQuestion("History", "Easy", "In which year did Apollo 11 first land humans on the Moon?", "1969", listOf("1969", "1965", "1971", "1973"), false),
        TriviaQuestion("History", "Medium", "Which ancient civilization built the citadel of Machu Picchu?", "Inca", listOf("Inca", "Maya", "Aztec", "Olmec"), false),
        TriviaQuestion("History", "Easy", "Who was the first Prime Minister of independent India?", "Jawaharlal Nehru", listOf("Jawaharlal Nehru", "Sardar Patel", "Mahatma Gandhi", "Rajendra Prasad"), false),
        TriviaQuestion("History", "Hard", "Which Greek mathematician shouted 'Eureka!' after discovering buoyancy?", "Archimedes", listOf("Archimedes", "Euclid", "Pythagoras", "Aristotle"), false),
        TriviaQuestion("History", "Medium", "The Rosetta Stone helped scholars decipher which ancient writing system?", "Egyptian Hieroglyphs", listOf("Egyptian Hieroglyphs", "Cuneiform", "Linear B", "Sanskrit"), false),
        TriviaQuestion("History", "Easy", "Which ship famously sank on its maiden voyage in April 1912?", "RMS Titanic", listOf("RMS Titanic", "RMS Lusitania", "HMS Endeavour", "SS Great Britain"), false),

        TriviaQuestion("Sports", "Easy", "How many players are on the field per team in a standard cricket match?", "11", listOf("11", "9", "10", "12"), false),
        TriviaQuestion("Sports", "Medium", "In tennis, what is a score of zero called?", "Love", listOf("Love", "Null", "Deuce", "Ace"), false),
        TriviaQuestion("Sports", "Easy", "How many interlocking rings appear on the Olympic Games flag?", "5", listOf("5", "4", "6", "7"), false),
        TriviaQuestion("Sports", "Medium", "Which country won the inaugural ICC Men's T20 World Cup in 2007?", "India", listOf("India", "Pakistan", "Australia", "England"), false),
        TriviaQuestion("Sports", "Hard", "What is the standard length of an Olympic swimming pool?", "50 meters", listOf("50 meters", "25 meters", "40 meters", "100 meters"), false),
        TriviaQuestion("Sports", "Easy", "Which chess piece can only move diagonally?", "Bishop", listOf("Bishop", "Rook", "Knight", "Queen"), false),

        TriviaQuestion("General Knowledge", "Medium", "Which chemical element has the symbol 'Au' on the periodic table?", "Gold", listOf("Gold", "Silver", "Argon", "Aluminum"), false),
        TriviaQuestion("General Knowledge", "Easy", "How many colors appear in a classic visible rainbow?", "7", listOf("7", "5", "6", "8"), false),
        TriviaQuestion("General Knowledge", "Easy", "Which musical instrument traditionally has 88 black and white keys?", "Piano", listOf("Piano", "Harpsichord", "Accordion", "Organ"), false),
        TriviaQuestion("General Knowledge", "Medium", "What is the currency of Japan?", "Yen", listOf("Yen", "Won", "Yuan", "Baht"), false),
        TriviaQuestion("General Knowledge", "Hard", "Which artist painted 'The Starry Night' in 1889?", "Vincent van Gogh", listOf("Vincent van Gogh", "Claude Monet", "Pablo Picasso", "Salvador Dali"), false),
        TriviaQuestion("General Knowledge", "Easy", "Which mammal is capable of true sustained flight?", "Bat", listOf("Bat", "Flying Squirrel", "Sugar Glider", "Colugo"), false),
        TriviaQuestion("General Knowledge", "Medium", "Which language has the largest number of native speakers in the world?", "Mandarin Chinese", listOf("Mandarin Chinese", "English", "Spanish", "Hindi"), false)
    )

    private val offlineFactsBank = listOf(
        "Honey never spoils under proper storage; archaeologists have found edible honey in 3,000-year-old Egyptian tombs.",
        "A single day on Venus lasts longer than its entire orbital year around the Sun.",
        "Octopuses have three hearts, nine brain centers, and blue copper-based blood.",
        "Bananas are botanically classified as berries, while strawberries and raspberries are not.",
        "The Eiffel Tower can grow up to 15 cm taller during hot summer days due to thermal expansion of its iron.",
        "There are more possible unique games of chess than estimated atoms in the observable universe.",
        "Wombat droppings are naturally cube-shaped, preventing them from rolling off rocks and logs.",
        "Sea otters hold hands while sleeping on ocean waves so they do not drift apart.",
        "Sharks existed in Earth's oceans before trees appeared on land—over 400 million years ago.",
        "A cloud might look weightless, yet an average fluffy cumulus cloud weighs around 500 metric tons.",
        "The human nose can distinguish over one trillion different scent combinations.",
        "Oxford University is older than the Aztec Empire, having started teaching around 1096.",
        "Hot water can sometimes freeze faster than cold water under certain conditions—a phenomenon called the Mpemba effect.",
        "Dolphins give each other unique signature whistles that function much like personal names.",
        "Butterflies taste food using chemoreceptors located on their feet.",
        "Light from the Sun takes approximately 8 minutes and 20 seconds to reach Earth.",
        "Japan has more than 6,800 islands, though most of its population lives on the four largest.",
        "Bamboo is the fastest-growing woody plant on Earth—some species grow nearly 90 cm in a single day.",
        "Koala fingerprints are so similar to human fingerprints that they can confuse forensic microscopes.",
        "Cleopatra lived closer in time to the Moon landing than to the construction of the Great Pyramid of Giza.",
        "Sound travels more than four times faster in water than in dry air.",
        "A group of flamingos is officially called a flamboyance.",
        "Venus spins clockwise—opposite to almost every other planet in our solar system.",
        "Your heart pumps roughly 7,500 liters of blood through your circulatory system every single day.",
        "Rainbows are actually full circles; from the ground, the horizon simply blocks the lower half.",
        "Crows can recognize individual human faces and remember friendly or unfriendly people for years.",
        "Antarctica holds about 60% of the planet's fresh water, locked inside its massive ice sheets.",
        "Honeybees communicate the direction and distance to flowers using a 'waggle dance'.",
        "An ostrich's eye is physically bigger than its brain.",
        "Mercury has no atmosphere to trap heat, so temperatures swing from 430°C by day to -180°C at night.",
        "The shortest war in recorded history lasted under 45 minutes between Britain and Zanzibar in 1896.",
        "Pineapple contains bromelain, an enzyme that gently breaks down proteins—which is why fresh pineapple tingles on your tongue.",
        "Earth's rotation is gradually slowing by about 1.7 milliseconds every century due to lunar tides.",
        "A blue whale's tongue alone can weigh as much as an adult Asian elephant.",
        "The dot above a lowercase 'i' or 'j' is officially called a tittle.",
        "Saturn's density is lower than liquid water—if a giant ocean existed, Saturn could float in it.",
        "Sea stars (starfish) have no brain and no blood; they circulate filtered seawater through a vascular system.",
        "The Sahara Desert was lush green grassland with lakes and rivers just 6,000 to 10,000 years ago.",
        "Mosquitoes are attracted to carbon dioxide, body heat, and certain skin bacteria scents.",
        "Avocados are single-seeded berries rich in healthy monounsaturated fats.",
        "A bolt of lightning is roughly five times hotter than the visible surface of the Sun.",
        "Polar bear fur is actually transparent and hollow, scattering light to appear snow-white.",
        "In Switzerland, it is illegal to own just one guinea pig because they are highly social animals.",
        "The International Space Station orbits Earth roughly 16 times every 24 hours, giving astronauts 16 sunrises daily.",
        "Apples float in water because roughly 25% of their volume consists of tiny air pockets."
    )
}
