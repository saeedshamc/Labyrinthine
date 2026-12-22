package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object SoundManager {
    private const val TAG = "SoundManager"
    private const val SAMPLE_RATE = 22050

    private var moveTrack: AudioTrack? = null
    private var collisionTrack: AudioTrack? = null
    private var winTrack: AudioTrack? = null
    private var keyTrack: AudioTrack? = null
    private var portalTrack: AudioTrack? = null
    private var hintTrack: AudioTrack? = null
    private var lockTrack: AudioTrack? = null
    private var ambientTrack: AudioTrack? = null

    var isSoundEnabled: Boolean = true
    var isMusicEnabled: Boolean = true
    private var isAppInForeground: Boolean = true

    private var isInitialized: Boolean = false

    init {
        ensureInitialized()
    }

    @Synchronized
    fun ensureInitialized() {
        if (isInitialized) return
        try {
            generateMoveSound()
            generateCollisionSound()
            generateWinSound()
            generateKeySound()
            generatePortalSound()
            generateHintSound()
            generateLockSound()
            generateAmbientLoop()
            isInitialized = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize SoundManager", e)
        }
    }

    private fun generateMoveSound() {
        val duration = 0.05
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val envelope = 1.0 - (i.toDouble() / numSamples)
            val freq = 500.0 + (i.toDouble() / numSamples) * 200.0
            val wave = sin(2.0 * PI * freq * t)
            samples[i] = (wave * 32767.0 * envelope * 0.12).toInt().toShort()
        }
        moveTrack = createStaticTrack(samples)
    }

    private fun generateCollisionSound() {
        val duration = 0.08
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val envelope = exp(-5.0 * (i.toDouble() / numSamples))
            val freq = 120.0 - (i.toDouble() / numSamples) * 60.0
            val wave = sin(2.0 * PI * freq * t)
            samples[i] = (wave * 32767.0 * envelope * 0.30).toInt().toShort()
        }
        collisionTrack = createStaticTrack(samples)
    }

    private fun generateWinSound() {
        val duration = 1.0
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
        val delays = doubleArrayOf(0.0, 0.12, 0.24, 0.36)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            var sumWave = 0.0
            for (noteIdx in notes.indices) {
                val delay = delays[noteIdx]
                if (t >= delay) {
                    val noteT = t - delay
                    val noteEnvelope = exp(-3.0 * noteT)
                    sumWave += sin(2.0 * PI * notes[noteIdx] * noteT) * noteEnvelope * 0.25
                }
            }
            val masterEnvelope = 1.0 - (i.toDouble() / numSamples)
            samples[i] = ((sumWave * masterEnvelope).coerceIn(-1.0, 1.0) * 32767.0 * 0.45).toInt().toShort()
        }
        winTrack = createStaticTrack(samples)
    }

    private fun generateKeySound() {
        val duration = 0.32
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        val notes = doubleArrayOf(880.0, 1174.66, 1567.98)
        val delays = doubleArrayOf(0.0, 0.07, 0.14)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            var sum = 0.0
            for (n in notes.indices) {
                if (t >= delays[n]) {
                    val nt = t - delays[n]
                    sum += sin(2.0 * PI * notes[n] * nt) * exp(-7.0 * nt) * 0.32
                }
            }
            samples[i] = (sum.coerceIn(-1.0, 1.0) * 32767.0 * 0.4).toInt().toShort()
        }
        keyTrack = createStaticTrack(samples)
    }

    private fun generatePortalSound() {
        val duration = 0.28
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / numSamples
            val freq = 320.0 + 780.0 * progress * progress
            val wobble = 1.0 + 0.25 * sin(2.0 * PI * 24.0 * t)
            val env = sin(PI * progress)
            val wave = sin(2.0 * PI * freq * t * wobble)
            samples[i] = ((wave * env).coerceIn(-1.0, 1.0) * 32767.0 * 0.26).toInt().toShort()
        }
        portalTrack = createStaticTrack(samples)
    }

    private fun generateHintSound() {
        val duration = 0.36
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / numSamples
            val env = sin(PI * progress)
            val wave = sin(2.0 * PI * 659.25 * t) * 0.6 + sin(2.0 * PI * 987.77 * t) * 0.4
            samples[i] = ((wave * env).coerceIn(-1.0, 1.0) * 32767.0 * 0.22).toInt().toShort()
        }
        hintTrack = createStaticTrack(samples)
    }

    private fun generateLockSound() {
        val duration = 0.14
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = if (t < 0.06) exp(-35.0 * t) else exp(-35.0 * (t - 0.06))
            val wave = sin(2.0 * PI * 190.0 * t)
            samples[i] = ((wave * env).coerceIn(-1.0, 1.0) * 32767.0 * 0.30).toInt().toShort()
        }
        lockTrack = createStaticTrack(samples)
    }

    /**
     * Synthesizes a calm, seamless 8-second looping ambient chord pad.
     */
    private fun generateAmbientLoop() {
        val duration = 8.0
        val numSamples = (duration * SAMPLE_RATE).toInt()
        val samples = ShortArray(numSamples)
        // Warm suspended / major-9 frequencies that loop smoothly over integer cycles in 8s
        val freqs = doubleArrayOf(130.75, 196.0, 261.5, 293.625, 329.625)
        for (i in 0 until numSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / numSamples
            val breathe = 0.72 + 0.28 * sin(2.0 * PI * progress)
            var sum = 0.0
            for (idx in freqs.indices) {
                val slowPan = 0.65 + 0.35 * sin(2.0 * PI * (progress + idx * 0.2))
                sum += sin(2.0 * PI * freqs[idx] * t) * slowPan * (0.20 / freqs.size * 2.2)
            }
            samples[i] = ((sum * breathe).coerceIn(-1.0, 1.0) * 32767.0 * 0.14).toInt().toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.setLoopPoints(0, numSamples, -1)
        ambientTrack = track
    }

    private fun createStaticTrack(samples: ShortArray): AudioTrack {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        track.write(samples, 0, samples.size)
        return track
    }

    private fun playTrack(trackProvider: () -> AudioTrack?) {
        if (!isSoundEnabled) return
        ensureInitialized()
        try {
            trackProvider()?.let {
                if (it.state == AudioTrack.STATE_INITIALIZED) {
                    it.stop()
                    it.setPlaybackHeadPosition(0)
                    it.play()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error playing track", e)
        }
    }

    fun playMove() = playTrack { moveTrack }
    fun playCollision() = playTrack { collisionTrack }
    fun playWin() = playTrack { winTrack }
    fun playKeyPickup() = playTrack { keyTrack }
    fun playPortal() = playTrack { portalTrack }
    fun playHint() = playTrack { hintTrack }
    fun playLockedDoor() = playTrack { lockTrack }

    fun syncAmbientMusic() {
        try {
            if (isMusicEnabled && isAppInForeground) {
                ensureInitialized()
                val track = ambientTrack ?: return
                if (track.state == AudioTrack.STATE_INITIALIZED && track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
            } else {
                val track = ambientTrack ?: return
                if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error toggling ambient music", e)
        }
    }

    fun setAppForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) ensureInitialized()
        syncAmbientMusic()
    }

    @Synchronized
    fun release() {
        try {
            moveTrack?.release()
            collisionTrack?.release()
            winTrack?.release()
            keyTrack?.release()
            portalTrack?.release()
            hintTrack?.release()
            lockTrack?.release()
            ambientTrack?.let {
                if (it.state == AudioTrack.STATE_INITIALIZED && it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    it.stop()
                }
                it.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing tracks", e)
        } finally {
            moveTrack = null
            collisionTrack = null
            winTrack = null
            keyTrack = null
            portalTrack = null
            hintTrack = null
            lockTrack = null
            ambientTrack = null
            isInitialized = false
        }
    }
}
