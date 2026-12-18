package com.iqrali.reader

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.graphics.Color
import android.net.Uri
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private lateinit var input: EditText
    private lateinit var status: TextView
    private var rate = 1.0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        buildUi()
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(13, 20, 38))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        fun label(text: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color); gravity = Gravity.CENTER; setPadding(0, 8, 0, 8)
        }
        content.addView(label("اقرأ لي", 30f))
        content.addView(label("حدّد النص… ودعنا نقرأه لك", 17f, Color.LTGRAY))
        status = label("جاهز للقراءة", 14f, Color.rgb(126, 220, 180))
        content.addView(status)
        input = EditText(this).apply {
            hint = "الصق النص هنا، أو شاركه مع اقرأ لي من أي تطبيق…"
            textSize = 18f; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            gravity = Gravity.TOP or Gravity.RIGHT; minLines = 7
            setPadding(16, 16, 16, 16); setBackgroundColor(Color.rgb(29, 39, 61))
        }
        content.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 18 })
        val speak = Button(this).apply { text = "▶ اقرأ النص"; setOnClickListener { speakText(input.text.toString()) } }
        content.addView(speak, fullWidth())
        val pause = Button(this).apply { text = "Ⅱ إيقاف مؤقت / إيقاف"; setOnClickListener { tts?.stop(); status.text = "تم إيقاف القراءة" } }
        content.addView(pause, fullWidth())
        val open = Button(this).apply { text = "فتح ملف نصي"; setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "text/*"; addCategory(Intent.CATEGORY_OPENABLE) }
            startActivityForResult(i, 41)
        } }
        content.addView(open, fullWidth())
        val speedLabel = label("سرعة القراءة", 15f, Color.LTGRAY); content.addView(speedLabel)
        val speed = SeekBar(this).apply { max = 15; progress = 5; setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) { rate = 0.5f + p / 10f; tts?.setSpeechRate(rate) }
            override fun onStartTrackingTouch(s: SeekBar?) {}; override fun onStopTrackingTouch(s: SeekBar?) {}
        }) }
        content.addView(speed, fullWidth())
        content.addView(label("التشغيل من التطبيقات الأخرى", 19f))
        val access = Button(this).apply { text = "1 ـ تفعيل خدمة تحديد وقراءة النص"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        content.addView(access, fullWidth())
        val overlay = Button(this).apply { text = "2 ـ تفعيل الزر العائم"; setOnClickListener {
            if (!Settings.canDrawOverlays(this@MainActivity)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            else startService(Intent(this@MainActivity, FloatingReaderService::class.java))
        } }
        content.addView(overlay, fullWidth())
        content.addView(label("ملاحظة: بعض التطبيقات لا تسمح للنظام بكشف النص المحدد. النصوص داخل الصور تحتاج إلى OCR، وسيضاف دعمها في مرحلة لاحقة.", 13f, Color.LTGRAY))
        scroll.addView(content); root.addView(scroll); setContentView(root)
    }

    private fun fullWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 7 }
    override fun onInit(result: Int) {
        ready = result == TextToSpeech.SUCCESS
        if (ready) {
            val ar = tts?.setLanguage(Locale("ar"))
            runOnUiThread { status.text = if (ar == TextToSpeech.LANG_MISSING_DATA || ar == TextToSpeech.LANG_NOT_SUPPORTED) "محرك العربية غير متوفر؛ اختر صوتاً عربياً من إعدادات الهاتف" else "محرك القراءة جاهز — الصوت حسب الأصوات المثبتة على الهاتف" }
        }
    }
    private fun speakText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) { status.text = "أضف نصاً أولاً أو حدّد نصاً من تطبيق آخر"; return }
        if (!ready) { status.text = "محرك الصوت لم يجهز بعد"; return }
        tts?.setSpeechRate(rate); tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "iqra-main")
        status.text = "جارٍ قراءة النص"
    }
    private fun handleIntent(i: Intent?) {
        val shared = i?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        if (!shared.isNullOrBlank() && ::input.isInitialized) input.setText(shared)
        if (i?.action == Intent.ACTION_PROCESS_TEXT) {
            val selected = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
            if (::input.isInitialized) input.setText(selected)
        }
    }
    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) data?.data?.let { uri ->
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { input.setText(it.readText()) }
        }
    }
    override fun onDestroy() { tts?.stop(); tts?.shutdown(); tts = null; super.onDestroy() }
}
