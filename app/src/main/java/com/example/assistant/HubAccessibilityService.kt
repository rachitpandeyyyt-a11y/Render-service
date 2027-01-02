package com.example.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Optional, strictly user-enabled AccessibilityService allowing Anaya to execute
 * requested screen controls (Home, Back, Recents, Notifications, Quick Settings,
 * Screenshot, Lock Screen, Scroll, Swipe, Tap visible text) AND display an optional
 * draggable floating rose-gold quick-control bubble via TYPE_ACCESSIBILITY_OVERLAY
 * (no SYSTEM_ALERT_WINDOW permission required).
 */
class HubAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var bubbleRoot: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: LinearLayout? = null
    private var isExpanded = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WindowManager::class.java)
        if (isFloatingBubbleEnabled(this)) {
            mainHandler.post { showFloatingBubble() }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No passive scraping or background logging — actions run only on explicit user command.
    }

    override fun onInterrupt() {
        // Nothing ongoing to interrupt.
    }

    override fun onDestroy() {
        removeFloatingBubble()
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun performHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun performBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun performRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun performNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun performQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun performScreenshot(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun performLockScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }

    fun performScroll(down: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels * 0.5f
        val startY = if (down) metrics.heightPixels * 0.75f else metrics.heightPixels * 0.28f
        val endY = if (down) metrics.heightPixels * 0.25f else metrics.heightPixels * 0.75f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun performSwipe(left: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val cy = metrics.heightPixels * 0.5f
        val startX = if (left) metrics.widthPixels * 0.82f else metrics.widthPixels * 0.18f
        val endX = if (left) metrics.widthPixels * 0.18f else metrics.widthPixels * 0.82f
        val path = Path().apply {
            moveTo(startX, cy)
            lineTo(endX, cy)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun performTapAt(x: Float, y: Float): Boolean {
        if (x <= 0f || y <= 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun tapByText(target: String): Boolean {
        val needle = target.trim().lowercase()
        if (needle.isEmpty()) return false
        if (needle in setOf("first", "first video", "pehla", "pehla video", "1st", "1st video")) {
            return tapFirstContentItemNow()
        }
        val root = activeRootNode() ?: return false
        val match = findNodeByText(root, needle, exact = true)
            ?: findNodeByText(root, needle, exact = false)
            ?: return false
        return clickNodeOrGesture(match)
    }

    fun typeText(
        text: String,
        submitSearch: Boolean = true,
        autoOpenSearchIcon: Boolean = true
    ): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val root = activeRootNode() ?: return false
        val editable = findEditableNode(root)
        if (editable != null) {
            return fillAndSubmitNode(editable, clean, submitSearch)
        }
        if (autoOpenSearchIcon) {
            val searchTrigger = findSearchTriggerNode(root)
            if (searchTrigger != null && clickNodeOrGesture(searchTrigger)) {
                mainHandler.postDelayed({
                    val nextRoot = activeRootNode() ?: return@postDelayed
                    val nextEdit = findEditableNode(nextRoot)
                    if (nextEdit != null) {
                        fillAndSubmitNode(nextEdit, clean, submitSearch)
                    }
                }, 550L)
                return true
            }
        }
        return false
    }

    fun openAppAndSearch(query: String, delayMs: Long = 1050L) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        mainHandler.postDelayed({
            val typed = typeText(clean, submitSearch = true, autoOpenSearchIcon = true)
            if (!typed) {
                mainHandler.postDelayed({
                    typeText(clean, submitSearch = true, autoOpenSearchIcon = true)
                }, 900L)
            }
        }, delayMs)
    }

    fun tapFirstYouTubeVideoDelayed(query: String, delayMs: Long = 1550L) {
        val qTokens = query.trim().lowercase().split(Regex("""\s+""")).filter { it.length >= 3 }
        mainHandler.postDelayed({
            val tapped = tapFirstContentItemNow(qTokens)
            if (!tapped) {
                mainHandler.postDelayed({
                    tapFirstContentItemNow(qTokens)
                }, 1100L)
            }
        }, delayMs)
    }

    private fun tapFirstContentItemNow(queryTokens: List<String> = emptyList()): Boolean {
        val root = activeRootNode() ?: return false
        val minTop = (resources.displayMetrics.heightPixels * 0.16f).toInt()
        val maxBottom = (resources.displayMetrics.heightPixels * 0.85f).toInt()
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectClickableContentCandidates(root, minTop, maxBottom, candidates)
        if (candidates.isEmpty()) return false
        val preferred = if (queryTokens.isNotEmpty()) {
            candidates.firstOrNull { node ->
                val combined = collectSubtreeText(node).lowercase()
                queryTokens.any { combined.contains(it) }
            }
        } else null
        return clickNodeOrGesture(preferred ?: candidates.first())
    }

    private fun collectClickableContentCandidates(
        node: AccessibilityNodeInfo,
        minTop: Int,
        maxBottom: Int,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        val rect = android.graphics.Rect()
        node.getBoundsInScreen(rect)
        if (node.isClickable && node.isVisibleToUser &&
            !node.isEditable &&
            rect.top >= minTop && rect.bottom <= maxBottom &&
            rect.width() >= dp(140) && rect.height() >= dp(72)
        ) {
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val cls = node.className?.toString()?.lowercase().orEmpty()
            if (!cls.contains("edittext") && !viewId.contains("search_bar") && !viewId.contains("toolbar")) {
                out.add(node)
                return
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectClickableContentCandidates(child, minTop, maxBottom, out)
        }
    }

    private fun collectSubtreeText(node: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        node.text?.let { sb.append(it).append(' ') }
        node.contentDescription?.let { sb.append(it).append(' ') }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            sb.append(collectSubtreeText(child))
            if (sb.length > 320) break
        }
        return sb.toString()
    }

    private fun fillAndSubmitNode(
        editable: AccessibilityNodeInfo,
        text: String,
        submitSearch: Boolean
    ): Boolean {
        editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        editable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = android.os.Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!setOk) return false
        if (submitSearch) {
            mainHandler.postDelayed({
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sent = editable.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                    if (sent) return@postDelayed
                }
                val rootNow = activeRootNode() ?: return@postDelayed
                val submitBtn = findSubmitSearchButton(rootNow)
                if (submitBtn != null) {
                    clickNodeOrGesture(submitBtn)
                }
            }, 220L)
        }
        return true
    }

    private fun activeRootNode(): AccessibilityNodeInfo? {
        rootInActiveWindow?.let { return it }
        return windows?.firstOrNull { it.isActive }?.root
    }

    private fun clickNodeOrGesture(node: AccessibilityNodeInfo): Boolean {
        var clickable: AccessibilityNodeInfo? = node
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        val clicked = (clickable ?: node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (clicked) return true
        val rect = android.graphics.Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            return performTapAt(rect.exactCenterX(), rect.exactCenterY())
        }
        return false
    }

    private fun findEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val cls = node.className?.toString()?.lowercase().orEmpty()
        if ((node.isEditable || cls.contains("edittext")) && node.isVisibleToUser) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditableNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun findSearchTriggerNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isVisibleToUser) {
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val txt = node.text?.toString()?.lowercase().orEmpty()
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val isSearch = desc.contains("search") || desc.contains("khoj") ||
                txt == "search" || viewId.contains("search")
            if (isSearch && (node.isClickable || node.parent?.isClickable == true)) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSearchTriggerNode(child)
            if (found != null) return found
        }
        return null
    }

    private fun findSubmitSearchButton(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && node.isClickable) {
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val cls = node.className?.toString()?.lowercase().orEmpty()
            if (!cls.contains("edittext") && (
                    viewId.contains("search_go") ||
                        viewId.contains("submit") ||
                        desc == "search" ||
                        desc.contains("submit")
                    )
            ) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findSubmitSearchButton(child)
            if (found != null) return found
        }
        return null
    }

    private fun findNodeByText(
        node: AccessibilityNodeInfo,
        needle: String,
        exact: Boolean
    ): AccessibilityNodeInfo? {
        val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        val matched = if (exact) {
            txt == needle || desc == needle
        } else {
            (txt.isNotEmpty() && txt.contains(needle)) || (desc.isNotEmpty() && desc.contains(needle))
        }
        if (matched && node.isVisibleToUser) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeByText(child, needle, exact)
            if (found != null) return found
        }
        return null
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    @SuppressLint("ClickableViewAccessibility")
    fun showFloatingBubble() {
        mainHandler.post {
            if (bubbleRoot != null) return@post
            val wm = windowManager ?: return@post

            val container = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            // Expandable quick-control pill panel
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                visibility = View.GONE
                setPadding(dp(8), dp(6), dp(8), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(Color.parseColor("#E61F0E22"))
                    setStroke(dp(1), Color.parseColor("#F472B6"))
                }
            }

            val actions: List<Pair<String, () -> Unit>> = listOf(
                "Anaya AI" to {
                    collapsePanel()
                    openAnayaApp()
                },
                "Back" to {
                    collapsePanel()
                    performBack()
                },
                "Home" to {
                    collapsePanel()
                    performHome()
                },
                "Shot" to {
                    collapsePanel()
                    mainHandler.postDelayed({ performScreenshot() }, 180L)
                },
                "↓" to {
                    collapsePanel()
                    performScroll(down = true)
                },
                "✕" to {
                    setFloatingBubbleEnabled(this@HubAccessibilityService, false)
                }
            )

            actions.forEach { (label, onClick) ->
                val chip = TextView(this).apply {
                    text = label
                    setTextColor(Color.parseColor("#FDF2F8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    minWidth = dp(40)
                    minHeight = dp(40)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(18).toFloat()
                        setColor(Color.parseColor(if (label == "Anaya AI") "#DB2777" else "#381B3F"))
                    }
                    setOnClickListener { onClick() }
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(4)
                }
                panel.addView(chip, lp)
            }

            // Draggable Anaya AI sparkle orb
            val orb = TextView(this).apply {
                text = "✦"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
                contentDescription = "Anaya AI floating quick control"
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        Color.parseColor("#F472B6"),
                        Color.parseColor("#C084FC")
                    )
                ).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(2), Color.parseColor("#FCE7F3"))
                }
                elevation = dp(6).toFloat()
            }

            val orbLp = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginStart = dp(6)
            }

            container.addView(panel)
            container.addView(orb, orbLp)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = dp(12)
                y = resources.displayMetrics.heightPixels / 3
            }

            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var moved = false

            orb.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        downY = event.rawY
                        startX = params.x
                        startY = params.y
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downX
                        val dy = event.rawY - downY
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                        if (moved) {
                            params.x = (startX - dx.toInt()).coerceAtLeast(0)
                            params.y = (startY + dy.toInt()).coerceIn(dp(48), resources.displayMetrics.heightPixels - dp(120))
                            runCatching { wm.updateViewLayout(container, params) }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            togglePanel()
                        }
                        true
                    }
                    else -> false
                }
            }

            runCatching {
                wm.addView(container, params)
                bubbleRoot = container
                bubbleParams = params
                panelView = panel
                isExpanded = false
            }
        }
    }

    private fun togglePanel() {
        isExpanded = !isExpanded
        panelView?.visibility = if (isExpanded) View.VISIBLE else View.GONE
    }

    private fun collapsePanel() {
        isExpanded = false
        panelView?.visibility = View.GONE
    }

    private fun openAnayaApp() {
        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
        }
    }

    fun removeFloatingBubble() {
        mainHandler.post {
            val view = bubbleRoot ?: return@post
            runCatching { windowManager?.removeView(view) }
            bubbleRoot = null
            bubbleParams = null
            panelView = null
            isExpanded = false
        }
    }

    companion object {
        private const val PREFS_NAME = "anaya_bg_prefs"
        private const val KEY_BUBBLE_ENABLED = "floating_bubble_enabled"

        @Volatile
        var instance: HubAccessibilityService? = null
            private set

        private val _bubbleEnabledFlow = MutableStateFlow(false)
        val bubbleEnabledFlow: StateFlow<Boolean> = _bubbleEnabledFlow.asStateFlow()

        fun isFloatingBubbleEnabled(context: Context): Boolean {
            val enabled = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_BUBBLE_ENABLED, false)
            _bubbleEnabledFlow.value = enabled
            return enabled
        }

        fun setFloatingBubbleEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BUBBLE_ENABLED, enabled)
                .apply()
            _bubbleEnabledFlow.value = enabled
            if (enabled) {
                instance?.showFloatingBubble()
            } else {
                instance?.removeFloatingBubble()
            }
        }

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            return runCatching {
                val expected = ComponentName(context, HubAccessibilityService::class.java)
                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ).orEmpty()
                val splitter = TextUtils.SimpleStringSplitter(':')
                splitter.setString(enabledServices)
                while (splitter.hasNext()) {
                    val component = ComponentName.unflattenFromString(splitter.next())
                    if (component == expected) return@runCatching true
                }
                false
            }.getOrDefault(false)
        }
    }
}
