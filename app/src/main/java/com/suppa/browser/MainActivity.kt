package com.suppa.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * AndroidCraft's one window. Layers, bottom to top:
 *   the bar (ui.html, fills the screen) -> the page (covers the bar's #hole)
 *   -> the tabs screen -> menus and dialogs -> a full-screen video.
 */
class MainActivity : Activity() {
    companion object {
        lateinit var act: MainActivity
    }

    lateinit var root: FrameLayout
    lateinit var stage: FrameLayout
    private lateinit var pages: FrameLayout
    private var fullscreenView: View? = null
    private var fullscreen = false
    private var holeTop = 0f
    private var holeBottom = 0f
    private var keyboardUp = false
    /** Below the stage: the gesture line or the navigation buttons (or the keyboard). */
    private var navInset = 0
    /** Of that, what the page must stay above: buttons and the keyboard (not the gesture line). */
    private var navReserve = 0
    /** The address bar slid away while scrolling down. */
    private var barHidden = false
    /** Typing in the address bar: the bar shows its suggestions where the page was. */
    private var typing = false
    private var barAnim: android.animation.ValueAnimator? = null
    /** When the bar last slid: the page's own resize right after is not scrolling. */
    var barMovedAt = 0L
        private set

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        act = this
        U.ctx = applicationContext
        Prefs.load()
        WebView.setWebContentsDebuggingEnabled(true)
        CookieManager.getInstance().setAcceptCookie(true)

        root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor(Prefs.color("bg")))
        stage = FrameLayout(this)
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        edgeToEdge()

        // The bar
        val bar = WebView(this)
        bar.settings.javaScriptEnabled = true
        bar.setBackgroundColor(Color.parseColor(Prefs.color("bg")))
        bar.isVerticalScrollBarEnabled = false
        bar.isHorizontalScrollBarEnabled = false
        bar.overScrollMode = View.OVER_SCROLL_NEVER
        bar.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? = Bridge.serve(r.url.toString(), true)
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = true
        }
        Bar.view = bar
        Bridge.attach(bar) { _, _, text -> Bar.onMessage(text) }
        stage.addView(bar, FrameLayout.LayoutParams(-1, -1))

        // The page
        pages = FrameLayout(this)
        pages.setBackgroundColor(Color.parseColor(Prefs.color("bg")))
        stage.addView(pages, FrameLayout.LayoutParams(-1, -1).apply { topMargin = U.dp(52f) })
        Tabs.container = pages

        Gestures.init(stage)
        Switcher.init(stage)
        Popup.init(stage)

        bar.loadUrl("https://suppa.ui/ui.html")

        // Started again from the recent apps after Android closed it: the link that
        // first opened it is already one of the restored tabs.
        val fromHistory = saved != null || (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (fromHistory || !handleIntent(intent)) {
            if (!Tabs.restore()) Tabs.newTab()
        }
        if (Tabs.tabs.isEmpty()) Tabs.newTab()

        AdBlock.init()
        Links.init()
        Scripts.watch()
        U.later(60_000) { Tabs.sleepTick() }
        Updater.onStart()
        U.later(2500) { askDefault() }
    }

    // ---- layout ------------------------------------------------------------------------

    private fun edgeToEdge() {
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        root.setOnApplyWindowInsetsListener { _, ins ->
            if (fullscreen) {
                stage.setPadding(0, 0, 0, 0)
                navInset = 0
                navReserve = 0
            } else {
                val bars = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = ins.getInsets(WindowInsets.Type.ime())
                // Navigation buttons (not the thin gesture line) must not cover the page.
                val tappable = ins.getInsets(WindowInsets.Type.tappableElement())
                // The page goes all the way down, behind the gesture line (like Chrome):
                // no empty strip at the bottom of the screen.
                stage.setPadding(bars.left, bars.top, bars.right, 0)
                navInset = maxOf(bars.bottom, ime.bottom)
                navReserve = maxOf(tappable.bottom, ime.bottom)
                // Keyboard closed (Back): the address field stops typing, its buttons come back.
                val up = ime.bottom > 0
                if (keyboardUp && !up) Bar.post("{\"type\":\"keyboard_closed\"}")
                if (up) showBar(false)
                keyboardUp = up
            }
            layoutStage()
            WindowInsets.CONSUMED
        }
    }

    /** Where the page goes: below the rows at the top, above the rows at the bottom (bar px). */
    fun setHole(top: Float, bottom: Float) {
        holeTop = top
        holeBottom = bottom
        layoutStage()
    }

    fun isFullscreen() = fullscreen || fullscreenView != null

    /** The navigation bar (or keyboard) height under the stage: menus and screens stay above it. */
    fun bottomInset() = navInset

    /** The page's top inside the stage (the pull-to-reload circle comes out of it). */
    fun pageTop(): Float = (pages.layoutParams as FrameLayout.LayoutParams).topMargin + pages.translationY

    /**
     * The bar fills the stage above the navigation bar (its bottom rows stay
     * above the gesture line or buttons); the page covers its #hole, or the
     * whole stage while the bar is hidden.
     */
    private fun layoutStage() {
        if (!::pages.isInitialized || !Switcher.ready()) return
        val blp = Bar.view.layoutParams as FrameLayout.LayoutParams
        if (blp.bottomMargin != navInset) {
            blp.bottomMargin = navInset
            Bar.view.layoutParams = blp
        }
        // The tabs screen too: its buttons stay above the navigation bar.
        val slp = Switcher.view.layoutParams as FrameLayout.LayoutParams
        if (slp.bottomMargin != navInset) {
            slp.bottomMargin = navInset
            Switcher.view.layoutParams = slp
        }
        if (fullscreen) return
        val hidden = barHidden && !typing
        val t = if (hidden) 0 else Math.round(holeTop)
        val b = when {
            hidden -> navReserve
            holeBottom > 0.5f -> Math.round(holeBottom) + navInset
            else -> navReserve
        }
        val lp = pages.layoutParams as FrameLayout.LayoutParams
        if (lp.topMargin != t || lp.bottomMargin != b) {
            lp.topMargin = t
            lp.bottomMargin = b
            pages.layoutParams = lp
        }
    }

    /** Scrolling down: the page takes the whole screen; the bar slides away under it. */
    fun hideBar() {
        if (barHidden || !Prefs.hideBar || fullscreen || typing || keyboardUp || Find.isOpen() || Switcher.isOpen() || Popup.isOpen()) return
        if (holeTop < 1f && holeBottom < 1f) return
        barHidden = true
        slide(holeTop)
    }

    /** Scrolling up (or a new page, another tab...): the bar comes back. */
    fun showBar(animate: Boolean) {
        if (!barHidden) return
        barHidden = false
        if (animate) slide(-holeTop) else {
            barAnim?.cancel()
            pages.translationY = 0f
            layoutStage()
        }
    }

    /** The page jumps to its new place at once; moving it back by [from] px and then to 0 looks like a slide. */
    private fun slide(from: Float) {
        barMovedAt = System.currentTimeMillis()
        barAnim?.cancel()
        layoutStage()
        if (Math.abs(from) < 1f) return
        pages.translationY = from
        barAnim = android.animation.ValueAnimator.ofFloat(from, 0f).apply {
            duration = 160
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { pages.translationY = it.animatedValue as Float }
            start()
        }
    }

    /** Address field focused: the suggestions list (in the bar) takes the page's place. */
    fun setTyping(on: Boolean) {
        if (typing == on) return
        typing = on
        if (on) barHidden = false
        pages.visibility = if (on) View.INVISIBLE else View.VISIBLE
        layoutStage()
    }

    /** The bar's theme: the window around it, and dark or light system icons. */
    fun applyTheme(dark: Boolean, bg: String) {
        val c = try { Color.parseColor(bg) } catch (_: Exception) { Color.BLACK }
        root.setBackgroundColor(c)
        Bar.view.setBackgroundColor(c)
        window.insetsController?.setSystemBarsAppearance(
            if (dark) 0 else WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
        )
        applyPageBackground()
    }

    fun applyPageBackground() {
        val c = Color.parseColor(Prefs.color("bg"))
        pages.setBackgroundColor(c)
        Tabs.tabs.forEach { it.view?.setBackgroundColor(c) }
    }

    fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(root.windowToken, 0)
        currentFocus?.clearFocus()
    }

    // ---- full screen (≡ -> Full screen, and videos) ----------------------------------------

    private fun systemBars(show: Boolean) {
        val c = window.insetsController ?: return
        if (show) c.show(WindowInsets.Type.systemBars())
        else {
            c.hide(WindowInsets.Type.systemBars())
            c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    fun toggleFullscreen() {
        showBar(false)
        fullscreen = !fullscreen
        Bar.view.visibility = if (fullscreen) View.INVISIBLE else View.VISIBLE
        val lp = pages.layoutParams as FrameLayout.LayoutParams
        if (fullscreen) {
            lp.topMargin = 0
            lp.bottomMargin = 0
            pages.layoutParams = lp
        } else {
            layoutStage()
        }
        systemBars(!fullscreen)
        root.requestApplyInsets()
        if (fullscreen) Popup.message("Full screen", "Swipe from the edge of the screen and tap Back to leave full screen.")
    }

    fun showFullscreenView(v: View) {
        fullscreenView = v
        v.setBackgroundColor(Color.BLACK)
        root.addView(v, FrameLayout.LayoutParams(-1, -1))
        systemBars(false)
    }

    fun hideFullscreenView() {
        fullscreenView?.let { root.removeView(it) }
        fullscreenView = null
        if (!fullscreen) systemBars(true)
    }

    // ---- back ----------------------------------------------------------------------------

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val t = Tabs.activeTab()
        when {
            fullscreenView != null -> Tabs.activeView()?.webChromeClient?.onHideCustomView()
            Popup.isOpen() -> Popup.close()
            typing -> { hideKeyboard(); Bar.post("{\"type\":\"keyboard_closed\"}") }
            Find.isOpen() -> Find.close()
            Switcher.isOpen() -> Switcher.close()
            fullscreen -> toggleFullscreen()
            t?.reader == true -> Reader.close(t)
            t?.view?.canGoBack() == true -> t.view?.goBack()
            // Opened by a link from another app: back closes it and returns to that app (like Chrome).
            t != null && t.fromApp -> { Tabs.closeTab(Tabs.active); moveTaskToBack(true) }
            // Opened from another tab: closing it goes back there (like Chrome).
            t != null && t.openerId != 0 && Tabs.byId(t.openerId) != null -> Tabs.closeTab(Tabs.active)
            else -> moveTaskToBack(true)
        }
    }

    // ---- links from other apps -------------------------------------------------------------

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?): Boolean {
        i ?: return false
        val text = { s: String? -> s?.trim()?.takeIf { it.isNotEmpty() }?.let { t -> Regex("https?://\\S+").find(t)?.value ?: U.normalizeInput(t, Prefs.searchBase()) } }
        var url: String? = when (i.action) {
            Intent.ACTION_VIEW -> i.dataString?.trim()
            Intent.ACTION_WEB_SEARCH, Intent.ACTION_SEARCH -> i.getStringExtra("query")?.let { U.normalizeInput(it, Prefs.searchBase()) }
            Intent.ACTION_SEND -> text(i.getStringExtra(Intent.EXTRA_TEXT))
            // Text selected in any app (and in pages here): "AndroidCraft" in its menu searches for it.
            Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.let { U.normalizeInput(it, Prefs.searchBase()) }
            else -> null
        }
        if (url.isNullOrEmpty()) return false
        val scheme = url.substringBefore(':').lowercase()
        if (scheme == "file" || scheme == "content" || scheme == "javascript") return false
        // A web link without a scheme ("example.com/page") from apps that send it like that.
        if (!url.contains("://") && scheme != "about" && scheme != "data") url = U.normalizeInput(url, Prefs.searchBase())
        url = Links.clean(url)
        if (Tabs.tabs.isEmpty()) Tabs.restore(activateSaved = false)
        // Whatever covers the page goes away, so the link is seen right away.
        if (fullscreenView != null) Tabs.activeView()?.webChromeClient?.onHideCustomView()
        Popup.close()
        Find.close()
        Switcher.close()
        hideKeyboard()
        showBar(false)
        // Opened from another app (not shared or searched here): Back returns to that app.
        val fromApp = i.action == Intent.ACTION_VIEW && i.getStringExtra("com.android.browser.application_id") != packageName
        val t = Tabs.newTab(url, true, false)
        t.fromApp = fromApp
        i.action = null
        return true
    }

    // ---- files, permissions, results -----------------------------------------------------

    private var nextReq = 100
    private val results = HashMap<Int, (Int, Intent?) -> Unit>()
    private val permResults = HashMap<Int, (Boolean) -> Unit>()

    private fun startForResult(i: Intent, cb: (Int, Intent?) -> Unit) {
        val code = nextReq++
        results[code] = cb
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, code)
        } catch (e: Exception) {
            results.remove(code)
            cb(RESULT_CANCELED, null)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        results.remove(requestCode)?.invoke(resultCode, data)
    }

    /** A page's <input type=file>. */
    fun pickFiles(i: Intent, cb: (Array<Uri>?) -> Unit) {
        startForResult(i) { code, data ->
            if (code != RESULT_OK || data == null) { cb(null); return@startForResult }
            val clip = data.clipData
            val list = if (clip != null) (0 until clip.itemCount).map { clip.getItemAt(it).uri } else listOfNotNull(data.data)
            cb(list.toTypedArray())
        }
    }

    fun openDocument(mimes: Array<String>, cb: (Uri?) -> Unit) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, mimes)
        startForResult(i) { code, data -> cb(if (code == RESULT_OK) data?.data else null) }
    }

    fun createDocument(name: String, mime: String, cb: (Uri?) -> Unit) {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name)
        startForResult(i) { code, data -> cb(if (code == RESULT_OK) data?.data else null) }
    }

    fun requestPerms(perms: Array<String>, cb: (Boolean) -> Unit) {
        val missing = perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) { cb(true); return }
        val code = nextReq++
        permResults[code] = cb
        requestPermissions(missing.toTypedArray(), code)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, perms, grants)
        permResults.remove(code)?.invoke(grants.any { it == PackageManager.PERMISSION_GRANTED })
    }

    // ---- default browser -------------------------------------------------------------------

    fun makeDefault() {
        val rm = getSystemService(ROLE_SERVICE) as RoleManager
        if (rm.isRoleAvailable(RoleManager.ROLE_BROWSER) && !rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
            startForResult(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER)) { _, _ -> PagesHost.broadcast() }
        } else {
            try { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } catch (_: Exception) { }
        }
    }

    private fun askDefault() {
        if (!Prefs.askDefault || PagesHost.isDefault() || Popup.isOpen()) return
        Popup.dialog("Make AndroidCraft your default browser?", "Links from other apps then open in AndroidCraft.", listOf("Make default", "Not now", "Don't ask again")) { i ->
            when (i) {
                0 -> makeDefault()
                2 -> { Prefs.askDefault = false; Prefs.save() }
            }
        }
    }

    // ---- life --------------------------------------------------------------------------

    /** Leaving the app while a video plays full screen: it keeps playing in a small window. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (fullscreenView != null && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            try {
                enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build())
            } catch (e: Exception) {
                U.log("picture in picture: $e")
            }
        }
    }

    /** Incognito tabs: no screenshots, and the recent apps screen shows no picture of them (like Chrome). */
    fun secure(on: Boolean) {
        if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onPause() {
        super.onPause()
        if (!restarting) Tabs.saveSession()
        CookieManager.getInstance().flush()
        Tabs.activeView()?.onPause()
    }

    override fun onStop() {
        super.onStop()
        // The launcher icon takes the accent colour (only while AndroidCraft is not on screen).
        if (!restarting) Icons.apply()
    }

    override fun onResume() {
        super.onResume()
        Tabs.activeView()?.onResume()
    }

    /** Update / restore: AndroidCraft starts again with the same tabs. */
    fun restart(saveSession: Boolean = true) {
        if (saveSession) Tabs.saveSession()
        // A restored backup's session.txt must not be overwritten on the way out.
        restarting = true
        CookieManager.getInstance().flush()
        startActivity(Intent(this, Restarter::class.java).putExtra("pid", android.os.Process.myPid()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private var restarting = false

    override fun onDestroy() {
        if (isFinishing && !restarting) Tabs.saveSession()
        super.onDestroy()
    }
}
