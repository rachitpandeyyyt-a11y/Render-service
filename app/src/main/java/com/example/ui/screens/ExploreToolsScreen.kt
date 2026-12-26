package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ApiResult
import com.example.data.FactResult
import com.example.data.TriviaQuestion
import com.example.data.WikiSummaryResult
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.IconBadge3D
import com.example.ui.components.RojCard
import com.example.ui.components.RojOutlinedPillButton
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatAmberBg
import com.example.ui.theme.CatAmberFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.softTint
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val WikiTopics = listOf("Artificial Intelligence", "Solar System", "Taj Mahal", "Quantum Computing")

private val TriviaCategories: List<Pair<Int?, String>> = listOf(
    null to "All Topics",
    9 to "General",
    17 to "Science",
    18 to "Tech",
    22 to "Geography",
    23 to "History",
    21 to "Sports"
)

@Composable
fun ExploreToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSearchWiki: suspend (String) -> ApiResult<List<String>>,
    onFetchWikiSummary: suspend (String) -> ApiResult<WikiSummaryResult>,
    onFetchTrivia: suspend (String, Int?) -> ApiResult<TriviaQuestion>,
    onFetchFact: suspend () -> FactResult
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabs = remember { listOf("Wiki", "Trivia & Facts", "Decision Kit") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Explore & Fun",
            subtitle = "Wikipedia, Trivia Quiz & 3D Decision Kit",
            accentColor = CatAmberFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatAmberFg
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    modifier = Modifier.testTag("explore_tab_$idx"),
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
            0 -> WikiSearchTab(navBottom, onSearchWiki, onFetchWikiSummary)
            1 -> TriviaAndFactsTab(navBottom, onFetchTrivia, onFetchFact)
            else -> DecisionKitTab(navBottom)
        }
    }
}

