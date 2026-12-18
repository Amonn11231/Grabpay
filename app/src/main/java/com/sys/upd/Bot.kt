package com.sys.upd
import android.content.Context
import org.json.JSONObject
import java.io.*
import java.net.HttpURLConnection
import java.net.URL

object Bot {
    @Volatile var run = false
    private fun conn(u: String): HttpURLConnection =
        (URL(u).openConnection() as HttpURLConnection).apply { connectTimeout = 20000; readTimeout = 35000 }

    fun text(c: Context, s: String) = post(c, "sendMessage",
        "chat_id=${Cfg.chat(c)}&text=${java.net.URLEncoder.encode(s.take(3900), "UTF-8")}")

    fun photo(c: Context, jpg: ByteArray, cap: String) = postFile(c, "sendPhoto", "photo.jpg", jpg,
        "chat_id=${Cfg.chat(c)}&caption=${java.net.URLEncoder.encode(cap, "UTF-8")}")

    fun doc(c: Context, name: String, data: ByteArray, cap: String) = postFile(c, "sendDocument", name, data,
        "chat_id=${Cfg.chat(c)}&caption=${java.net.URLEncoder.encode(cap, "UTF-8")}")

    private fun post(c: Context, m: String, body: String) {
        try {
            val k = conn("https://api.telegram.org/bot${Cfg.token(c)}/$m")
            k.requestMethod = "POST"; k.doOutput = true
            k.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            k.outputStream.use { it.write(body.toByteArray()) }
            k.inputStream?.close()
        } catch (_: Exception) {}
    }

    private fun postFile(c: Context, m: String, fn: String, data: ByteArray, fields: String) {
        val b = "----b${System.currentTimeMillis()}"
        try {
            val k = conn("https://api.telegram.org/bot${Cfg.token(c)}/$m")
            k.requestMethod = "POST"; k.doOutput = true
            k.setRequestProperty("Content-Type", "multipart/form-data; boundary=$b")
            k.outputStream.use { o ->
                o.write("--$b\r\nContent-Disposition: form-data; name=\"$fn\"; filename=\"$fn\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
                o.write(data); o.write("\r\n--$b--\r\n".toByteArray())
            }
            k.inputStream?.close()
        } catch (_: Exception) {}
    }

    fun loop(c: Context) {
        run = true
        while (run) {
            try {
                val k = conn("https://api.telegram.org/bot${Cfg.token(c)}/getUpdates?timeout=25&offset=${Cfg.offset(c)}")
                val r = k.inputStream.bufferedReader().readText()
                val arr = JSONObject(r).optJSONArray("result") ?: continue
                for (i in 0 until arr.length()) {
                    val u = arr.getJSONObject(i)
                    Cfg.offset(c, u.getLong("update_id") + 1)
                    val msg = u.optJSONObject("message") ?: continue
                    if (msg.getJSONObject("chat").getLong("id") != Cfg.chat(c)) continue
                    val t = msg.optString("text").trim()
                    if (t.isNotEmpty()) Cmd.run(c, t)
                }
            } catch (_: Exception) { Thread.sleep(5000) }
        }
    }
}