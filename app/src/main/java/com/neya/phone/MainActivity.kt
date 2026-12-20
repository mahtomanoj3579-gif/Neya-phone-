package com.neya.phone

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.io.File
import top.niunaijun.blackbox.core.RootCore
import java.util.concurrent.Executors

class MainActivity : Activity() {

    companion object {
        private var booted = false
        private const val REQ_APK = 1001
        private const val DLG = android.R.style.Theme_Material_Dialog_Alert
    }

    private lateinit var root: FrameLayout
    private lateinit var store: AppStore
    private val engine: VirtualEngine = BoxEngine()
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    private var homeShown = false
    private var screen: FrameLayout? = null
    private var grid: LinearLayout? = null
    private var overlay: View? = null
    private var batteryText: TextView? = null
    private var netText: TextView? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private val recents = ArrayList<VirtualApp>()

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AppStore(this)
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        setContentView(root)
        hideSystemBars()
        if (booted) showHome() else showBoot()
    }

    override fun onResume() {
        super.onResume()
        if (homeShown) startBattery()
    }

    override fun onPause() {
        super.onPause()
        stopBattery()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        goBack()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
    }

    // ---------------------------------------------------------------- boot animation

    private fun logoRes(): Int {
        val id = resources.getIdentifier("neya_logo", "drawable", packageName)
        return if (id != 0) id else R.drawable.ic_logo
    }

    private fun showBoot() {
        val boot = LinearLayout(this)
        boot.orientation = LinearLayout.VERTICAL
        boot.gravity = Gravity.CENTER
        boot.setBackgroundColor(Color.BLACK)

        val logo = ImageView(this)
        logo.setImageResource(logoRes())
        logo.alpha = 0f
        logo.scaleX = 0.85f
        logo.scaleY = 0.85f
        boot.addView(logo, LinearLayout.LayoutParams(dp(120), dp(120)))

        val title = TextView(this)
        title.text = "NEYA Phone"
        title.setTextColor(Color.WHITE)
        title.textSize = 26f
        title.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        title.letterSpacing = 0.12f
        title.alpha = 0f
        val tlp = LinearLayout.LayoutParams(WRAP, WRAP)
        tlp.topMargin = dp(24)
        boot.addView(title, tlp)

        val track = FrameLayout(this)
        track.background = roundedBg(Color.parseColor("#33FFFFFF"), dp(2).toFloat())
        val bar = View(this)
        bar.background = roundedBg(Color.parseColor("#7C4DFF"), dp(2).toFloat())
        bar.pivotX = 0f
        bar.scaleX = 0f
        track.addView(bar, FrameLayout.LayoutParams(MATCH, MATCH))
        val blp = LinearLayout.LayoutParams(dp(160), dp(3))
        blp.topMargin = dp(40)
        boot.addView(track, blp)

        root.addView(boot, FrameLayout.LayoutParams(MATCH, MATCH))

        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900).start()
        title.animate().alpha(1f).setStartDelay(500).setDuration(700).start()
        bar.animate().scaleX(1f).setStartDelay(300).setDuration(1900)
            .withEndAction { if (!isFinishing) showHome() }
            .start()
        // safety net in case the animation callback is dropped
        ui.postDelayed({ if (!isFinishing) showHome() }, 3500)
    }

    // ---------------------------------------------------------------- home screen

    private fun showHome() {
        if (homeShown) return
        homeShown = true
        booted = true
        root.removeAllViews()

        val wall = ImageView(this)
        wall.scaleType = ImageView.ScaleType.CENTER_CROP
        wall.setImageDrawable(loadWallpaper())
        root.addView(wall, FrameLayout.LayoutParams(MATCH, MATCH))

        val phone = LinearLayout(this)
        phone.orientation = LinearLayout.VERTICAL
        phone.addView(buildStatusBar())

        val sc = FrameLayout(this)
        screen = sc
        phone.addView(sc, LinearLayout.LayoutParams(MATCH, 0, 1f))
        phone.addView(buildNavBar(), LinearLayout.LayoutParams(MATCH, dp(48)))
        root.addView(phone, FrameLayout.LayoutParams(MATCH, MATCH))

        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        val g = LinearLayout(this)
        g.orientation = LinearLayout.VERTICAL
        g.setPadding(dp(8), dp(16), dp(8), dp(16))
        grid = g
        scroll.addView(g, FrameLayout.LayoutParams(MATCH, WRAP))
        sc.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))

        refreshGrid()
        phone.alpha = 0f
        phone.animate().alpha(1f).setDuration(350).start()
        startBattery()
    }

    /** Wallpaper is decoded at screen size in RGB_565 so it costs only a few MB of RAM. */
    @Suppress("DEPRECATION")
    private fun loadWallpaper(): Drawable {
        val custom = resources.getIdentifier("wallpaper", "drawable", packageName)
        val id = if (custom != 0) custom else R.drawable.wallpaper_default
        try {
            val dm = resources.displayMetrics
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            BitmapFactory.decodeResource(resources, id, bounds)
            if (bounds.outWidth > 0) {
                var s = 1
                while (bounds.outWidth / (s * 2) >= dm.widthPixels && bounds.outHeight / (s * 2) >= dm.heightPixels) s *= 2
                val o = BitmapFactory.Options()
                o.inSampleSize = s
                o.inPreferredConfig = Bitmap.Config.RGB_565
                val bmp = BitmapFactory.decodeResource(resources, id, o)
                if (bmp != null) return BitmapDrawable(resources, bmp)
            }
        } catch (e: Throwable) {
            // fall through to the default drawable
        }
        return resources.getDrawable(R.drawable.wallpaper_default, theme)
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val px = if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
        return maxOf(px, dp(24))
    }

    private fun buildStatusBar(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(18), 0, dp(18), 0)
        bar.setBackgroundColor(Color.parseColor("#33000000"))
        bar.layoutParams = LinearLayout.LayoutParams(MATCH, statusBarHeight())

        val clock = TextClock(this)
        clock.format12Hour = "h:mm a"
        clock.format24Hour = "HH:mm"
        clock.setTextColor(Color.WHITE)
        clock.textSize = 13f
        bar.addView(clock, LinearLayout.LayoutParams(0, WRAP, 1f))

        val net = TextView(this)
        net.setTextColor(Color.WHITE)
        net.textSize = 12f
        netText = net
        bar.addView(net, LinearLayout.LayoutParams(WRAP, WRAP))

        val bat = TextView(this)
        bat.setTextColor(Color.WHITE)
        bat.textSize = 12f
        bat.setPadding(dp(12), 0, 0, 0)
        batteryText = bat
        bar.addView(bat, LinearLayout.LayoutParams(WRAP, WRAP))
        return bar
    }

    private fun buildNavBar(): View {
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.setBackgroundColor(Color.parseColor("#F0000000"))
        val actions = listOf<() -> Unit>({ goBack() }, { goHome() }, { openRecents() })
        for (i in 0..2) {
            val cell = FrameLayout(this)
            cell.isClickable = true
            cell.setOnClickListener { actions[i]() }
            val lp = FrameLayout.LayoutParams(dp(40), dp(40))
            lp.gravity = Gravity.CENTER
            cell.addView(NavIcon(this, i), lp)
            nav.addView(cell, LinearLayout.LayoutParams(0, MATCH, 1f))
        }
        return nav
    }

    // ---------------------------------------------------------------- battery / network

    private fun startBattery() {
        if (batteryReceiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                updateStatus(i)
            }
        }
        batteryReceiver = r
        val f = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(r, f)
        }
        updateStatus(sticky)
    }

    private fun stopBattery() {
        batteryReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                // already unregistered
            }
        }
        batteryReceiver = null
    }

    private fun updateStatus(i: Intent?) {
        if (i != null) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            if (level >= 0 && scale > 0) {
                batteryText?.text = (level * 100 / scale).toString() + "%" + (if (charging) " \u26A1" else "")
            }
        }
        netText?.text = networkLabel()
    }

    @Suppress("DEPRECATION")
    private fun networkLabel(): String {
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val info = cm.activeNetworkInfo
            when {
                info == null || !info.isConnected -> "No network"
                info.type == ConnectivityManager.TYPE_WIFI -> "Wi-Fi"
                else -> "Mobile"
            }
        } catch (e: Exception) {
            ""
        }
    }

    // ---------------------------------------------------------------- app grid

    private fun refreshGrid() {
        val g = grid ?: return
        g.removeAllViews()
        val tiles = ArrayList<View>()
        tiles.add(builtinTile("Import App", "+", "#7C4DFF") { showImportDialog() })
        tiles.add(builtinTile("Superuser", "#", "#2E7D32") { openSuperuser() })
        tiles.add(builtinTile("Settings", "S", "#455A64") { openAbout() })
        for (a in store.list()) tiles.add(appTile(a))

        for (chunk in tiles.chunked(4)) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (t in chunk) row.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
            repeat(4 - chunk.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            g.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private fun tile(label: String, icon: View, onClick: () -> Unit, onLong: (() -> Unit)?): View {
        val t = LinearLayout(this)
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER_HORIZONTAL
        t.setPadding(dp(4), dp(10), dp(4), dp(10))
        t.isClickable = true
        t.setOnClickListener { onClick() }
        if (onLong != null) {
            t.setOnLongClickListener {
                onLong()
                true
            }
        }
        t.addView(icon, LinearLayout.LayoutParams(dp(56), dp(56)))
        val tv = TextView(this)
        tv.text = label
        tv.setTextColor(Color.WHITE)
        tv.textSize = 11f
        tv.maxLines = 2
        tv.ellipsize = TextUtils.TruncateAt.END
        tv.gravity = Gravity.CENTER
        tv.setShadowLayer(4f, 0f, 1f, Color.BLACK)
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(6)
        t.addView(tv, lp)
        return t
    }

    private fun builtinTile(label: String, glyph: String, color: String, onClick: () -> Unit): View {
        val icon = FrameLayout(this)
        icon.background = roundedBg(Color.parseColor(color), dp(14).toFloat())
        val g = TextView(this)
        g.text = glyph
        g.setTextColor(Color.WHITE)
        g.textSize = 28f
        g.gravity = Gravity.CENTER
        icon.addView(g, FrameLayout.LayoutParams(MATCH, MATCH))
        return tile(label, icon, onClick, null)
    }

    @Suppress("DEPRECATION")
    private fun appTile(app: VirtualApp): View {
        val iv = ImageView(this)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.background = roundedBg(Color.parseColor("#22FFFFFF"), dp(14).toFloat())
        io.execute {
            val d = engine.loadIcon(this, app)
            ui.post {
                if (!isFinishing && !isDestroyed) {
                    iv.setImageDrawable(d ?: resources.getDrawable(R.drawable.ic_logo, theme))
                }
            }
        }
        return tile(app.label, iv, { launchApp(app) }, { appMenu(app) })
    }

    private fun launchApp(app: VirtualApp) {
        val err = engine.launch(this, app)
        if (err != null) {
            toast(err)
        } else {
            recents.removeAll { it.pkg == app.pkg }
            recents.add(0, app)
            while (recents.size > 6) recents.removeAt(recents.size - 1)
        }
    }

    private fun appMenu(app: VirtualApp) {
        val items = arrayOf("Open", "Uninstall from NEYA Phone")
        AlertDialog.Builder(this, DLG)
            .setTitle(app.label)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> launchApp(app)
                    1 -> {
                        io.execute { engine.uninstall(app) }
                        store.remove(app.pkg)
                        recents.removeAll { it.pkg == app.pkg }
                        refreshGrid()
                    }
                }
            }
            .show()
    }

    // ---------------------------------------------------------------- import

    private fun showImportDialog() {
        AlertDialog.Builder(this, DLG)
            .setTitle("Import App")
            .setItems(arrayOf("From installed apps", "From an APK file (.apk)")) { _, which ->
                if (which == 0) pickInstalled() else pickApk()
            }
            .show()
    }

    private fun pickInstalled() {
        toast("Loading apps...")
        io.execute {
            val pm = packageManager
            val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val items = pm.queryIntentActivities(q, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
            ui.post { if (!isFinishing) showPicker(items) }
        }
    }

    private fun showPicker(items: List<Pair<String, String>>) {
        val labels = items.map { it.second }.toTypedArray()
        val checked = BooleanArray(items.size)
        AlertDialog.Builder(this, DLG)
            .setTitle("Select apps to import")
            .setMultiChoiceItems(labels, checked) { _, i, c -> checked[i] = c }
            .setPositiveButton("Import") { _, _ ->
                val chosen = items.filterIndexed { i, _ -> checked[i] }
                toast("Installing " + chosen.size + " app(s) inside NEYA Phone...")
                io.execute {
                    var ok = 0
                    var err: String? = null
                    for (p in chosen) {
                        val app = VirtualApp(p.second, p.first, null, VirtualApp.SRC_INSTALLED, true)
                        val e = engine.install(this, app)
                        if (e == null) {
                            store.add(app)
                            ok++
                        } else {
                            err = p.second + ": " + e
                        }
                    }
                    ui.post {
                        if (!isFinishing) {
                            refreshGrid()
                            toast(if (err == null) "$ok app(s) installed" else "$ok installed. $err")
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickApk() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.putExtra(
            Intent.EXTRA_MIME_TYPES,
            arrayOf("application/vnd.android.package-archive", "application/octet-stream")
        )
        try {
            startActivityForResult(i, REQ_APK)
        } catch (e: Exception) {
            toast("No file manager found")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_APK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        toast("Importing...")
        io.execute {
            val msg = importApk(uri)
            ui.post {
                if (!isFinishing) {
                    refreshGrid()
                    toast(msg)
                }
            }
        }
    }

    private fun importApk(uri: Uri): String {
        return try {
            val dir = File(filesDir, "apks")
            dir.mkdirs()
            val tmp = File(dir, "tmp_" + System.nanoTime() + ".apk")
            val input = contentResolver.openInputStream(uri) ?: return "Cannot read the selected file"
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }

            val pi = packageManager.getPackageArchiveInfo(tmp.absolutePath, 0)
            if (pi == null) {
                tmp.delete()
                return "Not a valid APK (split bundles like .apks/.xapk are not supported)"
            }
            val ai = pi.applicationInfo ?: return "Invalid APK"
            ai.sourceDir = tmp.absolutePath
            ai.publicSourceDir = tmp.absolutePath
            val label = ai.loadLabel(packageManager).toString()

            val dest = File(dir, pi.packageName + ".apk")
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
            val app = VirtualApp(label, pi.packageName, dest.absolutePath, VirtualApp.SRC_APK, true)
            val e = engine.install(this, app)
            if (e != null) {
                dest.delete()
                return "Install failed: $e"
            }
            store.add(app)
            "Installed inside NEYA Phone: $label"
        } catch (e: Throwable) {
            "Import failed: " + e.message
        }
    }

    // ---------------------------------------------------------------- navigation + screens

    private fun goBack() {
        if (overlay != null) closeScreen() else moveTaskToBack(true)
    }

    private fun goHome() {
        closeScreen()
    }

    private fun openScreen(v: View) {
        closeScreen()
        overlay = v
        screen?.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        v.alpha = 0f
        v.animate().alpha(1f).setDuration(150).start()
    }

    private fun closeScreen() {
        overlay?.let { screen?.removeView(it) }
        overlay = null
    }

    private fun page(title: String, build: (LinearLayout) -> Unit): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(20), dp(20), dp(20))
        val t = TextView(this)
        t.text = title
        t.setTextColor(Color.WHITE)
        t.textSize = 24f
        t.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        col.addView(t)
        build(col)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Color.parseColor("#F2101018"))
        sv.addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
        return sv
    }

    private fun note(text: String, color: String = "#BBBBBB"): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextColor(Color.parseColor(color))
        tv.textSize = 14f
        tv.setLineSpacing(0f, 1.2f)
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(14)
        tv.layoutParams = lp
        return tv
    }

    private fun row(text: String, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextColor(Color.WHITE)
        tv.textSize = 16f
        tv.setPadding(dp(16), dp(14), dp(16), dp(14))
        tv.background = roundedBg(Color.parseColor("#22FFFFFF"), dp(12).toFloat())
        tv.isClickable = true
        tv.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(10)
        tv.layoutParams = lp
        return tv
    }

    private fun openRecents() {
        openScreen(page("Recent apps") { col ->
            if (recents.isEmpty()) {
                col.addView(note("No recent apps"))
            } else {
                for (app in recents.toList()) {
                    col.addView(row(app.label) {
                        closeScreen()
                        launchApp(app)
                    })
                }
                col.addView(row("Clear all") {
                    recents.clear()
                    openRecents()
                })
            }
        })
    }

    private fun openSuperuser() {
        val log = RootCore.readLog()
        val count = HashMap<String, Int>()
        val last = HashMap<String, Long>()
        val denied = HashMap<String, Int>()
        for (l in log) {
            val p = l.split("|", limit = 4)
            if (p.size < 3) continue
            val ts = p[0].toLongOrNull() ?: 0L
            if (p[2] == "GRANTED") {
                count[p[1]] = (count[p[1]] ?: 0) + 1
                last[p[1]] = ts
            } else {
                denied[p[1]] = (denied[p[1]] ?: 0) + 1
            }
        }
        val fmt = java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault())
        openScreen(page("Superuser") { col ->
            val master = Switch(this)
            master.text = "Superuser enabled (all apps)"
            master.setTextColor(Color.WHITE)
            master.textSize = 16f
            master.isChecked = RootCore.isGlobalEnabled()
            master.setOnCheckedChangeListener { _, c -> RootCore.setGlobalEnabled(c) }
            val mlp = LinearLayout.LayoutParams(MATCH, WRAP)
            mlp.topMargin = dp(16)
            col.addView(master, mlp)

            col.addView(
                note(
                    "Virtual root: every app you install inside NEYA Phone gets root automatically. " +
                            "It sees a working su, root id, writable virtual /system/xbin, /system/etc/hosts, " +
                            "/data/local and /data/data. Switch an app off below to deny it.",
                    "#66BB6A"
                )
            )
            col.addView(
                note(
                    "Real phone protection: all of this lives in NEYA Phone's private folder. " +
                            "Your real /system, real apps and real files are not changed. " +
                            "Root is emulated: commands run with the app's own Android permission, " +
                            "so real uid 0 is not possible.",
                    "#FFB74D"
                )
            )

            val apps = store.list()
            col.addView(note("Apps", "#FFFFFF"))
            if (apps.isEmpty()) {
                col.addView(note("No apps installed yet. Tap Import App (+) on the home screen."))
            }
            for (app in apps) {
                val n = count[app.pkg] ?: 0
                val d = denied[app.pkg] ?: 0
                val info = if (n == 0 && d == 0) "No root request yet"
                else "Last used " + fmt.format(java.util.Date((last[app.pkg] ?: 0L) * 1000L)) +
                        " | " + n + " granted" + (if (d > 0) ", $d denied" else "")
                val sw = Switch(this)
                sw.text = app.label + "\n" + info
                sw.setTextColor(Color.WHITE)
                sw.isChecked = RootCore.isGranted(app.pkg)
                sw.setOnCheckedChangeListener { _, c -> RootCore.setGranted(app.pkg, c) }
                val lp = LinearLayout.LayoutParams(MATCH, WRAP)
                lp.topMargin = dp(14)
                col.addView(sw, lp)
            }

            col.addView(note("Recent requests", "#FFFFFF"))
            val recent = log.takeLast(8).reversed()
            if (recent.isEmpty()) col.addView(note("None"))
            for (l in recent) {
                val p = l.split("|", limit = 4)
                if (p.size < 4) continue
                val t = fmt.format(java.util.Date((p[0].toLongOrNull() ?: 0L) * 1000L))
                col.addView(note(t + "  " + p[1] + "  " + p[2] + "\n" + p[3].take(80)))
            }
            col.addView(row("Clear log") {
                RootCore.clearLog()
                openSuperuser()
            })
        })
    }

    private fun openAbout() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val total = mi.totalMem / 1048576
        val free = mi.availMem / 1048576
        openScreen(page("Settings") { col ->
            col.addView(
                note(
                    "NEYA Phone 1.0\n" +
                            "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n" +
                            "RAM: " + free + " MB free of " + total + " MB\n" +
                            "Engine: " + engine.name + "\n" +
                            "Installed apps: " + store.list().size,
                    "#FFFFFF"
                )
            )
            col.addView(
                note(
                    "Low-RAM mode: always on. Static UI, no background services, " +
                            "wallpaper decoded at screen size in RGB_565, icons loaded one at a time."
                )
            )
        })
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}
