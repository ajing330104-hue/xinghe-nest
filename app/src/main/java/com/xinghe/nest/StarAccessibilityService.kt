package com.xinghe.nest

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

class StarAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: StarAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }

    fun dumpUiTree(): String {
        val root = rootInActiveWindow ?: return JSONObject().put("error", "无法获取当前窗口").toString()
        val arr = JSONArray()
        collectNodes(root, arr, 0)
        return JSONObject()
            .put("packageName", root.packageName?.toString() ?: "")
            .put("count", arr.length())
            .put("nodes", arr)
            .toString()
    }

    private fun collectNodes(node: AccessibilityNodeInfo?, arr: JSONArray, depth: Int) {
        if (node == null || arr.length() >= 80 || depth > 20) return
        val text = node.text?.toString()?.trim() ?: ""
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        val clickable = node.isClickable
        val editable = node.isEditable
        if (text.isNotEmpty() || desc.isNotEmpty() || clickable || editable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val obj = JSONObject()
                .put("text", text)
                .put("desc", desc)
                .put("clickable", clickable)
                .put("editable", editable)
                .put("cx", rect.centerX())
                .put("cy", rect.centerY())
                .put("bounds", "${rect.left},${rect.top},${rect.right},${rect.bottom}")
            arr.put(obj)
        }
        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), arr, depth + 1)
        }
    }

    fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(100L, 2000L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun clickByText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val list = root.findAccessibilityNodeInfosByText(target)
        if (list.isNullOrEmpty()) return false
        for (node in list) {
            var cur: AccessibilityNodeInfo? = node
            while (cur != null) {
                if (cur.isClickable) {
                    return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                cur = cur.parent
            }
        }
        val rect = Rect()
        list[0].getBoundsInScreen(rect)
        return tap(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun inputText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun performSystem(action: String): Boolean {
        return when (action.lowercase()) {
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            else -> false
        }
    }
}
