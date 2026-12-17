package com.notchisland

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.content.res.ColorStateList
import kotlin.math.max

class MainActivity : Activity() {

    private val BG_TOP = 0xFF070A12.toInt()
    private val BG_BOT = 0xFF111830.toInt()
    private val CARD = 0xFF10162A.toInt()
    private val CARD_LINE = 0xFF1E2744.toInt()
    private val TXT = 0xFFF2F4FA.toInt()
    private val SUB = 0xFF8E97B2.toInt()
    private val OK = 0xFF4CE07A.toInt()

    private var preview: IslandView? = null
    private var aurora: AuroraView? = null
    private var intro = true
    private val ui = Handler(Looper.getMainLooper())
    private var demoI = 0
    private val demos = listOf(
        Notice("hello", kind = Notice.Kind.HELLO),
        Notice("Maya", "Are we still on for tonight? 🍕", kind = Notice.Kind.NOTIF),
        Notice("86%", kind = Notice.Kind.CHARGING, progress = 0.86f),
        Notice("Midnight City", "M83 · Hurry Up, We're Dreaming", kind = Notice.Kind.MEDIA),
        Notice("12%", kind = Notice.Kind.BATTERY, progress = 0.12f),
        Notice("9:41", "Battery 86% · Charging", kind = Notice.Kind.INFO, progress = 0.86f)
    )
    private val demoRun = object : Runnable {
        override fun run() {
            val p = preview
            if (p != null) {
                val n = demos[demoI++ % demos.size]
                if (n.kind == Notice.Kind.MEDIA) p.clearKind(Notice.Kind.MEDIA)
                p.show(n)
            }
            ui.postDelayed(this, 5600)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else @Suppress("DEPRECATION") {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.bool(this, "enabled", false) && Settings.canDrawOverlays(this) && !IslandService.running) {
            try { IslandService.start(this) } catch (e: Exception) { }
        }
        render()
        ui.removeCallbacks(demoRun)
        ui.postDelayed(demoRun, 900)
    }

    override fun onPause() {
        aurora?.alive = false
        ui.removeCallbacks(demoRun)
        super.onPause()
    }

    // ---------------- permission state ----------------

    private fun overlayOk() = Settings.canDrawOverlays(this)
    private fun postNotifOk() = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    private fun listenerOk(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(":").any { ComponentName.unflattenFromString(it)?.packageName == packageName }
    }

    private fun openOverlaySettings() =
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))

    private fun askPostNotif() {
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        if (r.isNotEmpty() && r[0] != PackageManager.PERMISSION_GRANTED) {
            try {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            } catch (e: Exception) { }
        }
        render()
    }

    private fun openListenerSettings() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(this, NotifListener::class.java).flattenToString()))
            } else startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun openAppInfo() =
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    // ---------------- ui helpers ----------------

    private fun box(color: Int, radiusDp: Int, line: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat()
        if (line != 0) setStroke(dp(1), line)
    }

    private fun tv(s: String, sp: Float, color: Int = TXT, bold: Boolean = false) = TextView(this).apply {
        text = s; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setLineSpacing(0f, 1.12f)
    }

    private fun lp(w: Int, h: Int, top: Int = 0, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top) }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = box(0x16FFFFFF, 30, 0x2AFFFFFF)
        setPadding(dp(20), dp(20), dp(20), dp(20))
    }

    private fun label(s: String) = tv(s.uppercase(), 11.5f, SUB, true).apply {
        letterSpacing = 0.14f; setPadding(dp(4), 0, 0, dp(8))
    }

    private fun pressFx(v: View) {
        v.setOnTouchListener { x, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> x.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    x.animate().scaleX(1f).scaleY(1f).setDuration(340).setInterpolator(OvershootInterpolator(3.2f)).start()
            }
            false
        }
    }

    private fun button(label: String, filled: Boolean, onClick: () -> Unit): TextView {
        val t = Themes.current(this)
        val base = if (filled) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(t.a, t.b)).apply {
            cornerRadius = dp(24).toFloat()
        } else box(0x14FFFFFF, 24, 0x33FFFFFF)
        return TextView(this).apply {
            text = label; gravity = Gravity.CENTER
            setTextColor(if (filled) Color.BLACK else TXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(22), dp(13), dp(22), dp(13))
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null)
            isClickable = true
            setOnClickListener { onClick() }
            pressFx(this)
        }
    }

    private fun badge(ok: Boolean, n: Int): TextView = tv(if (ok) "✓" else "$n", 15f, if (ok) Color.BLACK else TXT, true).apply {
        gravity = Gravity.CENTER
        background = if (ok) box(OK, 18) else box(0x1AFFFFFF, 18, 0x33FFFFFF)
        layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
    }

    private fun step(parent: LinearLayout, n: Int, ok: Boolean, title: String, desc: String,
                     extra: (LinearLayout) -> Unit = {}) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(badge(ok, n))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(tv(title, 16f, TXT, true))
        col.addView(tv(desc, 13.5f, SUB).apply { setPadding(0, dp(3), 0, 0) })
        if (!ok) extra(col)
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(14) })
        parent.addView(row, lp(-1, -2, if (n == 1) 0 else 20))
    }

    private fun slider(parent: LinearLayout, label: String, key: String, min: Int, max: Int, def: Int, unit: String = "dp") {
        val value = Prefs.int(this, key, def).coerceIn(min, max)
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(tv(label, 14f, TXT), LinearLayout.LayoutParams(0, -2, 1f))
        val vt = tv("$value $unit", 14f, SUB)
        head.addView(vt)
        parent.addView(head, lp(-1, -2, 16))
        val t = Themes.current(this)
        val sb = SeekBar(this).apply {
            this.max = max - min; progress = value - min
            progressTintList = ColorStateList.valueOf(t.a)
            thumbTintList = ColorStateList.valueOf(t.a)
            progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    val v = p + min
                    vt.text = "$v $unit"
                    Prefs.setInt(this@MainActivity, key, v)
                    pushPreview()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        parent.addView(sb, lp(-1, -2, 2))
    }

    private fun toggle(parent: LinearLayout, label: String, sub: String, key: String, def: Boolean) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(tv(label, 15.5f, TXT, true)); col.addView(tv(sub, 12.5f, SUB))
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(styledSwitch(Prefs.bool(this, key, def)) { Prefs.setBool(this, key, it) })
        parent.addView(row, lp(-1, -2, 16))
    }

    private fun styledSwitch(on: Boolean, change: (Boolean) -> Unit) = Switch(this).apply {
        val t = Themes.current(this@MainActivity)
        isChecked = on
        thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(t.a, 0xFF8E97B2.toInt()))
        trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf((t.a and 0x00FFFFFF) or 0x55000000, 0x33FFFFFF))
        setOnCheckedChangeListener { _, c -> change(c) }
    }

    private fun segmented(parent: LinearLayout, opts: List<String>, sel: Int, onSel: (Int) -> Unit) {
        val t = Themes.current(this)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = box(0x14FFFFFF, 22, 0x26FFFFFF)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        opts.forEachIndexed { i, o ->
            val on = i == sel
            wrap.addView(tv(o, 14f, if (on) Color.BLACK else TXT, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(11), dp(8), dp(11))
                background = if (on) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(t.a, t.b))
                    .apply { cornerRadius = dp(18).toFloat() } else null
                setOnClickListener { onSel(i) }
                pressFx(this)
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        parent.addView(wrap, lp(-1, -2, 10))
    }

    private fun pushPreview() {
        val d = resources.displayMetrics.density
        preview?.let {
            it.setNotch(Prefs.int(this, "w", 120) * d, Prefs.int(this, "h", 34) * d)
            it.setShape(Prefs.bool(this, "att", false), Prefs.int(this, "round", 55))
            it.translationX = Prefs.int(this, "x", 0) * d
            it.translationY = Prefs.int(this, "y", 0) * d
        }
    }

    // ---------------- screen ----------------

    private fun render() {
        val theme = Themes.current(this)
        val d = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_BOT))
        }
        val au = AuroraView(this, theme.a, theme.b)
        aurora = au
        root.addView(au, FrameLayout.LayoutParams(-1, -1))
        val sv = ScrollView(this).apply {
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnApplyWindowInsetsListener { v, ins ->
                v.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom); ins
            }
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(44))
        }
        sv.addView(col)

        // ---- header
        val title = tv("Notch Island", 36f, TXT, true).apply { letterSpacing = -0.02f }
        title.post {
            title.paint.shader = LinearGradient(0f, 0f, title.paint.measureText("Notch Island"), 0f,
                intArrayOf(Color.WHITE, theme.a, theme.b), null, Shader.TileMode.CLAMP)
            title.invalidate()
        }
        col.addView(title, lp(-2, -2, 6))
        col.addView(tv("A living island for your camera.", 15f, SUB).apply { setPadding(dp(2), dp(2), 0, 0) })

        // ---- hero: phone mock + live island
        val att = Prefs.bool(this, "att", false)
        val hero = FrameLayout(this)
        val statusCy = (Prefs.int(this, "y", 0) + Prefs.int(this, "h", 34) / 2f) * d
        hero.addView(PhoneView(this, theme.a, theme.b, statusCy), FrameLayout.LayoutParams(-1, -1))
        val island = IslandView(this).apply {
            applyTheme(theme)
            infoProvider = { demos.last() }
        }
        preview = island
        hero.addView(island, FrameLayout.LayoutParams(-1, dp(170)))
        pushPreview()
        hero.addView(tv("Live preview · tap, swipe up or hold the island", 11.5f, 0x99FFFFFF.toInt()).apply { gravity = Gravity.CENTER },
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = dp(10) })
        col.addView(hero, lp(-1, dp(300), 18))

        // ---- style swatches
        col.addView(label("Style"), lp(-2, -2, 22))
        val sw = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Themes.all.forEachIndexed { i, t ->
            val sel = t === theme
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setOnClickListener { Prefs.setInt(this@MainActivity, "theme", i); render() }
                pressFx(this)
            }
            item.addView(View(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(t.a, t.b)).apply {
                    shape = GradientDrawable.OVAL
                    if (sel) setStroke(dp(3), Color.WHITE)
                }
                if (sel) { scaleX = 1.12f; scaleY = 1.12f }
            }, LinearLayout.LayoutParams(dp(46), dp(46)))
            item.addView(tv(t.name, 11.5f, if (sel) TXT else SUB, sel).apply { setPadding(0, dp(6), 0, 0) })
            sw.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        col.addView(sw)

        // ---- master + setup (order depends on readiness)
        val ready = overlayOk()
        val on = Prefs.bool(this, "enabled", false) && ready && IslandService.running
        val master = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(20), dp(20), dp(20), dp(20))
            if (on) {
                text = "●  Island is on  ·  tap to turn off"; setTextColor(OK)
                background = box(0x1A4CE07A, 30, 0x884CE07A.toInt())
            } else {
                text = "Turn on island"; setTextColor(Color.BLACK)
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(theme.a, theme.b)).apply { cornerRadius = dp(30).toFloat() }
            }
            isClickable = true
            pressFx(this)
            setOnClickListener {
                if (on) { Prefs.setBool(this@MainActivity, "enabled", false); IslandService.stop(this@MainActivity); render() }
                else if (!overlayOk()) Toast.makeText(this@MainActivity, "Finish step 1 below first", Toast.LENGTH_SHORT).show()
                else {
                    Prefs.setBool(this@MainActivity, "enabled", true); IslandService.start(this@MainActivity)
                    ui.postDelayed({ Hub.post(Notice("hello", kind = Notice.Kind.HELLO)); render() }, 900)
                }
            }
        }

        val setup = card()
        val done = listOf(overlayOk(), postNotifOk(), listenerOk()).count { it }
        val hdr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(tv("Set up in 3 taps", 21f, TXT, true), LinearLayout.LayoutParams(0, -2, 1f))
        hdr.addView(tv("$done / 3", 13f, if (done == 3) Color.BLACK else TXT, true).apply {
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = if (done == 3) box(OK, 14) else box(0x1AFFFFFF, 14, 0x33FFFFFF)
        })
        setup.addView(hdr)
        setup.addView(tv("Nothing to type, nothing risky: each step opens the exact screen and you only flip one switch. No internet access, can't read your screen.",
            13.5f, SUB).apply { setPadding(0, dp(6), 0, dp(20)) })
        step(setup, 1, overlayOk(), "Show the island on screen",
            "Turn on “Allow display over other apps” for Notch Island. This is the only required step.") { c ->
            c.addView(button("Open the switch", true) { openOverlaySettings() }, lp(-2, -2, 12))
        }
        step(setup, 2, postNotifOk(), "Allow its small status notice",
            "Android needs this to keep the island running in the background. Tap Allow.") { c ->
            c.addView(button("Allow", true) { askPostNotif() }, lp(-2, -2, 12))
        }
        step(setup, 3, listenerOk(), "Optional: notifications & music",
            "Lets the island show incoming notifications and what's playing. Skip it and the island still works.") { c ->
            c.addView(button("Open notification access", false) { openListenerSettings() }, lp(-2, -2, 12))
            if (Build.VERSION.SDK_INT >= 33) {
                c.addView(tv("Switch greyed out or “Restricted setting”? Android blocks this for apps installed from a file. Open App info, tap ⋮ (top right) → Allow restricted settings, then come back.",
                    12.5f, 0xFFFFC857.toInt()).apply { setPadding(0, dp(10), 0, 0) })
                c.addView(button("Open App info", false) { openAppInfo() }, lp(-2, -2, 8))
            }
        }

        if (!ready) { col.addView(setup, lp(-1, -2, 22)); col.addView(master, lp(-1, -2, 14)) }
        else { col.addView(master, lp(-1, -2, 22)); col.addView(setup, lp(-1, -2, 14)) }
        if (on) col.addView(button("Send a test notification", false) {
            Hub.post(Notice("Hello!", "Your island is alive. ✨", kind = Notice.Kind.NOTIF))
        }, lp(-1, -2, 12))

        // ---- fit
        col.addView(label("Fit to your camera"), lp(-2, -2, 26))
        val fit = card()
        fit.addView(tv("Match your phone's shape", 20f, TXT, true))
        fit.addView(tv("Auto-detect reads the exact cut-out from Android so the island grows out of it naturally.", 13.5f, SUB)
            .apply { setPadding(0, dp(4), 0, dp(10)) })
        fit.addView(button("Auto-detect my camera", true) { autoDetect() }, lp(-1, -2, 4))
        segmented(fit, listOf("Punch-hole (floating)", "Notch (attached)"), if (att) 1 else 0) {
            Prefs.setBool(this, "att", it == 1); render()
        }
        slider(fit, "Width", "w", 16, 220, 120)
        slider(fit, "Height", "h", 14, 70, 34)
        if (att) slider(fit, "Corner roundness", "round", 0, 100, 55, "%")
        slider(fit, "Horizontal shift", "x", -160, 160, 0)
        slider(fit, "Vertical shift", "y", -12, 120, 0)
        col.addView(fit)

        // ---- what to show
        col.addView(label("What it shows"), lp(-2, -2, 26))
        val what = card()
        toggle(what, "Battery & charging", "Bolt with sparks when you plug in, warning when low", "batt", true)
        toggle(what, "Notifications", "Glows in each app's colour · needs step 3", "notifs", true)
        toggle(what, "Now playing", "Stays compact while music plays · needs step 3", "media", true)
        col.addView(what)

        root.addView(sv, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        if (intro) {
            intro = false
            for (i in 0 until col.childCount) {
                val v = col.getChildAt(i)
                v.alpha = 0f; v.translationY = dp(44).toFloat()
                v.animate().alpha(1f).translationY(0f).setStartDelay(60L + i * 80L).setDuration(640)
                    .setInterpolator(DecelerateInterpolator(2.2f)).start()
            }
        }
    }

    private fun autoDetect() {
        val d = resources.displayMetrics.density
        val cut = window.decorView.rootWindowInsets?.displayCutout
        val sh = resources.displayMetrics.heightPixels
        val r = cut?.boundingRects?.firstOrNull { it.width() > 0 && it.top < sh * 0.15f }
        if (r == null) {
            Toast.makeText(this, "Android didn't report a camera cut-out. Use the sliders.", Toast.LENGTH_LONG).show()
            return
        }
        val attached = r.top <= (2 * d)
        val w: Int; val h: Int; val y: Int
        if (attached) { w = (r.width() / d).toInt() + 3; h = (r.height() / d).toInt() + 1; y = 0 }
        else { w = (r.width() / d).toInt() + 4; h = (r.height() / d).toInt() + 4; y = max(0, (r.top / d).toInt() - 2) }
        val x = ((r.centerX() - resources.displayMetrics.widthPixels / 2f) / d).toInt()
        Prefs.setBool(this, "att", attached)
        Prefs.setInt(this, "w", w); Prefs.setInt(this, "h", h); Prefs.setInt(this, "x", x); Prefs.setInt(this, "y", y)
        Toast.makeText(this, (if (attached) "Notch" else "Punch-hole") + " found: $w × $h dp", Toast.LENGTH_SHORT).show()
        render()
    }
}
