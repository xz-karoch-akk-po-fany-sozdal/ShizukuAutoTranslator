package com.example.shizukutranslator.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.shizukutranslator.translator.TranslationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TranslationAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    companion object {
        var targetPackages: Set<String> = emptySet()
        var isTranslationActive: Boolean = false
        var lastTranslatedPreview: String = ""
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isTranslationActive || event == null) return
        val pkgName = event.packageName?.toString() ?: return
        if (pkgName == packageName || !targetPackages.contains(pkgName)) return

        val rootNode = rootInActiveWindow ?: return
        traverseAndTranslate(rootNode)
    }

    private fun traverseAndTranslate(node: AccessibilityNodeInfo?) {
        if (node == null) return

        val text = node.text?.toString()
        if (!text.isNullOrBlank() && TranslationManager.shouldTranslate(text)) {
            serviceScope.launch {
                val translated = TranslationManager.translateToRussian(text)
                if (translated != text) {
                    lastTranslatedPreview = "$text -> $translated"
                }
            }
        }

        for (i in 0 until node.childCount) {
            traverseAndTranslate(node.getChild(i))
        }
    }

    override fun onInterrupt() {
        // Служба прервана системой
    }
}
