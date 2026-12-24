package com.nightstand.launcher.core

import java.net.URI

/** Checks the address a person typed for their smart plug. */
object PlugAddress {
    /** @return what is wrong with it, or null if it can be used */
    fun problem(text: String): String? {
        val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return "That isn't a web address."
        val host = uri.host ?: return "Start with http:// or https:// and the plug's address."
        return when (uri.scheme?.lowercase()) {
            "https" -> null
            "http" -> if (isHomeNetwork(host)) null else "Use https:// for anything outside your home network."
            else -> "Start with http:// or https:// and the plug's address."
        }
    }

    /** Home Assistant webhooks only answer a POST. Shelly and Tasmota plugs use a plain GET. */
    fun needsPost(text: String): Boolean = "/api/webhook/" in text

    fun isHomeNetwork(host: String): Boolean {
        val h = host.lowercase()
        if (h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
        val parts = h.split(".").map { it.toIntOrNull() }
        if (parts.size == 1) return parts[0] == null && h.isNotEmpty() && ':' !in h
        if (parts.size != 4 || parts.any { it == null || it !in 0..255 }) return false
        val (a, b) = parts.map { it!! }
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
    }
}
