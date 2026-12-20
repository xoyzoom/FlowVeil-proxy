package com.v2ray.ang.core

import org.json.JSONObject
import java.io.Closeable
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder

internal class SingBatch(
    private val process: Process,
    private val port: Int,
    private val secret: String,
) : Closeable {
    /** A failed probe is -1. A controller error is distinct so the caller can fall back. */
    fun measure(index: Int, target: String, timeoutMs: Int): Long {
        val encoded = URLEncoder.encode(target, "UTF-8")
        val url = URL("http://127.0.0.1:$port/proxies/s$index/delay?timeout=$timeoutMs&url=$encoded")
        val http = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
        return try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 500
            http.readTimeout = timeoutMs + 500
            http.setRequestProperty("Authorization", "Bearer $secret")
            when (http.responseCode) {
                200 -> JSONObject(http.inputStream.bufferedReader().use { it.readText() }).getLong("delay")
                503, 504 -> -1L
                else -> error("Batch controller error")
            }
        } finally {
            http.disconnect()
        }
    }

    override fun close() = process.destroy()
}
