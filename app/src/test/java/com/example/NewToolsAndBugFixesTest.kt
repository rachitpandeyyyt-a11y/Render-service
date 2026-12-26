package com.example

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.model.ToolCatalog
import com.example.model.ToolCategoryId
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageToolsScreen
import com.example.ui.screens.ImageWatermarkSection
import com.example.ui.screens.ScanSignStudioScreen
import com.example.ui.theme.RojKitTheme
import com.example.util.CalcEngine
import com.example.util.DocumentAndImageHelpers
import com.example.util.ExtraCalcEngine
import com.example.util.SignatureStroke
import com.example.util.WatermarkPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewToolsAndBugFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `calcEngine prevents duplicate decimals and evaluates mobile percent and trig accurately`() {
        assertTrue(CalcEngine.canAppendDecimal(""))
        assertTrue(CalcEngine.canAppendDecimal("12+"))
        assertFalse(CalcEngine.canAppendDecimal("3.14"))
        assertTrue(CalcEngine.canAppendDecimal("3.14+5"))

        assertEquals(0.1, CalcEngine.evaluateExpression("10%") ?: -1.0, 1e-6)
        assertEquals(20.0, CalcEngine.evaluateExpression("200*10%") ?: -1.0, 1e-6)
        assertEquals(55.0, CalcEngine.evaluateExpression("50+10%") ?: -1.0, 1e-6)
        assertEquals(45.0, CalcEngine.evaluateExpression("50-10%") ?: -1.0, 1e-6)

        assertEquals(0.5, CalcEngine.evaluateExpression("sin(30)", useDegrees = true) ?: -1.0, 1e-6)
        assertEquals(1.0, CalcEngine.evaluateExpression("e^0", useDegrees = true) ?: -1.0, 1e-6)
        assertEquals("3.14", CalcEngine.formatNumber(3.14))
        assertEquals("42", CalcEngine.formatNumber(42.0))
    }

    @Test
    fun `all 12 extra calculators produce exact results`() {
        val pct = ExtraCalcEngine.calcPercentage(25.0, 200.0)
        assertEquals(50.0, pct.xPercentOfY, 1e-6)
        assertEquals(12.5, pct.xIsPercentOfY, 1e-6)

        val cgpa = ExtraCalcEngine.calcCgpa(8.0)
        assertEquals(76.0, cgpa.percentage, 1e-6)
        assertEquals(3.2, cgpa.gpa4Scale, 1e-6)

        val fuel = ExtraCalcEngine.calcFuel(150.0, 15.0, 100.0, 2)!!
        assertEquals(10.0, fuel.litresNeeded, 1e-6)
        assertEquals(1000.0, fuel.totalCost, 1e-6)
        assertEquals(500.0, fuel.costPerRider, 1e-6)

        val gold = ExtraCalcEngine.calcGold(10.0, 24, 70000.0, 10.0)
        assertEquals(70000.0, gold.goldValue, 1e-6)
        assertEquals(7000.0, gold.makingCharge, 1e-6)
        assertEquals(2310.0, gold.gst3, 1e-6)
        assertEquals(79310.0, gold.grandTotal, 1e-6)

        val sdt = ExtraCalcEngine.solveSdt(speed = 60.0, distance = 180.0, time = null)!!
        assertEquals(3.0, sdt.timeHours, 1e-6)

        val dateDiff = ExtraCalcEngine.calcDateDiff(2026, 1, 1, 2026, 1, 8, 10)!!
        assertEquals(7L, dateDiff.totalDays)
        assertEquals(1L, dateDiff.weeks)
        assertEquals("2026-01-11", dateDiff.targetPlusDays)

        val ratio = ExtraCalcEngine.calcRatio(12, 16, 6.0)
        assertEquals(3L, ratio.simpA)
        assertEquals(4L, ratio.simpB)
        assertEquals(8.0, ratio.missingD ?: 0.0, 1e-6)

        val quad = ExtraCalcEngine.solveQuadratic(1.0, -5.0, 6.0)!!
        assertEquals("3", quad.root1)
        assertEquals("2", quad.root2)

        val ohms = ExtraCalcEngine.solveOhms(v = 12.0, i = 2.0, r = null, p = null)!!
        assertEquals(6.0, ohms.resistance, 1e-6)
        assertEquals(24.0, ohms.power, 1e-6)
        assertNull(ExtraCalcEngine.solveOhms(v = 12.0, i = null, r = null, p = null))

        val be = ExtraCalcEngine.calcBreakEven(1000.0, 30.0, 50.0)!!
        assertEquals(50.0, be.breakEvenUnits, 1e-6)

        assertEquals(6L, ExtraCalcEngine.gcd(54, 24))
        assertEquals(72L, ExtraCalcEngine.lcm(18, 24))
        assertEquals(listOf(2L, 2L, 3L), ExtraCalcEngine.primeFactors(12))
        assertEquals("120", ExtraCalcEngine.factorialSafe(5))
    }

    @Test
    fun `image coordinate mapping color formatting signature and watermark helpers work`() {
        // Box 200x400 with bitmap 200x200 (centered at y 100..300)
        assertNull(DocumentAndImageHelpers.mapFitViewPointToBitmapPixel(100f, 50f, 200f, 400f, 200, 200))
        val center = DocumentAndImageHelpers.mapFitViewPointToBitmapPixel(100f, 200f, 200f, 400f, 200, 200)
        assertNotNull(center)
        assertTrue(abs(center!!.first - 100) <= 1)
        assertTrue(abs(center.second - 100) <= 1)

        val redInfo = DocumentAndImageHelpers.formatColorDetails(AndroidColor.RED)
        assertEquals("#FF0000", redInfo.hex)
        assertEquals("rgb(255, 0, 0)", redInfo.rgb)
        assertEquals("hsl(0°, 100%, 50%)", redInfo.hsl)

        val sig = DocumentAndImageHelpers.renderSignatureBitmap(
            strokes = listOf(SignatureStroke(listOf(10f to 10f, 90f to 90f), AndroidColor.BLACK, 6f)),
            widthPx = 200,
            heightPx = 120
        )
        assertNotNull(sig)
        assertEquals(200, sig!!.width)

        val base = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.BLUE)
        }
        val stamped = DocumentAndImageHelpers.stampSignatureOnBitmap(base, sig, 0.5f, 0.5f)
        assertEquals(200, stamped.width)

        val watermarked = DocumentAndImageHelpers.renderWatermarkedBitmap(
            source = base,
            watermarkText = "ROJKIT",
            colorArgb = AndroidColor.WHITE,
            alphaFraction = 0.8f,
            sizeFraction = 0.1f,
            rotationDeg = -25f,
            placement = WatermarkPlacement.CENTER
        )
        assertEquals(200, watermarked.width)

        val palette = DocumentAndImageHelpers.extractDominantPalette(base, maxColors = 4)
        assertTrue(palette.isNotEmpty())
    }

    @Test
    fun `tool catalog exposes scan sign suite, new image tools, and 12 calculators`() {
        assertTrue(ToolCategoryId.entries.contains(ToolCategoryId.SCAN_SIGN))
        assertEquals(3, ToolCatalog.byCategory(ToolCategoryId.SCAN_SIGN).size)
        assertTrue(ToolCatalog.byCategory(ToolCategoryId.IMAGE).any { it.id == "img_color_picker" })
        assertTrue(ToolCatalog.byCategory(ToolCategoryId.IMAGE).any { it.id == "img_watermark" })
        assertEquals(15, ToolCatalog.byCategory(ToolCategoryId.CALCULATOR).size)
    }

    @Test
    fun `calculator screen switches to 12+ tools tab and renders new calculators`() {
        composeRule.setContent {
            RojKitTheme(darkTheme = false) {
                CalculatorScreen(
                    initialTab = 2,
                    history = emptyList(),
                    isFavorite = false,
                    onBack = {},
                    onToggleFavorite = {},
                    onSaveHistory = { _, _ -> },
                    onClearHistory = {}
                )
            }
        }
        composeRule.onNodeWithTag("calc_tab_2").assertIsDisplayed()
        composeRule.onNodeWithTag("extra_calculators_list").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_calc_percent").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_calc_cgpa").performScrollTo().performClick()
    }

    @Test
    fun `scan sign studio screen renders OCR, Bill ID PDF, and Signature tabs`() {
        composeRule.setContent {
            RojKitTheme(darkTheme = false) {
                ScanSignStudioScreen(
                    initialTab = 0,
                    isFavorite = false,
                    onSavePngToGallery = { _, _, _ -> Result.failure(IllegalStateException("Test")) },
                    onBack = {},
                    onToggleFavorite = {}
                )
            }
        }
        composeRule.onNodeWithTag("ocr_scanner_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("ocr_pick_photo_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("ocr_camera_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("scansign_tab_1").performClick()
        composeRule.onNodeWithTag("bill_id_pdf_tab").performScrollToNode(hasTestTag("generate_bill_pdf_btn"))
        composeRule.onNodeWithTag("generate_bill_pdf_btn").assertIsDisplayed()

        composeRule.onNodeWithTag("scansign_tab_2").performClick()
        composeRule.onNodeWithTag("signature_pad_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("signature_canvas").assertIsDisplayed()
    }

    @Test
    fun `image tools screen renders watermark and color picker tabs`() {
        composeRule.setContent {
            RojKitTheme(darkTheme = false) {
                ImageToolsScreen(
                    initialTab = 5,
                    isFavorite = false,
                    onRemoveBackgroundOnDevice = { Result.failure(IllegalStateException("Test")) },
                    onBack = {},
                    onToggleFavorite = {}
                )
            }
        }
        composeRule.onNodeWithText("Color Picker from Image").assertIsDisplayed()
        composeRule.onNodeWithTag("image_tab_6").performScrollTo().performClick()
        composeRule.onNodeWithText("Photo Watermark Studio").assertIsDisplayed()
    }

    @Test
    fun `image watermark section renders controls when photo is loaded`() {
        val sample = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.CYAN)
        }
        composeRule.setContent {
            RojKitTheme(darkTheme = false) {
                ImageWatermarkSection(
                    sourceBitmap = sample,
                    onSaveToGallery = { _, _, _ -> Result.failure(IllegalStateException("Test")) },
                    onPickPhoto = {}
                )
            }
        }
        composeRule.onNodeWithTag("watermark_text_input").assertIsDisplayed()
        composeRule.onNodeWithTag("watermark_save_btn").assertExists()
    }

    @Test
    fun `home screen renders new scan sign and vpn bottom row cleanly`() {
        composeRule.setContent {
            RojKitTheme(darkTheme = false) {
                HomeScreen(
                    searchQuery = "",
                    hasUnreadNotifications = false,
                    onSearchChange = {},
                    onOpenNotifications = {},
                    onOpenSettings = {},
                    onOpenPremium = {},
                    onOpenChat = {},
                    onViewAllTools = {},
                    onOpenCategory = { _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("home_lazy_column").performScrollToNode(
            hasTestTag("grid_tool_scan_sign")
        )
        composeRule.onNodeWithTag("grid_tool_scan_sign").assertIsDisplayed()
        composeRule.onNodeWithTag("grid_tool_vpn").assertIsDisplayed()
    }
}
