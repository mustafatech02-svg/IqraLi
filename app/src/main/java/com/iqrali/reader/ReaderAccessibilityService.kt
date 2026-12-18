package com.iqrali.reader

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import java.util.Locale

/** Reads text-selection events only when the foreground app exposes selected text to Accessibility. */
class ReaderAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var lastText = ""
    override fun onServiceConnected() { super.onServiceConnected(); tts = TextToSpeech(this, this) }
    override fun onInit(status: Int) { ready = status == TextToSpeech.SUCCESS; if (ready) tts?.setLanguage(Locale("ar")) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) return
        val node = event.source
        val full = node?.text?.toString().orEmpty()
        val selected = if (full.isNotBlank() && event.fromIndex >= 0 && event.toIndex > event.fromIndex && event.toIndex <= full.length)
            full.substring(event.fromIndex, event.toIndex) else event.text?.joinToString(" ")?.trim().orEmpty()
        node?.recycle()
        val clean = selected.trim()
        if (clean.length < 2 || clean == lastText) return
        lastText = clean
        if (ready) tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "iqra-selection")
    }
    override fun onInterrupt() { tts?.stop() }
    override fun onDestroy() { tts?.stop(); tts?.shutdown(); tts = null; super.onDestroy() }
}
