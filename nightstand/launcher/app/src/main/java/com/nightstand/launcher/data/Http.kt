package com.nightstand.launcher.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Http {
    private const val TIMEOUT_MS = 10_000

    /** @throws IOException if the request fails or the answer isn't a success */
    suspend fun request(url: String, method: String = "GET"): String = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = method
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Answered $code")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
