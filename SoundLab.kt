package com.xeus.music

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer

/**
 * Attach these effects to the active ExoPlayer audioSessionId.
 * Device support and band ranges vary; always catch UnsupportedOperationException.
 */
class SoundLab(audioSessionId: Int) : AutoCloseable {
    private val equalizer = runCatching { Equalizer(0, audioSessionId).apply { enabled = true } }.getOrNull()
    private val bass = runCatching { BassBoost(0, audioSessionId).apply { enabled = true } }.getOrNull()
    private val virtualizer = runCatching { Virtualizer(0, audioSessionId).apply { enabled = true } }.getOrNull()

    fun setBass(percent: Int) {
        bass?.let { runCatching { it.setStrength(percent.coerceIn(0, 1000).toShort()) } }
    }

    fun setVirtualizer(percent: Int) {
        virtualizer?.let { runCatching { it.setStrength(percent.coerceIn(0, 1000).toShort()) } }
    }

    fun setBand(band: Short, level: Int) {
        equalizer?.let { eq ->
            runCatching {
                val range = eq.bandLevelRange
                eq.setBandLevel(band, level.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
            }
        }
    }

    override fun close() {
        equalizer?.release()
        bass?.release()
        virtualizer?.release()
    }
}
