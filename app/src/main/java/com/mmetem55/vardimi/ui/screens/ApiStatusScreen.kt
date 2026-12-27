package com.mmetem55.vardimi.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Http
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.SmallButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProbeKind { GET, FORM, SOAP }

private data class EndpointSpec(
    val id: String,
    val group: String,
    val name: String,
    val url: String,
    val kind: ProbeKind = ProbeKind.GET,
    val body: String = "",
    val soapAction: String = "",
    val headers: Map<String, String> = emptyMap(),
)

private data class ProbeResult(
    val ok: Boolean,
    val code: Int,
    val ms: Long,
    val bytes: Int,
    val summary: String,
    val detail: String,
    val at: String,
)

private val ENDPOINTS = listOf(
    // İETT Web (iett.istanbul)
    EndpointSpec(
        "iett_status", "İETT Web", "Hat Durumu (GetLineStatus)",
        "https://iett.istanbul/tr/RouteStation/GetLineStatus?rcode=15F",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),
    EndpointSpec(
        "iett_routes", "İETT Web", "Güzergâhlar (GetAllRoute)",
        "https://iett.istanbul/tr/RouteStation/GetAllRoute?rcode=15F",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),
    EndpointSpec(
        "iett_pin", "İETT Web", "Güzergâh Çizgisi (GetRoutePinV2)",
        "https://iett.istanbul/tr/RouteStation/GetRoutePinV2?q=15F_G_D0",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),
    EndpointSpec(
        "iett_plan_web", "İETT Web", "Sefer Saatleri (Web)",
        "https://iett.istanbul/tr/RouteStation/GetScheduledDepartureTimes",
        kind = ProbeKind.FORM,
        body = "rstart=&rend=&timeschule=&freq=&lngid=1&hCode=15F",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),
    EndpointSpec(
        "iett_ann_web", "İETT Web", "Duyurular (Web)",
        "https://iett.istanbul/tr/Announcement/GetAnnouncementForHomepage?langid=1",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),
    EndpointSpec(
        "iett_stop_routes", "İETT Web", "Duraktan Geçen Hatlar (JSON)",
        "https://iett.istanbul/tr/RouteStationAgent/GetRouteByStation?dcode=262541&langid=1&debug=1",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),
    EndpointSpec(
        "iett_station_eta", "İETT Web", "Durak Varış / ETA (GetStationInfo)",
        "https://iett.istanbul/tr/RouteStation/GetStationInfo?dcode=262541&langid=1",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),
    EndpointSpec(
        "iett_ann_page", "İETT Web", "Tüm Duyurular (Sayfalı POST)",
        "https://iett.istanbul/tr/Announcement",
        kind = ProbeKind.FORM,
        body = "Page=1&lngid=1",
        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
    ),

    // İETT SOAP (api.ibb.gov.tr/iett)
    EndpointSpec(
        "soap_filo", "İETT SOAP", "Canlı Araç (SeferGerceklesme)",
        "https://api.ibb.gov.tr/iett/FiloDurum/SeferGerceklesme.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetHatOtoKonum_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetHatOtoKonum_json xmlns="http://tempuri.org/"><HatKodu>15F</HatKodu></GetHatOtoKonum_json></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "soap_hdg", "İETT SOAP", "Hat Listesi (HatDurakGuzergah)",
        "https://api.ibb.gov.tr/iett/UlasimAnaVeri/HatDurakGuzergah.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetGaraj_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetGaraj_json xmlns="http://tempuri.org/"/></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "soap_plan", "İETT SOAP", "Sefer Saati (PlanlananSeferSaati)",
        "https://api.ibb.gov.tr/iett/UlasimAnaVeri/PlanlananSeferSaati.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetPlanlananSeferSaati_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetPlanlananSeferSaati_json xmlns="http://tempuri.org/"><HatKodu>15F</HatKodu></GetPlanlananSeferSaati_json></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "soap_duy", "İETT SOAP", "Duyurular (Duyurular.asmx)",
        "https://api.ibb.gov.tr/iett/UlasimDinamikVeri/Duyurular.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetDuyurular_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetDuyurular_json xmlns="http://tempuri.org/"/></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "soap_ibb", "İETT SOAP", "Hat Durakları (ibb.asmx)",
        "https://api.ibb.gov.tr/iett/ibb/ibb.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/DurakDetay_GYY",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><DurakDetay_GYY xmlns="http://tempuri.org/"><hat_kodu>15F</hat_kodu></DurakDetay_GYY></soap:Body></soap:Envelope>"""
    ),

    // İETT (Ek Servisler)
    EndpointSpec(
        "iett_ek_bozuk", "İETT (Ek)", "Bozuk Yol (GetBozukSatih)",
        "https://api.ibb.gov.tr/iett/FiloDurum/SeferGerceklesme.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetBozukSatih_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetBozukSatih_json xmlns="http://tempuri.org/"/></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "iett_ek_kaza", "İETT (Ek)", "Otobüs Kazaları (GetKazaLokasyon)",
        "https://api.ibb.gov.tr/iett/FiloDurum/SeferGerceklesme.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetKazaLokasyon_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetKazaLokasyon_json xmlns="http://tempuri.org/"><Tarih>2026-12-26</Tarih></GetKazaLokasyon_json></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "iett_ek_hatservis", "İETT (Ek)", "Hat Durumu XML (HatServisi_GYY)",
        "https://api.ibb.gov.tr/iett/ibb/ibb.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/HatServisi_GYY",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><HatServisi_GYY xmlns="http://tempuri.org/"><hat_kodu>15F</hat_kodu></HatServisi_GYY></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "iett_ek_yolculuk", "İETT (Ek)", "En Yoğun 50 Hat (ibb360)",
        "https://api.ibb.gov.tr/iett/ibb/ibb360.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetIettYolculukHat_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetIettYolculukHat_json xmlns="http://tempuri.org/"><Tarih>2026-12-25</Tarih></GetIettYolculukHat_json></soap:Body></soap:Envelope>"""
    ),
    EndpointSpec(
        "iett_ek_yakit", "İETT (Ek)", "Akaryakıt Toplam (AracOzellik)",
        "https://api.ibb.gov.tr/iett/AracAnaVeri/AracOzellik.asmx",
        kind = ProbeKind.SOAP,
        soapAction = "http://tempuri.org/GetAkarYakitToplamLitre_json",
        body = """<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><GetAkarYakitToplamLitre_json xmlns="http://tempuri.org/"><Yil>2026</Yil><Ay>11</Ay></GetAkarYakitToplamLitre_json></soap:Body></soap:Envelope>"""
    ),

    // İBB REST & Açık Veri
    EndpointSpec(
        "metro_lines", "İBB REST & Açık Veri", "Metro İstanbul Hatlar",
        "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/GetLines"
    ),
    EndpointSpec(
        "metro_status", "İBB REST & Açık Veri", "Metro İstanbul Sefer Durumu",
        "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/GetServiceStatuses"
    ),
    EndpointSpec(
        "metro_stations", "İBB REST & Açık Veri", "Metro İstanbul İstasyonlar",
        "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/GetStations"
    ),
    EndpointSpec(
        "ispark", "İBB REST & Açık Veri", "İSPARK Otopark",
        "https://api.ibb.gov.tr/ispark/Park"
    ),
    EndpointSpec(
        "aqi", "İBB REST & Açık Veri", "Hava Kalitesi İstasyonları",
        "https://api.ibb.gov.tr/havakalitesi/OpenDataPortalHandler/GetAQIStations"
    ),
    EndpointSpec(
        "tkm_idx", "İBB REST & Açık Veri", "TKM Trafik Endeksi",
        "https://api.ibb.gov.tr/tkmservices/api/TrafficData/v1/TrafficIndexHistory/28/H"
    ),
    EndpointSpec(
        "tkm_live", "İBB REST & Açık Veri", "TKM Anlık Trafik (Avr/And)",
        "https://tkmservices.ibb.gov.tr/web/api/TrafficData/v1/TrafficIndex_Sc1_Cont"
    ),
    EndpointSpec(
        "tkm_ann", "İBB REST & Açık Veri", "TKM Trafik Duyuruları",
        "https://tkmservices.ibb.gov.tr/web/api/IntensityMap/v1/CurrentAnnouncement"
    ),
    EndpointSpec(
        "ckan", "İBB REST & Açık Veri", "İBB Açık Veri (CKAN)",
        "https://data.ibb.gov.tr/api/3/action/package_search?q=iett&rows=1"
    ),

    // Üçüncü Taraf
    EndpointSpec(
        "pharmacy", "Diğer Servisler", "Nöbetçi Eczane (TeknikZeka)",
        "https://api.teknikzeka.net/eczane/api.php?islem=nobetci&il=ISTANBUL"
    ),
    EndpointSpec(
        "afad", "Diğer Servisler", "AFAD Son Depremler",
        "https://servisnet.afad.gov.tr/apigateway/deprem/apiv2/event/filter?limit=1&orderby=timedesc"
    ),
    EndpointSpec(
        "dams", "Diğer Servisler", "Baraj Doluluk (dolulukorani.com)",
        "https://www.dolulukorani.com/api/v1/provinces/istanbul"
    ),
    EndpointSpec(
        "photon", "Diğer Servisler", "Yer Arama (Photon)",
        "https://photon.komoot.io/api/?q=taksim&limit=1"
    ),
)

