package com.notchisland

import android.content.Context
import android.graphics.*
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A stylised phone top (wallpaper + lock-screen clock) so the island is judged in context. */
class PhoneView(ctx: Context, private val a: Int, private val b: Int, private val statusCy: Float) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobA = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobB = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rr = RectF()

    private fun dark(c: Int, f: Float) = Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        paint.shader = LinearGradient(0f, 0f, w * 0.9f, h * 1.3f,
            intArrayOf(dark(a, 0.36f), dark(b, 0.46f), 0xFF05070D.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        blobA.shader = RadialGradient(w * 0.2f, h * 0.55f, w * 0.65f, (a and 0xFFFFFF) or (0x70 shl 24), a and 0xFFFFFF, Shader.TileMode.CLAMP)
        blobB.shader = RadialGradient(w * 0.85f, h * 0.25f, w * 0.6f, (b and 0xFFFFFF) or (0x70 shl 24), b and 0xFFFFFF, Shader.TileMode.CLAMP)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val rad = 38f * d
        rr.set(0f, 0f, w, h + 90f * d)
        path.reset(); path.addRoundRect(rr, rad, rad, Path.Direction.CW)
        c.save(); c.clipPath(path)
        c.drawRect(rr, paint); c.drawRect(rr, blobA); c.drawRect(rr, blobB)

        // status bar
        txt.color = Color.WHITE; txt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        txt.textSize = 13.5f * d; txt.textAlign = Paint.Align.LEFT; txt.alpha = 235
        val time = SimpleDateFormat("H:mm", Locale.getDefault()).format(Date())
        c.drawText(time, 30f * d, statusCy - (txt.ascent() + txt.descent()) / 2f, txt)
        // signal bars
        paint.shader.let { }
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 235 }
        var x = w - 74f * d
        for (i in 0 until 4) {
            val bh = (4f + i * 2.4f) * d
            c.drawRoundRect(x, statusCy + 5f * d - bh, x + 3f * d, statusCy + 5f * d, 1f * d, 1f * d, sp)
            x += 4.6f * d
        }
        // battery
        val bx = w - 50f * d
        sp.style = Paint.Style.STROKE; sp.strokeWidth = 1.2f * d; sp.alpha = 200
        c.drawRoundRect(bx, statusCy - 5.5f * d, bx + 22f * d, statusCy + 5.5f * d, 3.4f * d, 3.4f * d, sp)
        sp.style = Paint.Style.FILL; sp.alpha = 235
        c.drawRoundRect(bx + 2.2f * d, statusCy - 3.3f * d, bx + 2.2f * d + 14f * d, statusCy + 3.3f * d, 1.8f * d, 1.8f * d, sp)

        // lock-screen clock
        txt.textAlign = Paint.Align.CENTER
        txt.alpha = 190; txt.textSize = 14.5f * d; txt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        c.drawText(SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()), w / 2f, h * 0.60f, txt)
        txt.alpha = 240; txt.textSize = 76f * d; txt.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        c.drawText(time, w / 2f, h * 0.60f + 78f * d, txt)
        c.restore()

        // bezel
        paint.shader = null
        val bz = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f * d; color = 0x55FFFFFF }
        rr.inset(1.2f * d, 1.2f * d)
        c.save(); c.clipRect(0f, 0f, w, h)
        c.drawRoundRect(rr, rad, rad, bz)
        c.restore()
        onSizeChanged(width, height, 0, 0)
    }
}
