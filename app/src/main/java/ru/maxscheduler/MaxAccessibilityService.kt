package ru.maxscheduler

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.Handler
import android.os.Looper
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

class MaxAccessibilityService : AccessibilityService() {
    private val handler=Handler(Looper.getMainLooper())
    private var stage=0
    private var lastRun=0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val p=getSharedPreferences("prefs",MODE_PRIVATE)
        val msg=p.getString("pending_message",null) ?: return
        val chat=p.getString("pending_chat","") ?: return
        if(System.currentTimeMillis()-lastRun < 8000) return
        lastRun=System.currentTimeMillis()
        if(rootInActiveWindow==null) return
        if(stage==0) {
            val found=findText(rootInActiveWindow,chat)
            if(found!=null) { found.performAction(AccessibilityNodeInfo.ACTION_CLICK); stage=1; handler.postDelayed({processMessage(msg)},1800) }
            else {
                // If no visible chat title match, leave it pending rather than risk sending to the wrong conversation.
            }
        }
    }

    private fun processMessage(msg:String) {
        val root=rootInActiveWindow ?: return
        val edit=findEditable(root)
        if(edit==null) { stage=0; return }
        edit.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args=android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,msg) }
        val ok=edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args)
        if(!ok) {
            val cm=getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("message",msg))
            edit.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }
        handler.postDelayed({
            val r=rootInActiveWindow ?: return@postDelayed
            val send=findSend(r)
            if(send!=null) {
                send.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                getSharedPreferences("prefs",MODE_PRIVATE).edit().remove("pending_message").remove("pending_chat").apply()
            }
            stage=0
        },900)
    }

    private fun findText(n:AccessibilityNodeInfo?, text:String):AccessibilityNodeInfo? {
        if(n==null) return null
        val t=(n.text?.toString() ?: "")+" "+(n.contentDescription?.toString() ?: "")
        if(t.contains(text,true) && n.isClickable) return n
        for(i in 0 until n.childCount) { val x=findText(n.getChild(i),text); if(x!=null) return x }
        return null
    }
    private fun findEditable(n:AccessibilityNodeInfo?):AccessibilityNodeInfo? {
        if(n==null) return null
        if(n.isEditable) return n
        for(i in 0 until n.childCount) { val x=findEditable(n.getChild(i)); if(x!=null) return x }
        return null
    }
    private fun findSend(n:AccessibilityNodeInfo?):AccessibilityNodeInfo? {
        if(n==null) return null
        val t=((n.text?.toString() ?: "")+" "+(n.contentDescription?.toString() ?: "")).lowercase()
        if(n.isClickable && (t.contains("отправ") || t.contains("send"))) return n
        for(i in 0 until n.childCount) { val x=findSend(n.getChild(i)); if(x!=null) return x }
        return null
    }
    override fun onInterrupt() {}
}
