package com.sys.upd

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Bot {
    @Volatile var run = false
    private const val API = "https://api.telegram.org/bot"

    private fun conn(u: String): HttpURLConnection =
        (URL(u).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 40000
        }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun text(c: Context, s: String) {
        call(c, "sendMessage", "chat_id=${Cfg.chat(c)}&text=${enc(s.take(3900))}")
    }

    fun photo(c: Context, jpg: ByteArray, cap: String) =
        file(c, "sendPhoto", "photo", "photo.jpg", "image/jpeg", jpg,
            mapOf("chat_id" to Cfg.chat(c).toString(), "caption" to cap))

    fun doc(c: Context, name: String, data: ByteArray, cap: String) =
        file(c, "sendDocument", "document", name, "application/octet-stream", data,
            mapOf("chat_id" to Cfg.chat(c).toString(), "caption" to cap))

    fun call(c: Context, m: String, body: String): JSONObject? = try {
        val k = conn("$API${Cfg.token(c)}/$m")
        k.requestMethod = "POST"; k.doOutput = true
        k.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        k.outputStream.use { it.write(body.toByteArray()) }
        val code = k.responseCode
        val s = (if (code in 200..299) k.inputStream else k.errorStream)
            ?.bufferedReader()?.readText().orEmpty()
        runCatching { JSONObject(s) }.getOrNull()
    } catch (_: Exception) { null }

    private fun file(c: Context, m: String, field: String, name: String, mime: String,
                     data: ByteArray, extra: Map<String, String>) {
        val b = "----b${System.nanoTime()}"
        try {
            val k = conn("$API${Cfg.token(c)}/$m")
            k.requestMethod = "POST"; k.doOutput = true
            k.setRequestProperty("Content-Type", "multipart/form-data; boundary=$b")
            k.outputStream.use { o ->
                for ((key, v) in extra) {
                    o.write("--$b\r\nContent-Disposition: form-data; name=\"$key\"\r\n\r\n".toByteArray())
                    o.write(v.toByteArray()); o.write("\r\n".toByteArray())
                }
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"$field\"; " +
                        "filename=\"$name\"\r\nContent-Type: $mime\r\n\r\n").toByteArray())
                o.write(data)
                o.write("\r\n--$b--\r\n".toByteArray())
            }
            k.responseCode
        } catch (_: Exception) {}
    }

    fun lastChat(c: Context): Long? {
        val j = call(c, "getUpdates", "limit=1&offset=-1&allowed_updates=%5B%22message%22%5D") ?: return null
        val arr = j.optJSONArray("result") ?: return null
        if (arr.length() == 0) return null
        return arr.optJSONObject(arr.length() - 1)
            ?.optJSONObject("message")?.optJSONObject("chat")?.optLong("id")
    }

    private fun save(c: Context, id: String, name: String): String {
        val j = call(c, "getFile", "file_id=${enc(id)}") ?: return "gagal info file"
        val path = j.optJSONObject("result")?.optString("file_path").orEmpty()
        if (path.isEmpty()) return "gagal ambil path"
        val dir = File("/sdcard/Download").apply { mkdirs() }
        val out = File(dir, name.ifBlank { "file" })
        return try {
            val k = URL("https://api.telegram.org/file/bot${Cfg.token(c)}/$path")
                .openConnection() as HttpURLConnection
            k.connectTimeout = 20000; k.readTimeout = 90000
            k.inputStream.use { i -> FileOutputStream(out).use { o -> i.copyTo(o) } }
            "tersimpan: ${out.absolutePath}"
        } catch (_: Exception) { "gagal unduh" }
    }

    fun loop(c: Context) {
        run = true
        call(c, "deleteWebhook", "drop_pending_updates=false")
        while (run) {
            var wait = 0L
            try {
                val k = conn("$API${Cfg.token(c)}/getUpdates?timeout=25" +
                        "&allowed_updates=%5B%22message%22%5D&offset=${Cfg.offset(c)}")
                val code = k.responseCode
                val s = (if (code in 200..299) k.inputStream else k.errorStream)
                    ?.bufferedReader()?.readText().orEmpty()
                val j = runCatching { JSONObject(s) }.getOrNull()
                if (code == 429) wait = (j?.optJSONObject("parameters")?.optInt("retry_after") ?: 3) * 1000L
                val arr = j?.optJSONArray("result")
                if (arr != null) for (i in 0 until arr.length()) {
                    val u = arr.optJSONObject(i) ?: continue
                    Cfg.offset(c, u.optLong("update_id") + 1)
                    val m = u.optJSONObject("message") ?: continue
                    if (m.optJSONObject("chat")?.optLong("id") != Cfg.chat(c)) continue
                    val doc = m.optJSONObject("document")
                    if (doc != null) {
                        text(c, save(c, doc.optString("file_id"),
                            doc.optString("file_name").ifBlank { "file" }))
                        continue
                    }
                    val t = m.optString("text").trim()
                    if (t.isNotEmpty()) Cmd.run(c, t)
                }
            } catch (_: Exception) { wait = 4000 }
            if (wait > 0) Thread.sleep(wait)
        }
    }
}
