package com.suppa.browser

import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Addresses and payment methods (cards, PayPal) that AndroidCraft fills into
 * forms. Kept encrypted on the phone with the passwords' key (autofill.json).
 *
 * Pages never see the list: page.js only shows a "Fill in" button under a
 * form's address or card field; the choice is made in AndroidCraft's own
 * dialog, and only the chosen entry is handed to that page. A card is handed
 * over only after the fingerprint, face or screen lock. Security codes (CVV)
 * are never saved.
 */
object Autofill {
    val KINDS = listOf("address", "card", "paypal")
    // Fields of each kind (also what the Settings page edits).
    private val FIELDS = mapOf(
        "address" to listOf("given", "family", "org", "line1", "line2", "city", "state", "zip", "country", "tel", "email"),
        "card" to listOf("name", "number", "month", "year", "nick"),
        "paypal" to listOf("email", "nick"),
    )

    private var data: JSONObject? = null
    private fun file() = File(U.dataDir(), "autofill.json")

    private fun all(): JSONObject {
        data?.let { return it }
        val enc = try { JSONObject(U.readText(file()) ?: "{}").optString("enc") } catch (_: Exception) { "" }
        val o = (if (enc.isEmpty()) null else Passwords.decrypt(enc))?.let { try { JSONObject(it) } catch (_: Exception) { null } } ?: JSONObject()
        for (k in KINDS) if (o.optJSONArray(k) == null) o.put(k, JSONArray())
        return o.also { data = it }
    }

    private fun save() {
        U.writeAtomic(file(), U.obj("v" to 1, "enc" to Passwords.encrypt(all().toString())).toString())
        version++
        Sync.changed()
    }

    // ---- sync with BrowserCraft (Sync.kt) ---------------------------------------------------

    /** Goes up with every change (sync checks nothing changed while it worked). */
    var version = 0
        private set

    /** Copies of the saved entries of [kind] (each has an id). */
    fun forSync(kind: String): List<JSONObject> = items(kind).map { o ->
        JSONObject(o.toString()).also { if (it.optString("id").isEmpty()) { val id = UUID.randomUUID().toString(); o.put("id", id); it.put("id", id) } }
    }

    /** The synced entries replace the saved ones of [kind] (fields AndroidCraft keeps itself stay). */
    fun replaceFromSync(kind: String, entries: List<JSONObject>) {
        val old = items(kind).associateBy { it.optString("id") }
        val a = JSONArray()
        for (e in entries) {
            val o = old[e.optString("id")]?.let { JSONObject(it.toString()) } ?: JSONObject()
            for (k in e.keys()) {
                val v = e.optString(k)
                if (v.isEmpty()) o.remove(k) else o.put(k, v)
            }
            a.put(o)
        }
        all().put(kind, a)
        save()
        PagesHost.broadcast()
    }

    private fun list(kind: String): JSONArray = all().optJSONArray(kind) ?: JSONArray().also { all().put(kind, it) }
    private fun items(kind: String): List<JSONObject> = list(kind).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
    private fun find(kind: String, id: String) = items(kind).firstOrNull { it.optString("id") == id }

    fun has(kind: String) = items(kind).isNotEmpty()

    // ---- names shown in lists --------------------------------------------------------------

    fun digits(s: String) = s.filter { it.isDigit() }

    fun brand(number: String): String {
        val n = digits(number)
        return when {
            n.startsWith("4") -> "Visa"
            Regex("^(5[1-5]|2[2-7])").containsMatchIn(n) -> "Mastercard"
            Regex("^3[47]").containsMatchIn(n) -> "American Express"
            Regex("^(6011|65|64[4-9])").containsMatchIn(n) -> "Discover"
            Regex("^35(2[89]|[3-8])").containsMatchIn(n) -> "JCB"
            n.startsWith("62") -> "UnionPay"
            n.startsWith("220") -> "Mir"
            Regex("^(5018|5020|5038|56|57|58|6304|67)").containsMatchIn(n) -> "Maestro"
            else -> I18n.t("Card")
        }
    }

    fun label(kind: String, o: JSONObject): String = when (kind) {
        "card" -> {
            val n = digits(o.optString("number"))
            val nick = o.optString("nick").trim()
            val exp = if (o.optString("month").isNotEmpty()) "  " + o.optString("month").padStart(2, '0') + "/" + o.optString("year").takeLast(2) else ""
            (if (nick.isNotEmpty()) "$nick - " else "") + brand(n) + " •••• " + n.takeLast(4) + exp
        }
        "paypal" -> "PayPal: " + o.optString("email") + o.optString("nick").trim().let { if (it.isEmpty()) "" else " ($it)" }
        else -> listOf(
            listOf(o.optString("given"), o.optString("family")).filter { it.isNotBlank() }.joinToString(" "),
            o.optString("line1"), o.optString("city"),
        ).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { o.optString("email") }
    }

    // ---- the page side ---------------------------------------------------------------------

