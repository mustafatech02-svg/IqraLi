package com.iqrali.reader

import android.app.*
import android.content.Intent
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.*
import android.widget.Toast
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class ScreenSelectionService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var selector: SelectionView? = null
    private var overlay: WindowManager? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var width = 0
    private var height = 0
    private var density = 1

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotification()
        val code = intent?.getIntExtra("resultCode", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra("projectionData", Intent::class.java) else @Suppress("DEPRECATION") intent?.getParcelableExtra("projectionData")
        if (code != Activity.RESULT_OK || data == null) { stopSelf(); return START_NOT_STICKY }
        val metrics = resources.displayMetrics
        width = metrics.widthPixels; height = metrics.heightPixels; density = metrics.densityDpi
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(code, data)
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, main)
        display = projection?.createVirtualDisplay("IqraLiCapture", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, main)
        showSelector()
        return START_NOT_STICKY
    }

    private fun createNotification() {
        val channel = "iqra_capture"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(channel, "تحديد الشاشة", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channel) else Notification.Builder(this)
        startForeground(731, notification.setContentTitle("اقرأ لي").setContentText("اختر منطقة النص على الشاشة").setSmallIcon(android.R.drawable.ic_menu_view).build())
    }

    private fun showSelector() {
        overlay = getSystemService(WINDOW_SERVICE) as WindowManager
        selector = SelectionView(this) { rect ->
            overlay?.removeView(selector)
            selector = null
            main.postDelayed({ captureAndRead(rect) }, 350)
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(width, height, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START }
        overlay?.addView(selector, params)
    }

    private fun captureAndRead(rect: Rect) {
        try {
            val image = reader?.acquireLatestImage()
            if (image == null) { showMessage("تعذر التقاط الشاشة، حاول مرة أخرى"); stopSelf(); return }
            val bitmap = imageToBitmap(image)
            image.close()
            val left = rect.left.coerceIn(0, bitmap.width - 1)
            val top = rect.top.coerceIn(0, bitmap.height - 1)
            val right = rect.right.coerceIn(left + 1, bitmap.width)
            val bottom = rect.bottom.coerceIn(top + 1, bitmap.height)
            val crop = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
            bitmap.recycle()
            worker.execute { runOcr(crop) }
        } catch (e: Exception) {
            showMessage("حدث خطأ أثناء قراءة المنطقة المحددة")
            stopSelf()
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val padded = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(buffer)
        val result = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        padded.recycle()
        return result
    }

    private fun runOcr(bitmap: Bitmap) {
        try {
            val base = File(filesDir, "tesseract")
            val tessdata = File(base, "tessdata")
            tessdata.mkdirs()
            listOf("ara.traineddata", "eng.traineddata").forEach { name ->
                val target = File(tessdata, name)
                if (!target.exists()) assets.open(name).use { input -> FileOutputStream(target).use { input.copyTo(it) } }
            }
            val api = TessBaseAPI()
            if (!api.init(base.absolutePath, "ara+eng")) throw IllegalStateException("OCR init failed")
            api.setImage(bitmap)
            val text = api.utF8Text.orEmpty().trim()
            api.end()
            bitmap.recycle()
            main.post {
                if (text.isBlank()) showMessage("لم أجد نصاً واضحاً في المنطقة المحددة")
                else {
                    val speak = Intent(this, SpeechService::class.java).putExtra("text", text)
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(speak) else startService(speak)
                    Toast.makeText(this, "تم استخراج النص وبدء قراءته", Toast.LENGTH_LONG).show()
                }
                stopSelf()
            }
        } catch (e: Exception) {
            bitmap.recycle()
            main.post { showMessage("تعذر تشغيل قارئ النصوص. أعد المحاولة."); stopSelf() }
        }
    }

    private fun showMessage(message: String) { main.post { Toast.makeText(this, message, Toast.LENGTH_LONG).show() } }
    override fun onDestroy() {
        try { selector?.let { overlay?.removeView(it) } } catch (_: Exception) {}
        display?.release(); reader?.close(); projection?.stop(); worker.shutdown()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null
}

private class SelectionView(context: android.content.Context, val onSelected: (Rect) -> Unit) : View(context) {
    private val shade = Paint().apply { color = 0x99000000.toInt() }
    private val border = Paint().apply { color = Color.rgb(25, 190, 170); style = Paint.Style.STROKE; strokeWidth = 5f }
    private val fill = Paint().apply { color = 0x3325BEAA }
    private val text = Paint().apply { color = Color.WHITE; textSize = 42f; isFakeBoldText = true }
    private var sx = 0f; private var sy = 0f; private var ex = 0f; private var ey = 0f; private var selecting = false
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0x99000000.toInt())
        canvas.drawText("اسحب لتحديد النص ثم ارفع إصبعك", 28f, 70f, text)
        if (selecting) {
            val r = rectF()
            canvas.drawRect(r, fill); canvas.drawRect(r, border)
        }
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> { sx = event.x; sy = event.y; ex = sx; ey = sy; selecting = true; invalidate(); return true }
            MotionEvent.ACTION_MOVE -> { ex = event.x; ey = event.y; invalidate(); return true }
            MotionEvent.ACTION_UP -> {
                ex = event.x; ey = event.y
                val r = rectF()
                if (r.width() > 25 && r.height() > 20) onSelected(Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()))
                else { selecting = false; invalidate() }
                return true
            }
        }
        return true
    }
    private fun rectF() = RectF(minOf(sx, ex), minOf(sy, ey), maxOf(sx, ex), maxOf(sy, ey))
}