@Composable
private fun WikiSearchTab(
    navBottom: androidx.compose.ui.unit.Dp,
    onSearchWiki: suspend (String) -> ApiResult<List<String>>,
    onFetchWikiSummary: suspend (String) -> ApiResult<WikiSummaryResult>
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var summary by remember { mutableStateOf<WikiSummaryResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun openArticle(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        keyboard?.hide()
        scope.launch {
            loading = true
            errorMsg = null
            copied = false
            when (val sug = onSearchWiki(clean)) {
                is ApiResult.Success -> suggestions = sug.data
                is ApiResult.Error -> Unit
            }
            when (val res = onFetchWikiSummary(clean)) {
                is ApiResult.Success -> summary = res.data
                is ApiResult.Error -> errorMsg = res.message
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (summary == null) openArticle("Solar System")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "wiki_search") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search Wikipedia topics") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { openArticle(query) }),
                    trailingIcon = {
                        IconButton(
                            onClick = { openArticle(query) },
                            modifier = Modifier.testTag("wiki_search_btn")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search Wikipedia", tint = CatAmberFg)
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CatAmberFg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wiki_search_input")
                )
                val chipsToShow = if (suggestions.isNotEmpty()) suggestions else WikiTopics
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chipsToShow, key = { it }) { topic ->
                        FilterChip(
                            selected = summary?.title.equals(topic, ignoreCase = true),
                            onClick = { query = topic; openArticle(topic) },
                            label = { Text(topic) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CatAmberFg,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }
        }

        if (loading) {
            item(key = "wiki_loading") {
                RojCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = CatAmberFg, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Loading article summary...")
                    }
                }
            }
        }

        if (errorMsg != null) {
            item(key = "wiki_err") {
                RojCard(containerColor = softTint(CatRedFg, CatRedBg)) {
                    Text(errorMsg.orEmpty(), color = CatRedFg, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val item = summary
        if (item != null) {
            item(key = "wiki_result") {
                RojCard {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge3D(
                                icon = AppIcons.MenuBook,
                                fgColor = CatAmberFg,
                                bgColor = CatAmberBg,
                                size = 36.dp,
                                cornerRadius = 11.dp,
                                iconSize = 18.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Surface(shape = RoundedCornerShape(50), color = softTint(CatAmberFg, CatAmberBg)) {
                                Text(
                                    text = "WIKIPEDIA SUMMARY",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = CatAmberFg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.testTag("wiki_title_text")
                        )
                        if (item.subtitle.isNotBlank()) {
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = CatAmberFg
                            )
                        }
                        Text(
                            text = item.extract,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RojOutlinedPillButton(
                                text = if (copied) "Copied" else "Copy",
                                leadingIcon = if (copied) Icons.Rounded.Check else AppIcons.ContentCopy,
                                accentColor = CatAmberFg,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    clipboard.setText(AnnotatedString("${item.title}\n\n${item.extract}\n\n${item.articleUrl}"))
                                    copied = true
                                }
                            )
                            RojOutlinedPillButton(
                                text = "Share",
                                leadingIcon = Icons.Rounded.Share,
                                accentColor = CatAmberFg,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    FileShareHelper.shareText(context, "${item.title}\n\n${item.extract}\n\nRead more: ${item.articleUrl}")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TriviaAndFactsTab(
    navBottom: androidx.compose.ui.unit.Dp,
    onFetchTrivia: suspend (String, Int?) -> ApiResult<TriviaQuestion>,
    onFetchFact: suspend () -> FactResult
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var difficulty by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var question by remember { mutableStateOf<TriviaQuestion?>(null) }
    var selectedOption by remember { mutableStateOf<String?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var totalAnswered by remember { mutableIntStateOf(0) }
    var loadingQuiz by remember { mutableStateOf(false) }

    var fact by remember { mutableStateOf<FactResult?>(null) }
    var factCount by remember { mutableIntStateOf(0) }
    var loadingFact by remember { mutableStateOf(false) }

    fun loadNextQuestion(diff: String = difficulty, cat: Int? = categoryId) {
        scope.launch {
            loadingQuiz = true
            selectedOption = null
            when (val res = onFetchTrivia(diff, cat)) {
                is ApiResult.Success -> question = res.data
                is ApiResult.Error -> Unit
            }
            loadingQuiz = false
        }
    }

    fun loadNextFact() {
        scope.launch {
            loadingFact = true
            fact = onFetchFact()
            factCount += 1
            loadingFact = false
        }
    }

    LaunchedEffect(Unit) {
        if (question == null) loadNextQuestion()
        if (fact == null) loadNextFact()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "quiz_categories") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TriviaCategories, key = { it.second }) { (id, label) ->
                    FilterChip(
                        selected = categoryId == id,
                        onClick = {
                            categoryId = id
                            loadNextQuestion(difficulty, id)
                        },
                        label = { Text(label) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CatAmberFg,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        item(key = "quiz_header") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    items(listOf("" to "Any", "easy" to "Easy", "medium" to "Medium", "hard" to "Hard")) { (k, label) ->
                        FilterChip(
                            selected = difficulty == k,
                            onClick = {
                                difficulty = k
                                loadNextQuestion(k, categoryId)
                            },
                            label = { Text(label) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Surface(shape = RoundedCornerShape(50), color = softTint(CatAmberFg, CatAmberBg)) {
                    Text(
                        text = "$score/$totalAnswered • ${streak}x",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = CatAmberFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        item(key = "quiz_card") {
            RojCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val q = question
                    if (loadingQuiz && q == null) {
                        CircularProgressIndicator(color = CatAmberFg, modifier = Modifier.size(24.dp))
                    } else if (q != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${q.category} • ${q.difficulty}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = CatAmberFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (q.isLive) softTint(CatGreenFg, CatGreenBg) else softTint(CatAmberFg, CatAmberBg)
                            ) {
                                Text(
                                    text = if (q.isLive) "LIVE" else "OFFLINE BANK",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (q.isLive) CatGreenFg else CatAmberFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(q.question, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

                        q.options.forEach { opt ->
                            val answered = selectedOption != null
                            val isCorrect = opt == q.correctAnswer
                            val isPicked = opt == selectedOption
                            val bg = when {
                                !answered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                isCorrect -> softTint(CatGreenFg, CatGreenBg)
                                isPicked -> softTint(CatRedFg, CatRedBg)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                            }
                            val borderColor = when {
                                answered && isCorrect -> CatGreenFg
                                answered && isPicked -> CatRedFg
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = bg,
                                border = BorderStroke(1.dp, borderColor),
                                onClick = {
                                    if (selectedOption == null) {
                                        selectedOption = opt
                                        totalAnswered += 1
                                        if (opt == q.correctAnswer) {
                                            score += 1
                                            streak += 1
                                        } else {
                                            streak = 0
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                        }

                        GradientPillButton(
                            text = if (loadingQuiz) "Loading..." else "Next Question",
                            onClick = { loadNextQuestion() },
                            enabled = !loadingQuiz,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "trivia_next_btn"
                        )
                    }
                }
            }
        }

        item(key = "fact_card") {
            RojCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge3D(
                                icon = AppIcons.Lightbulb,
                                fgColor = CatAmberFg,
                                bgColor = CatAmberBg,
                                size = 38.dp,
                                cornerRadius = 12.dp,
                                iconSize = 20.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Did You Know?", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    text = if (fact?.isLive == true) "Live discovery • #$factCount" else "Curated fact • #$factCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CatAmberFg
                                )
                            }
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    fact?.text?.let { FileShareHelper.shareText(context, "Did you know? $it") }
                                },
                                enabled = fact != null
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share fact", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { loadNextFact() }, enabled = !loadingFact) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "New fact", tint = CatAmberFg)
                            }
                        }
                    }
                    Text(
                        text = fact?.text ?: "Tap refresh for an interesting random fact.",
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DecisionKitTab(navBottom: androidx.compose.ui.unit.Dp) {
    var coinFace by remember { mutableStateOf("Heads") }
    var coinFlips by remember { mutableIntStateOf(0) }

    var dieOne by remember { mutableIntStateOf(4) }
    var dieTwo by remember { mutableIntStateOf(6) }
    var twoDice by remember { mutableStateOf(true) }
    var diceRollCount by remember { mutableIntStateOf(0) }

    var choiceInput by remember { mutableStateOf("") }
    var choices by remember { mutableStateOf(listOf("Pizza", "Biryani", "Tacos", "Pasta")) }
    var pickedChoice by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 32.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "coin_card") {
            RojCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RealisticCoin3D(face = coinFace, flipTick = coinFlips)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Coin: $coinFace",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Total flips: $coinFlips (Offline)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GradientPillButton(
                        text = "Flip",
                        onClick = {
                            coinFace = if (Random.nextBoolean()) "Heads" else "Tails"
                            coinFlips += 1
                        },
                        testTag = "coin_flip_btn"
                    )
                }
            }
        }

        item(key = "dice_card") {
            RojCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("3D Dice Roller (Offline)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        FilterChip(selected = twoDice, onClick = { twoDice = !twoDice }, label = { Text(if (twoDice) "2 Dice" else "1 Die") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        RealisticDice3D(value = dieOne, rollTick = diceRollCount, seedSign = 1f)
                        if (twoDice) RealisticDice3D(value = dieTwo, rollTick = diceRollCount, seedSign = -1f)
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("TOTAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${if (twoDice) dieOne + dieTwo else dieOne}",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = CatAmberFg
                            )
                        }
                    }
                    GradientPillButton(
                        text = "Roll Dice",
                        leadingIcon = AppIcons.Casino,
                        onClick = {
                            dieOne = Random.nextInt(1, 7)
                            dieTwo = Random.nextInt(1, 7)
                            diceRollCount += 1
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "dice_roll_btn"
                    )
                }
            }
        }

        item(key = "picker_card") {
            RojCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Random Choice Picker", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = choiceInput,
                            onValueChange = { choiceInput = it },
                            label = { Text("Add option") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val clean = choiceInput.trim()
                                if (clean.isNotEmpty() && clean !in choices) {
                                    choices = choices + clean
                                    choiceInput = ""
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add option", tint = CatAmberFg)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(choices, key = { it }) { item ->
                            FilterChip(
                                selected = pickedChoice == item,
                                onClick = { if (choices.size > 2) choices = choices - item },
                                label = { Text(item) },
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                    if (pickedChoice != null) {
                        Text(
                            text = "Winner: $pickedChoice",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = CatAmberFg
                        )
                    }
                    GradientPillButton(
                        text = "Pick Randomly",
                        onClick = { if (choices.isNotEmpty()) pickedChoice = choices.random() },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "random_pick_btn"
                    )
                }
            }
        }
    }
}

@Composable
private fun RealisticCoin3D(face: String, flipTick: Int) {
    val flipAngle by animateFloatAsState(
        targetValue = flipTick * 720f,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        label = "coinFlip"
    )
    val isHeads = face == "Heads"
    val goldFaceBrush = remember(isHeads) {
        if (isHeads) {
            Brush.linearGradient(
                colors = listOf(Color(0xFFFFF5B8), Color(0xFFF6C644), Color(0xFFD98B14), Color(0xFF9F5E06))
            )
        } else {
            Brush.linearGradient(
                colors = listOf(Color(0xFFF3F6FA), Color(0xFFD7E0EA), Color(0xFF9FB0C4), Color(0xFF6B7C90))
            )
        }
    }
    val rimEdgeColor = if (isHeads) Color(0xFF8C5103) else Color(0xFF556373)
    val innerBorderColor = if (isHeads) Color(0xFFB36D08) else Color(0xFF69788A)
    val letterColor = if (isHeads) Color(0xFF7A4400) else Color(0xFF3A4654)

    Box(
        modifier = Modifier
            .size(82.dp)
            .graphicsLayer {
                rotationY = flipAngle
                cameraDistance = 14f * density
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val radius = (minOf(w, h) / 2f) - 4f

            // Ground shadow
            drawOval(
                color = Color.Black.copy(alpha = 0.16f),
                topLeft = Offset(cx - radius * 0.72f, cy + radius * 0.78f),
                size = Size(radius * 1.44f, radius * 0.28f)
            )
            // 3D metallic edge thickness
            drawCircle(
                color = rimEdgeColor,
                radius = radius,
                center = Offset(cx, cy + 3.5.dp.toPx())
            )
            // Main coin disc gradient
            drawCircle(
                brush = goldFaceBrush,
                radius = radius,
                center = Offset(cx, cy)
            )
            // Milled reeded edge notches around coin perimeter
            val notchCount = 36
            val outerR = radius * 0.96f
            val innerNotchR = radius * 0.89f
            for (i in 0 until notchCount) {
                val angleRad = (i * (2.0 * PI / notchCount)).toFloat()
                val sx = cx + cos(angleRad) * innerNotchR
                val sy = cy + sin(angleRad) * innerNotchR
                val ex = cx + cos(angleRad) * outerR
                val ey = cy + sin(angleRad) * outerR
                drawLine(
                    color = rimEdgeColor.copy(alpha = 0.35f),
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = 1.2.dp.toPx()
                )
            }
            // Inner embossed ring
            drawCircle(
                color = innerBorderColor.copy(alpha = 0.5f),
                radius = radius * 0.82f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Glossy top-left metallic sheen
            drawCircle(
                color = Color.White.copy(alpha = 0.36f),
                radius = radius * 0.38f,
                center = Offset(cx - radius * 0.26f, cy - radius * 0.28f)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (isHeads) "H" else "T",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.offset(y = 1.dp)
                )
                Text(
                    text = if (isHeads) "H" else "T",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = letterColor
                )
            }
            Text(
                text = if (isHeads) "HEADS" else "TAILS",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                color = letterColor.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun RealisticDice3D(value: Int, rollTick: Int, seedSign: Float) {
    val spinDeg by animateFloatAsState(
        targetValue = rollTick * (360f * seedSign),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "diceRoll"
    )
    val ivoryBrush = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F2EA), Color(0xFFE4DDD0))
        )
    }

    Canvas(
        modifier = Modifier
            .size(72.dp)
            .graphicsLayer {
                rotationZ = spinDeg
            }
    ) {
        val pad = 4.dp.toPx()
        val bevel = 5.dp.toPx()
        val faceSize = size.minDimension - pad * 2f - bevel
        val corner = CornerRadius(14.dp.toPx(), 14.dp.toPx())

        // Ground shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.14f),
            topLeft = Offset(pad + 2.dp.toPx(), pad + bevel + 2.dp.toPx()),
            size = Size(faceSize, faceSize),
            cornerRadius = corner
        )
        // 3D bottom & right extruded cube depth
        drawRoundRect(
            color = Color(0xFFBDB5A6),
            topLeft = Offset(pad + 1.5.dp.toPx(), pad + bevel),
            size = Size(faceSize, faceSize),
            cornerRadius = corner
        )
        // Ivory front die face
        drawRoundRect(
            brush = ivoryBrush,
            topLeft = Offset(pad, pad),
            size = Size(faceSize, faceSize),
            cornerRadius = corner
        )
        // Crisp specular face border
        drawRoundRect(
            color = Color(0xFFD5CEC0),
            topLeft = Offset(pad, pad),
            size = Size(faceSize, faceSize),
            cornerRadius = corner,
            style = Stroke(width = 1.2.dp.toPx())
        )

        val pipPositions: List<Pair<Float, Float>> = when (value) {
            1 -> listOf(0.5f to 0.5f)
            2 -> listOf(0.27f to 0.27f, 0.73f to 0.73f)
            3 -> listOf(0.26f to 0.26f, 0.5f to 0.5f, 0.74f to 0.74f)
            4 -> listOf(0.27f to 0.27f, 0.73f to 0.27f, 0.27f to 0.73f, 0.73f to 0.73f)
            5 -> listOf(0.26f to 0.26f, 0.74f to 0.26f, 0.5f to 0.5f, 0.26f to 0.74f, 0.74f to 0.74f)
            else -> listOf(0.28f to 0.23f, 0.72f to 0.23f, 0.28f to 0.5f, 0.72f to 0.5f, 0.28f to 0.77f, 0.72f to 0.77f)
        }
        val pipRadius = if (value == 1) faceSize * 0.125f else faceSize * 0.092f
        val pipColor = if (value == 1) Color(0xFFD32F2F) else Color(0xFF1E2430)

        pipPositions.forEach { (nx, ny) ->
            val px = pad + faceSize * nx
            val py = pad + faceSize * ny
            // Recessed pit highlight beneath pip
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = pipRadius,
                center = Offset(px, py + 1.dp.toPx())
            )
            // Dark enamel pip
            drawCircle(
                color = pipColor,
                radius = pipRadius,
                center = Offset(px, py)
            )
            // Subtle inner gloss dot
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = pipRadius * 0.26f,
                center = Offset(px - pipRadius * 0.25f, py - pipRadius * 0.25f)
            )
        }
    }
}
