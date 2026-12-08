// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]
package org.meshmsg.app.hamyar

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import org.meshmsg.app.ui.theme.HamyarColors as Hy

/**
 * A dorm guest's gate pass (Hamyar worker src/routes/guest-link.ts). The guest gets a link by Bale Safir:
 * https://<university>.hamyared.ir/guest/<id>.<signature>. Its page's «add to the Hamyar app» button opens
 * hamyarpass://add?u=<link>; the app fetches <link>/pass.json and keeps it. While a pass is valid today and this phone
 * holds no student card, the phone answers the guard's NFC tap (CardHceService) with the pass's HYG1 code.
 * No Hamyar account is needed: a guest is usually not a student.
 */
data class GuestPass(
    val link: String, val guestName: String, val dormitory: String, val host: String,
    val startDate: String, val endDate: String, val startJalali: String, val endJalali: String,
    val status: String, val statusFa: String, val nfc: String?, val qr: String?,
)

object GuestPasses {
    private const val PREFS = "hamyar_guest_passes"
    /** Only links of Hamyar's own university sites are fetched. */
    private val LINK = Regex("""^https://[a-z0-9-]{1,40}\.hamyared\.ir/guest/\d{1,12}\.[A-Za-z0-9_-]{43}$""")
    val NFC = Regex("""^HYG1\.[a-z0-9-]{1,40}\.\d{1,12}\.[A-Za-z0-9_-]{22}$""")

    fun isLink(s: String?) = s != null && LINK.matches(s.trim())

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(ctx: Context): List<GuestPass> {
        val a = runCatching { JSONArray(prefs(ctx).getString("passes", "[]")) }.getOrElse { JSONArray() }
        return (0 until a.length()).mapNotNull { runCatching { parse(a.getJSONObject(it)) }.getOrNull() }
    }

    private fun save(ctx: Context, list: List<GuestPass>) {
        val a = JSONArray()
        list.forEach { p ->
            a.put(JSONObject().put("link", p.link).put("guest_name", p.guestName).put("dormitory", p.dormitory).put("host", p.host)
                .put("start_date", p.startDate).put("end_date", p.endDate).put("start_jalali", p.startJalali).put("end_jalali", p.endJalali)
                .put("status", p.status).put("status_fa", p.statusFa)
                .put("pass", if (p.nfc == null) JSONObject.NULL else JSONObject().put("nfc", p.nfc).put("qr", p.qr)))
        }
        prefs(ctx).edit().putString("passes", a.toString()).apply()
    }

    private fun parse(o: JSONObject): GuestPass {
        val pass = o.optJSONObject("pass")
        val nfc = pass?.optString("nfc")?.takeIf { NFC.matches(it) }
        return GuestPass(
            o.getString("link"), o.optString("guest_name"), o.optString("dormitory"), o.optString("host"),
            o.optString("start_date"), o.optString("end_date"), o.optString("start_jalali"), o.optString("end_jalali"),
            o.optString("status"), o.optString("status_fa"), nfc, pass?.optString("qr")?.takeIf { it.startsWith("https://") },
        )
    }

    /** Fetches the link's pass and keeps it (a pass already kept is refreshed: approval may have changed). */
    suspend fun fetch(ctx: Context, link: String): GuestPass = withContext(Dispatchers.IO) {
        val l = link.trim()
        if (!isLink(l)) throw HamyarError("bad_link", 400)
        val c = URL("$l/pass.json").openConnection() as HttpURLConnection
        val p = try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            if (code == 404) throw HamyarError("bad_link", 404)
            if (code >= 400) throw HamyarError("http_$code", code)
            parse(JSONObject(c.inputStream.bufferedReader().use { it.readText() }).put("link", l))
        } catch (e: java.io.IOException) {
            throw HamyarError("network", 0)
        } finally {
            c.disconnect()
        }
        save(ctx, listOf(p) + all(ctx).filter { it.link != l })
        p
    }

    fun remove(ctx: Context, link: String) = save(ctx, all(ctx).filter { it.link != link })

    private fun today() = LocalDate.now(ZoneId.of("Asia/Tehran")).toString()

    /** Valid now: approved, and today within its dates (the server checks again when the guard taps). */
    fun validToday(p: GuestPass) = p.nfc != null && p.status == "approved" && today() >= p.startDate && today() <= p.endDate

    /** The NFC answer for the guard's phone: the first pass valid today, or null. */
    fun nfcCode(ctx: Context): String? = all(ctx).firstOrNull(::validToday)?.nfc
}

