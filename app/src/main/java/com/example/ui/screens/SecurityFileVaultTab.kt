package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatShieldBg
import com.example.ui.theme.CatShieldFg
import com.example.ui.theme.softTint
import com.example.util.VaultFileEntry
import java.util.Locale

fun LazyListScope.encryptedFileVaultItems(
    files: List<VaultFileEntry>,
    statusMessage: String,
    isBusy: Boolean,
    onImportPhoto: () -> Unit,
    onImportDocument: () -> Unit,
    onLockVault: () -> Unit,
    onPreviewImage: (VaultFileEntry) -> Unit,
    onExportDownloads: (VaultFileEntry) -> Unit,
    onShareEntry: (VaultFileEntry) -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    item {
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(AppIcons.FolderLock, contentDescription = null, tint = CatShieldFg, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("AES-256-GCM Private Locker", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Files are encrypted offline inside RojKit app storage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(onClick = onLockVault, shape = RoundedCornerShape(50)) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lock")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GradientPillButton(
                        text = if (isBusy) "Encrypting..." else "Hide Photo",
                        leadingIcon = AppIcons.AddPhotoAlternate,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vault_add_photo_button"),
                        onClick = onImportPhoto
                    )
                    OutlinedButton(
                        onClick = onImportDocument,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vault_add_file_button")
                    ) {
                        Icon(AppIcons.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hide File", maxLines = 1)
                    }
                }

                if (statusMessage.isNotEmpty()) {
                    Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = CatGreenFg)
                }
            }
        }
    }

    if (files.isEmpty()) {
        item {
            RojCard(Modifier.fillMaxWidth()) {
                Text(
                    "Your encrypted locker is empty. Import private photos, PDFs, or IDs — zero storage permission needed.",
                    modifier = Modifier.padding(20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        items(files, key = { it.id }) { entry ->
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = softTint(CatShieldFg, CatShieldBg),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (entry.isImage) AppIcons.Image else AppIcons.Description,
                            contentDescription = null,
                            tint = CatShieldFg,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            entry.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${formatVaultBytes(entry.sizeBytes)} • AES-256 Encrypted",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (entry.isImage) {
                        IconButton(onClick = { onPreviewImage(entry) }) {
                            Icon(AppIcons.Visibility, contentDescription = "View encrypted photo", tint = CatShieldFg)
                        }
                    }
                    IconButton(onClick = { onExportDownloads(entry) }) {
                        Icon(AppIcons.SaveAlt, contentDescription = "Restore to Downloads", tint = CatShieldFg)
                    }
                    IconButton(onClick = { onShareEntry(entry) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share decrypted file", tint = CatShieldFg)
                    }
                    IconButton(onClick = { onDeleteEntry(entry.id) }) {
                        Icon(AppIcons.DeleteOutline, contentDescription = "Delete from vault")
                    }
                }
            }
        }
    }
}

@Composable
fun VaultPhotoPreviewDialog(
    title: String,
    bitmap: Bitmap,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun rememberVaultPickers(
    onUriPicked: (Uri) -> Unit
): Pair<() -> Unit, () -> Unit> {
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onUriPicked(uri) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onUriPicked(uri) }

    return {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    } to {
        filePicker.launch(arrayOf("*/*"))
    }
}

fun decodeVaultPreviewBitmap(bytes: ByteArray): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

private fun formatVaultBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}
