package com.suppa.browser

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.min

/**
 * A page's WebView. It tells [Gestures] about every touch (pull down to
 * reload, the address bar that follows your finger) before the page gets it;
 * the page always gets every touch too (Gestures never takes one away).
 */
@SuppressLint("ViewConstructor")
class PageView(ctx: Context) : WebView(ctx) {
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        // The bar moved with your finger: the page slid along under it, so that much of the
        // move is taken out of the touch (the page doesn't also scroll by it).
        val moved = Gestures.onTouch(this, e)
        // A tap after the address bar or a menu had the focus: the page takes it
        // first, so its drop-down lists (<select>) and text fields open on the first tap.
        if (e.actionMasked == MotionEvent.ACTION_DOWN && !hasFocus()) requestFocus()
        if (moved == 0f || e.pointerCount != 1) return super.dispatchTouchEvent(e)
        // Only the finger's latest place, moved back by what the bar took: the in-between places
        // Android groups into one event would each be off by a different amount, and the page
        // would see the finger shake (it scrolls back and forth a little, the text jitters).
        val pp = arrayOf(MotionEvent.PointerProperties().also { e.getPointerProperties(0, it) })
        val pc = arrayOf(MotionEvent.PointerCoords().also { e.getPointerCoords(0, it); it.y -= moved })
        val m = MotionEvent.obtain(e.downTime, e.eventTime, e.action, 1, pp, pc, e.metaState, e.buttonState,
            e.xPrecision, e.yPrecision, e.deviceId, e.edgeFlags, e.source, e.flags)
        try { return super.dispatchTouchEvent(m) } finally { m.recycle() }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        Gestures.onScroll(this, t, t - oldt)
    }
}

/** Pull down to reload, and the address bar that hides while you scroll down (like Chrome). */
object Gestures {
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var atTop = false
    private var pulling = false
    private var pullFrom = 0f
    private var pull = 0f
    /** The page said this touch is its own (an inner list scrolled, a map, a game...). */
    private var vetoAt = 0L
    /** The page has no pull to reload (overscroll-behavior), but the bar still follows. */
    private var pullVetoAt = 0L
    private var touching = false
    private var lastTouch = 0L
    private var scrollSum = 0
    private var downRawX = 0f
    private var downRawY = 0f
    private var multi = false
    /** Scrolling after you let go (a fling), one way so far. */
    private var flingSum = 0
    /** This touch moves the bar (decided once it starts moving: up or down, one finger, the page's). */
    private var dragging = false
    private var decided = false
    /** When a touch the bar followed ended. */
    private var dragEndAt = 0L
    private var lastRawY = 0f
    lateinit var indicator: PullIndicator
    /** AndroidCraft itself scrolls the page (keeping the text still while the bar moves). */
    @JvmStatic var selfScroll = false
    /** When the page last scrolled by itself or by your finger (not by AndroidCraft). */
    var lastScrollAt = 0L
    /** The page is still moving after you let go (a fling). */
    fun settling() = !touching && android.os.SystemClock.uptimeMillis() - lastScrollAt < 90

    private fun slop() = ViewConfiguration.get(MainActivity.act).scaledTouchSlop

