package com.suppa.browser

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle

/**
 * "Waze" in the menu of selected text in pages (an address): Waze opens and
 * looks it up, ready to drive there. Only inside AndroidCraft (not exported)
 * and only while Waze is installed.
 */
class WazeActivity : Activity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            ?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (text.isNotEmpty()) {
            val uri = Uri.parse("https://waze.com/ul?q=" + Uri.encode(text) + "&navigate=yes")
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(WAZE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                try { startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }
        }
        finish()
    }

    companion object {
        const val WAZE = "com.waze"

        /** The menu item shows only while Waze is installed. */
        fun sync(ctx: Context) {
            val pm = ctx.packageManager
            val has = try { pm.getPackageInfo(WAZE, 0); true } catch (_: Exception) { false }
            val c = ComponentName(ctx, WazeActivity::class.java)
            val want = if (has) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            try {
                if (pm.getComponentEnabledSetting(c) != want) pm.setComponentEnabledSetting(c, want, PackageManager.DONT_KILL_APP)
            } catch (_: Exception) {}
        }
    }
}
