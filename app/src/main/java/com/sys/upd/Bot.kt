package com.sys.upd

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Bot {
    private const val API = "https://api.telegram.org/bot"
    private const val UPD = "%5B%22message%22%5D"

    @Volatile private var gen = 0
    @Volatile var running = false
        private set

    private fun conn(u: String): HttpURLConnection =
        (URL(u).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 45000
        }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun read(k: HttpURLConnection): String {
        val code = k.responseCode
        return (if (code in 200..299) k.inputStream else k.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
    }

    fun call(c: Context, m: String, body: String): JSONObject? = try {
        val k = conn("$API${Cfg.token(c)}/$m")
        k.requestMethod = "POST"; k.doOutput = true
        k.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        k.outputStream.use { it.write(body.toByteArray()) }
        runCatching { JSONObject(read(k)) }.getOrNull()
    } catch (_: Exception) { null }

    fun text(c: Context, s: String) {
        call(c, "sendMessage",
            "chat_id=${Cfg.chat(c)}&disable_web_page_preview=true&text=${enc(s.take(3900))}")
    }

    fun me(c: Context): String? {
        val j = call(c, "getMe", "") ?: return null
        if (!j.optBoolean("ok")) return null
        return j.optJSONObject("result")?.optString("username")
    }

    fun photo(c: Context, jpg: ByteArray, cap: String) =
        file(c, "sendPhoto", "photo", "photo.jpg", "image/jpeg", jpg,
            mapOf("chat_id" to Cfg.chat(c).toString(), "caption" to cap))

    fun doc(c: Context, name: String, data: ByteArray, cap: String) =
        file(c, "sendDocument", "document", name, "application/octet-stream", data,
            mapOf("chat_id" to Cfg.chat(c).toString(), "caption" to cap))

    private fun file(c: Context, m: String, field: String, name: String, mime: String,
                     data: ByteArray, extra: Map<String, String>): Boolean {
        val b = "----b${System.nanoTime()}"
        return try {
            val k = conn("$API${Cfg.token(c)}/$m")
            k.requestMethod = "POST"; k.doOutput = true
            k.setRequestProperty("Content-Type", "multipart/form-data; boundary=$b")
            k.setChunkedStreamingMode(64 * 1024)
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
            val code = k.responseCode
            read(k)
            code in 200..299
        } catch (_: Exception) { false }
    }

    fun photoId(c: Context, jpg: ByteArray): Int? {
        val b = "----b${System.nanoTime()}"
        return try {
            val k = conn("$API${Cfg.token(c)}/sendPhoto")
            k.requestMethod = "POST"; k.doOutput = true
            k.setRequestProperty("Content-Type", "multipart/form-data; boundary=$b")
            k.setChunkedStreamingMode(64 * 1024)
            k.outputStream.use { o ->
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n" +
                    Cfg.chat(c) + "\r\n").toByteArray())
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"disable_notification\"\r\n\r\ntrue\r\n").toByteArray())
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"m.jpg\"\r\n" +
                    "Content-Type: image/jpeg\r\n\r\n").toByteArray())
                o.write(jpg)
                o.write("\r\n--$b--\r\n".toByteArray())
            }
            runCatching { JSONObject(read(k)) }.getOrNull()
                ?.optJSONObject("result")?.optInt("message_id")
        } catch (_: Exception) { null }
    }

    fun editPhoto(c: Context, id: Int, jpg: ByteArray): Boolean {
        val b = "----b${System.nanoTime()}"
        return try {
            val k = conn("$API${Cfg.token(c)}/editMessageMedia")
            k.requestMethod = "POST"; k.doOutput = true
            k.setRequestProperty("Content-Type", "multipart/form-data; boundary=$b")
            k.setChunkedStreamingMode(64 * 1024)
            k.outputStream.use { o ->
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"chat_id\"\r\n\r\n" +
                    Cfg.chat(c) + "\r\n").toByteArray())
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"message_id\"\r\n\r\n" +
                    id + "\r\n").toByteArray())
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"media\"\r\n\r\n" +
                    "{\"type\":\"photo\",\"media\":\"attach://p\"}\r\n").toByteArray())
                o.write(("--$b\r\nContent-Disposition: form-data; name=\"p\"; filename=\"m.jpg\"\r\n" +
                    "Content-Type: image/jpeg\r\n\r\n").toByteArray())
                o.write(jpg)
                o.write("\r\n--$b--\r\n".toByteArray())
            }
            val code = k.responseCode
            read(k)
            code in 200..299
        } catch (_: Exception) { false }
    }

    fun lastChat(c: Context): Long? {
        val j = call(c, "getUpdates", "limit=1&offset=-1&allowed_updates=$UPD") ?: return null
        val arr = j.optJSONArray("result") ?: return null
        if (arr.length() == 0) return null
        return arr.optJSONObject(arr.length() - 1)
            ?.optJSONObject("message")?.optJSONObject("chat")?.optLong("id")
    }

    fun save(c: Context, fileId: String, name: String): String {
        val j = call(c, "getFile", "file_id=${enc(fileId)}") ?: return "gagal info file"
        val path = j.optJSONObject("result")?.optString("file_path").orEmpty()
        if (path.isEmpty()) return "gagal ambil path"

        var safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        if (safe.isBlank()) safe = path.substringAfterLast('/').ifBlank { "file" }
        val dir = Cfg.dir(c)
        var out = File(dir, safe)
        var n = 1
        while (out.exists() && n < 999) {
            out = File(dir, "${safe.substringBeforeLast('.')}_${n++}." +
                    safe.substringAfterLast('.', "bin"))
        }

        return try {
            val k = URL("https://api.telegram.org/file/bot${Cfg.token(c)}/$path")
                .openConnection() as HttpURLConnection
            k.connectTimeout = 20000; k.readTimeout = 90000
            k.inputStream.use { i -> FileOutputStream(out).use { o -> i.copyTo(o) } }
            "tersimpan: ${out.absolutePath}"
        } catch (_: Exception) { "gagal unduh" }
    }

    fun start(c: Context) {
        if (running) return
        if (!Cfg.ready(c) || !Cfg.want(c)) return
        running = true
        val my = ++gen
        Keep.beat()
        Thread { loop(c, my) }.apply { isDaemon = true }.start()
    }

    fun kick(c: Context) {
        val my = ++gen
        running = false
        Thread { Thread.sleep(150); start(c) }.apply { isDaemon = true }.start()
    }

    fun stop() {
        gen++
        running = false
    }

    private fun loop(c: Context, my: Int) {
        call(c, "deleteWebhook", "drop_pending_updates=false")
        var backoff = 1000L
        try {
            while (running && gen == my) {
                var wait = 0L
                try {
                    if (Cfg.token(c).isEmpty()) { Thread.sleep(5000); continue }
                    val k = conn("$API${Cfg.token(c)}/getUpdates?timeout=25" +
                            "&allowed_updates=$UPD&offset=${Cfg.offset(c)}")
                    val code = k.responseCode
                    Keep.beat()
                    val j = runCatching { JSONObject(read(k)) }.getOrNull()

                    when {
                        code == 401 -> wait = 30_000L
                        code == 429 ->
                            wait = (j?.optJSONObject("parameters")?.optInt("retry_after") ?: 3) * 1000L
                        j?.optBoolean("ok") != true -> {
                            wait = backoff
                            backoff = (backoff * 2).coerceAtMost(15_000L)
                        }
                    }

                    val arr = j?.optJSONArray("result")
                    if (arr != null) {
                        backoff = 1000L
                        for (i in 0 until arr.length()) {
                            val u = arr.optJSONObject(i) ?: continue
                            Cfg.offset(c, u.optLong("update_id") + 1)
                            val m = u.optJSONObject("message") ?: continue
                            val from = m.optJSONObject("chat")?.optLong("id") ?: continue
                            if (from != Cfg.chat(c)) continue

                            m.optJSONObject("document")?.let { d ->
                                text(c, save(c, d.optString("file_id"), d.optString("file_name")))
                            }
                            m.optJSONArray("photo")?.let { ph ->
                                val f = ph.optJSONObject(ph.length() - 1)
                                if (f != null) text(c, save(c, f.optString("file_id"), "img.jpg"))
                            }
                            (m.optJSONObject("voice") ?: m.optJSONObject("audio"))?.let { v ->
                                text(c, save(c, v.optString("file_id"),
                                    v.optString("file_name").ifBlank { "voice.m4a" }))
                            }
                            m.optJSONObject("video")?.let { v ->
                                text(c, save(c, v.optString("file_id"),
                                    v.optString("file_name").ifBlank { "video.mp4" }))
                            }

                            var t = m.optString("text").trim()
                            if (t.startsWith("/")) {
                                val base = t.substringBefore('@')
                                val rest = t.substringAfter('@', "")
                                t = if (rest.contains(' ')) base + " " + rest.substringAfter(' ') else base
                            }
                            if (t.isNotEmpty()) Cmd.run(c, t)
                        }
                    } else if (wait == 0L) wait = 1000L
                } catch (_: Exception) {
                    wait = backoff
                    backoff = (backoff * 2).coerceAtMost(15_000L)
                }
                if (wait > 0) Thread.sleep(wait)
            }
        } finally {
            if (gen == my) running = false
        }
    }
}
