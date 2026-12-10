package com.podbattery.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Debug: a short chime on the media stream, to hear whether audio really comes out of the AirPods. */
object TestSound {
    private const val RATE = 48_000

    /** Two notes (A5 then E6), each a soft sine with a gentle overtone and a bell-like fade. */
    private val chime: ShortArray by lazy {
        val notes = listOf(880.0 to 0.0, 1318.5 to 0.16) // frequency Hz to start time s
        val length = 1.2
        val samples = (RATE * length).toInt()
        val mix = DoubleArray(samples)
        for ((freq, start) in notes) {
            val from = (start * RATE).toInt()
            for (i in from until samples) {
                val t = (i - from).toDouble() / RATE
                val attack = min(1.0, t / 0.008) // 8 ms fade-in: no click
                val decay = exp(-t * 4.5)
                val tone = sin(2 * PI * freq * t) + 0.25 * sin(2 * PI * freq * 2 * t) * exp(-t * 8)
                mix[i] += tone * attack * decay
            }
        }
        val fadeOut = (RATE * 0.05).toInt() // last 50 ms to silence
        ShortArray(samples) { i ->
            val tail = if (i > samples - fadeOut) (samples - i).toDouble() / fadeOut else 1.0
            (mix[i] * tail * 0.3 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    /** Plays the chime and says where media audio should be going. */
    fun play(context: Context): String {
        val audio = context.getSystemService(AudioManager::class.java)
        val bluetooth = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return "Media volume is 0"
        return try {
            val pcm = chime
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            val ms = pcm.size * 1000L / RATE
            Handler(Looper.getMainLooper()).postDelayed({ track.release() }, ms + 300)
            if (bluetooth != null) "Sent to ${bluetooth.productName} \u2713"
            else "Phone speaker (no Bluetooth)"
        } catch (e: Exception) {
            "Failed: ${e.message}"
        }
    }
}