private fun runProbe(spec: EndpointSpec): ProbeResult {
    val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    val t0 = System.currentTimeMillis()
    val timeoutMs = if (spec.kind == ProbeKind.SOAP) 8_000 else 10_000
    var conn: HttpURLConnection? = null
    return try {
        val u = URL(spec.url)
        if (!u.protocol.equals("https", ignoreCase = true)) {
            throw SecurityException("Yalnızca HTTPS desteklenir")
        }
        conn = (u.openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", Http.UA)
            spec.headers.forEach { (k, v) -> setRequestProperty(k, v) }
            when (spec.kind) {
                ProbeKind.GET -> {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json, text/html, */*; q=0.8")
                }
                ProbeKind.FORM -> {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    setRequestProperty("Accept", "text/html, */*; q=0.8")
                    outputStream.use { it.write(spec.body.toByteArray(Charsets.UTF_8)) }
                }
                ProbeKind.SOAP -> {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "text/xml; charset=utf-8")
                    setRequestProperty("SOAPAction", "\"${spec.soapAction}\"")
                    setRequestProperty("Accept", "text/xml")
                    outputStream.use { it.write(spec.body.toByteArray(Charsets.UTF_8)) }
                }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val ms = System.currentTimeMillis() - t0
        val clean = raw.replace(Regex("""\s+"""), " ").trim()
        val fault = Regex("""<faultstring[^>]*>(.*?)</faultstring>""", RegexOption.DOT_MATCHES_ALL)
            .find(raw)?.groupValues?.get(1)?.trim()
        val summary = when {
            code == 200 && raw.isBlank() -> "Boş yanıt (200)"
            code == 200 -> "Çalışıyor"
            !fault.isNullOrBlank() -> fault.take(64)
            else -> "HTTP $code"
        }
        val detail = buildString {
            appendLine("URL: ${spec.url}")
            appendLine("Durum: HTTP $code · ${ms} ms · ${raw.toByteArray(Charsets.UTF_8).size} bayt · $stamp")
            if (!fault.isNullOrBlank()) appendLine("SOAP Hata: $fault")
            if (clean.isNotBlank()) append("Önizleme: ${clean.take(260)}")
        }
        ProbeResult(code == 200 && raw.isNotBlank(), code, ms, raw.toByteArray(Charsets.UTF_8).size, summary, detail, stamp)
    } catch (e: java.net.SocketTimeoutException) {
        val ms = System.currentTimeMillis() - t0
        ProbeResult(false, -1, ms, 0, "Zaman aşımı", "URL: ${spec.url}\nDurum: Zaman aşımı (${ms} ms) · $stamp\nHata: ${e.message ?: "timeout"}", stamp)
    } catch (e: Exception) {
        val ms = System.currentTimeMillis() - t0
        ProbeResult(false, -1, ms, 0, e.javaClass.simpleName, "URL: ${spec.url}\nDurum: Hata (${ms} ms) · $stamp\n${e.javaClass.simpleName}: ${e.message ?: "-"}", stamp)
    } finally {
        conn?.disconnect()
    }
}

@Composable
fun ApiStatusScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val results = remember { mutableStateMapOf<String, ProbeResult>() }
    var running by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var circuitSec by remember { mutableStateOf(Http.iettRemainingSec()) }

    fun testOne(spec: EndpointSpec) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runProbe(spec) }
            results[spec.id] = r
            circuitSec = Http.iettRemainingSec()
        }
    }

    fun testAll() {
        if (running) return
        running = true
        scope.launch {
            for (spec in ENDPOINTS) {
                val r = withContext(Dispatchers.IO) { runProbe(spec) }
                results[spec.id] = r
            }
            circuitSec = Http.iettRemainingSec()
            running = false
        }
    }

    fun copyReport() {
        val sb = StringBuilder()
        sb.appendLine("Vardı mı? — Veri Kaynakları Durum Raporu")
        sb.appendLine("Tarih: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}")
        sb.appendLine("İETT Circuit Breaker: ${if (circuitSec > 0) "AÇIK (${circuitSec}s, ${Http.iettOpenReason()})" else "Kapalı"}")
        sb.appendLine()
        for (spec in ENDPOINTS) {
            val r = results[spec.id]
            if (r == null) sb.appendLine("[BEKLIYOR] ${spec.group} | ${spec.name}")
            else {
                sb.appendLine("[${if (r.ok) "OK" else "HATA"} ${r.code}] ${spec.group} | ${spec.name} (${r.ms} ms, ${r.bytes} B) — ${r.summary}")
                sb.appendLine(r.detail.prependIndent("  "))
            }
        }
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("VardiMi API Raporu", sb.toString()))
        Toast.makeText(ctx, R.string.api_diag_copied, Toast.LENGTH_SHORT).show()
    }

    val okCount = results.values.count { it.ok }
    val failCount = results.values.count { !it.ok }
    val grouped = remember { ENDPOINTS.groupBy { it.group }.entries.toList() }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(
            stringResource(R.string.api_diag_title),
            stringResource(R.string.api_diag_sub),
            Modifier.padding(top = 8.dp),
            onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(Icons.Filled.ContentCopy, stringResource(R.string.api_diag_copy), { copyReport() })
                    IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), { testAll() })
                }
            }
        )
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SectionCard(stringResource(R.string.api_diag_summary)) {
                    Hint(
                        if (results.isEmpty()) stringResource(R.string.api_diag_hint)
                        else "$okCount çalışan · $failCount hatalı · ${ENDPOINTS.size} uç nokta"
                    )
                    if (circuitSec > 0) {
                        Text(
                            "İETT SOAP devre kesici açık: ${circuitSec} sn (${Http.iettOpenReason()})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallButton(
                            stringResource(if (running) R.string.api_diag_testing else R.string.api_diag_test_all),
                            { testAll() },
                            Icons.Filled.NetworkCheck,
                            filled = true
                        )
                        if (circuitSec > 0) {
                            SmallButton(
                                stringResource(R.string.api_diag_reset_cb),
                                { Http.resetIettCircuit(); circuitSec = 0L },
                                Icons.Filled.Refresh
                            )
                        }
                        if (running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }
            items(grouped) { (group, specs) ->
                SectionCard(group) {
                    specs.forEachIndexed { idx, spec ->
                        if (idx > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        val r = results[spec.id]
                        val isOpen = expanded == spec.id
                        val statusColor = when {
                            r == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            r.ok -> Color(0xFF1B8E3E)
                            else -> MaterialTheme.colorScheme.error
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { expanded = if (isOpen) null else spec.id }
                                .padding(vertical = 4.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(spec.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Text(
                                    when {
                                        r == null -> "—"
                                        r.ok -> "OK · ${r.ms} ms"
                                        r.code > 0 -> "HTTP ${r.code} · ${r.ms} ms"
                                        else -> "${r.summary} · ${r.ms} ms"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = statusColor
                                )
                            }
                            if (r != null && !r.ok) {
                                Text(r.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            if (isOpen) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    r?.detail ?: "URL: ${spec.url}\nHenüz test edilmedi.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                TextButton(onClick = { testOne(spec) }, contentPadding = PaddingValues(0.dp)) {
                                    Text(stringResource(R.string.api_diag_test_one))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
