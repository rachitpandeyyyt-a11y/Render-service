package com.example.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.CatAmberBg
import com.example.ui.theme.CatAmberFg
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.CatCyanBg
import com.example.ui.theme.CatCyanFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatIndigoBg
import com.example.ui.theme.CatIndigoFg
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
import com.example.ui.theme.CatTealBg
import com.example.ui.theme.CatTealFg
import com.example.ui.theme.AppIcons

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
        icon = AppIcons.Calculate,
        fgColor = CatBlueFg,
        bgColor = CatBlueBg
    ),
    PDF(
        route = "tool_pdf",
        title = "PDF Tools",
        subtitle = "Convert & Edit",
        icon = AppIcons.PictureAsPdf,
        fgColor = CatRedFg,
        bgColor = CatRedBg
    ),
    IMAGE(
        route = "tool_image",
        title = "Image Tools",
        subtitle = "Edit & Enhance",
        icon = AppIcons.Image,
        fgColor = CatGreenFg,
        bgColor = CatGreenBg
    ),
    TIME(
        route = "tool_time",
        title = "Time Tools",
        subtitle = "Clock & Timer",
        icon = AppIcons.Schedule,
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
        icon = AppIcons.Shield,
        fgColor = CatShieldFg,
        bgColor = CatShieldBg
    ),
    PRODUCTIVITY(
        route = "tool_productivity",
        title = "Productivity",
        subtitle = "Plan & Organize",
        icon = AppIcons.TaskAlt,
        fgColor = CatPurpleFg,
        bgColor = CatPurpleBg
    ),
    LANGUAGE(
        route = "tool_language",
        title = "Language Tools",
        subtitle = "Translate & Learn",
        icon = AppIcons.Translate,
        fgColor = CatSkyFg,
        bgColor = CatSkyBg,
        isOnline = true
    ),
    QR(
        route = "tool_qr",
        title = "QR Tools",
        subtitle = "Scan & Generate",
        icon = AppIcons.QrCode2,
        fgColor = CatQrFg,
        bgColor = CatQrBg
    ),
    CONVERTER(
        route = "tool_converter",
        title = "Converters",
        subtitle = "Currency & Units",
        icon = AppIcons.CurrencyDollar,
        fgColor = CatTealFg,
        bgColor = CatTealBg,
        isOnline = true
    ),
    WEATHER(
        route = "tool_weather",
        title = "Weather & Sky",
        subtitle = "Forecast & AQI",
        icon = AppIcons.LightMode,
        fgColor = CatCyanFg,
        bgColor = CatCyanBg,
        isOnline = true
    ),
    EXPLORE(
        route = "tool_explore",
        title = "Explore & Fun",
        subtitle = "Wiki, Quiz & Dice",
        icon = AppIcons.Explore,
        fgColor = CatAmberFg,
        bgColor = CatAmberBg,
        isOnline = true
    ),
    CREATOR(
        route = "tool_creator",
        title = "Text & Fonts",
        subtitle = "Styles, Bio & Code",
        icon = AppIcons.TextFields,
        fgColor = CatPurpleFg,
        bgColor = CatPurpleBg
    ),
    FINANCE(
        route = "tool_finance",
        title = "Finance & Math",
        subtitle = "EMI, SIP & Split",
        icon = AppIcons.AccountBalance,
        fgColor = CatTealFg,
        bgColor = CatTealBg
    ),
    POCKET(
        route = "tool_pocket",
        title = "Device & Pocket",
        subtitle = "Level, Compass & Torch",
        icon = AppIcons.Sensors,
        fgColor = CatOrangeFg,
        bgColor = CatOrangeBg
    ),
    SCAN_SIGN(
        route = "tool_scan_sign",
        title = "Scan & Sign",
        subtitle = "OCR, Bill PDF & Sign",
        icon = AppIcons.DocumentScanner,
        fgColor = CatIndigoFg,
        bgColor = CatIndigoBg
    ),
    VPN(
        route = "tool_vpn",
        title = "RojKit VPN",
        subtitle = "Fast Private Shield",
        icon = AppIcons.VpnLock,
        fgColor = CatShieldFg,
        bgColor = CatShieldBg,
        isOnline = true
    ),
    WEB2APK(
        route = "tool_web2apk",
        title = "Web2APK",
        subtitle = "Website to App",
        icon = AppIcons.Public,
        fgColor = CatIndigoFg,
        bgColor = CatIndigoBg
    ),
    DEV_TOOLS(
        route = "tool_dev",
        title = "Dev & API",
        subtitle = "API Test & JSON/XML",
        icon = AppIcons.Code,
        fgColor = CatIndigoFg,
        bgColor = CatIndigoBg
    ),
    VIDEO_APK(
        route = "tool_video_apk",
        title = "Media & APK",
        subtitle = "Compress & Extract",
        icon = AppIcons.Movie,
        fgColor = CatTealFg,
        bgColor = CatTealBg
    ),
    PHOTO_STUDIO(
        route = "tool_photo_studio",
        title = "Passport & Grid",
        subtitle = "ID Photo & Insta Grid",
        icon = AppIcons.GridOn,
        fgColor = CatPinkFg,
        bgColor = CatPinkBg
    )
}

