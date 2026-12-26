package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.model.SubToolItem
import com.example.model.ToolCatalog
import com.example.model.ToolCategoryId
import com.example.ui.components.CircleIconButton
import com.example.ui.components.IconBadge3D
import com.example.ui.components.RojCard
import com.example.ui.theme.CatSkyBg
import com.example.ui.theme.CatSkyFg
import com.example.ui.theme.RojGold
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPremiumBlue
import com.example.ui.theme.RojPremiumViolet
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleLight
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import java.util.Calendar
import com.example.ui.theme.AppIcons

private val HeroBannerBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF4B39D6), Color(0xFF6453E6), Color(0xFF7B6CF2))
)
private val PremiumBannerBrush = Brush.horizontalGradient(listOf(RojPremiumBlue, RojPremiumViolet))
private val RojPurpleIndigoBrush = Brush.linearGradient(listOf(RojPurple, RojIndigo))
private val ImgGenBadgeBrush = Brush.linearGradient(listOf(Color(0xFF7B4BFF), Color(0xFFFF5C8A)))

private val ShapePill = RoundedCornerShape(50)
private val ShapeLogo = RoundedCornerShape(13.dp)
private val ShapeCard16 = RoundedCornerShape(16.dp)
private val ShapeCard18 = RoundedCornerShape(18.dp)
private val ShapeCard20 = RoundedCornerShape(20.dp)
private val ShapeHero24 = RoundedCornerShape(24.dp)
private val CategoryRows: List<List<ToolCategoryId>> = ToolCategoryId.entries.chunked(3)

@Immutable
private data class QuickToolPick(
    val id: String,
    val label: String,
    val badge: String,
    val icon: ImageVector,
    val fg: Color,
    val bg: Color,
    val category: ToolCategoryId,
    val tabIndex: Int
)