    /** The "Fill in" button under a field was tapped: AndroidCraft's own list, then the chosen entry for that page. */
    fun choose(kinds: List<String>, reply: (String) -> Unit) {
        U.ui {
            val entries = kinds.filter { it in KINDS }.flatMap { k -> items(k).map { k to it } }
            if (entries.isEmpty()) {
                Popup.dialog(I18n.t("Nothing saved yet"), I18n.t("Add addresses, cards and PayPal accounts in Settings -> Addresses and payments."),
                    listOf(I18n.t("Open Settings"), I18n.t("Cancel"))) { if (it == 0) manage() }
                return@ui
            }
            val title = when {
                entries.all { it.first == "address" } -> I18n.t("Fill in an address")
                else -> I18n.t("Fill in a payment method")
            }
            val buttons = entries.map { (k, o) -> label(k, o) } + I18n.t("Manage...")
            Popup.dialog(title, "", buttons) { i ->
                if (i == entries.size) { manage(); return@dialog }
                val (k, o) = entries.getOrNull(i) ?: return@dialog
                val send = { reply(U.obj("t" to "af_fill", "kind" to k, "data" to JSONObject(o.toString()).apply { remove("id"); remove("nick") }).toString()) }
                if (k == "card") {
                    Auth.require(I18n.t("Fill in a saved card")) { ok -> if (ok) send() }
                } else send()
            }
        }
    }

    private fun manage() = Commands.run("autofill")

    private var asking = false

    /** A form with an address or a card was sent: offer to save it. */
    fun offerSave(kind: String, d: JSONObject) {
        if (!Prefs.autofill || !Prefs.autofillSave || asking || kind !in KINDS) return
        val clean = JSONObject()
        for (f in FIELDS.getValue(kind)) d.optString(f).trim().take(200).let { if (it.isNotEmpty()) clean.put(f, it) }
        when (kind) {
            "card" -> {
                val n = digits(clean.optString("number"))
                if (n.length !in 12..19 || !luhn(n)) return
                clean.put("number", n)
                if (items("card").any { digits(it.optString("number")) == n }) return
            }
            "address" -> {
                if (clean.optString("line1").isEmpty() || (clean.optString("city").isEmpty() && clean.optString("zip").isEmpty())) return
                val key = { o: JSONObject -> (o.optString("line1") + "|" + o.optString("zip")).lowercase().replace(" ", "") }
                if (items("address").any { key(it) == key(clean) }) return
            }
            "paypal" -> {
                if (!clean.optString("email").contains("@")) return
                if (items("paypal").any { it.optString("email").equals(clean.optString("email"), true) }) return
            }
        }
        U.ui {
            asking = true
            val title = when (kind) {
                "card" -> I18n.t("Save this card?")
                "paypal" -> I18n.t("Save this PayPal account?")
                else -> I18n.t("Save this address?")
            }
            val note = if (kind == "card") I18n.t("The security code (CVV) is never saved.") else ""
            Popup.dialog(title, label(kind, clean) + (if (note.isNotEmpty()) "\n$note" else ""), listOf(I18n.t("Save"), I18n.t("Not now"), I18n.t("Never ask"))) { i ->
                asking = false
                when (i) {
                    0 -> { clean.put("id", UUID.randomUUID().toString()); list(kind).put(clean); save() }
                    2 -> { Prefs.autofillSave = false; Prefs.save(); PagesHost.broadcast() }
                }
            }
        }
    }

    fun luhn(n: String): Boolean {
        var sum = 0
        n.reversed().forEachIndexed { i, c ->
            var d = c - '0'
            if (i % 2 == 1) { d *= 2; if (d > 9) d -= 9 }
            sum += d
        }
        return sum % 10 == 0
    }

    // ---- Settings -> Addresses and payments ------------------------------------------------

    private fun listJson(): String {
        val o = U.obj("type" to "af_list", "on" to Prefs.autofill, "save" to Prefs.autofillSave)
        for (k in KINDS) {
            o.put(k, JSONArray().apply {
                items(k).forEach { e ->
                    val view = JSONObject(e.toString())
                    // The full card number goes to the page only for editing, after the lock screen.
                    if (k == "card") view.put("number", "")
                    put(U.obj("id" to e.optString("id"), "label" to label(k, e), "data" to view))
                }
            })
        }
        return o.toString()
    }

    fun onPage(view: WebView, v: JSONObject) {
        val reply = { s: String -> Bridge.send(view, s) }
        val kind = v.optString("kind")
        val id = v.optString("id")
        when (v.optString("op")) {
            "list" -> reply(listJson())
            "get" -> {
                val e = find(kind, id) ?: return
                Auth.require(I18n.t("Edit a saved card")) { ok ->
                    if (ok) reply(U.obj("type" to "af_item", "kind" to kind, "id" to id, "data" to e).toString())
                    else reply(U.obj("type" to "pw_toast", "text" to I18n.t("Not confirmed")).toString())
                }
            }
            "save" -> {
                if (kind !in KINDS) return
                val d = v.optJSONObject("data") ?: return
                val e = (if (id.isNotEmpty()) find(kind, id) else null) ?: JSONObject().also {
                    it.put("id", UUID.randomUUID().toString())
                    list(kind).put(it)
                }
                for (f in FIELDS.getValue(kind)) {
                    var s = d.optString(f).trim().take(200)
                    if (kind == "card" && f == "number") s = digits(s)
                    if (s.isEmpty()) e.remove(f) else e.put(f, s)
                }
                save()
                reply(listJson())
            }
            "delete" -> {
                val a = list(kind)
                for (i in a.length() - 1 downTo 0) if (a.optJSONObject(i)?.optString("id") == id) a.remove(i)
                save()
                reply(listJson())
            }
        }
    }

    fun deleteAll() {
        data = JSONObject().apply { for (k in KINDS) put(k, JSONArray()) }
        file().delete()
        version++
        Sync.changed()
    }
}
