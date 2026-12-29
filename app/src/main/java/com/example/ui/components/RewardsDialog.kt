package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.RewardsUiState
import com.example.ui.theme.AppIcons
import com.example.ui.theme.HubCyan
import com.example.ui.theme.HubEmerald
import com.example.ui.theme.HubGold
import com.example.ui.theme.HubViolet

@Composable
fun RewardsDialog(
    state: RewardsUiState,
    onRefresh: () -> Unit,
    onRedeemCode: (String) -> Unit,
    onClaimInvite: (String) -> Unit,
    onClaimTelegram: (String) -> Unit,
    onClearFeedback: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val summary = state.summary
    var redeemInput by remember { mutableStateOf("") }
    var inviteInput by remember { mutableStateOf("") }
    var openedGroup by remember { mutableStateOf(false) }
    var openedChannel by remember { mutableStateOf(false) }

    fun copy(label: String, value: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun openUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Couldn't open link", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareInvite(code: String) {
        val shareText = "Join me on Ai Api Hub for ai-api-hub Chat, ai-api-hub-image Generator, Online HD Voices & Developer API Keys!\n\nUse my invite code: $code to earn +${summary.inviteBonusTokens} bonus tokens!\n\nTelegram: ${summary.telegramChannelUrl}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Invite friends to Ai Api Hub"))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("rewards_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(HubEmerald, HubCyan))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.WorkspacePremium,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rewards & Tokens",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Telegram +${summary.telegramGroupBonus + summary.telegramChannelBonus} • Invite • Redeem",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onClearFeedback(); onRefresh() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh rewards")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close rewards")
                    }
                }

                Spacer(Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Status / Error Banner
                    item {
                        AnimatedVisibility(visible = !state.statusMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = HubEmerald.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = HubEmerald,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (!state.statusMessage.isNullOrBlank()) 8.dp else 0.dp)
                            ) {
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    // Hero Offer & Wallet Card
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.linearGradient(
                                        if (summary.offerActive) listOf(Color(0xFF064E3B), Color(0xFF0E7490), Color(0xFF4C1D95))
                                        else listOf(Color(0xFF0F172A), Color(0xFF1E293B))
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (summary.offerActive) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.White.copy(alpha = 0.16f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.AutoAwesome,
                                                contentDescription = null,
                                                tint = HubGold,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = summary.offerLabel.ifBlank { "Free Unlimited until Feb 27" },
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = "Bonus Token Wallet",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            text = "${summary.tokenBalance} tokens",
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = Color.White
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "Daily Allowance",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            text = if (summary.offerActive) "UNLIMITED" else "${summary.remainingToday} left",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (summary.offerActive) Color(0xFF6EE7B7) else Color(0xFF38BDF8)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Telegram Community Rewards (+300 total)
                    item {
                        Text(
                            text = "Join Telegram • Earn +${summary.telegramGroupBonus + summary.telegramChannelBonus} Tokens",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TelegramRewardCard(
                                title = "Ai Api Hub Telegram Group",
                                subtitle = "Ask questions, share builds & get live help",
                                bonus = summary.telegramGroupBonus,
                                claimed = summary.claimedTelegramGroup,
                                readyToClaim = openedGroup,
                                isSubmitting = state.isSubmitting,
                                accent = HubCyan,
                                onOpen = {
                                    openedGroup = true
                                    openUrl(summary.telegramGroupUrl)
                                },
                                onClaim = { onClaimTelegram("group") }
                            )
                            TelegramRewardCard(
                                title = "Ai Api Hub Official Channel",
                                subtitle = "Offers, redeem codes & new model drops",
                                bonus = summary.telegramChannelBonus,
                                claimed = summary.claimedTelegramChannel,
                                readyToClaim = openedChannel,
                                isSubmitting = state.isSubmitting,
                                accent = HubViolet,
                                onOpen = {
                                    openedChannel = true
                                    openUrl(summary.telegramChannelUrl)
                                },
                                onClaim = { onClaimTelegram("channel") }
                            )
                        }
                    }

                    // Redeem Code Section
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Icon(AppIcons.Key, contentDescription = null, tint = HubGold, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Redeem Token Code",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    text = "Got a promo or giveaway code from Telegram? Enter it below to boost your wallet.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = redeemInput,
                                        onValueChange = { redeemInput = it.uppercase().take(32) },
                                        singleLine = true,
                                        placeholder = { Text("E.g. HUB2026") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("redeem_code_input")
                                    )
                                    Button(
                                        enabled = redeemInput.isNotBlank() && !state.isSubmitting,
                                        colors = ButtonDefaults.buttonColors(containerColor = HubEmerald),
                                        onClick = {
                                            val code = redeemInput.trim()
                                            redeemInput = ""
                                            onRedeemCode(code)
                                        },
                                        modifier = Modifier
                                            .height(52.dp)
                                            .testTag("redeem_code_button")
                                    ) {
                                        if (state.isSubmitting) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Text("Redeem", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Invite & Earn Section
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Icon(AppIcons.Public, contentDescription = null, tint = HubCyan, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "Invite & Earn",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = HubCyan.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "${summary.referralCount} joined",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = HubCyan,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "Both you and your friend receive +${summary.inviteBonusTokens} tokens when they apply your code.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // User's invite code pill
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Your invite code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = summary.inviteCode.ifBlank { if (state.isLoading) "Loading..." else "AAH-SYNC" },
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.sp
                                                ),
                                                color = HubEmerald
                                            )
                                        }
                                        IconButton(
                                            enabled = summary.inviteCode.isNotBlank(),
                                            onClick = { copy("Invite code", summary.inviteCode) }
                                        ) {
                                            Icon(AppIcons.ContentCopy, contentDescription = "Copy invite code", tint = HubEmerald, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            enabled = summary.inviteCode.isNotBlank(),
                                            onClick = { shareInvite(summary.inviteCode) }
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Share invite code", tint = HubCyan, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                // Claim a friend's invite code
                                if (summary.referredByCode.isBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = inviteInput,
                                            onValueChange = { inviteInput = it.uppercase().take(16) },
                                            singleLine = true,
                                            placeholder = { Text("Friend's code (AAH-...)") },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("invite_code_input")
                                        )
                                        OutlinedButton(
                                            enabled = inviteInput.isNotBlank() && !state.isSubmitting,
                                            onClick = {
                                                val code = inviteInput.trim()
                                                inviteInput = ""
                                                onClaimInvite(code)
                                            },
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Text("Apply", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = HubEmerald, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Invited by ${summary.referredByCode}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = HubEmerald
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

@Composable
private fun TelegramRewardCard(
    title: String,
    subtitle: String,
    bonus: Int,
    claimed: Boolean,
    readyToClaim: Boolean,
    isSubmitting: Boolean,
    accent: Color,
    onOpen: () -> Unit,
    onClaim: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, if (claimed) HubEmerald.copy(alpha = 0.45f) else accent.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (claimed) Icons.Rounded.Check else AppIcons.Public,
                        contentDescription = null,
                        tint = if (claimed) HubEmerald else accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (claimed) HubEmerald.copy(alpha = 0.16f) else accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (claimed) "Claimed" else "+$bonus",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (claimed) HubEmerald else accent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            if (!claimed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpen,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Join Telegram", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (readyToClaim) HubEmerald else accent
                        ),
                        onClick = onClaim,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(
                            text = if (readyToClaim) "Claim +$bonus" else "Verify & Claim",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
