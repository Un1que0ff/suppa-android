package com.suppa.browser

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Parcel

/**
 * Many apps (mail, chat, social apps) open links in a "custom tab" of the
 * default browser, and use their own small in-app browser when the default
 * browser offers none. AndroidCraft offers the service, so those links come to
 * MainActivity like any other link and open in a normal tab (Back returns to the app).
 *
 * The service only answers: warm-up and new sessions say yes, everything else
 * (prefetching, extra commands, messages) says no / nothing. No library needed.
 */
class CustomTabs : Service() {
    private val binder = object : Binder("android.support.customtabs.ICustomTabsService") {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == INTERFACE_TRANSACTION) return super.onTransact(code, data, reply, flags)
            reply?.writeNoException()
            // 1 = warmup, 2 = newSession: "true". Every other answer is 0: false, or no result.
            reply?.writeInt(if (code == FIRST_CALL_TRANSACTION || code == FIRST_CALL_TRANSACTION + 1) 1 else 0)
            return true
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder
}
