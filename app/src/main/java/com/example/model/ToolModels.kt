package com.example.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatPinkBg
import com.example.ui.theme.CatPinkFg
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.CatQrBg
import com.example.ui.theme.CatQrFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.CatShieldBg
import com.example.ui.theme.CatShieldFg
import com.example.ui.theme.CatSkyBg
import com.example.ui.theme.CatSkyFg

enum class ToolCategoryId(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val fgColor: Color,
    val bgColor: Color,
    val isOnline: Boolean = false
) {
    CALCULATOR(
        route = "tool_calculator",
        title = "Calculator",
        subtitle = "Quick & Smart",
        icon = Icons.Rounded.Calculate,
        fgColor = CatBlueFg,
        bgColor = CatBlueBg
    ),
    PDF(
        route = "tool_pdf",
        title = "PDF Tools",
        subtitle = "Convert & Edit",
        icon = Icons.Rounded.PictureAsPdf,
        fgColor = CatRedFg,
        bgColor = CatRedBg
    ),
    IMAGE(
        route = "tool_image",
        title = "Image Tools",
        subtitle = "Edit & Enhance",
        icon = Icons.Rounded.Image,
        fgColor = CatGreenFg,
        bgColor = CatGreenBg
    ),
    TIME(
        route = "tool_time",
        title = "Time Tools",
        subtitle = "Clock & Timer",
        icon = Icons.Rounded.Schedule,
        fgColor = CatOrangeFg,
        bgColor = CatOrangeBg
    ),
    HEALTH(
        route = "tool_health",
        title = "Health Tools",
        subtitle = "Track & Care",
        icon = Icons.Rounded.Favorite,
        fgColor = CatPinkFg,
        bgColor = CatPinkBg
    ),
    SECURITY(
        route = "tool_security",
        title = "Security Tools",
        subtitle = "Protect & Secure",
        icon = Icons.Rounded.Shield,
        fgColor = CatShieldFg,
        bgColor = CatShieldBg
    ),
    PRODUCTIVITY(
        route = "tool_productivity",
        title = "Productivity",
        subtitle = "Plan & Organize",
        icon = Icons.Rounded.TaskAlt,
        fgColor = CatPurpleFg,
        bgColor = CatPurpleBg
    ),
    LANGUAGE(
        route = "tool_language",
        title = "Language Tools",
        subtitle = "Translate & Learn",
        icon = Icons.Rounded.Translate,
        fgColor = CatSkyFg,
        bgColor = CatSkyBg,
        isOnline = true
    ),
    QR(
        route = "tool_qr",
        title = "QR Tools",
        subtitle = "Scan & Generate",
        icon = Icons.Rounded.QrCode2,
        fgColor = CatQrFg,
        bgColor = CatQrBg
    )
}

data class SubToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: ToolCategoryId,
    val tabIndex: Int,
    val icon: ImageVector,
    val isPremium: Boolean = false,
    val requiresOnline: Boolean = false
)

