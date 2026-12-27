package com.sys.upd

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import java.io.ByteArrayOutputStream

object Rec {
    enum class Mode { MIC, CALL, PLAY, ALL }

    private const val RATE = 44100

    private fun pcm(src: Int): AudioRecord? = runCatching {
        val min = AudioRecord.getMinBufferSize(
            RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(src, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, min.coerceAtLeast(4096) * 2)
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); null } else r
    }.getOrNull()

    private fun pcmApp(p: MediaProjection): AudioRecord? = runCatching {
        val cfg = AudioPlaybackCaptureConfiguration.Builder(p)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .addMatchingUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .build()
        val min = AudioRecord.getMinBufferSize(
            RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord.Builder()
            .setAudioFormat(AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
            .setBufferSizeInBytes(min.coerceAtLeast(4096) * 2)
            .setAudioPlaybackCaptureConfig(cfg)
            .build()
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); null } else r
    }.getOrNull()

    private fun label(s: Int) = when (s) {
        MediaRecorder.AudioSource.VOICE_CALL -> "voice call"
        MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "voice communication"
        MediaRecorder.AudioSource.VOICE_RECOGNITION -> "voice recognition"
        else -> "mic"
    }

    private fun probe(src: Int): AudioRecord? {
        val r = pcm(src) ?: return null
        val buf = ShortArray(2048)
        var peak = 0
        runCatching { r.startRecording() }
        val end = System.currentTimeMillis() + 700
        while (System.currentTimeMillis() < end) {
            val n = runCatching { r.read(buf, 0, buf.size) }.getOrDefault(0)
            for (i in 0 until maxOf(n, 0)) if (kotlin.math.abs(buf[i].toInt()) > peak) peak = kotlin.math.abs(buf[i].toInt())
        }
        runCatching { r.stop(); r.release() }
        return if (peak > 0) pcm(src) else null
    }

    private fun wav(pcm: ByteArray): ByteArray {
        val o = ByteArrayOutputStream()
        val size = pcm.size
        fun le32(v: Int) = o.write(byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(),
            ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte()))
        fun le16(v: Int) = o.write(byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte()))
        o.write("RIFF".toByteArray()); le32(36 + size); o.write("WAVEfmt ".toByteArray())
        le32(16); le16(1); le16(1); le32(RATE); le32(RATE * 2); le16(2); le16(16)
        o.write("data".toByteArray()); le32(size); o.write(pcm)
        return o.toByteArray()
    }

    /** null = gagal total. Pair pertama data WAV, kedua keterangan sumber. */
    fun record(c: Context, secs: Int, mode: Mode): Pair<ByteArray, String>? {
        val dur = secs.coerceIn(1, 300)
        val proj = Proj.active()
        var a: AudioRecord? = null
        var b: AudioRecord? = null
        var used = ""

        when (mode) {
            Mode.PLAY -> { a = proj?.let { pcmApp(it) }; used = "audio app" }
            Mode.ALL -> {
                a = proj?.let { pcmApp(it) }
                b = pcm(MediaRecorder.AudioSource.MIC)
                used = "audio app + mic"
            }
            Mode.MIC -> { a = pcm(MediaRecorder.AudioSource.MIC); used = "mic" }
            Mode.CALL -> for (s in intArrayOf(
                MediaRecorder.AudioSource.VOICE_CALL,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.VOICE_RECOGNITION)) {
                a = probe(s)
                if (a != null) { used = label(s); break }
            }
        }
        if (a == null && b == null) return null

        val out = ByteArrayOutputStream()
        var peak = 0
        val end = System.currentTimeMillis() + dur * 1000L
        runCatching { a?.startRecording() }
        runCatching { b?.startRecording() }
        val ba = ShortArray(2048)
        val bb = ShortArray(2048)

        try {
            while (System.currentTimeMillis() < end) {
                val na = a?.let { runCatching { it.read(ba, 0, ba.size) }.getOrDefault(0) } ?: 0
                val nb = b?.let { runCatching { it.read(bb, 0, bb.size) }.getOrDefault(0) } ?: 0
                val n = maxOf(na, nb)
                if (n <= 0) { Thread.sleep(10); continue }
                val bytes = ByteArray(n * 2)
                for (i in 0 until n) {
                    var v = 0
                    if (i < na) v += ba[i].toInt()
                    if (i < nb) v += bb[i].toInt()
                    if (v > 32767) v = 32767
                    if (v < -32768) v = -32768
                    if (kotlin.math.abs(v) > peak) peak = kotlin.math.abs(v)
                    bytes[i * 2] = (v and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
                }
                out.write(bytes)
            }
        } finally {
            runCatching { a?.stop() }; runCatching { a?.release() }
            runCatching { b?.stop() }; runCatching { b?.release() }
        }

        val raw = out.toByteArray()
        if (raw.isEmpty()) return null
        return wav(raw) to if (peak == 0) "$used (senyap)" else used
    }
}
