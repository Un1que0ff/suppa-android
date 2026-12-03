package com.suppa.browser

import android.content.ComponentName
import android.content.pm.PackageManager

/**
 * The launcher icon follows the accent colour: AndroidManifest.xml has one
 * launcher entry (activity-alias) per accent colour, and only the one closest
 * to the chosen accent is turned on. It changes when AndroidCraft goes to the
 * background, so the launcher never redraws under your finger.
 */
object Icons {
    private val COLORS = listOf(
        "purple" to "#b07cff", "green" to "#4cd37b", "cyan" to "#3cd6e0", "yellow" to "#ffd43b",
        "red" to "#ff8a8a", "blue" to "#5b9dff", "orange" to "#ff9a3c", "pink" to "#ff6fb5",
    )

    /** The icon colour nearest to the accent (any custom colour or the phone's own). */
    fun nameFor(accent: String): String {
        val c = accent.removePrefix("#").toLongOrNull(16) ?: return "purple"
        fun ch(v: Long, s: Int) = (v shr s and 255).toDouble()
        return COLORS.minByOrNull { (_, hex) ->
            val o = hex.removePrefix("#").toLong(16)
            // Weighted RGB distance (green counts most for the eye).
            val dr = ch(c, 16) - ch(o, 16)
            val dg = ch(c, 8) - ch(o, 8)
            val db = ch(c, 0) - ch(o, 0)
            2 * dr * dr + 4 * dg * dg + 3 * db * db
        }?.first ?: "purple"
    }

    fun apply() {
        val want = nameFor(Prefs.accentColor())
        val pm = U.ctx.packageManager
        val pkg = U.ctx.packageName
        try {
            val target = ComponentName(pkg, "com.suppa.browser.Icon_$want")
            if (pm.getComponentEnabledSetting(target) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(target, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            }
            for ((name, _) in COLORS) {
                if (name == want) continue
                val c = ComponentName(pkg, "com.suppa.browser.Icon_$name")
                val state = pm.getComponentEnabledSetting(c)
                val on = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && name == "purple")
                if (on) pm.setComponentEnabledSetting(c, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        } catch (e: Exception) {
            U.log("launcher icon: $e")
        }
    }
}