    fun init(stage: FrameLayout) {
        indicator = PullIndicator(stage.context)
        stage.addView(indicator, FrameLayout.LayoutParams(U.dp(40f), U.dp(40f)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
        indicator.visibility = View.GONE
    }

    /** page.js: the page handles this touch itself (its own scrolling, preventDefault...). */
    fun veto(pullOnly: Boolean = false) {
        if (pullOnly) pullVetoAt = System.currentTimeMillis() else vetoAt = System.currentTimeMillis()
        if (pulling) cancelPull()
    }

    /** Returns how far the page moved with the bar for this touch (see [MainActivity.dragBar]). */
    fun onTouch(v: WebView, e: MotionEvent): Float {
        if (Tabs.activeView() !== v) return 0f
        var moved = 0f
        lastTouch = System.currentTimeMillis()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                downX = e.x
                downY = e.y
                downRawX = e.rawX
                downRawY = e.rawY
                multi = false
                flingSum = 0
                downAt = System.currentTimeMillis()
                atTop = !v.canScrollVertically(-1)
                pulling = false
                pull = 0f
                scrollSum = 0
                dragging = false
                decided = false
                lastRawY = e.rawY
                MainActivity.act.holdBar()
            }
            MotionEvent.ACTION_POINTER_DOWN -> { multi = true; dragging = false; decided = true; if (pulling) cancelPull() else atTop = false }
            MotionEvent.ACTION_MOVE -> {
                val dy = e.y - downY
                val dx = e.x - downX
                val act = MainActivity.act
                if (!decided && !pulling) {
                    val ry = e.rawY - downRawY
                    val rx = e.rawX - downRawX
                    // Past the page's own slop first: what moved so far goes to the page, so it
                    // knows this is a scroll and never takes it for a tap on a link.
                    if (abs(ry) > 1.5f * slop() || abs(rx) > 1.5f * slop()) {
                        decided = true
                        // Up or down, not a long press (selecting text), not a touch the page keeps.
                        dragging = act.barFollows() && e.pointerCount == 1 && abs(ry) > abs(rx) && vetoAt < downAt &&
                            System.currentTimeMillis() - downAt < ViewConfiguration.getLongPressTimeout()
                        lastRawY = e.rawY
                    }
                } else if (dragging) {
                    // The page said it is its own after all: the bar stops following.
                    if (vetoAt >= downAt) dragging = false
                    else {
                        val d = e.rawY - lastRawY
                        lastRawY = e.rawY
                        moved = act.dragBar(d)
                    }
                }
                if (!pulling) {
                    if (atTop && Prefs.pullRefresh && act.barShown() && !act.barPartway() && e.pointerCount == 1 && vetoAt < downAt && pullVetoAt < downAt && dy > slop() && dy > 2 * abs(dx) &&
                        System.currentTimeMillis() - downAt < 600 && !v.canScrollVertically(-1) && !MainActivity.act.isFullscreen()
                    ) {
                        pulling = true
                        pullFrom = e.y
                    }
                } else {
                    if (v.canScrollVertically(-1)) { cancelPull(); return moved }
                    pull = e.y - pullFrom
                    if (pull < 0) { cancelPull(); atTop = false; return moved }
                    indicator.drag(pull)
                }
            }
            MotionEvent.ACTION_UP -> {
                touching = false
                if (dragging || MainActivity.act.barPartway()) dragEndAt = System.currentTimeMillis()
                if (MainActivity.act.barPartway()) MainActivity.act.settleBar()
                else if (!pulling && !dragging) barAfterSwipe(v, e)
                dragging = false
                if (pulling) {
                    pulling = false
                    if (pull > U.dp(PullIndicator.TRIGGER_DP).toFloat()) {
                        indicator.spin()
                        Commands.run("reload")
                    } else {
                        indicator.retract()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                touching = false
                dragging = false
                MainActivity.act.settleBar()
                if (pulling) cancelPull()
            }
        }
        return moved
    }

    private fun cancelPull() {
        pulling = false
        indicator.retract()
    }

    /** You let go after a swipe the bar didn't follow (the page kept it): up hides the bar, down brings it back. */
    private fun barAfterSwipe(v: WebView, e: MotionEvent) {
        val act = MainActivity.act
        if (multi) return
        val fy = e.rawY - downRawY
        val fx = e.rawX - downRawX
        if (abs(fy) < U.dp(24f) || abs(fy) < 1.5f * abs(fx)) return
        val canScroll = v.canScrollVertically(1) || v.canScrollVertically(-1)
        // A long swipe that moved nothing: what the page is made of goes to the log (once per
        // page), to find out why a site can't be scrolled.
        if (abs(fy) > U.dp(80f) && scrollSum == 0) scrollReport(v, e.x, e.y)
        if (fy < 0) {
            // The page scrolled down, or it can't scroll at all (the bar is the only thing to move).
            // The page scrolled down, it is at its end, or it can't scroll at all.
            if (scrollSum > 0 || (!v.canScrollVertically(1) && vetoAt < downAt) || (!canScroll && vetoAt < downAt)) { U.log("bar: hide (swipe fy=$fy scrolled=$scrollSum)"); act.hideBar() }
        } else {
            // At the top a swipe down always brings it back, even on pages that keep their touches
            // (overscroll-behavior, own handlers): nothing else could, the page can't scroll up.
            if (scrollSum < 0 || !v.canScrollVertically(-1)) { U.log("bar: show (swipe down fy=$fy scrolled=$scrollSum top=${!v.canScrollVertically(-1)})"); act.showBar(true) }
        }
    }

    /** The page scrolled: the bar waits while your finger is down; a fling far enough one way moves it. */
    fun onScroll(v: WebView, y: Int, dy: Int) {
        if (Tabs.activeView() !== v || dy == 0 || selfScroll) return
        lastScrollAt = android.os.SystemClock.uptimeMillis()
        val act = MainActivity.act
        if (touching) { scrollSum += dy; return }
        // At the top of the page (scrolled up to it, not just after the bar followed your finger:
        // the page can rest at its top with the bar hidden): the bar comes back.
        if (y <= 0 && dy < 0 && System.currentTimeMillis() - dragEndAt > 1000) { if (!act.barShown()) U.log("bar: show (top y=$y dy=$dy)"); act.showBar(true, force = true); return }
        // Only your fling, not the page moving by itself.
        if (System.currentTimeMillis() - lastTouch > 2500) return
        if ((dy > 0) != (flingSum > 0)) flingSum = 0
        flingSum += dy
        val need = U.dp(48f)
        if (flingSum > need && act.barShown()) act.hideBar()
        // (A fling never brings the bar back: only a swipe down does, or the top of the page.)
    }

    fun isTouching() = touching

    private var reportedUrl = ""

    private fun scrollReport(v: WebView, x: Float, y: Float) {
        val url = v.url ?: return
        if (url == reportedUrl || !url.startsWith("http")) return
        reportedUrl = url
        @Suppress("DEPRECATION") val f = v.scale.takeIf { it > 0f } ?: U.density()
        val js = """(function(x,y){try{var o=[],d=document,se=d.scrollingElement||d.documentElement,cs=function(e){return getComputedStyle(e)};
o.push('vp '+innerWidth+'x'+innerHeight+' vv '+(window.visualViewport?Math.round(visualViewport.height):'-')+' doc '+se.scrollHeight+' top '+se.scrollTop+' frames '+d.querySelectorAll('iframe,frame').length);
var m=d.querySelector('meta[name=viewport]');o.push('meta '+(m?m.content:'-'));
['documentElement','body'].forEach(function(k){var e=d[k];if(e){var c=cs(e);o.push(k+' h '+e.clientHeight+'/'+e.scrollHeight+' ov '+c.overflowY+' pos '+c.position+' ta '+c.touchAction+' ob '+c.overscrollBehaviorY);}});
var el=d.elementFromPoint(x,y),n=0;while(el&&n<14){var c=cs(el);if(el.scrollHeight>el.clientHeight+2||c.overflowY!=='visible'||c.position==='fixed'||c.touchAction!=='auto'){o.push((el.tagName+'.'+String(el.className||'').slice(0,30))+' h '+el.clientHeight+'/'+el.scrollHeight+' st '+el.scrollTop+' ov '+c.overflowY+' pos '+c.position+' ta '+c.touchAction+' pe '+c.pointerEvents);}el=el.parentElement;n++;}
return o.join(' | ');}catch(e){return 'err '+e;}})(${(x / f).toInt()},${(y / f).toInt()})"""
        v.evaluateJavascript(js) { r -> U.log("scroll check ${U.siteOf(url)}: ${r?.trim('"')?.take(1500)}") }
    }

    /** A page finished loading: a spinning indicator goes away. */
    fun loaded() {
        if (indicator.visibility == View.VISIBLE && !pulling) indicator.retract()
    }
}

/** The round reload arrow that follows your finger (Chrome's pull-to-refresh circle). */
class PullIndicator(ctx: Context) : View(ctx) {
    companion object {
        const val TRIGGER_DP = 90f
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val box = RectF()
    private var progress = 0f
    private var spinning = false
    private var spinAngle = 0f
    private var anim: ValueAnimator? = null

    init {
        elevation = U.dp(6f).toFloat()
    }

    /** Where the page starts (its top inside the stage). */
    private fun top(): Float = MainActivity.act.pageTop()

    fun drag(d: Float) {
        anim?.cancel()
        spinning = false
        visibility = VISIBLE
        val trigger = U.dp(TRIGGER_DP).toFloat()
        progress = min(1f, d / trigger)
        // Follows the finger, slower the further it goes.
        val travel = min(d * 0.55f, trigger * 0.9f)
        translationY = top() - height + travel
        alpha = 0.4f + 0.6f * progress
        rotation = d * 0.8f
        invalidate()
    }

    fun spin() {
        anim?.cancel()
        spinning = true
        progress = 1f
        alpha = 1f
        translationY = top() + U.dp(16f)
        anim = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 800
            repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { spinAngle = it.animatedValue as Float; invalidate() }
            start()
        }
        // Never spins forever (a page that never finishes loading).
        U.later(8000) { if (spinning) retract() }
    }

    fun retract() {
        anim?.cancel()
        spinning = false
        if (visibility != VISIBLE) return
        animate().translationY(top() - height).alpha(0f).setDuration(180).withEndAction { visibility = GONE }.start()
    }

    override fun onDraw(c: Canvas) {
        val accent = try { Color.parseColor(Prefs.accentColor()) } catch (_: Exception) { Color.MAGENTA }
        paint.color = try { Color.parseColor(Prefs.color("panel")) } catch (_: Exception) { Color.DKGRAY }
        val r = width / 2f
        c.drawCircle(r, r, r, paint)
        ring.color = accent
        ring.strokeWidth = U.dp(2.5f).toFloat()
        val p = U.dp(11f).toFloat()
        box.set(p, p, width - p, height - p)
        if (spinning) {
            c.drawArc(box, spinAngle, 270f, false, ring)
        } else {
            c.drawArc(box, -90f, 300f * progress, false, ring)
            if (progress >= 1f) {
                // Ready: a filled dot in the middle says "let go".
                paint.color = accent
                c.drawCircle(r, r, U.dp(3f).toFloat(), paint)
            }
        }
    }
}
