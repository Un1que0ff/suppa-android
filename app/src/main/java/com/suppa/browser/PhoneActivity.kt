package com.suppa.browser

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/**
 * "Call or text" in the menu of selected text in pages (a phone number): one list
 * with the phone app and the messaging apps (Textra, Messages...). Only inside
 * AndroidCraft (not exported).
 */
class PhoneActivity : Activity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val num = number(text)
        if (num == null) {
            Toast.makeText(this, I18n.t("No phone number in the selected text"), Toast.LENGTH_SHORT).show()
        } else {
            val call = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num)))
            val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num)))
            val pick = Intent.createChooser(sms, num)
                .putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(call))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { startActivity(pick) } catch (_: Exception) {
                try { startActivity(call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }
        }
        finish()
    }

    companion object {
        /** The phone number in [text] (+, digits), if it is one: 6 to 15 digits, little else. */
        fun number(text: String): String? {
            val t = text.trim()
            if (t.length > 40 || !Regex("^[+(]?[0-9][0-9 ()./-]*$").matches(t.removePrefix("tel:").trim())) return null
            val digits = t.filter { it.isDigit() }
            if (digits.length !in 6..15) return null
            return (if (t.contains('+')) "+" else "") + digits
        }
    }
}
