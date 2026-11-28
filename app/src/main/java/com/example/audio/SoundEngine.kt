package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural real-time stadium audio synthesizer using Android AudioTrack.
 * Produces authentic referee whistle, ball strikes, goalpost clang, slide tackles,
 * crowd cheers, goal horn, and an optional energetic stadium synth menu loop.
 */
class SoundEngine {
    private val sampleRate = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var sfxEnabled: Boolean = true

    @Volatile
    var menuMusicEnabled: Boolean = true

    private var menuMusicJob: Job? = null
    private var crowdBedJob: Job? = null

    fun playKick(power: Float = 0.6f) {
        if (!sfxEnabled) return
        scope.launch {
            val durSec = 0.13f
            val samples = (sampleRate * durSec).toInt()
            val pcm = ShortArray(samples)
            val amp = (0.45f + power * 0.45f).coerceIn(0.3f, 0.95f)
            val baseFreq = 115f + power * 55f
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val env = exp((-t * 28.0)).toFloat()
                val freq = baseFreq * exp((-t * 14.0)).toFloat() + 38f
                val thud = sin(2.0 * PI * freq * t).toFloat()
                val slap = (Random.nextFloat() * 2f - 1f) * exp((-t * 90.0)).toFloat() * 0.45f
                val sample = ((thud * 0.85f + slap) * env * amp * 30000f).toInt().coerceIn(-32767, 32767)
                pcm[i] = sample.toShort()
            }
            playPcm(pcm)
        }
    }

    fun playWhistle(longBlast: Boolean = false) {
        if (!sfxEnabled) return
        scope.launch {
            val durSec = if (longBlast) 0.55f else 0.28f
            val samples = (sampleRate * durSec).toInt()
            val pcm = ShortArray(samples)
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val attack = (t / 0.02f).coerceAtMost(1f)
                val release = ((durSec - t) / 0.05f).coerceIn(0f, 1f)
                val trill = 0.72f + 0.28f * sin(2.0 * PI * 36.0 * t).toFloat()
                val f1 = 2780f + 90f * sin(2.0 * PI * 28.0 * t).toFloat()
                val f2 = 2920f
                val tone = sin(2.0 * PI * f1 * t).toFloat() * 0.6f + sin(2.0 * PI * f2 * t).toFloat() * 0.35f
                val sample = (tone * trill * attack * release * 14500f).toInt().coerceIn(-32767, 32767)
                pcm[i] = sample.toShort()
            }
            playPcm(pcm)
        }
    }

    fun playPostClang() {
        if (!sfxEnabled) return
        scope.launch {
            val durSec = 0.38f
            val samples = (sampleRate * durSec).toInt()
            val pcm = ShortArray(samples)
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val env = exp((-t * 9.5)).toFloat()
                val tone = sin(2.0 * PI * 420.0 * t) * 0.5 +
                    sin(2.0 * PI * 890.0 * t) * 0.35 +
                    sin(2.0 * PI * 1480.0 * t) * 0.22
                pcm[i] = (tone * env * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(pcm)
        }
    }

    fun playSlideTackle() {
        if (!sfxEnabled) return
        scope.launch {
            val durSec = 0.24f
            val samples = (sampleRate * durSec).toInt()
            val pcm = ShortArray(samples)
            var lp = 0f
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val env = sin(PI * (t / durSec)).toFloat()
                val noise = Random.nextFloat() * 2f - 1f
                lp += (noise - lp) * 0.24f
                pcm[i] = (lp * env * 18000f).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(pcm)
        }
    }

    fun playGoalCelebration() {
        if (!sfxEnabled) return
        scope.launch {
            val durSec = 1.65f
            val samples = (sampleRate * durSec).toInt()
            val pcm = ShortArray(samples)
            var lp = 0f
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val crowdEnv = (t / 0.18f).coerceAtMost(1f) * ((durSec - t) / 0.4f).coerceIn(0f, 1f)
                val noise = Random.nextFloat() * 2f - 1f
                lp += (noise - lp) * 0.18f
                // Stadium brass goal horn chord
                val hornEnv = if (t < 0.9f) (t / 0.06f).coerceAtMost(1f) * ((0.9f - t) / 0.25f).coerceIn(0f, 1f) else 0f
                val horn = (sin(2.0 * PI * 220.0 * t) + 0.6 * sin(2.0 * PI * 330.0 * t) + 0.45 * sin(2.0 * PI * 440.0 * t)).toFloat() * 0.28f
                val mixed = (lp * 0.95f * crowdEnv + horn * hornEnv) * 20000f
                pcm[i] = mixed.toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(pcm)
        }
    }

    fun playCrowdOoh() {
        if (!sfxEnabled) return
        scope.launch {
            val durSec = 0.65f
            val samples = (sampleRate * durSec).toInt()
            val pcm = ShortArray(samples)
            var lp = 0f
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val env = sin(PI * (t / durSec)).toFloat()
                val noise = Random.nextFloat() * 2f - 1f
                lp += (noise - lp) * 0.14f
                pcm[i] = (lp * env * 15000f).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(pcm)
        }
    }

    fun playUiClick() {
        if (!sfxEnabled) return
        scope.launch {
            val samples = (sampleRate * 0.045f).toInt()
            val pcm = ShortArray(samples)
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val env = exp((-t * 65.0)).toFloat()
                val tone = sin(2.0 * PI * 860.0 * t).toFloat()
                pcm[i] = (tone * env * 11000f).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(pcm)
        }
    }

    fun playPackRevealFanfare() {
        if (!sfxEnabled) return
        scope.launch {
            val notes = listOf(440.0, 554.37, 659.25, 880.0)
            val durSec = 0.95f
            val samples = (sampleRate * durSec).toInt()
            val pcm = ShortArray(samples)
            for (i in 0 until samples) {
                val t = i.toFloat() / sampleRate
                val idx = ((t / durSec) * notes.size).toInt().coerceIn(0, notes.lastIndex)
                val noteT = t - idx * (durSec / notes.size)
                val env = exp((-noteT * 5.0)).toFloat()
                val f = notes[idx]
                val tone = sin(2.0 * PI * f * t) * 0.6 + sin(2.0 * PI * f * 2.0 * t) * 0.25
                pcm[i] = (tone * env * 15000.0).toInt().coerceIn(-32767, 32767).toShort()
            }
            playPcm(pcm)
        }
    }

    fun startStadiumCrowdBed() {
        stopStadiumCrowdBed()
        crowdBedJob = scope.launch {
            val chunkSamples = sampleRate / 2
            val pcm = ShortArray(chunkSamples)
            var lp = 0f
            while (isActive) {
                if (sfxEnabled) {
                    for (i in 0 until chunkSamples) {
                        val noise = Random.nextFloat() * 2f - 1f
                        lp += (noise - lp) * 0.07f
                        val swell = 0.75f + 0.25f * sin(2.0 * PI * 0.4 * (i.toDouble() / sampleRate)).toFloat()
                        pcm[i] = (lp * swell * 4200f).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    playPcm(pcm)
                } else {
                    delay(400)
                }
            }
        }
    }

    fun stopStadiumCrowdBed() {
        crowdBedJob?.cancel()
        crowdBedJob = null
    }

    fun startMenuMusic() {
        if (menuMusicJob?.isActive == true) return
        menuMusicJob = scope.launch {
            val chordRoots = listOf(110.0, 130.81, 146.83, 123.47) // A2, C3, D3, B2 modern sports pad
            var step = 0
            while (isActive) {
                if (!menuMusicEnabled) {
                    delay(500)
                    continue
                }
                val root = chordRoots[step % chordRoots.size]
                step++
                val durSec = 1.6f
                val samples = (sampleRate * durSec).toInt()
                val pcm = ShortArray(samples)
                for (i in 0 until samples) {
                    val t = i.toFloat() / sampleRate
                    val padEnv = sin(PI * (t / durSec)).toFloat() * 0.55f + 0.45f
                    val pulse = exp((-((t % 0.4f) * 14.0))).toFloat()
                    val bass = sin(2.0 * PI * root * t) * 0.45 + sin(2.0 * PI * root * 1.5 * t) * 0.25
                    val arpFreq = root * if (((t / 0.4f).toInt() % 2) == 0) 2.0 else 3.0
                    val arp = sin(2.0 * PI * arpFreq * t) * pulse * 0.22
                    pcm[i] = ((bass * padEnv + arp) * 4800.0).toInt().coerceIn(-32767, 32767).toShort()
                }
                playPcm(pcm)
            }
        }
    }

    fun stopMenuMusic() {
        menuMusicJob?.cancel()
        menuMusicJob = null
    }

    private fun playPcm(pcm: ShortArray) {
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(pcm.size * 2)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            val sleepMs = ((pcm.size.toFloat() / sampleRate) * 1000f).toLong().coerceAtLeast(40L)
            Thread.sleep(sleepMs)
        } catch (_: Throwable) {
            // Safely ignore audio device unavailability on headless containers
        } finally {
            runCatching {
                track?.stop()
                track?.release()
            }
        }
    }

    fun release() {
        stopMenuMusic()
        stopStadiumCrowdBed()
    }
}