/** The guest's passes: QR for the guard's camera, NFC while the phone is unlocked. Reached from the guest's link. */
@Composable
fun GuestPassScreen(addLink: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var passes by remember { mutableStateOf(GuestPasses.all(ctx)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun refresh(link: String) {
        busy = true; error = null
        scope.launch {
            runCatching { GuestPasses.fetch(ctx, link) }.onFailure { error = errCode(it) }
            passes = GuestPasses.all(ctx)
            busy = false
        }
    }
    // a new link is added; the kept ones are refreshed (their approval or dates may have changed)
    LaunchedEffect(addLink) {
        if (addLink != null) refresh(addLink)
        else passes.forEach { p -> runCatching { GuestPasses.fetch(ctx, p.link) } }.also { passes = GuestPasses.all(ctx) }
    }
    Column(Modifier.fillMaxSize().background(Hy.sand100).verticalScroll(rememberScrollState())) {
        HyHeader("برگهٔ ورود مهمان", "برای ورود به خوابگاه دانشگاه", onBack)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (busy) Text("در حال دریافت برگه…", color = Hy.ink600, fontSize = 13.sp)
            when (error) {
                null -> {}
                "bad_link" -> Text("این لینک دعوت معتبر نیست.", color = Hy.rose600, fontSize = 13.sp)
                else -> ErrorLine(error)
            }
            if (passes.isEmpty() && !busy) Text("هنوز برگه‌ای در این گوشی نیست. لینک دعوتی را که در «بله» گرفته‌اید باز کنید و «افزودن به اپ همیار» را بزنید.", color = Hy.ink600, fontSize = 13.sp, lineHeight = 22.sp)
            passes.forEach { p -> GuestPassCard(p) { GuestPasses.remove(ctx, p.link); passes = GuestPasses.all(ctx) } }
        }
    }
}

@Composable
private fun GuestPassCard(p: GuestPass, onRemove: () -> Unit) {
    val ok = GuestPasses.validToday(p)
    HyCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(p.guestName, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Hy.ink900)
            Text("خوابگاه ${p.dormitory}${if (p.host.isNotEmpty()) " · مهمانِ ${p.host}" else ""}", fontSize = 13.sp, color = Hy.ink600)
            Text("از ${fa(p.startJalali)} تا ${fa(p.endJalali)}", fontSize = 13.sp, color = Hy.ink600)
            Text(
                when {
                    ok -> "✓ معتبر برای امروز"
                    p.nfc != null && p.status == "approved" -> "امروز در بازهٔ این دعوت نیست"
                    else -> p.statusFa.ifEmpty { p.status }
                },
                color = if (ok) Hy.emerald700 else Hy.rose700, fontWeight = FontWeight.Bold,
            )
            val qr = p.qr
            if (ok && qr != null) {
                val bmp = remember(qr) { qrBitmap(qr) }
                Image(bmp, "کد QR برگهٔ ورود", Modifier.size(220.dp).align(Alignment.CenterHorizontally))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconTile(Icons.Filled.Lock, Hy.brand700, Hy.brand50, 36.dp)
                    Text("با NFC: قفل گوشی را باز کنید و آن را پشت گوشی نگهبان بگیرید؛ یا همین کد را نشان دهید.", fontSize = 12.sp, color = Hy.ink900, modifier = Modifier.weight(1f))
                }
            }
            HyPill("حذف از این گوشی", bg = Hy.sand200, fg = Hy.ink900, onClick = onRemove)
        }
    }
}
