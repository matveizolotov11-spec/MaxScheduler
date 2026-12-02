package ru.maxscheduler

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.Handler
import android.os.Looper
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect

class MaxAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var stage = 0
    private var lastRun = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        val msg = prefs.getString("pending_message", null) ?: return
        val chat = prefs.getString("pending_chat", "") ?: return
        if (System.currentTimeMillis() - lastRun < 8000) return
        lastRun = System.currentTimeMillis()
        if (rootInActiveWindow == null || stage != 0) return

        val found = findText(rootInActiveWindow, chat)
        if (found != null) {
            found.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            stage = 1
            handler.postDelayed({ processMessage(msg) }, 1800)
        }
    }

    private fun processMessage(msg: String) {
        val root = rootInActiveWindow
        if (root == null) { stage = 0; return }
        val edit = findEditable(root)
        if (edit == null) { stage = 0; return }

        edit.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = android.os.Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, msg)
        }
        val ok = edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("message", msg))
            edit.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }

        handler.postDelayed({
            val currentRoot = rootInActiveWindow
            val currentEdit = currentRoot?.let { findEditable(it) }
            var sent = false

            // Some MAX versions expose the send control as an IME action.
            if (currentEdit != null) {
                sent = currentEdit.performAction(AccessibilityNodeInfo.ACTION_IME_ENTER)
            }

            // Otherwise use the accessible button label or resource id.
            if (!sent && currentRoot != null) {
                val send = findSend(currentRoot)
                if (send != null) sent = clickNodeOrParent(send)
            }

            // Last fallback: the unlabeled send icon is commonly immediately
            // to the right of the message field. Only click a nearby clickable node.
            if (!sent && currentRoot != null && currentEdit != null) {
                val candidate = findRightSideButton(currentRoot, currentEdit)
                if (candidate != null) sent = clickNodeOrParent(candidate)
            }

            if (sent) {
                handler.postDelayed({
                    getSharedPreferences("prefs", MODE_PRIVATE).edit()
                        .remove("pending_message").remove("pending_chat").apply()
                }, 700)
            }
            stage = 0
        }, 1200)
    }

    private fun findText(n: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? {
        if (n == null) return null
        val t = (n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")
        if (t.contains(text, true) && n.isClickable) return n
        for (i in 0 until n.childCount) {
            val found = findText(n.getChild(i), text)
            if (found != null) return found
        }
        return null
    }

    private fun findEditable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isEditable) return n
        for (i in 0 until n.childCount) {
            val found = findEditable(n.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findSend(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        val t = ((n.text?.toString() ?: "") + " " +
            (n.contentDescription?.toString() ?: "") + " " +
            (n.viewIdResourceName ?: "")).lowercase()
        if (n.isClickable && (t.contains("отправ") || t.contains("send") ||
                t.contains("message_send") || t.contains("send_button"))) return n
        for (i in 0 until n.childCount) {
            val found = findSend(n.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findRightSideButton(
        root: AccessibilityNodeInfo,
        edit: AccessibilityNodeInfo
    ): AccessibilityNodeInfo? {
        val editRect = Rect()
        edit.getBoundsInScreen(editRect)
        var best: AccessibilityNodeInfo? = null
        var bestScore = Int.MAX_VALUE

        fun visit(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.isClickable && node !== edit) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val sameRow = kotlin.math.abs(rect.centerY() - editRect.centerY()) < editRect.height()
                val toRight = rect.left >= editRect.right - 8
                val close = rect.left - editRect.right < editRect.height() * 2
                if (!rect.isEmpty && sameRow && toRight && close) {
                    val score = (rect.left - editRect.right) + kotlin.math.abs(rect.centerY() - editRect.centerY())
                    if (score < bestScore) {
                        best = node
                        bestScore = score
                    }
                }
            }
            for (i in 0 until node.childCount) visit(node.getChild(i))
        }
        visit(root)
        return best
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        repeat(4) {
            if (current == null) return false
            if (current!!.isClickable &&
                current!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            current = current!!.parent
        }
        return false
    }

    override fun onInterrupt() {}
}
