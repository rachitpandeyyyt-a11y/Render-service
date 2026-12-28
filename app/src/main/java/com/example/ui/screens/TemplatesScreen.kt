package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TemplateSummary
import com.example.data.UserAppQuotaStatus
import com.example.ui.components.BuildxCard
import com.example.ui.components.BuildxIconActionButton
import com.example.ui.components.CircleIconButton
import com.example.ui.components.GradientPillButton
import com.example.ui.components.IconBadge3D
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.BuildxCyan
import com.example.ui.theme.BuildxEmerald
import com.example.ui.theme.BuildxGold
import com.example.ui.theme.BuildxIndigo
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.softTint
import java.util.Locale

private val TemplatesSpotlightBrush = Brush.linearGradient(
    listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), Color(0xFF4338CA))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplatesScreen(
    templates: List<TemplateSummary>,
    templatesLoading: Boolean,
    appQuotaStatus: UserAppQuotaStatus,
    onRefresh: () -> Unit,
    onPreviewTemplate: (TemplateSummary) -> Unit,
    onUseTemplateWithAi: (TemplateSummary) -> Unit,
    onBuildCustomApp: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val filteredTemplates = remember(templates, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase(Locale.US)
        templates.filter { tpl ->
            val nameLow = tpl.name.lowercase(Locale.US)
            val descLow = tpl.description.lowercase(Locale.US)
            val slugLow = tpl.slug.lowercase(Locale.US)
            val catMatch = when (selectedCategory) {
                "Camera & Mic" -> tpl.permissions.any {
                    it.contains("CAMERA") || it.contains("RECORD_AUDIO") || it.contains("LOCATION")
                } || listOf("camera", "speech", "voice", "audio", "mic", "qr", "scan", "gps")
                    .any { kw -> slugLow.contains(kw) || nameLow.contains(kw) }
                "Calculators" -> listOf("calc", "converter", "bmi", "loan", "tip", "currency", "gpa", "age", "discount", "percentage", "math")
                    .any { kw -> slugLow.contains(kw) || nameLow.contains(kw) }
                "Games" -> listOf("game", "snake", "chess", "tic", "tetris", "sudoku", "2048", "flappy", "pong", "quiz", "memory", "dino", "breakout", "minesweeper", "whack", "simon", "puzzle")
                    .any { kw -> slugLow.contains(kw) || nameLow.contains(kw) || descLow.contains(kw) }
                "Finance & Notes" -> listOf("expense", "budget", "finance", "invoice", "note", "todo", "habit", "journal", "diary", "checklist", "planner")
                    .any { kw -> slugLow.contains(kw) || nameLow.contains(kw) || descLow.contains(kw) }
                "Tools" -> listOf("timer", "clock", "paint", "draw", "qr", "password", "markdown", "json", "regex", "color", "editor", "clipboard", "calendar", "compass", "stopwatch")
                    .any { kw -> slugLow.contains(kw) || nameLow.contains(kw) }
                else -> true
            }
            if (!catMatch) return@filter false
            if (q.isEmpty()) return@filter true
            nameLow.contains(q) ||
                slugLow.contains(q) ||
                descLow.contains(q) ||
                tpl.keywords.any { it.lowercase(Locale.US).contains(q) } ||
                tpl.permissions.any { it.lowercase(Locale.US).contains(q) }
        }
    }

    val templatePairs = remember(filteredTemplates) {
        filteredTemplates.chunked(2)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        val useTwoColumns = maxWidth >= 600.dp
        val contentMaxWidth = if (useTwoColumns) 960.dp else 720.dp

        LazyColumn(
            modifier = Modifier
                .widthIn(max = contentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Templates",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Instant preview, customize & export signed Android APK",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = softTint(BuildxBlue, BuildxBlueSoft)
                        ) {
                            Text(
                                text = "${templates.size} Apps",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = BuildxBlue,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        CircleIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh app templates",
                            onClick = onRefresh,
                            testTag = "templates_tab_refresh"
                        )
                    }
                }
            }

            // Spotlight Banner
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, BuildxCyan.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TemplatesSpotlightBrush)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        IconBadge3D(
                            icon = AppIcons.Category,
                            fgColor = BuildxCyan,
                            bgColor = CatBlueBg,
                            size = 48.dp,
                            useSolidGradient = true
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "${templates.size}+ Ready App Blueprints",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = "${appQuotaStatus.appsBuiltCount}/${appQuotaStatus.maxAppsPerUser} project slots active • Preview before building or customize via AI",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }

            // Search & Category Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search ${templates.size} templates (camera, speech, calc...)") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear template search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BuildxBlue,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_search_input")
                    )

                    val categories = listOf("All", "Camera & Mic", "Calculators", "Games", "Finance & Notes", "Tools")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val selected = selectedCategory == cat
                            val labelText = if (cat == "All") "All (${templates.size})" else cat
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) BuildxBlue else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) BuildxBlue else MaterialTheme.colorScheme.outlineVariant
                                ),
                                onClick = { selectedCategory = cat },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (templatesLoading && templates.isEmpty()) {
                item {
                    BuildxCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Syncing app templates...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else if (templates.isEmpty()) {
                item {
                    BuildxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No App Templates Synced Yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Describe any Android app in AI Studio to generate it cleanly, or tap refresh to sync templates from the studio catalog.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GradientPillButton(
                                text = "Open AI App Builder",
                                leadingIcon = AppIcons.AutoAwesome,
                                onClick = { onBuildCustomApp(null) },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "empty_templates_create_button"
                            )
                        }
                    }
                }
            } else if (filteredTemplates.isEmpty()) {
                item {
                    BuildxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No matching template found",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Build \"$searchQuery\" from scratch right now in Buildx AI Studio.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GradientPillButton(
                                text = "Ask Buildx AI to Build It",
                                leadingIcon = AppIcons.AutoAwesome,
                                onClick = {
                                    val q = searchQuery.trim()
                                    onBuildCustomApp(if (q.isNotEmpty()) "Create a $q app" else null)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else if (useTwoColumns) {
                items(templatePairs, key = { pair -> pair.first().id }) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TemplateBlueprintCard(
                            template = pair[0],
                            onPreviewTemplate = { onPreviewTemplate(pair[0]) },
                            onUseTemplate = { onUseTemplateWithAi(pair[0]) },
                            modifier = Modifier.weight(1f)
                        )
                        if (pair.size > 1) {
                            TemplateBlueprintCard(
                                template = pair[1],
                                onPreviewTemplate = { onPreviewTemplate(pair[1]) },
                                onUseTemplate = { onUseTemplateWithAi(pair[1]) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(filteredTemplates, key = { it.id }) { tpl ->
                    TemplateBlueprintCard(
                        template = tpl,
                        onPreviewTemplate = { onPreviewTemplate(tpl) },
                        onUseTemplate = { onUseTemplateWithAi(tpl) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateBlueprintCard(
    template: TemplateSummary,
    onPreviewTemplate: () -> Unit,
    onUseTemplate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (accentFg, accentBg) = remember(template.slug, template.permissions) {
        when {
            template.permissions.any { it.contains("CAMERA") || it.contains("RECORD_AUDIO") } ->
                CatOrangeFg to CatOrangeBg
            template.permissions.isNotEmpty() -> CatPurpleFg to CatPurpleBg
            template.slug.contains("calc") || template.slug.contains("finance") -> CatGreenFg to CatGreenBg
            else -> CatBlueFg to CatBlueBg
        }
    }

    BuildxCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        onClick = onPreviewTemplate
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconBadge3D(
                    icon = AppIcons.Code,
                    fgColor = accentFg,
                    bgColor = accentBg,
                    size = 46.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = template.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sizeKb = (template.sizeBytes / 1024L).coerceAtLeast(1L)
                    val moduleLabel = if (template.fileCount > 1) "${template.fileCount} modules" else "App module"
                    Text(
                        text = "$moduleLabel • ${sizeKb} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BuildxIconActionButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Preview ${template.name}",
                        accentColor = BuildxEmerald,
                        onClick = onPreviewTemplate,
                        testTag = "preview_tpl_${template.slug}"
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = softTint(BuildxBlue, BuildxBlueSoft),
                        onClick = onUseTemplate,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("use_tpl_${template.slug}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = BuildxBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Use",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = BuildxBlue
                            )
                        }
                    }
                }
            }

            if (template.description.isNotBlank()) {
                Text(
                    text = template.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (template.permissions.isNotEmpty() || template.keywords.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    template.permissions.forEach { perm ->
                        BlueprintPillTag(
                            label = perm.substringAfterLast('.'),
                            fg = BuildxGold,
                            bg = Color(0xFFFEF3C7)
                        )
                    }
                    template.keywords.take(4).forEach { kw ->
                        BlueprintPillTag(
                            label = "#$kw",
                            fg = MaterialTheme.colorScheme.onSurfaceVariant,
                            bg = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlueprintPillTag(label: String, fg: Color, bg: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = softTint(fg, bg)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
