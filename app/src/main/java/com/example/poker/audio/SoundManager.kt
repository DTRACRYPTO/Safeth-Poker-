package com.example.poker.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

enum class PokerSoundEffect {
    SHUFFLE,
    DEAL_CARD,
    BET_CHIPS,
    CHECK_TAP,
    FOLD,
    WIN_POT,
}

interface PokerSoundPlayer {
    val isMuted: StateFlow<Boolean>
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
        }
    }
    fun playShuffle()
    fun playDealCard()
    fun playBetChips()
    fun playCheckTap()
    fun playFold()
    fun playWinHand()
    fun release()
}

object NoOpSoundPlayer : PokerSoundPlayer {
    private val _isMuted = MutableStateFlow(false)
    override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()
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
    override fun release() = Unit
}

class SoundManager(context: Context) : PokerSoundPlayer {

    private val _isMuted = MutableStateFlow(false)
    override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val loadedSounds = ConcurrentHashMap<Int, Boolean>()
    private val pendingVolumes = ConcurrentHashMap<Int, Float>()
    @Volatile
    private var released = false

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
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
        _isMuted.value = !_isMuted.value
    }

    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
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

    private fun playSample(soundId: Int, volume: Float) {
        if (released || _isMuted.value || soundId == 0) return
        if (loadedSounds[soundId] != true) {
            // Queue once so initial deal/shuffle sounds still play right after SoundPool finishes loading
            pendingVolumes[soundId] = volume
            return
        }
        runCatching {
            soundPool.play(soundId, volume, volume, 1, 0, 1.0f)
        }
    }

    override fun release() {
        if (released) return
        released = true
        loadedSounds.clear()
        pendingVolumes.clear()
        runCatching {
            soundPool.release()
        }
    }
}

typealias PokerAudioManager = SoundManager