private val QuickToolPicks = listOf(
    QuickToolPick("qp_api", "API Tester", "NEW", AppIcons.Api, com.example.ui.theme.CatIndigoFg, com.example.ui.theme.CatIndigoBg, ToolCategoryId.DEV_TOOLS, 0),
    QuickToolPick("qp_json_xml", "JSON / XML", "NEW", AppIcons.Code, com.example.ui.theme.CatIndigoFg, com.example.ui.theme.CatIndigoBg, ToolCategoryId.DEV_TOOLS, 1),
    QuickToolPick("qp_video_comp", "Video Shrink", "NEW", AppIcons.Movie, com.example.ui.theme.CatTealFg, com.example.ui.theme.CatTealBg, ToolCategoryId.VIDEO_APK, 0),
    QuickToolPick("qp_apk_ext", "APK Extract", "NEW", AppIcons.AndroidApk, com.example.ui.theme.CatTealFg, com.example.ui.theme.CatTealBg, ToolCategoryId.VIDEO_APK, 1),
    QuickToolPick("qp_vault", "File Vault", "AES-256", AppIcons.FolderLock, com.example.ui.theme.CatShieldFg, com.example.ui.theme.CatShieldBg, ToolCategoryId.SECURITY, 4),
    QuickToolPick("qp_passport", "Passport Photo", "NEW", AppIcons.Badge, com.example.ui.theme.CatPinkFg, com.example.ui.theme.CatPinkBg, ToolCategoryId.PHOTO_STUDIO, 0),
    QuickToolPick("qp_insta_grid", "Insta Grid", "NEW", AppIcons.GridOn, com.example.ui.theme.CatPinkFg, com.example.ui.theme.CatPinkBg, ToolCategoryId.PHOTO_STUDIO, 1),
    QuickToolPick("qp_web2apk", "Web2APK", "STUDIO", AppIcons.Public, com.example.ui.theme.CatIndigoFg, com.example.ui.theme.CatIndigoBg, ToolCategoryId.WEB2APK, 0),
    QuickToolPick("qp_vpn", "RojKit VPN", "LIVE", AppIcons.VpnLock, com.example.ui.theme.CatShieldFg, com.example.ui.theme.CatShieldBg, ToolCategoryId.VPN, 0),
    QuickToolPick("qp_ocr", "OCR Scan", "OFFLINE", AppIcons.DocumentScanner, com.example.ui.theme.CatIndigoFg, com.example.ui.theme.CatIndigoBg, ToolCategoryId.SCAN_SIGN, 0),
    QuickToolPick("qp_bill_pdf", "Bill/ID PDF", "OFFLINE", AppIcons.Receipt, com.example.ui.theme.CatIndigoFg, com.example.ui.theme.CatIndigoBg, ToolCategoryId.SCAN_SIGN, 1),
    QuickToolPick("qp_sign", "Sign Pad", "OFFLINE", AppIcons.Draw, com.example.ui.theme.CatIndigoFg, com.example.ui.theme.CatIndigoBg, ToolCategoryId.SCAN_SIGN, 2),
    QuickToolPick("qp_color_pick", "Color Picker", "OFFLINE", AppIcons.Colorize, com.example.ui.theme.CatGreenFg, com.example.ui.theme.CatGreenBg, ToolCategoryId.IMAGE, 5),
    QuickToolPick("qp_watermark", "Watermark", "OFFLINE", AppIcons.BrandingWatermark, com.example.ui.theme.CatGreenFg, com.example.ui.theme.CatGreenBg, ToolCategoryId.IMAGE, 6),
    QuickToolPick("qp_calcs", "12+ Calcs", "OFFLINE", AppIcons.Calculate, com.example.ui.theme.CatBlueFg, com.example.ui.theme.CatBlueBg, ToolCategoryId.CALCULATOR, 2),
    QuickToolPick("qp_fonts", "Stylish Fonts", "OFFLINE", AppIcons.TextFields, com.example.ui.theme.CatPurpleFg, com.example.ui.theme.CatPurpleBg, ToolCategoryId.CREATOR, 0),
    QuickToolPick("qp_emi", "EMI Calc", "OFFLINE", AppIcons.AccountBalance, com.example.ui.theme.CatTealFg, com.example.ui.theme.CatTealBg, ToolCategoryId.FINANCE, 0),
    QuickToolPick("qp_level", "Bubble Level", "OFFLINE", AppIcons.Straighten, com.example.ui.theme.CatOrangeFg, com.example.ui.theme.CatOrangeBg, ToolCategoryId.POCKET, 0),
    QuickToolPick("qp_currency", "Currency", "LIVE", AppIcons.CurrencyDollar, com.example.ui.theme.CatTealFg, com.example.ui.theme.CatTealBg, ToolCategoryId.CONVERTER, 0),
    QuickToolPick("qp_weather", "Weather", "LIVE", AppIcons.LightMode, com.example.ui.theme.CatCyanFg, com.example.ui.theme.CatCyanBg, ToolCategoryId.WEATHER, 0),
    QuickToolPick("qp_wiki", "Wikipedia", "LIVE", AppIcons.MenuBook, com.example.ui.theme.CatAmberFg, com.example.ui.theme.CatAmberBg, ToolCategoryId.EXPLORE, 0),
    QuickToolPick("qp_trivia", "Trivia Quiz", "LIVE", AppIcons.Lightbulb, com.example.ui.theme.CatAmberFg, com.example.ui.theme.CatAmberBg, ToolCategoryId.EXPLORE, 1),
    QuickToolPick("qp_dice", "Decision Kit", "OFFLINE", AppIcons.Casino, com.example.ui.theme.CatAmberFg, com.example.ui.theme.CatAmberBg, ToolCategoryId.EXPLORE, 2)
)

private fun greetingForCurrentHour(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good Morning"
        in 12..16 -> "Good Afternoon"
        else -> "Good Evening"
    }
}

