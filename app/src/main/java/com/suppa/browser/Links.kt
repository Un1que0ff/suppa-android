package com.suppa.browser

import android.net.Uri

/**
 * Addresses before they open: tracking parts removed (Clean links), and
 * http:// sites tried as https:// first (Secure connections first), like BrowserCraft.
 */
object Links {
    /** Query parameters that only track you (a built-in list; nothing is downloaded). */
    private val TRACKING = setOf(
        "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "ysclid", "twclid", "ttclid",
        "igshid", "igsh", "mc_cid", "mc_eid", "mkt_tok", "_hsenc", "_hsmi", "hsctatracking", "oly_anon_id", "oly_enc_id",
        "vero_id", "vero_conv", "__s", "_openstat", "spm", "scm", "s_cid", "wickedid", "rb_clickid", "sc_cid",
        "trk", "trkCampaign", "trackingId", "ref_src", "ref_url", "si", "feature", "pp",
    )
    private val TRACKING_PREFIX = listOf("utm_", "pk_", "mtm_", "hsa_", "ga_", "itm_")
    private val TRACKING_LC = TRACKING.map { it.lowercase() }.toSet()

    private fun isTracking(host: String, name: String): Boolean {
        val n = name.lowercase()
        if (TRACKING_PREFIX.any { n.startsWith(it) }) return true
        if (n !in TRACKING_LC) return false
        // A few short names are tracking only on some sites.
        return when (n) {
            "si" -> host.endsWith("youtube.com") || host == "youtu.be"
            "feature", "pp" -> host.endsWith("youtube.com") || host == "youtu.be"
            "trk" -> host.endsWith("linkedin.com")
            "spm", "scm" -> host.endsWith("aliexpress.com") || host.endsWith("taobao.com") || host.endsWith("tmall.com")
            else -> true
        }
    }

    /** The address without its tracking parameters (Settings -> Browsing -> Clean links). */
    fun clean(url: String): String {
        if (!Prefs.cleanLinks || !url.startsWith("http") || !url.contains('?')) return url
        return try {
            val u = Uri.parse(url)
            val host = u.host?.lowercase() ?: return url
            val q = u.encodedQuery ?: return url
            val parts = q.split('&').filter { it.isNotEmpty() }
            val kept = parts.filter { p -> !isTracking(host, Uri.decode(p.substringBefore('='))) }
            if (kept.size == parts.size) return url
            u.buildUpon().encodedQuery(if (kept.isEmpty()) null else kept.joinToString("&")).build().toString()
        } catch (_: Exception) {
            url
        }
    }

    private fun isLocal(host: String): Boolean =
        host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home") || host.endsWith(".internal") ||
            !host.contains('.') || Regex("^[0-9.]+$").matches(host) || host.contains(':')

    /** http://site -> https://site, unless the site is local or you opened its http version anyway. */
    fun upgrade(url: String): String? {
        if (!Prefs.httpsFirst || !url.startsWith("http://", ignoreCase = true)) return null
        val host = U.hostOf(url)
        if (host.isEmpty() || isLocal(host) || Prefs.hostIn(Prefs.httpAllow, host)) return null
        return "https://" + url.substring(7)
    }

    /** "Open anyway": this site's http:// pages open without asking again. */
    fun allowHttp(url: String) {
        val h = U.siteOf(url)
        if (h.isEmpty() || h in Prefs.httpAllow) return
        Prefs.httpAllow.add(h)
        Prefs.save()
    }
}
