package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxEmerald
import com.example.ui.theme.BuildxGold

@Composable
fun HtmlPreviewDialog(
    htmlCode: String,
    extraAssets: Map<String, ByteArray> = emptyMap(),
    declaredPermissions: List<String> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val controller = rememberBuildxPreviewController(
        htmlCode = htmlCode,
        extraAssets = extraAssets,
        declaredPermissions = declaredPermissions
    )
    var viewportMode by remember { mutableStateOf(0) } // 0 = Full, 1 = Phone, 2 = Tablet
    var copied by remember(htmlCode) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("html_preview_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Surface(
                    color = Color(0xFF0D1117),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF34D399))
                            )
                            Text(
                                text = "App Live Preview",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (viewportMode != 0) BuildxBlue else Color(0xFF21262D),
                                onClick = { viewportMode = (viewportMode + 1) % 3 },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("html_preview_viewport_toggle")
                            ) {
                                Text(
                                    text = when (viewportMode) {
                                        1 -> "Phone"
                                        2 -> "Tablet"
                                        else -> "Full"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                            IconButton(
                                onClick = { controller.reload() },
                                modifier = Modifier.testTag("html_preview_reload_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reload preview",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    context.getSystemService(ClipboardManager::class.java)
                                        ?.setPrimaryClip(ClipData.newPlainText("App Code", htmlCode))
                                    copied = true
                                },
                                modifier = Modifier.testTag("html_preview_copy_button")
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else AppIcons.ContentCopy,
                                    contentDescription = "Copy app code",
                                    tint = if (copied) Color(0xFF4ADE80) else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("html_preview_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close preview",
                                    tint = Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }

                val runtimePerms = controller.permissionStatuses.filter { it.isRuntime }
                if (runtimePerms.isNotEmpty()) {
                    Surface(color = Color(0xFF161B22)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            runtimePerms.forEach { info ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (info.isGranted) BuildxEmerald.copy(alpha = 0.2f) else BuildxGold.copy(alpha = 0.2f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (info.isGranted) BuildxEmerald.copy(alpha = 0.5f) else BuildxGold.copy(alpha = 0.6f)
                                    ),
                                    onClick = {
                                        if (!info.isGranted) {
                                            controller.requestPermissions(listOf(info.permission))
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = if (info.isGranted) "${info.shortLabel}: Granted" else "Grant ${info.shortLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (info.isGranted) Color(0xFF6EE7B7) else Color(0xFFFCD34D),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (controller.loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { controller.loadProgress / 100f },
                        color = BuildxBlue,
                        trackColor = Color(0xFF21262D),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(if (viewportMode != 0) Color(0xFF0B0D12) else Color.White),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        modifier = when (viewportMode) {
                            1 -> Modifier
                                .widthIn(max = 390.dp)
                                .fillMaxSize()
                                .padding(vertical = 10.dp)
                            2 -> Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxSize()
                                .padding(vertical = 10.dp)
                            else -> Modifier.fillMaxSize()
                        },
                        shape = if (viewportMode != 0) RoundedCornerShape(18.dp) else RoundedCornerShape(0.dp),
                        border = if (viewportMode != 0) BorderStroke(1.dp, Color(0xFF28303D)) else null,
                        color = Color.White
                    ) {
                        AndroidView(
                            factory = { controller.webView },
                            update = { controller.loadDocument(htmlCode, extraAssets) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                controller.jsErrorText?.let { err ->
                    Surface(
                        color = Color(0xFF2D1B12),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("html_preview_js_error_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Runtime Notice: $err",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFBBF24),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { controller.dismissError() },
                                modifier = Modifier.testTag("html_preview_dismiss_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