@Immutable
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
        SubToolItem("calc_basic", "Basic Calculator", "Add, subtract, multiply, divide", ToolCategoryId.CALCULATOR, 0, AppIcons.Calculate),
        SubToolItem("calc_sci", "Scientific Mode", "Trig, logs, powers & constants", ToolCategoryId.CALCULATOR, 1, AppIcons.AutoAwesome),
        SubToolItem("calc_hist", "History Log", "View & reuse past calculations", ToolCategoryId.CALCULATOR, 3, AppIcons.History),
        SubToolItem("calc_percent", "Percentage & Change", "Percent of, X is % of Y & delta", ToolCategoryId.CALCULATOR, 100, AppIcons.Calculate),
        SubToolItem("calc_cgpa", "CGPA & GPA Calc", "Percentage conversion & weighted GPA", ToolCategoryId.CALCULATOR, 101, AppIcons.Calculate),
        SubToolItem("calc_programmer", "Programmer Bitwise", "AND, OR, XOR, shifts, Bin/Oct/Hex", ToolCategoryId.CALCULATOR, 102, AppIcons.Calculate),
        SubToolItem("calc_fuel", "Fuel & Trip Cost", "Mileage, fuel liters & per-km cost", ToolCategoryId.CALCULATOR, 103, AppIcons.Calculate),
        SubToolItem("calc_gold", "Gold & Jewellery Price", "Weight, karat, making charge & GST", ToolCategoryId.CALCULATOR, 104, AppIcons.CurrencyDollar),
        SubToolItem("calc_speed", "Speed Distance Time", "Solve speed, trip time & distance", ToolCategoryId.CALCULATOR, 105, AppIcons.Schedule),
        SubToolItem("calc_date", "Date Diff & Workdays", "Exact days, weeks & business days", ToolCategoryId.CALCULATOR, 106, AppIcons.EventNote),
        SubToolItem("calc_ratio", "Ratio & Proportion", "Simplify A:B and scale proportions", ToolCategoryId.CALCULATOR, 107, AppIcons.Calculate),
        SubToolItem("calc_quadratic", "Quadratic Solver", "Roots, discriminant & vertex finder", ToolCategoryId.CALCULATOR, 108, AppIcons.AutoAwesome),
        SubToolItem("calc_ohms", "Ohm's Law & Power", "Voltage, current, resistance & watts", ToolCategoryId.CALCULATOR, 109, AppIcons.Lightbulb),
        SubToolItem("calc_breakeven", "Break-Even & Margin", "Units to profit, margin & markup", ToolCategoryId.CALCULATOR, 110, AppIcons.TrendUp),
        SubToolItem("calc_numtheory", "GCD, LCM & Primes", "Divisors, factors & factorial math", ToolCategoryId.CALCULATOR, 111, AppIcons.Calculate),

        // PDF Tools
        SubToolItem("pdf_merge", "Merge PDFs", "Combine multiple PDFs into one", ToolCategoryId.PDF, 0, AppIcons.MergeType),
        SubToolItem("pdf_split", "Split PDF Pages", "Extract selected page ranges", ToolCategoryId.PDF, 1, AppIcons.Description),
        SubToolItem("pdf_compress", "Compress PDF", "Shrink PDF size cleanly", ToolCategoryId.PDF, 2, AppIcons.Compress, isPremium = true),
        SubToolItem("pdf_convert", "Convert PDF", "Image to PDF & PDF to images", ToolCategoryId.PDF, 3, AppIcons.Transform),
        SubToolItem("pdf_text", "PDF to Text", "Inspect metadata & extract text", ToolCategoryId.PDF, 4, AppIcons.TextSnippet),

        // Image Tools
        SubToolItem("img_resize", "Resize Image", "Set custom pixel dimensions", ToolCategoryId.IMAGE, 0, AppIcons.PhotoSizeSelectLarge),
        SubToolItem("img_compress", "Compress Image", "Adjust quality & check file size", ToolCategoryId.IMAGE, 1, AppIcons.Compress),
        SubToolItem("img_crop", "Crop & Rotate", "Rotate 90° and crop ratios", ToolCategoryId.IMAGE, 2, AppIcons.CropRotate),
        SubToolItem("img_bg", "Background Remover", "On-device AI cutout • Free", ToolCategoryId.IMAGE, 3, AppIcons.AutoFixHigh),
        SubToolItem("img_convert", "Format Converter", "Export JPG, PNG, or WEBP", ToolCategoryId.IMAGE, 4, AppIcons.Transform),
        SubToolItem("img_color_picker", "Color Picker", "Sample HEX, RGB, HSL & palette", ToolCategoryId.IMAGE, 5, AppIcons.Colorize),
        SubToolItem("img_watermark", "Watermark Tool", "Stamp text, tile & custom opacity", ToolCategoryId.IMAGE, 6, AppIcons.BrandingWatermark),

        // Time Tools
        SubToolItem("time_stopwatch", "Stopwatch", "Precision laps & split times", ToolCategoryId.TIME, 0, AppIcons.Timer),
        SubToolItem("time_timer", "Countdown Timer", "Quick presets & vibrate alert", ToolCategoryId.TIME, 1, AppIcons.Schedule),
        SubToolItem("time_world", "World Clock", "Live global time zones", ToolCategoryId.TIME, 2, AppIcons.Public),
        SubToolItem("time_alarm", "Alarm Manager", "Create & toggle daily alarms", ToolCategoryId.TIME, 3, AppIcons.Alarm),

        // Health Tools
        SubToolItem("health_bmi", "BMI Calculator", "Healthy weight & body index", ToolCategoryId.HEALTH, 0, AppIcons.MonitorWeight),
        SubToolItem("health_water", "Water Tracker", "Daily hydration goal log", ToolCategoryId.HEALTH, 1, AppIcons.WaterDrop),
        SubToolItem("health_steps", "Step Counter", "Device sensor & manual tally", ToolCategoryId.HEALTH, 2, AppIcons.DirectionsWalk),
        SubToolItem("health_calorie", "Calorie Tracker", "Log meals & daily energy", ToolCategoryId.HEALTH, 3, AppIcons.LocalFireDepartment),

        // Security Tools
        SubToolItem("sec_gen", "Password Generator", "Cryptographic random keys", ToolCategoryId.SECURITY, 0, AppIcons.Key),
        SubToolItem("sec_strength", "Strength Checker", "Entropy score & leak tips", ToolCategoryId.SECURITY, 1, AppIcons.Security),
        SubToolItem("sec_vault", "PIN Vault", "Lock private credentials & IDs", ToolCategoryId.SECURITY, 2, Icons.Rounded.Lock, isPremium = true),
        SubToolItem("sec_notes", "Secure Notes", "Hidden notes inside your vault", ToolCategoryId.SECURITY, 3, AppIcons.HealthAndSafety),
        SubToolItem("sec_file_vault", "Encrypted File Vault", "AES-256-GCM hide photos & files", ToolCategoryId.SECURITY, 4, AppIcons.FolderLock, isPremium = true),

        // Productivity
        SubToolItem("prod_todo", "To-Do List", "Tasks with priority & reminders", ToolCategoryId.PRODUCTIVITY, 0, AppIcons.Checklist),
        SubToolItem("prod_notes", "Notes App", "Color-tagged quick offline notes", ToolCategoryId.PRODUCTIVITY, 1, AppIcons.NoteAlt),
        SubToolItem("prod_planner", "Daily Planner", "Morning, afternoon & evening", ToolCategoryId.PRODUCTIVITY, 2, AppIcons.EventNote),

        // Language Tools
        SubToolItem("lang_translate", "Text Translator", "Live multi-language translation", ToolCategoryId.LANGUAGE, 0, AppIcons.Translate, requiresOnline = true),
        SubToolItem("lang_dict", "Dictionary", "Meanings, phonetics & synonyms", ToolCategoryId.LANGUAGE, 1, AppIcons.MenuBook, requiresOnline = true),
        SubToolItem("lang_tts", "Text-to-Speech", "Offline natural voice playback", ToolCategoryId.LANGUAGE, 2, AppIcons.RecordVoiceOver),

        // QR Tools
        SubToolItem("qr_scan", "QR Scanner", "Live camera-based scanning", ToolCategoryId.QR, 0, AppIcons.QrCodeScanner),
        SubToolItem("qr_gen", "QR Generator", "Text, URL, Contact & WiFi QR", ToolCategoryId.QR, 1, AppIcons.QrCode2),

        // Converters
        SubToolItem("conv_currency", "Live Currency", "150+ currencies with live rates", ToolCategoryId.CONVERTER, 0, AppIcons.CurrencyDollar, requiresOnline = true),
        SubToolItem("conv_units", "Unit Converter", "Length, weight, temp, speed & data", ToolCategoryId.CONVERTER, 1, AppIcons.Straighten),
        SubToolItem("conv_age_gst", "Age & GST Calc", "Exact age & tax/discount calc", ToolCategoryId.CONVERTER, 2, AppIcons.Calculate),

        // Weather & Sky
        SubToolItem("weather_city", "City Weather", "Live temp, wind & 5-day forecast", ToolCategoryId.WEATHER, 0, AppIcons.LightMode, requiresOnline = true),
        SubToolItem("weather_aqi", "Air Quality & Sun", "Live US AQI, PM2.5 & sunrise", ToolCategoryId.WEATHER, 1, AppIcons.Air, requiresOnline = true),

        // Explore & Fun
        SubToolItem("explore_wiki", "Wiki Quick Search", "Instant Wikipedia article summaries", ToolCategoryId.EXPLORE, 0, AppIcons.MenuBook, requiresOnline = true),
        SubToolItem("explore_trivia", "Trivia & Facts", "Live trivia quiz & fun facts", ToolCategoryId.EXPLORE, 1, AppIcons.Lightbulb, requiresOnline = true),
        SubToolItem("explore_dice", "Decision Kit", "Coin flip, dice roll & choice picker", ToolCategoryId.EXPLORE, 2, AppIcons.Casino),

        // Text & Fonts (5 Offline Tools)
        SubToolItem("text_stylish_fonts", "Stylish Fonts", "11 live Unicode font converters", ToolCategoryId.CREATOR, 0, AppIcons.TextFields),
        SubToolItem("text_bio_maker", "Stylish Bio Maker", "Aesthetic framed bios & names", ToolCategoryId.CREATOR, 1, AppIcons.AutoAwesome),
        SubToolItem("text_case_stats", "Case & Word Stats", "Live counts & case transforms", ToolCategoryId.CREATOR, 2, AppIcons.TextFields),
        SubToolItem("text_list_diff", "List & Diff Cleaner", "Dedupe, sort & compare lists", ToolCategoryId.CREATOR, 3, AppIcons.Checklist),
        SubToolItem("text_morse_code", "Morse & Code", "Morse, Binary, Base64 & URL", ToolCategoryId.CREATOR, 4, AppIcons.Transform),

        // Finance & Math (5 Offline Tools)
        SubToolItem("fin_emi", "EMI Loan Calc", "Monthly EMI & interest chart", ToolCategoryId.FINANCE, 0, AppIcons.AccountBalance),
        SubToolItem("fin_sip", "SIP & Compound", "Monthly investment projection", ToolCategoryId.FINANCE, 1, AppIcons.TrendUp),
        SubToolItem("fin_split", "Split Bill & Tip", "Split expenses & share summary", ToolCategoryId.FINANCE, 2, AppIcons.Receipt),
        SubToolItem("fin_discount", "Discount & Profit", "Sale savings, margin & markup", ToolCategoryId.FINANCE, 3, AppIcons.CurrencyDollar),
        SubToolItem("fin_base_roman", "Base & Roman", "Bin/Oct/Hex/Roman & prime check", ToolCategoryId.FINANCE, 4, AppIcons.Calculate),

        // Device & Pocket (5 Offline Tools)
        SubToolItem("pkt_level", "Bubble Level", "Live 2-axis surface spirit level", ToolCategoryId.POCKET, 0, AppIcons.Straighten),
        SubToolItem("pkt_compass", "Compass", "Magnetic heading & cardinal dial", ToolCategoryId.POCKET, 1, AppIcons.Explore),
        SubToolItem("pkt_flashlight", "Flashlight & SOS", "Instant torch & SOS signal blink", ToolCategoryId.POCKET, 2, AppIcons.FlashlightOn),
        SubToolItem("pkt_breathe", "Focus Breathing", "Box 4-4-4-4 & calm 4-7-8 orb", ToolCategoryId.POCKET, 3, AppIcons.SelfImprovement),
        SubToolItem("pkt_tally", "Habit Tally", "Tap counter with haptic goal ring", ToolCategoryId.POCKET, 4, AppIcons.TouchApp),

        // Scan & Sign Studio
        SubToolItem("scan_ocr", "OCR Text Scanner", "Extract editable text from photo or camera", ToolCategoryId.SCAN_SIGN, 0, AppIcons.DocumentScanner),
        SubToolItem("scan_bill_pdf", "Bill & ID PDF Maker", "Itemized receipt PDF & front/back ID PDF", ToolCategoryId.SCAN_SIGN, 1, AppIcons.Receipt),
        SubToolItem("scan_signature", "Digital Signature Pad", "Draw sign, save PNG & stamp photo", ToolCategoryId.SCAN_SIGN, 2, AppIcons.Draw),

        // VPN Tool
        SubToolItem("vpn_tunnel", "RojKit Shield", "Private encrypted tunnel & IP protection", ToolCategoryId.VPN, 0, AppIcons.VpnLock, requiresOnline = true),
        SubToolItem("vpn_servers", "VPN Server Finder", "Multi-country live ping & DNS shield", ToolCategoryId.VPN, 1, AppIcons.Public, requiresOnline = true),

        // Web2APK Studio
        SubToolItem("web2apk_builder", "Web2APK Builder", "Convert any website URL into a signed APK", ToolCategoryId.WEB2APK, 0, AppIcons.Public),
        SubToolItem("web2apk_design", "Icon & Splash Designer", "Custom app icon, theme color & splash screen", ToolCategoryId.WEB2APK, 1, AppIcons.AutoAwesome),
        SubToolItem("web2apk_behavior", "Web App Controls", "Toolbar, desktop mode, zoom & cache options", ToolCategoryId.WEB2APK, 2, AppIcons.Transform),

        // Dev & API Tools
        SubToolItem("dev_api_tester", "Mini API Tester", "HTTP GET/POST/PUT/DELETE & latency", ToolCategoryId.DEV_TOOLS, 0, AppIcons.Api, requiresOnline = true),
        SubToolItem("dev_json_xml", "JSON & XML Formatter", "Beautify, minify & validate syntax", ToolCategoryId.DEV_TOOLS, 1, AppIcons.Code),

        // Media & APK Tools
        SubToolItem("media_video_compress", "Video Compressor", "Shrink MP4 resolution & bitrate", ToolCategoryId.VIDEO_APK, 0, AppIcons.Movie),
        SubToolItem("media_apk_extractor", "APK Extractor", "Extract & share installed app APKs", ToolCategoryId.VIDEO_APK, 1, AppIcons.AndroidApk),

        // Passport & Insta Grid Studio
        SubToolItem("photo_passport", "Passport Photo Maker", "35×45mm, Visa & A4 print sheet PDF", ToolCategoryId.PHOTO_STUDIO, 0, AppIcons.Badge),
        SubToolItem("photo_insta_grid", "Insta Grid Maker", "Split photo into 3×1, 3×2, 3×3 tiles", ToolCategoryId.PHOTO_STUDIO, 1, AppIcons.GridOn)
    )

    private val groupedByCategory: Map<ToolCategoryId, List<SubToolItem>> = allSubTools.groupBy { it.category }

    fun byCategory(category: ToolCategoryId): List<SubToolItem> =
        groupedByCategory[category] ?: emptyList()
}
