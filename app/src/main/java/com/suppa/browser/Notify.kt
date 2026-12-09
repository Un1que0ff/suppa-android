package com.suppa.browser

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.webkit.JavaScriptReplyProxy
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Site notifications (BrowserCraft's notify.rs): a website asks to show notifications,
 * AndroidCraft asks you once per site and remembers it (Settings -> Browsing -> Site
 * permissions). Android's WebView has no notifications of its own, so page.js gives pages
 * window.Notification, and its notifications become Android ones; tapping one opens its tab.
 * They come while the page is open in a tab (no push messages when it is closed).
 */
object Notify {
    private const val CHANNEL = "sites"
    const val EXTRA_TAB = "suppa_notif_tab"
    const val EXTRA_ID = "suppa_notif_id"
    const val EXTRA_URL = "suppa_notif_url"

    /** An Android notification -> the page that showed it (to tell it about a tap). */
    private class Shown(val tabId: Int, val pageId: Int, val reply: JavaScriptReplyProxy)
    private val shown = HashMap<Int, Shown>()

    private fun key(origin: String) = origin.trimEnd('/') + "|notifications"

    /** "granted", "denied" or "default" (not asked yet). */
    fun state(origin: String): String = when (Prefs.sitePerms[key(origin)]) {
        true -> if (androidAllows()) "granted" else "default"
        false -> "denied"
        null -> "default"
    }

    /** Allowed for the page in [t] (it is not put to sleep: its notifications keep coming). */
    fun allowed(t: Tab): Boolean {
        if (t.incognito || !t.url.startsWith("http")) return false
        val o = try { java.net.URI(t.url).let { "${it.scheme}://${it.authority}" } } catch (_: Exception) { return false }
        return Prefs.sitePerms[key(o)] == true
    }

    private fun androidAllows() = Build.VERSION.SDK_INT < 33 || Perms.has(Manifest.permission.POST_NOTIFICATIONS)

    private fun manager() = MainActivity.act.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun perm(reply: JavaScriptReplyProxy, p: String) =
        try { reply.postMessage(U.obj("t" to "notif_perm", "p" to p).toString()) } catch (_: Exception) { }

    /** {t:'notif_q' | 'notif_ask' | 'notif_show' | 'notif_close'} from page.js (main frame of a tab). */
    fun onMessage(tab: Tab, m: JSONObject, origin: String, reply: JavaScriptReplyProxy) {
        if (tab.incognito || !origin.startsWith("http")) {
            if (m.optString("t") == "notif_ask") perm(reply, "denied")
            return
        }
        when (m.optString("t")) {
            "notif_q" -> perm(reply, state(origin))
            "notif_ask" -> ask(origin, reply)
            "notif_show" -> if (state(origin) == "granted") show(tab, origin, m, reply)
            "notif_close" -> {
                val id = nid(origin, m)
                shown.remove(id)
                manager().cancel(id)
            }
        }
    }

    private fun ask(origin: String, reply: JavaScriptReplyProxy) {
        val now = state(origin)
        if (now != "default" && !(now == "granted" && !androidAllows())) return perm(reply, now)
        val allow = {
            MainActivity.act.requestPerms(if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()) { _ ->
                perm(reply, state(origin))
            }
        }
        if (Prefs.sitePerms[key(origin)] == true) return allow()
        Popup.dialog(
            I18n.f("{} wants to show notifications.", U.siteOf(origin)),
            I18n.t("AndroidCraft remembers your answer for this site."),
            listOf("Allow", "Block"), center = true,
        ) { i ->
            when (i) {
                0 -> {
                    Prefs.sitePerms[key(origin)] = true
                    Prefs.save()
                    allow()
                }
                1 -> {
                    Prefs.sitePerms[key(origin)] = false
                    Prefs.save()
                    perm(reply, "denied")
                }
                else -> perm(reply, "default")
            }
        }
    }

    /** One Android notification per site and tag (a new one with the same tag replaces it). */
    private fun nid(origin: String, m: JSONObject): Int {
        val tag = m.optString("tag")
        return if (tag.isNotEmpty()) (origin + "|" + tag).hashCode() else (origin + "|#" + m.optInt("id")).hashCode()
    }

    private fun show(tab: Tab, origin: String, m: JSONObject, reply: JavaScriptReplyProxy) {
        val ctx = MainActivity.act
        val nm = manager()
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, I18n.t("Website notifications"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val id = nid(origin, m)
        shown[id] = Shown(tab.id, m.optInt("id"), reply)
        val open = Intent(ctx, MainActivity::class.java)
            .setAction("com.suppa.browser.NOTIFICATION.$id")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_TAB, tab.id)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_URL, tab.url)
        val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = m.optString("title").take(200)
        val body = m.optString("body").take(1000)
        val build = { icon: Bitmap? ->
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_mono)
                .setContentTitle(title.ifEmpty { U.siteOf(origin) })
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setSubText(U.siteOf(origin))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setOnlyAlertOnce(m.optBoolean("renotify").not() && m.optString("tag").isNotEmpty())
            if (icon != null) n.setLargeIcon(icon)
            try { nm.notify(id, n.build()) } catch (e: Exception) { U.log("notify: $e") }
        }
        val iconUrl = m.optString("icon")
        if (!iconUrl.startsWith("https://")) return build(null)
        U.bg {
            val bmp = fetchIcon(iconUrl)
            U.ui { build(bmp) }
        }
    }

    private fun fetchIcon(url: String): Bitmap? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 5_000
        c.readTimeout = 5_000
        try {
            if (c.responseCode !in 200..299 || c.contentLengthLong > 2_000_000) null
            else c.inputStream.use { s -> BitmapFactory.decodeStream(s) }?.let { b ->
                if (b.width > 256 || b.height > 256) Bitmap.createScaledBitmap(b, 256, 256 * b.height / b.width.coerceAtLeast(1), true) else b
            }
        } finally { c.disconnect() }
    } catch (_: Exception) { null }

    /** A notification was tapped (MainActivity): its tab comes up, and the page hears about it. */
    fun opened(i: Intent): Boolean {
        val tabId = i.getIntExtra(EXTRA_TAB, 0).takeIf { it != 0 } ?: return false
        val id = i.getIntExtra(EXTRA_ID, 0)
        val url = i.getStringExtra(EXTRA_URL) ?: ""
        val site = U.hostOf(url)
        // (After a restart the tab may have another number: then a tab of that site, or the page again.)
        val t = Tabs.byId(tabId)?.takeIf { U.hostOf(it.url) == site }
            ?: Tabs.tabs.firstOrNull { !it.incognito && site.isNotEmpty() && U.hostOf(it.url) == site }
        if (t == null) {
            if (url.startsWith("http")) Tabs.newTab(url, true, false, Tabs.tabs.size)
            // (Started by the tap with the tabs restored but none shown yet: the last one.)
            else if (Tabs.activeView() == null) { if (Tabs.tabs.isEmpty()) Tabs.newTab() else Tabs.activate(Tabs.active.coerceIn(0, Tabs.tabs.size - 1)) }
        } else {
            if (Switcher.shown) Switcher.close()
            Tabs.activate(Tabs.tabs.indexOf(t))
            shown.remove(id)?.takeIf { it.tabId == tabId }?.let { s ->
                try { s.reply.postMessage(U.obj("t" to "notif_click", "id" to s.pageId).toString()) } catch (_: Exception) { }
            }
        }
        return true
    }
}
