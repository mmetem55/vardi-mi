package com.mmetem55.vardimi.data

import com.mmetem55.vardimi.Native

import java.io.File
import kotlinx.coroutines.ensureActive
import java.net.HttpURLConnection
import java.net.URL

object Http {
    private const val NS = "http://tempuri.org/"
    const val UA = "VardiMi/0.3.0 (open-source Android; github.com/mmetem55/vardi-mi)"
    /** Cheap sanity check before a response is cached: well-formed JSON with at least [min] top-level items. */
    fun looksJson(s: String, min: Int = 1): Boolean = runCatching {
        when (val v = org.json.JSONTokener(s.trim()).nextValue()) { is org.json.JSONArray -> v.length() >= min; is org.json.JSONObject -> v.length() >= min; else -> false }
    }.getOrDefault(false)

    class Status(val code: Int) : java.io.IOException("HTTP $code")

    /** İBB services often answer 500/502/503 for a short while: read requests are tried again with a growing pause. */
    private fun <T> retrying(retries: Int, block: () -> T): T {
        var attempt = 0
        while (true) {
            try { return block() } catch (e: java.io.IOException) {
                val temporary = e !is Status || e.code == 429 || e.code >= 500
                // no route to the host is not going to heal within seconds
                if (attempt >= retries || !temporary || e is java.net.UnknownHostException) throw e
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
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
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
            c.outputStream.use { it.write(json.toByteArray()) }
            if (c.responseCode != 200) throw Status(c.responseCode)
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun unesc(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

    /** Raw SOAP 1.1 call. Returns the text inside <{method}Result>…</…>, XML-unescaped when it is an escaped JSON string. */
    fun soap(url: String, method: String, params: Map<String, String> = emptyMap(), timeoutMs: Int = 30_000, retries: Int = 2): String = retrying(retries) { soap0(url, method, params, timeoutMs) }
    private fun soap0(url: String, method: String, params: Map<String, String>, timeoutMs: Int): String {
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
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            if (code != 200) throw Status(code)
            val txt = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return runCatching { Native.extractSoapResult(txt, method) }.getOrElse {
                val s = txt.indexOf("Result>")
                if (s < 0) return ""
                val start = s + 7
                val end = txt.lastIndexOf("</${method}Result>")
                if (end < start) return ""
                val inner = txt.substring(start, end)
                if (inner.startsWith("<")) inner else unesc(inner)
            }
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
