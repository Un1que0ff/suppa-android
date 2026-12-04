package com.suppa.browser

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * "Translate" in the menu of text selected in pages: Google Translate with it, in a new
 * tab (into the interface language). Only inside AndroidCraft (not exported).
 */
class TranslateActivity : Activity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        if (text.isNotBlank() && MainActivity.isRunning()) Translate.selection(text)
        finish()
    }
}
