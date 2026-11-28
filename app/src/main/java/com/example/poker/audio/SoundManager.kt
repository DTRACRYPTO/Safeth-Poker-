package com.example.poker.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class PokerSoundEffect {
    SHUFFLE,
    DEAL_CARD,
    BET_CHIPS,
    CHECK_TAP,
    FOLD,
    WIN_POT,
    BLACKJACK_BUST,
    ROULETTE_SPIN,
    ROULETTE_BALL_DROP,
    SLOT_SPIN,
    SLOT_REEL_STOP,
    SLOT_JACKPOT,
}

interface PokerSoundPlayer {
    val isMuted: StateFlow<Boolean>
    val isSlotsMusicPlaying: StateFlow<Boolean>
        get() = NoOpSoundPlayer.isSlotsMusicPlaying
    fun toggleMute()
    fun setMuted(muted: Boolean)
    fun play(effect: PokerSoundEffect) {
        when (effect) {
            PokerSoundEffect.SHUFFLE -> playShuffle()
            PokerSoundEffect.DEAL_CARD -> playDealCard()
            PokerSoundEffect.BET_CHIPS -> playBetChips()
            PokerSoundEffect.CHECK_TAP -> playCheckTap()
            PokerSoundEffect.FOLD -> playFold()
            PokerSoundEffect.WIN_POT -> playWinHand()
            PokerSoundEffect.BLACKJACK_BUST -> playBlackjackBust()
            PokerSoundEffect.ROULETTE_SPIN -> playRouletteWheelSpin()
            PokerSoundEffect.ROULETTE_BALL_DROP -> playRouletteBallDrop()
            PokerSoundEffect.SLOT_SPIN -> playSlotSpin()
            PokerSoundEffect.SLOT_REEL_STOP -> playSlotReelStop()
            PokerSoundEffect.SLOT_JACKPOT -> playSlotJackpot()
        }
    }
    fun playShuffle()
    fun playDealCard()
    fun playBetChips()
    fun playCheckTap()
    fun playFold()
    fun playWinHand()
    fun playBlackjackBust() = Unit
    fun playRouletteWheelSpin() = Unit
    fun playRouletteBallDrop() = Unit
    fun playSlotSpin() = Unit
    fun playSlotReelStop() = Unit
    fun playSlotJackpot() = Unit
    fun startSlotsMusic() = Unit
    fun stopSlotsMusic() = Unit
    fun toggleSlotsMusic() = Unit
    fun release()
}

object NoOpSoundPlayer : PokerSoundPlayer {
    private val _isMuted = MutableStateFlow(false)
    override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSlotsMusicPlaying = MutableStateFlow(false)
    override val isSlotsMusicPlaying: StateFlow<Boolean> = _isSlotsMusicPlaying.asStateFlow()

    override fun toggleMute() {
        _isMuted.value = !_isMuted.value
    }

    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
    }

    override fun playShuffle() = Unit
    override fun playDealCard() = Unit
    override fun playBetChips() = Unit
    override fun playCheckTap() = Unit
    override fun playFold() = Unit
    override fun playWinHand() = Unit
    override fun playBlackjackBust() = Unit
    override fun playRouletteWheelSpin() = Unit
    override fun playRouletteBallDrop() = Unit
    override fun playSlotSpin() = Unit
    override fun playSlotReelStop() = Unit
    override fun playSlotJackpot() = Unit
    override fun startSlotsMusic() {
        _isSlotsMusicPlaying.value = true
    }
    override fun stopSlotsMusic() {
        _isSlotsMusicPlaying.value = false
    }
    override fun toggleSlotsMusic() {
        _isSlotsMusicPlaying.value = !_isSlotsMusicPlaying.value
    }
    override fun release() = Unit
}

/**
 * Manages SoundPool cardroom/casino SFX plus synthesized AudioTrack casino room effects
 * and seamless looping background lounge music for the Safeth Slots Room.
 */
class SoundManager(context: Context) : PokerSoundPlayer {

    private val _isMuted = MutableStateFlow(false)
    override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSlotsMusicPlaying = MutableStateFlow(false)
    override val isSlotsMusicPlaying: StateFlow<Boolean> = _isSlotsMusicPlaying.asStateFlow()

    private var slotsMusicWanted = false
    private var slotsMusicTrack: AudioTrack? = null

    private val loadedSounds = ConcurrentHashMap<Int, Boolean>()
    private val pendingVolumes = ConcurrentHashMap<Int, Float>()
    @Volatile
    private var released = false

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val shuffleDeckId: Int
    private val dealCardId: Int
    private val betChipsId: Int
    private val checkTapId: Int
    private val foldCardsId: Int
    private val winChimeId: Int