object ToolCatalog {
    val allSubTools: List<SubToolItem> = listOf(
        // Calculator
        SubToolItem("calc_basic", "Basic Calculator", "Add, subtract, multiply, divide", ToolCategoryId.CALCULATOR, 0, Icons.Rounded.Calculate),
        SubToolItem("calc_sci", "Scientific Mode", "Trig, logs, powers & constants", ToolCategoryId.CALCULATOR, 1, Icons.Rounded.AutoAwesome),
        SubToolItem("calc_hist", "History Log", "View & reuse past calculations", ToolCategoryId.CALCULATOR, 2, Icons.Rounded.History),

        // PDF Tools
        SubToolItem("pdf_merge", "Merge PDFs", "Combine multiple PDFs into one", ToolCategoryId.PDF, 0, Icons.Rounded.MergeType),
        SubToolItem("pdf_split", "Split PDF Pages", "Extract selected page ranges", ToolCategoryId.PDF, 1, Icons.Rounded.Description),
        SubToolItem("pdf_compress", "Compress PDF", "Shrink PDF size cleanly", ToolCategoryId.PDF, 2, Icons.Rounded.Compress, isPremium = true),
        SubToolItem("pdf_convert", "Convert PDF", "Image to PDF & PDF to images", ToolCategoryId.PDF, 3, Icons.Rounded.Transform),
        SubToolItem("pdf_text", "PDF to Text", "Inspect metadata & extract text", ToolCategoryId.PDF, 4, Icons.Rounded.TextSnippet),

        // Image Tools
        SubToolItem("img_resize", "Resize Image", "Set custom pixel dimensions", ToolCategoryId.IMAGE, 0, Icons.Rounded.PhotoSizeSelectLarge),
        SubToolItem("img_compress", "Compress Image", "Adjust quality & check file size", ToolCategoryId.IMAGE, 1, Icons.Rounded.Compress),
        SubToolItem("img_crop", "Crop & Rotate", "Rotate 90° and crop ratios", ToolCategoryId.IMAGE, 2, Icons.Rounded.CropRotate),
        SubToolItem("img_bg", "Background Remover", "Edge-cutout transparent PNG", ToolCategoryId.IMAGE, 3, Icons.Rounded.AutoFixHigh, isPremium = true),
        SubToolItem("img_convert", "Format Converter", "Export JPG, PNG, or WEBP", ToolCategoryId.IMAGE, 4, Icons.Rounded.Transform),

        // Time Tools
        SubToolItem("time_stopwatch", "Stopwatch", "Precision laps & split times", ToolCategoryId.TIME, 0, Icons.Rounded.Timer),
        SubToolItem("time_timer", "Countdown Timer", "Quick presets & vibrate alert", ToolCategoryId.TIME, 1, Icons.Rounded.Schedule),
        SubToolItem("time_world", "World Clock", "Live global time zones", ToolCategoryId.TIME, 2, Icons.Rounded.Public),
        SubToolItem("time_alarm", "Alarm Manager", "Create & toggle daily alarms", ToolCategoryId.TIME, 3, Icons.Rounded.Alarm),

        // Health Tools
        SubToolItem("health_bmi", "BMI Calculator", "Healthy weight & body index", ToolCategoryId.HEALTH, 0, Icons.Rounded.MonitorWeight),
        SubToolItem("health_water", "Water Tracker", "Daily hydration goal log", ToolCategoryId.HEALTH, 1, Icons.Rounded.WaterDrop),
        SubToolItem("health_steps", "Step Counter", "Device sensor & manual tally", ToolCategoryId.HEALTH, 2, Icons.Rounded.DirectionsWalk),
        SubToolItem("health_calorie", "Calorie Tracker", "Log meals & daily energy", ToolCategoryId.HEALTH, 3, Icons.Rounded.LocalFireDepartment),

        // Security Tools
        SubToolItem("sec_gen", "Password Generator", "Cryptographic random keys", ToolCategoryId.SECURITY, 0, Icons.Rounded.Key),
        SubToolItem("sec_strength", "Strength Checker", "Entropy score & leak tips", ToolCategoryId.SECURITY, 1, Icons.Rounded.Security),
        SubToolItem("sec_vault", "PIN Vault", "Lock private credentials & IDs", ToolCategoryId.SECURITY, 2, Icons.Rounded.Lock, isPremium = true),
        SubToolItem("sec_notes", "Secure Notes", "Hidden notes inside your vault", ToolCategoryId.SECURITY, 3, Icons.Rounded.HealthAndSafety),

        // Productivity
        SubToolItem("prod_todo", "To-Do List", "Tasks with priority & reminders", ToolCategoryId.PRODUCTIVITY, 0, Icons.Rounded.Checklist),
        SubToolItem("prod_notes", "Notes App", "Color-tagged quick offline notes", ToolCategoryId.PRODUCTIVITY, 1, Icons.Rounded.NoteAlt),
        SubToolItem("prod_planner", "Daily Planner", "Morning, afternoon & evening", ToolCategoryId.PRODUCTIVITY, 2, Icons.Rounded.EventNote),

        // Language Tools
        SubToolItem("lang_translate", "Text Translator", "Live multi-language translation", ToolCategoryId.LANGUAGE, 0, Icons.Rounded.Translate, requiresOnline = true),
        SubToolItem("lang_dict", "Dictionary", "Meanings, phonetics & synonyms", ToolCategoryId.LANGUAGE, 1, Icons.Rounded.MenuBook, requiresOnline = true),
        SubToolItem("lang_tts", "Text-to-Speech", "Offline natural voice playback", ToolCategoryId.LANGUAGE, 2, Icons.Rounded.RecordVoiceOver),

        // QR Tools
        SubToolItem("qr_scan", "QR Scanner", "Live camera-based scanning", ToolCategoryId.QR, 0, Icons.Rounded.QrCodeScanner),
        SubToolItem("qr_gen", "QR Generator", "Text, URL, Contact & WiFi QR", ToolCategoryId.QR, 1, Icons.Rounded.QrCode2)
    )

    fun byCategory(category: ToolCategoryId): List<SubToolItem> =
        allSubTools.filter { it.category == category }
}
