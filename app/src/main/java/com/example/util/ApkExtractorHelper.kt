package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import com.example.ui.components.FileShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

@Immutable
data class InstalledApkInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val sourceApkPath: String,
    val apkSizeBytes: Long,
    val isSystemApp: Boolean,
    val splitCount: Int
)

object ApkExtractorHelper {

    /**
     * Queries only launchable apps via ACTION_MAIN + CATEGORY_LAUNCHER matching AndroidManifest <queries>,
     * keeping RojKit strictly compliant with Google Play Package Visibility policy (no QUERY_ALL_PACKAGES).
     */
    suspend fun loadLaunchableApps(context: Context): List<InstalledApkInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val seen = HashSet<String>()
        val items = ArrayList<InstalledApkInfo>(resolved.size)
        for (ri in resolved) {
            val appInfo = ri.activityInfo?.applicationInfo ?: continue
            val pkg = appInfo.packageName ?: continue
            if (!seen.add(pkg)) continue
            val sourcePath = appInfo.sourceDir ?: continue
            val apkFile = File(sourcePath)
            if (!apkFile.exists() || !apkFile.canRead()) continue

            val label = runCatching { ri.loadLabel(pm)?.toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: runCatching { pm.getApplicationLabel(appInfo)?.toString() }.getOrNull()
                ?: pkg

            val versionName = runCatching {
                val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                pInfo.versionName ?: "1.0"
            }.getOrDefault("1.0")

            val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

            items.add(
                InstalledApkInfo(
                    packageName = pkg,
                    appName = label,
                    versionName = versionName,
                    sourceApkPath = sourcePath,
                    apkSizeBytes = apkFile.length(),
                    isSystemApp = isSys,
                    splitCount = appInfo.splitSourceDirs?.size ?: 0
                )
            )
        }
        items.sortWith(compareBy<InstalledApkInfo> { it.isSystemApp }.thenBy { it.appName.lowercase() })
        items
    }

    suspend fun extractToCache(context: Context, app: InstalledApkInfo): Result<File> = withContext(Dispatchers.IO) {
        try {
            val src = File(app.sourceApkPath)
            if (!src.exists() || !src.canRead()) {
                return@withContext Result.failure(IllegalStateException("Source APK is not readable on this device."))
            }
            val safeName = sanitizeFileToken(app.appName).ifBlank { "app" }
            val safeVer = sanitizeFileToken(app.versionName).ifBlank { "1" }
            val outFile = File(FileShareHelper.getExportsDir(context), "${safeName}_v${safeVer}.apk")
            FileInputStream(src).use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveApkToDownloads(context: Context, app: InstalledApkInfo): Result<String> = withContext(Dispatchers.IO) {
        try {
            val src = File(app.sourceApkPath)
            if (!src.exists() || !src.canRead()) {
                return@withContext Result.failure(IllegalStateException("Source APK is not readable on this device."))
            }
            val safeName = sanitizeFileToken(app.appName).ifBlank { "app" }
            val safeVer = sanitizeFileToken(app.versionName).ifBlank { "1" }
            val fileName = "${safeName}_v${safeVer}_${System.currentTimeMillis() % 10000}.apk"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/RojKit")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create Downloads entry."))
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(src).use { input -> input.copyTo(out, bufferSize = 64 * 1024) }
                } ?: return@withContext Result.failure(IllegalStateException("Could not write APK to Downloads."))
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                Result.success("Downloads/RojKit/$fileName")
            } else {
                val cacheCopy = extractToCache(context, app).getOrThrow()
                Result.success("Saved to Share cache: ${cacheCopy.name}")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun sanitizeFileToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_').take(36)
}