    init {
        val appContext = context.applicationContext
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedSounds[sampleId] = true
                val queuedVolume = pendingVolumes.remove(sampleId)
                if (queuedVolume != null && !released && !_isMuted.value) {
                    runCatching {
                        soundPool.play(sampleId, queuedVolume, queuedVolume, 1, 0, 1.0f)
                    }
                }
            } else {
                pendingVolumes.remove(sampleId)
            }
        }
        shuffleDeckId = soundPool.load(appContext, R.raw.sfx_deck_shuffle, 1)
        dealCardId = soundPool.load(appContext, R.raw.sfx_card_deal, 1)
        betChipsId = soundPool.load(appContext, R.raw.sfx_chip_bet, 1)
        checkTapId = soundPool.load(appContext, R.raw.sfx_check_tap, 1)
        foldCardsId = soundPool.load(appContext, R.raw.sfx_fold_cards, 1)
        winChimeId = soundPool.load(appContext, R.raw.sfx_win_chime, 1)
    }

    override fun toggleMute() {
        setMuted(!_isMuted.value)
    }

    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        if (muted) {
            pauseSlotsTrackInternal()
        } else if (slotsMusicWanted) {
            startSlotsMusicInternal()
        }
    }

    override fun playShuffle() {
        playSample(shuffleDeckId, volume = 0.76f)
    }

    override fun playDealCard() {
        playSample(dealCardId, volume = 0.72f)
    }

    override fun playBetChips() {
        playSample(betChipsId, volume = 0.78f)
    }

    override fun playCheckTap() {
        playSample(checkTapId, volume = 0.68f)
    }

    override fun playFold() {
        playSample(foldCardsId, volume = 0.62f)
    }

    override fun playWinHand() {
        playSample(winChimeId, volume = 0.85f)
    }

    override fun playBlackjackBust() {
        // Descending minor thud synthesized cleanly on a background thread
        playSynthesizedSfx(durationMs = 240) { t, dur ->
            val freq = 260.0 - (140.0 * (t / dur))
            val env = (1.0 - (t / dur)).coerceIn(0.0, 1.0)
            (sin(2.0 * PI * freq * t) * 0.55 + sin(2.0 * PI * freq * 0.5 * t) * 0.45) * env * 0.42
        }
    }

    override fun playRouletteWheelSpin() {
        // Mechanical ball-track whirr with wooden fret ticks
        playSample(shuffleDeckId, volume = 0.52f, rate = 1.25f)
        playSynthesizedSfx(durationMs = 460) { t, dur ->
            val pulseRate = 24.0 - 12.0 * (t / dur)
            val tick = kotlin.math.abs(sin(PI * pulseRate * t))
            val click = if (tick > 0.94) 1.0 else 0.15
            val env = exp(-2.2 * (t / dur))
            sin(2.0 * PI * (680.0 - 180.0 * t) * t) * click * env * 0.35
        }
    }

    override fun playRouletteBallDrop() {
        // Crisp ivory-on-mahogany pocket click followed by subtle settle
        playSample(checkTapId, volume = 0.82f, rate = 1.35f)
    }

    override fun playSlotSpin() {
        // Upward arcade lever + reel spin arpeggio
        playSynthesizedSfx(durationMs = 260) { t, dur ->
            val step = (t / dur * 4.0).toInt().coerceIn(0, 3)
            val freqs = doubleArrayOf(392.0, 493.88, 587.33, 783.99)
            val env = (1.0 - (t / dur) * 0.35)
            sin(2.0 * PI * freqs[step] * t) * env * 0.34
        }
    }

    override fun playSlotReelStop() {
        // Crisp mechanical reel lock clunk
        playSample(checkTapId, volume = 0.78f, rate = 0.92f)
    }

    override fun playSlotJackpot() {
        // Bright major-7th celebration fanfare layered over win chime
        playSample(winChimeId, volume = 0.92f, rate = 1.08f)
        playSynthesizedSfx(durationMs = 520) { t, dur ->
            val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51)
            val idx = ((t / dur) * notes.size).toInt().coerceIn(0, notes.lastIndex)
            val env = exp(-2.0 * (t / dur))
            (sin(2.0 * PI * notes[idx] * t) * 0.7 + sin(2.0 * PI * notes[idx] * 2.0 * t) * 0.3) * env * 0.36
        }
    }

    override fun startSlotsMusic() {
        if (released) return
        slotsMusicWanted = true
        if (!_isMuted.value) {
            startSlotsMusicInternal()
        }
    }

    override fun stopSlotsMusic() {
        slotsMusicWanted = false
        pauseSlotsTrackInternal()
    }

    override fun toggleSlotsMusic() {
        if (_isSlotsMusicPlaying.value) {
            stopSlotsMusic()
        } else {
            if (_isMuted.value) setMuted(false)
            startSlotsMusic()
        }
    }

    private fun startSlotsMusicInternal() {
        if (released || _isMuted.value) return
        Thread {
            runCatching {
                val track = slotsMusicTrack ?: buildSlotsLoungeMusicTrack().also { slotsMusicTrack = it }
                if (!released && slotsMusicWanted && !_isMuted.value) {
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                        track.play()
                    }
                    _isSlotsMusicPlaying.value = true
                }
            }
        }.start()
    }

    private fun pauseSlotsTrackInternal() {
        _isSlotsMusicPlaying.value = false
        runCatching {
            slotsMusicTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.setPlaybackHeadPosition(0)
                }
            }
        }
    }

    private fun buildSlotsLoungeMusicTrack(): AudioTrack {
        val sampleRate = 22_050
        val loopSeconds = 4.0 // Warm 4-bar 120 BPM lounge chord progression
        val totalFrames = (sampleRate * loopSeconds).toInt()
        val samples = ShortArray(totalFrames)

        // Smooth Fmaj7 -> G6 -> Em7 -> Am7 casino lounge synth progression
        val chords = arrayOf(
            doubleArrayOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
            doubleArrayOf(196.00, 246.94, 293.66, 329.63), // G6
            doubleArrayOf(164.81, 196.00, 246.94, 293.66), // Em7
            doubleArrayOf(220.00, 261.63, 329.63, 392.00), // Am7
        )
        val arpNotes = doubleArrayOf(
            349.23, 440.00, 523.25, 659.25,
            392.00, 493.88, 587.33, 659.25,
            329.63, 392.00, 493.88, 587.33,
            440.00, 523.25, 659.25, 783.99,
        )

        for (i in 0 until totalFrames) {
            val t = i.toDouble() / sampleRate
            val barIdx = (t.toInt()).coerceIn(0, 3)
            val chord = chords[barIdx]
            val localBarT = t - barIdx

            // Warm soft-attack pad envelope per bar so loop wraps seamlessly
            val padEnv = sin(PI * (localBarT / 1.0)).coerceIn(0.0, 1.0)
            var pad = 0.0
            for (freq in chord) {
                pad += sin(2.0 * PI * freq * t)
            }
            pad = (pad / chord.size) * padEnv * 0.20

            // Gentle sub-bass pulse on quarter notes
            val beatT = (t * 2.0) % 1.0
            val bassEnv = exp(-4.5 * beatT)
            val bass = sin(2.0 * PI * (chord[0] * 0.5) * t) * bassEnv * 0.18

            // Shimmering electric marimba arpeggio (16 eighth notes across 4s)
            val arpIdx = ((t / loopSeconds) * arpNotes.size).toInt().coerceIn(0, arpNotes.lastIndex)
            val arpStepT = (t * 4.0) % 1.0
            val arpEnv = exp(-5.0 * arpStepT)
            val arp = sin(2.0 * PI * arpNotes[arpIdx] * t) * arpEnv * 0.14

            val mixed = ((pad + bass + arp) * Short.MAX_VALUE * 0.55)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            samples[i] = mixed.toShort()
        }

        val bufferBytes = samples.size * 2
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
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.setLoopPoints(0, totalFrames, -1)
        track.setVolume(0.32f)
        return track
    }

    private fun playSynthesizedSfx(
        durationMs: Int,
        generator: (tSec: Double, totalSec: Double) -> Double,
    ) {
        if (released || _isMuted.value) return
        Thread {
            runCatching {
                val sampleRate = 22_050
                val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
                val pcm = ShortArray(count)
                val totalSec = durationMs / 1000.0
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val sample = (generator(t, totalSec) * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    pcm[i] = sample.toShort()
                }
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
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((durationMs + 40).toLong())
                track.stop()
                track.release()
            }
        }.start()
    }

    private fun playSample(soundId: Int, volume: Float, rate: Float = 1.0f) {
        if (released || _isMuted.value || soundId == 0) return
        if (loadedSounds[soundId] != true) {
            pendingVolumes[soundId] = volume
            return
        }
        runCatching {
            soundPool.play(soundId, volume, volume, 1, 0, rate)
        }
    }

    override fun release() {
        if (released) return
        released = true
        slotsMusicWanted = false
        _isSlotsMusicPlaying.value = false
        runCatching {
            slotsMusicTrack?.stop()
            slotsMusicTrack?.release()
        }
        slotsMusicTrack = null
        loadedSounds.clear()
        pendingVolumes.clear()
        runCatching {
            soundPool.release()
        }
    }
}

typealias PokerAudioManager = SoundManager
