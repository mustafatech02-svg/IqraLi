package com.iqrali.reader

import android.accessibilityservice.AccessibilityService
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * Reads the exact text range selected by the user in apps that expose
 * Android text-selection accessibility events. This is the same Android
 * accessibility mechanism used by screen-reading/select-to-speak features.
 */
class ReaderAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var lastSpoken = ""
    private var lastEventAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            // Keep the engine's system language when possible; fall back to Arabic.
            val current = Locale.getDefault()
            val result = tts?.setLanguage(current)
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale("ar"))
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) return

        val selected = extractSelection(event).trim()
        if (selected.length < 2) return

        val now = System.currentTimeMillis()
        // Ignore duplicate accessibility events emitted by some apps for one selection.
        if (selected == lastSpoken && now - lastEventAt < 1200L) return
        lastSpoken = selected
        lastEventAt = now

        if (ready) {
            tts?.speak(selected, TextToSpeech.QUEUE_FLUSH, null, "iqra-selection-$now")
        }
    }

    private fun extractSelection(event: AccessibilityEvent): String {
        var node: AccessibilityNodeInfo? = null
        try {
            node = event.source
            val fullText = node?.text?.toString().orEmpty()
            val start = event.fromIndex
            val end = event.toIndex
            if (fullText.isNotBlank() && start >= 0 && end > start && end <= fullText.length) {
                return fullText.substring(start, end)
            }
            // Many apps report only the selected fragment in event.text.
            return event.text?.joinToString(" ")?.toString().orEmpty()
        } finally {
            node?.recycle()
        }
    }

    override fun onInterrupt() {
        tts?.stop()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
