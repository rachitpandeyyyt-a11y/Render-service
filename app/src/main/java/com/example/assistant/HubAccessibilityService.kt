package com.example.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Optional, strictly user-enabled AccessibilityService allowing Anaya to execute
 * requested screen controls (Home, Back, Recents, Notifications, Quick Settings,
 * Screenshot, Lock Screen, Scroll, and Tap visible text/button).
 */
class HubAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No passive scraping or background logging — actions run only on explicit user command.
    }

    override fun onInterrupt() {
        // Nothing ongoing to interrupt.
    }

    override fun onDestroy() {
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

    fun tapByText(target: String): Boolean {
        val needle = target.trim().lowercase()
        if (needle.isEmpty()) return false
        val root = rootInActiveWindow ?: return false
        return try {
            val match = findNodeByText(root, needle) ?: return false
            var clickable: AccessibilityNodeInfo? = match
            while (clickable != null && !clickable.isClickable) {
                clickable = clickable.parent
            }
            (clickable ?: match).performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } finally {
            // Do not crash on recycled nodes on older Android versions.
        }
    }

    private fun findNodeByText(node: AccessibilityNodeInfo, needle: String): AccessibilityNodeInfo? {
        val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        if ((txt.isNotEmpty() && txt.contains(needle)) || (desc.isNotEmpty() && desc.contains(needle))) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeByText(child, needle)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: HubAccessibilityService? = null
            private set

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
