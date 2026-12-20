package com.v2ray.ang.net

/** Xray accepts comma-separated ports and ranges. Unsupported forms stay on Xray unchanged. */
object Hy2Ports {
    fun ranges(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',').map { part ->
            val bounds = part.trim().split('-', ':')
            if (bounds.size > 2) return null
            val first = bounds.first().toIntOrNull() ?: return null
            val last = bounds.last().toIntOrNull() ?: return null
            if (first !in 1..65535 || last !in first..65535) return null
            "$first:$last"
        }
    }
}