@Composable
fun HomeScreen(
    searchQuery: String,
    hasUnreadNotifications: Boolean,
    dailyChatLimit: Int = 25,
    announcementBanner: String = "",
    onSearchChange: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenChat: () -> Unit,
    onViewAllTools: () -> Unit,
    onOpenCategory: (ToolCategoryId, Int) -> Unit
) {
    val greeting = remember { greetingForCurrentHour() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val aiSearchMatches = remember(searchQuery, dailyChatLimit) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else buildList {
            if ("rojkit chat".contains(q) || "ai chat".contains(q) || "assistant".contains(q) || "chatbot".contains(q) || q == "ai") {
                add(Triple("ai_chat", "RojKit Chat", "Smart AI assistant • $dailyChatLimit / day"))
            }
        }
    }
    val searchResults = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else ToolCatalog.allSubTools.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.category.title.lowercase().contains(q)
        }.take(8)
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_lazy_column"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 104.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "home_header", contentType = "header") {
            HomeHeaderBar(
                hasUnreadNotifications = hasUnreadNotifications,
                onOpenNotifications = onOpenNotifications,
                onOpenSettings = onOpenSettings
            )
        }

        item(key = "home_hero", contentType = "hero") {
            HomeHeroCard(greeting = greeting)
        }

        if (announcementBanner.isNotBlank()) {
            item(key = "home_announcement", contentType = "announcement") {
                Box(modifier = Modifier.animateItem()) {
                    HomeAnnouncementCard(
                        announcementText = announcementBanner,
                        onClick = onOpenNotifications
                    )
                }
            }
        }

        item(key = "home_search", contentType = "search_bar") {
            HomeSearchBar(
                searchQuery = searchQuery,
                onSearchChange = onSearchChange,
                onSubmitSearch = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    val firstAi = aiSearchMatches.firstOrNull()?.first
                    if (firstAi == "ai_chat") onOpenChat()
                    else searchResults.firstOrNull()?.let { onOpenCategory(it.category, it.tabIndex) }
                }
            )
        }

        if (searchQuery.isNotBlank()) {
            val totalMatches = aiSearchMatches.size + searchResults.size
            item(key = "search_header", contentType = "search_header") {
                Text(
                    text = if (totalMatches == 0) "No matching tools found" else "Matches ($totalMatches)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(
                items = aiSearchMatches,
                key = { "search_ai_${it.first}" },
                contentType = { "search_ai_result" }
            ) { (id, title, subtitle) ->
                RojCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_result_$id"),
                    cornerRadius = 18.dp,
                    onClick = onOpenChat
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconBadge3D(
                            icon = AppIcons.AutoAwesome,
                            fgColor = RojPurple,
                            bgColor = RojPurpleSoft,
                            size = 46.dp,
                            cornerRadius = 14.dp,
                            iconSize = 22.dp,
                            contentDescription = title,
                            useSolidGradient = true
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open",
                            tint = RojPurple,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            items(
                items = searchResults,
                key = { "search_${it.id}" },
                contentType = { "search_result" }
            ) { tool ->
                SubToolRowCard(
                    tool = tool,
                    isFavorite = false,
                    showStar = false,
                    onClick = { onOpenCategory(tool.category, tool.tabIndex) },
                    onToggleFav = {}
                )
            }
        }

        item(key = "ai_studio_header", contentType = "section_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.AutoAwesome,
                    contentDescription = null,
                    tint = RojPurple,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "AI Studio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = ShapePill,
                    color = softTint(RojPurple, RojPurpleSoft)
                ) {
                    Text(
                        text = "DAILY QUOTA",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = RojPurple,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }

        item(key = "home_ai_studio_row", contentType = "ai_studio") {
            HomeAiChatCard(
                dailyChatLimit = dailyChatLimit,
                onOpenChat = onOpenChat
            )
        }

        item(key = "quick_live_header", contentType = "section_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.Explore,
                    contentDescription = null,
                    tint = RojPurple,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Quick Utilities",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = ShapePill,
                    color = softTint(CatSkyFg, CatSkyBg)
                ) {
                    Text(
                        text = "LIVE & OFFLINE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = CatSkyFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }

        item(key = "home_quick_live_row", contentType = "quick_picks") {
            HomeQuickPicksRow(onOpenCategory = onOpenCategory)
        }

        item(key = "all_tools_header", contentType = "section_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.GridView,
                    contentDescription = null,
                    tint = RojPurple,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.all_tools),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(ShapePill)
                        .clickable(onClick = onViewAllTools)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("view_all_tools_link"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.view_all),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = RojPurple
                    )
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = RojPurple,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        items(
            items = CategoryRows,
            key = { row -> row.joinToString("_") { it.name } },
            contentType = { row -> if (row.size == 1) "category_featured_row" else "category_row" }
        ) { rowCats ->
            if (rowCats.size == 1) {
                val category = rowCats[0]
                val openCat = remember(category, onOpenCategory) { { onOpenCategory(category, 0) } }
                ToolCategoryFeaturedCard(
                    category = category,
                    onClick = openCat
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowCats.forEach { category ->
                        val openCat = remember(category, onOpenCategory) { { onOpenCategory(category, 0) } }
                        ToolCategoryGridCard(
                            category = category,
                            modifier = Modifier.weight(1f),
                            onClick = openCat
                        )
                    }
                }
            }
        }

        item(key = "home_premium_banner", contentType = "premium_banner") {
            HomeProFooterCard(onOpenPremium = onOpenPremium)
        }
    }
}

@Composable
private fun HomeHeaderBar(
    hasUnreadNotifications: Boolean,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ic_rojkit_logo),
            contentDescription = "RojKit Logo",
            modifier = Modifier
                .size(42.dp)
                .clip(ShapeLogo)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ShapeLogo),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "RojKit",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = ".",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp),
                    color = RojPurple
                )
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = ShapePill,
                    color = softTint(RojPurple, RojPurpleSoft)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = RojPurple,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.app_tagline).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        CircleIconButton(
            icon = Icons.Rounded.Notifications,
            contentDescription = "Notifications",
            onClick = onOpenNotifications,
            showBadgeDot = hasUnreadNotifications,
            testTag = "notifications_button"
        )
        Spacer(Modifier.width(8.dp))
        CircleIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = "Settings",
            onClick = onOpenSettings,
            testTag = "settings_button"
        )
    }
}

