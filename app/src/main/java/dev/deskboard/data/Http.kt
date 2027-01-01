package dev.deskboard.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Http {
    /** 본문을 글자로 돌려준다. 2xx 가 아니면 [IOException]. [maxBytes] 를 넘는 응답은 받지 않는다. */
    fun get(url: String, timeoutMs: Int = 15_000, maxBytes: Int = 8 * 1024 * 1024): String {
        val http = URL(url).openConnection() as HttpURLConnection
        http.connectTimeout = timeoutMs
        http.readTimeout = timeoutMs
        http.setRequestProperty("User-Agent", "deskboard")
        try {
            if (http.responseCode !in 200..299) throw IOException("HTTP ${http.responseCode}")
            val out = java.io.ByteArrayOutputStream()
            http.inputStream.use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > maxBytes) throw IOException("응답이 너무 크다")
                    out.write(buffer, 0, read)
                }
            }
            return out.toString("UTF-8")
        } finally {
            http.disconnect()
        }
    }
}
