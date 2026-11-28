package com.negahban.app

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ImageChecker(ctx: Context) {
    private var interp: Interpreter? = null
    private val size = 224
    private val input = ByteBuffer.allocateDirect(4 * size * size * 3).order(ByteOrder.nativeOrder())
    private val output = Array(1) { FloatArray(5) }
    private val pixels = IntArray(size * size)

    val ready: Boolean get() = interp != null

    init {
        try {
            val bytes = ctx.assets.open("nsfw.tflite").use { it.readBytes() }
            val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            buf.put(bytes)
            buf.rewind()
            val opts = Interpreter.Options()
            opts.setNumThreads(2)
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
        val tops = listOf(0, (h - side) / 2, h - side).distinct()
        for (top in tops) {
            val crop = Bitmap.createBitmap(bmp, (w - side) / 2, top, side, side)
            if (score(crop) >= 0.6f) return true
        }
        return false
    }

    private fun score(bmp: Bitmap): Float {
        val m = interp ?: return 0f
        val s = Bitmap.createScaledBitmap(bmp, size, size, true)
        s.getPixels(pixels, 0, size, 0, 0, size, size)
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