@Composable
private fun HomeAnnouncementCard(
    announcementText: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_announcement_banner"),
        shape = ShapeCard16,
        color = softTint(RojPurple, RojPurpleSoft),
        border = BorderStroke(1.dp, RojPurple.copy(alpha = 0.28f)),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Notifications,
                contentDescription = "Announcement",
                tint = RojPurple,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = announcementText,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HomeHeroCard(greeting: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF3323A6), ShapeHero24)
            .padding(bottom = 3.5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ShapeHero24)
                .background(HeroBannerBrush)
                .drawWithCache {
                    val r1 = size.height * 0.68f
                    val c1 = Offset(size.width * 0.88f, size.height * 0.12f)
                    val color1 = Color.White.copy(alpha = 0.08f)
                    val r2 = size.height * 0.45f
                    val c2 = Offset(size.width * 0.15f, size.height * 0.96f)
                    val color2 = Color.White.copy(alpha = 0.06f)
                    onDrawBehind {
                        drawCircle(color = color1, radius = r1, center = c1)
                        drawCircle(color = color2, radius = r2, center = c2)
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = ShapePill,
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "${ToolCategoryId.entries.size} SUITES • ONLINE & OFFLINE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                letterSpacing = 0.9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${ToolCatalog.allSubTools.size + 2}+ fast utilities, custom keyboard & AI studio.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Image(
                    painter = painterResource(R.drawable.img_hero_rocket),
                    contentDescription = "Workspace illustration",
                    modifier = Modifier
                        .size(92.dp)
                        .clip(ShapeCard18)
                        .border(1.5.dp, Color.White.copy(alpha = 0.28f), ShapeCard18),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun HomeQuickPicksRow(
    onOpenCategory: (ToolCategoryId, Int) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(
            items = QuickToolPicks,
            key = { it.id },
            contentType = { "quick_pick" }
        ) { pick ->
            val onPickClick = remember(pick, onOpenCategory) { { onOpenCategory(pick.category, pick.tabIndex) } }
            RojCard(
                modifier = Modifier
                    .width(126.dp)
                    .testTag("quick_pick_${pick.id}"),
                cornerRadius = 18.dp,
                onClick = onPickClick
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconBadge3D(
                            icon = pick.icon,
                            fgColor = pick.fg,
                            bgColor = pick.bg,
                            size = 38.dp,
                            cornerRadius = 12.dp,
                            iconSize = 19.dp,
                            contentDescription = pick.label
                        )
                        Surface(
                            shape = ShapePill,
                            color = softTint(pick.fg, pick.bg)
                        ) {
                            Text(
                                text = pick.badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = pick.fg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = pick.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSearchBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSubmitSearch: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = ShapePill,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_tools_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(RojPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = RojPurple,
                onClick = onSubmitSearch
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeAiChatCard(
    dailyChatLimit: Int,
    onOpenChat: () -> Unit
) {
    RojCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_ai_chat_card"),
        cornerRadius = 22.dp,
        onClick = onOpenChat
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge3D(
                icon = AppIcons.AutoAwesome,
                fgColor = RojPurple,
                bgColor = RojPurpleSoft,
                size = 50.dp,
                cornerRadius = 16.dp,
                iconSize = 24.dp,
                contentDescription = "RojKit Chat",
                useSolidGradient = true
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "RojKit Chat",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = ShapePill,
                        color = softTint(RojPurple, RojPurpleSoft)
                    ) {
                        Text(
                            text = "$dailyChatLimit / day",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = RojPurple,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Smart AI assistant with Markdown, code & emojis",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open chat",
                tint = RojPurple,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun HomeProFooterCard(onOpenPremium: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF282078), ShapeCard20)
            .padding(bottom = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ShapeCard20)
                .background(PremiumBannerBrush)
                .clickable(onClick = onOpenPremium)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("premium_banner_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(ShapeCard16)
                        .background(Color.White.copy(alpha = 0.2f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), ShapeCard16),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.WorkspacePremium,
                        contentDescription = "Premium",
                        tint = RojGold,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.premium_tools),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.premium_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = ShapePill,
                    color = Color.White,
                    onClick = onOpenPremium,
                    modifier = Modifier.testTag("premium_explore_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.explore),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = RojIndigo
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = RojIndigo,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolCategoryGridCard(
    category: ToolCategoryId,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    RojCard(
        modifier = modifier.testTag("grid_tool_${category.name.lowercase()}"),
        cornerRadius = 18.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconBadge3D(
                icon = category.icon,
                fgColor = category.fgColor,
                bgColor = category.bgColor,
                size = 50.dp,
                cornerRadius = 16.dp,
                iconSize = 25.dp,
                contentDescription = category.title
            )
            Spacer(Modifier.height(9.dp))
            Text(
                text = category.title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = category.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolCategoryFeaturedCard(
    category: ToolCategoryId,
    onClick: () -> Unit
) {
    RojCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("grid_tool_${category.name.lowercase()}"),
        cornerRadius = 20.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge3D(
                icon = category.icon,
                fgColor = category.fgColor,
                bgColor = category.bgColor,
                size = 48.dp,
                cornerRadius = 15.dp,
                iconSize = 24.dp,
                contentDescription = category.title
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = ShapePill,
                        color = softTint(category.fgColor, category.bgColor)
                    ) {
                        Text(
                            text = if (category.isOnline) "LIVE" else "READY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = category.fgColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (category == ToolCategoryId.VPN) {
                        "${category.subtitle} • Multi-country protection"
                    } else {
                        category.subtitle
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open ${category.title}",
                tint = category.fgColor,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
fun CategoriesScreen(
    favoriteIds: List<String>,
    onToggleFavorite: (String) -> Unit,
    onOpenCategory: (ToolCategoryId, Int) -> Unit,
    onOpenChat: () -> Unit = {}
) {
    var selectedCategory by remember { mutableStateOf<ToolCategoryId?>(null) }

    val displayedCategories = remember(selectedCategory) {
        selectedCategory?.let { listOf(it) } ?: ToolCategoryId.entries
    }
    val favoriteSet = remember(favoriteIds) { favoriteIds.toHashSet() }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("categories_lazy_column"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 104.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "cat_header", contentType = "cat_header") {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp)
            ) {
                Text(
                    text = "Categories",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${ToolCatalog.allSubTools.size + 1} utilities across AI Chat & ${ToolCategoryId.entries.size} suites",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "cat_chips", contentType = "cat_chips") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "chip_all", contentType = "cat_chip") {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") },
                        shape = ShapePill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RojPurple,
                            selectedLabelColor = Color.White
                        )
                    )
                }
                items(ToolCategoryId.entries, key = { it.name }, contentType = { "cat_chip" }) { cat ->
                    val onSelectCat = remember(cat) { { selectedCategory = cat } }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = onSelectCat,
                        label = { Text(cat.title) },
                        shape = ShapePill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cat.fgColor,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        if (selectedCategory == null) {
            item(key = "cat_ai_studio", contentType = "cat_ai_studio") {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        IconBadge3D(
                            icon = AppIcons.AutoAwesome,
                            fgColor = RojPurple,
                            bgColor = RojPurpleSoft,
                            size = 38.dp,
                            cornerRadius = 12.dp,
                            iconSize = 19.dp,
                            useSolidGradient = true
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "AI Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "1 tool",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RojCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cat_ai_chat_card"),
                        cornerRadius = 18.dp,
                        onClick = onOpenChat
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconBadge3D(
                                icon = AppIcons.AutoAwesome,
                                fgColor = RojPurple,
                                bgColor = RojPurpleSoft,
                                size = 44.dp,
                                cornerRadius = 14.dp,
                                iconSize = 21.dp,
                                contentDescription = "RojKit Chat",
                                useSolidGradient = true
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "RojKit Chat",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Smart AI assistant with Markdown & emojis",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Open",
                                tint = RojPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        displayedCategories.forEach { cat ->
            val tools = ToolCatalog.byCategory(cat)
            item(key = "cat_hdr_${cat.route}", contentType = "cat_section_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 6.dp)
                ) {
                    IconBadge3D(
                        icon = cat.icon,
                        fgColor = cat.fgColor,
                        bgColor = cat.bgColor,
                        size = 38.dp,
                        cornerRadius = 12.dp,
                        iconSize = 19.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = cat.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${tools.size} tools",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(
                items = tools,
                key = { "cat_tool_${it.id}" },
                contentType = { "subtool_row" }
            ) { tool ->
                Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                    val onToolClick = remember(tool, onOpenCategory) { { onOpenCategory(tool.category, tool.tabIndex) } }
                    val onToolFav = remember(tool.id, onToggleFavorite) { { onToggleFavorite(tool.id) } }
                    SubToolRowCard(
                        tool = tool,
                        isFavorite = tool.id in favoriteSet || tool.category.route in favoriteSet,
                        showStar = true,
                        onClick = onToolClick,
                        onToggleFav = onToolFav
                    )
                }
            }
        }
    }
}

@Composable
fun SubToolRowCard(
    tool: SubToolItem,
    isFavorite: Boolean,
    showStar: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit
) {
    RojCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge3D(
                icon = tool.icon,
                fgColor = tool.category.fgColor,
                bgColor = tool.category.bgColor,
                size = 46.dp,
                cornerRadius = 14.dp,
                iconSize = 22.dp,
                contentDescription = tool.title
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (tool.isPremium) {
                        Spacer(Modifier.width(6.dp))
                        Surface(shape = RoundedCornerShape(50), color = RojGold.copy(alpha = 0.2f)) {
                            Text(
                                "PRO",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = RojGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (tool.requiresOnline) {
                        Spacer(Modifier.width(6.dp))
                        Surface(shape = RoundedCornerShape(50), color = softTint(CatSkyFg, CatSkyBg)) {
                            Text(
                                "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CatSkyFg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showStar) {
                IconButton(onClick = onToggleFav) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else AppIcons.StarOutline,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                        tint = if (isFavorite) RojGold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Open",
                    tint = RojPurple,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
