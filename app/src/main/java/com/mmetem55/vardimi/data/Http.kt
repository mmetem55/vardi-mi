package com.mmetem55.vardimi.data

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Http {
    private const val NS = "http://tempuri.org/"
    const val UA = "VardiMi/0.2.7 (open-source Android; github.com/mmetem55/vardi-mi)"
    /** Cheap sanity check before a response is cached: well-formed JSON with at least [min] top-level items. */
    fun looksJson(s: String, min: Int = 1): Boolean = runCatching {
        when (val v = org.json.JSONTokener(s.trim()).nextValue()) { is org.json.JSONArray -> v.length() >= min; is org.json.JSONObject -> v.length() >= min; else -> false }
    }.getOrDefault(false)

    /** Plain GET (or empty-body POST) returning the body text. */
    fun get(url: String, timeoutMs: Int = 25_000, post: Boolean = false): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("User-Agent", UA); c.setRequestProperty("Accept", "application/json")
            if (post) { c.requestMethod = "POST"; c.doOutput = true; c.outputStream.use { } }
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Streams a URL into a file (gzip is decoded by the platform). */
    fun download(url: String, dest: File, timeoutMs: Int = 120_000) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs; c.setRequestProperty("User-Agent", UA)
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            c.inputStream.use { i -> dest.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
        } finally { c.disconnect() }
    }

    /** POST a JSON body, return the response text. */
    fun postJson(url: String, json: String, timeoutMs: Int = 20_000): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("Accept", "application/json"); c.setRequestProperty("User-Agent", UA)
            c.outputStream.use { it.write(json.toByteArray()) }
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun unesc(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

    /** Raw SOAP 1.1 call. Returns the text inside <{method}Result>…</…>, XML-unescaped when it is an escaped JSON string. */
    fun soap(url: String, method: String, params: Map<String, String> = emptyMap(), timeoutMs: Int = 30_000): String {
        val body = buildString {
            append("""<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body>""")
            append("<$method xmlns=\"$NS\">")
            params.forEach { (k, v) -> append("<$k>${esc(v)}</$k>") }
            append("</$method></soap:Body></soap:Envelope>")
        }
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("Content-Type", "text/xml; charset=utf-8")
            c.setRequestProperty("SOAPAction", "\"$NS$method\"")
            c.setRequestProperty("User-Agent", UA)
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            if (code != 200) throw java.io.IOException("HTTP $code")
            val txt = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val s = txt.indexOf("Result>")
            if (s < 0) return ""
            val start = s + 7
            val end = txt.lastIndexOf("</${method}Result>")
            if (end < start) return ""
            val inner = txt.substring(start, end)
            return if (inner.startsWith("<")) inner else unesc(inner)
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
    fun clear() { dir.listFiles()?.forEach { it.delete() } }
}
