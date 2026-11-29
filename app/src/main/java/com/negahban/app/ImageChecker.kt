package com.negahban.app

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ImageChecker(ctx: Context) {
    private var interp: Interpreter? = null
    private val size = 224
    private val input = ByteBuffer.allocateDirect(4 * size * size * 3).order(ByteOrder.nativeOrder())
    private val output = Array(1) { FloatArray(5) }
    private val pixels = IntArray(size * size)
    private val small = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(small)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var lastSig = 0L

    val ready: Boolean get() = interp != null

    init {
        try {
            val bytes = ctx.assets.open("nsfw.tflite").use { it.readBytes() }
            val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            buf.put(bytes)
            buf.rewind()
            val opts = Interpreter.Options()
            opts.setNumThreads(1)
            val i = Interpreter(buf, opts)
            i.resizeInput(0, intArrayOf(1, size, size, 3))
            i.allocateTensors()
            interp = i
        } catch (e: Throwable) {
            interp = null
        }
    }

    fun isNsfw(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        val side = minOf(w, h)
        val left = (w - side) / 2
        val tops = listOf((h - side) / 2, 0, h - side).distinct()
        for ((n, top) in tops.withIndex()) {
            canvas.drawBitmap(bmp, Rect(left, top, left + side, top + side), Rect(0, 0, size, size), paint)
            small.getPixels(pixels, 0, size, 0, 0, size, size)
            if (n == 0) {
                var sig = 0L
                var k = 0
                while (k < pixels.size) { sig = sig * 31 + (pixels[k] and 0xE0E0E0); k += 211 }
                if (sig == lastSig) return false
                lastSig = sig
            }
            if (score() >= 0.6f) { lastSig = 0L; return true }
        }
        return false
    }

    private fun score(): Float {
        val m = interp ?: return 0f
        input.rewind()
        for (p in pixels) {
            input.putFloat(((p shr 16) and 0xFF) / 255f)
            input.putFloat(((p shr 8) and 0xFF) / 255f)
            input.putFloat((p and 0xFF) / 255f)
        }
        input.rewind()
        m.run(input, output)
        val o = output[0]
        return o[1] + o[3] + o[4]
    }
}

class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "اگر این را غیرفعال کنید، نگهبان قابل حذف می‌شود."
}
