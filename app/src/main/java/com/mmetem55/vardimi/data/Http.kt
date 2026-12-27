package com.mmetem55.vardimi.data

import com.mmetem55.vardimi.Native

import java.io.File
import kotlinx.coroutines.ensureActive
import java.net.HttpURLConnection
import java.net.URL

object Http {
    private const val NS = "http://tempuri.org/"
    private const val MAX_BODY_BYTES = 16 * 1024 * 1024 // 16 MiB cap prevents OOM/DoS on oversized responses

    private fun readBounded(stream: java.io.InputStream, maxBytes: Int = MAX_BODY_BYTES): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        stream.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) throw java.io.IOException("Response exceeded limit")
                out.write(buf, 0, n)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun assertHttps(c: HttpURLConnection) {
        if (!c.url.protocol.equals("https", ignoreCase = true)) throw SecurityException("HTTPS downgrade blocked")
    }
    const val UA = "VardiMi/0.3.1 (open-source Android; github.com/mmetem55/vardi-mi)"
    /** Cheap sanity check before a response is cached: well-formed JSON with at least [min] top-level items. */
    fun looksJson(s: String, min: Int = 1): Boolean = runCatching {
        when (val v = org.json.JSONTokener(s.trim()).nextValue()) { is org.json.JSONArray -> v.length() >= min; is org.json.JSONObject -> v.length() >= min; else -> false }
    }.getOrDefault(false)

    class Status(val code: Int, val detail: String = "") : java.io.IOException(
        if (detail.isNotBlank()) "HTTP $code: $detail" else "HTTP $code"
    ) {
        /** CA/Broadcom Layer7 API Gateway assertion fault — not transient, do not blind-retry. */
        val isPolicyFault: Boolean
            get() = detail.contains("Policy Falsified", ignoreCase = true) ||
                detail.contains("Error in Assertion Processing", ignoreCase = true)
    }

    // Circuit breaker for api.ibb.gov.tr/iett/* SOAP endpoints (avoids 20s hangs + wasted retries while gateway fails).
    private const val IETT_HOST = "api.ibb.gov.tr/iett/"
    @Volatile private var iettOpenUntilMs = 0L
    @Volatile private var iettOpenReason = ""
    @Volatile private var iettTimeouts = 0

    fun isIettOpen(): Boolean = System.currentTimeMillis() < iettOpenUntilMs
    fun iettOpenReason(): String = iettOpenReason
    fun iettRemainingSec(): Long = ((iettOpenUntilMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    fun resetIettCircuit() = resetIett()
    private fun tripIett(durationMs: Long, reason: String) {
        iettOpenUntilMs = System.currentTimeMillis() + durationMs
        iettOpenReason = reason
        android.util.Log.w("VardiHttp", "IETT circuit open for ${durationMs / 1000}s: $reason")
    }
    private fun resetIett() {
        iettTimeouts = 0
        if (iettOpenUntilMs != 0L) {
            iettOpenUntilMs = 0L
            iettOpenReason = ""
        }
    }

    private fun readErrorSnippet(c: HttpURLConnection): String = runCatching {
        val raw = c.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.take(2048).orEmpty()
        if (raw.isBlank()) return@runCatching ""
        val fault = Regex("""<faultstring[^>]*>(.*?)</faultstring>""", RegexOption.DOT_MATCHES_ALL)
            .find(raw)?.groupValues?.get(1)
            ?: Regex("""<soapenv:Text[^>]*>(.*?)</soapenv:Text>""", RegexOption.DOT_MATCHES_ALL)
                .find(raw)?.groupValues?.get(1)
            ?: raw
        fault.replace(Regex("""\s+"""), " ").trim().take(160)
    }.getOrDefault("")

    /** İBB services often answer 500/502/503 for a short while: read requests are tried again with a growing pause. */
    private fun <T> retrying(retries: Int, block: () -> T): T {
        var attempt = 0
        while (true) {
            try { return block() } catch (e: java.io.IOException) {
                val temporary = e !is Status || ((e.code == 429 || e.code >= 500) && !e.isPolicyFault)
                // no route to the host is not going to heal within seconds
                if (attempt >= retries || !temporary || e is java.net.UnknownHostException || e is javax.net.ssl.SSLException) throw e
                attempt++
                Thread.sleep(600L * attempt * attempt)
            }
        }
    }

    /** Plain GET (or empty-body POST) returning the body text. */
    fun get(url: String, timeoutMs: Int = 25_000, post: Boolean = false, retries: Int = 2): String = retrying(retries) { get0(url, timeoutMs, post) }
    private fun get0(url: String, timeoutMs: Int, post: Boolean): String {
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) throw SecurityException("Only HTTPS is allowed")
        val c = parsed.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", UA); c.setRequestProperty("Accept", "application/json")
            if (post) { c.requestMethod = "POST"; c.doOutput = true; c.outputStream.use { } }
            if (c.responseCode != 200) throw Status(c.responseCode)
            assertHttps(c); return readBounded(c.inputStream)
        } finally { c.disconnect() }
    }

    /** Lightweight HTTPS GET with optional extra headers (e.g. for iett.istanbul JSON endpoints). */
    fun getText(url: String, timeoutMs: Int = 10_000, headers: Map<String, String> = emptyMap()): String {
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) throw SecurityException("Only HTTPS is allowed")
        val c = parsed.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val code = c.responseCode
            if (code != 200) throw Status(code, readErrorSnippet(c))
            assertHttps(c); return readBounded(c.inputStream)
        } finally { c.disconnect() }
    }

    /** HTTPS POST with application/x-www-form-urlencoded body (used for iett.istanbul form endpoints). */
    fun postForm(
        url: String,
        params: Map<String, String>,
        timeoutMs: Int = 10_000,
        headers: Map<String, String> = emptyMap()
    ): String {
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) throw SecurityException("Only HTTPS is allowed")
        val encoded = params.entries.joinToString("&") { (k, v) ->
            java.net.URLEncoder.encode(k, "UTF-8") + "=" + java.net.URLEncoder.encode(v, "UTF-8")
        }
        val c = parsed.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.setRequestProperty("Accept", "text/html, */*; q=0.8")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code != 200) throw Status(code, readErrorSnippet(c))
            assertHttps(c); return readBounded(c.inputStream)
        } finally { c.disconnect() }
    }

    /** Streams a URL into a file (gzip is decoded by the platform). */
    fun download(url: String, dest: File, timeoutMs: Int = 120_000) {
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) throw SecurityException("Only HTTPS is allowed")
        val c = parsed.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs; c.setRequestProperty("User-Agent", UA)
            if (c.responseCode != 200) throw Status(c.responseCode)
            c.inputStream.use { i -> dest.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
        } finally { c.disconnect() }
    }

    /**
     * Resumable download: bytes go to `<dest>.part`, a retry continues where the last one stopped (HTTP Range).
     * The file is renamed to [dest] only when its length matches the server's Content-Length and, if given, the catalogue size [expected].
     */
    suspend fun fetchFile(url: String, dest: File, expected: Long = 0L, timeoutMs: Int = 60_000, onProgress: (Long, Long) -> Unit = { _, _ -> }): Boolean {
        val part = File(dest.path + ".part"); dest.parentFile?.mkdirs()
        for (attempt in 0 until 4) {
            try {
                var have = if (part.exists()) part.length() else 0L
                val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) throw SecurityException("Only HTTPS is allowed")
        val c = parsed.openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
                    c.setRequestProperty("User-Agent", UA); c.setRequestProperty("Accept-Encoding", "identity")
                    if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                    val code = c.responseCode
                    var total = -1L
                    if (code == 416 && have > 0) total = have // the partial file already holds everything
                    else {
                        if (code != 200 && code != 206) throw java.io.IOException("HTTP $code")
                        val resumed = code == 206 && have > 0
                        if (!resumed) have = 0
                        val len = c.contentLengthLong; if (len >= 0) total = have + len
                        java.io.FileOutputStream(part, resumed).use { o -> c.inputStream.use { i ->
                            val buf = ByteArray(1 shl 16); var n = 0L
                            var told = 0L
                            val all = if (total > 0) total else expected
                            while (true) { val r = i.read(buf); if (r < 0) break; o.write(buf, 0, r); n += r
                                if (n - told > 1 shl 20) { told = n; kotlin.coroutines.coroutineContext.ensureActive(); if (all > 0) onProgress(have + n, all) } }
                        } }
                    }
                    val size = part.length()
                    if (total >= 0 && size != total) throw java.io.IOException("truncated $size/$total")
                    if (expected > 0 && size < expected) throw java.io.IOException("shorter than the catalogue: $size/$expected")
                    if (expected > 0 && size != expected) android.util.Log.w("VardiHttp", "size differs from the catalogue: $size vs $expected")
                    dest.delete()
                    if (part.renameTo(dest)) return true
                    throw java.io.IOException("rename failed")
                } finally { c.disconnect() }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: java.io.IOException) { android.util.Log.w("VardiHttp", "attempt ${attempt + 1} failed: $e"); kotlinx.coroutines.delay(1500L * (attempt + 1)) }
        }
        return false
    }
    /** POST a JSON body, return the response text. */
    fun postJson(url: String, json: String, timeoutMs: Int = 20_000, retries: Int = 1): String = retrying(retries) { postJson0(url, json, timeoutMs) }
    private fun postJson0(url: String, json: String, timeoutMs: Int): String {
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) throw SecurityException("Only HTTPS is allowed")
        val c = parsed.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Accept", "application/json"); c.setRequestProperty("User-Agent", UA)
            c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            if (c.responseCode != 200) throw Status(c.responseCode)
            assertHttps(c); return readBounded(c.inputStream)
        } finally { c.disconnect() }
    }

    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun unesc(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

    /** Full HTML entity decoder (numeric &#252;/&#xFC; + named entities like &ouml;, &uuml;, &nbsp;). */
    fun unescHtml(s: String): String {
        var r = Regex("""&#(\d+);""").replace(s) { m ->
            m.groupValues[1].toIntOrNull()?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } ?: m.value
        }
        r = Regex("""&#x([0-9A-Fa-f]+);""").replace(r) { m ->
            m.groupValues[1].toIntOrNull(16)?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } ?: m.value
        }
        return r.replace("&nbsp;", " ")
            .replace("&uuml;", "ü").replace("&Uuml;", "Ü")
            .replace("&ouml;", "ö").replace("&Ouml;", "Ö")
            .replace("&ccedil;", "ç").replace("&Ccedil;", "Ç")
            .replace("&acirc;", "â").replace("&Acirc;", "Â")
            .replace("&icirc;", "î").replace("&Icirc;", "Î")
            .replace("&rsquo;", "’").replace("&lsquo;", "‘")
            .replace("&rdquo;", "”").replace("&ldquo;", "“")
            .replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'")
            .replace("&amp;", "&")
    }

    /** Raw SOAP 1.1 call. Returns the text inside <{method}Result>…</…>, XML-unescaped when it is an escaped JSON string. */
    fun soap(url: String, method: String, params: Map<String, String> = emptyMap(), timeoutMs: Int = 30_000, retries: Int = 2): String = retrying(retries) { soap0(url, method, params, timeoutMs) }
    private fun soap0(url: String, method: String, params: Map<String, String>, timeoutMs: Int): String {
        val isIett = url.contains(IETT_HOST, ignoreCase = true)
        if (isIett && isIettOpen()) throw Status(503, iettOpenReason.ifBlank { "IETT circuit open" })
        val body = buildString {
            append("""<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>""")
            append("<$method xmlns=\"$NS\">")
            params.forEach { (k, v) -> append("<$k>${esc(v)}</$k>") }
            append("</$method></soap:Body></soap:Envelope>")
        }
        val parsed = URL(url)
        if (!parsed.protocol.equals("https", ignoreCase = true)) throw SecurityException("Only HTTPS is allowed")
        val c = parsed.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("Content-Type", "text/xml; charset=utf-8")
            c.setRequestProperty("SOAPAction", "\"$NS$method\"")
            c.setRequestProperty("User-Agent", UA)
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code != 200) {
                val detail = readErrorSnippet(c)
                val st = Status(code, detail)
                if (isIett && st.isPolicyFault) tripIett(5 * 60_000L, "Policy Falsified")
                android.util.Log.w("VardiHttp", "SOAP $method failed: ${st.message}")
                throw st
            }
            if (isIett) resetIett()
            assertHttps(c); val txt = readBounded(c.inputStream)
            return runCatching { Native.extractSoapResult(txt, method) }.getOrElse {
                val s = txt.indexOf("Result>")
                if (s < 0) return ""
                val start = s + 7
                val end = txt.lastIndexOf("</${method}Result>")
                if (end < start) return ""
                val inner = txt.substring(start, end)
                if (inner.startsWith("<")) inner else unesc(inner)
            }
        } catch (e: java.net.SocketTimeoutException) {
            if (isIett) {
                iettTimeouts++
                if (iettTimeouts >= 2) tripIett(2 * 60_000L, "Timeout")
            }
            throw e
        } finally { c.disconnect() }
    }
}

/** Tiny file cache in app cache/files dir. */
class DiskCache(private val dir: File) {
    init { dir.mkdirs() }
    private fun f(name: String) = File(dir, name)
    fun read(name: String, maxAgeMs: Long): String? {
        val file = f(name)
        if (!file.exists() || System.currentTimeMillis() - file.lastModified() > maxAgeMs) return null
        return runCatching { file.readText() }.getOrNull()
    }
    fun age(name: String): Long = f(name).takeIf { it.exists() }?.let { System.currentTimeMillis() - it.lastModified() } ?: Long.MAX_VALUE
    fun readAny(name: String): String? = f(name).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
    fun write(name: String, text: String) { val t = File(dir, "$name.tmp"); t.writeText(text); t.renameTo(f(name)) }
    fun list(): List<String> = dir.list()?.filter { !it.endsWith(".tmp") } ?: emptyList()
    fun delete(name: String) { f(name).delete() }
    fun file(name: String): File = f(name)
    fun clear() { dir.listFiles()?.forEach { it.delete() } }
}
