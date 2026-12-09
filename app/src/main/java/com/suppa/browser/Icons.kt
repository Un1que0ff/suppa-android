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
        "purple" to "#b07cff", "green" to "#4cd37b", "mint" to "#52b28d", "cyan" to "#3cd6e0", "yellow" to "#ffd43b",
        "red" to "#ff8a8a", "blue" to "#5b9dff", "orange" to "#ff9a3c", "pink" to "#ff6fb5",
    )

    /** The icon colour nearest to the accent (any custom colour or the phone's own), by its hue:
     *  teal and turquoise get the cyan icon, not the green one. */
    fun nameFor(accent: String): String {
        val c = accent.removePrefix("#").toLongOrNull(16) ?: return "purple"
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toInt() or 0xff000000.toInt(), hsv)
        // Grey (no colour of its own): the default icon.
        if (hsv[1] < 0.12f) return "purple"
        return COLORS.minByOrNull { (_, hex) ->
            val o = FloatArray(3)
            android.graphics.Color.colorToHSV(hex.removePrefix("#").toLong(16).toInt() or 0xff000000.toInt(), o)
            val d = Math.abs(hsv[0] - o[0])
            minOf(d, 360f - d)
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
