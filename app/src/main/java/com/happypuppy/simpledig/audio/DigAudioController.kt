package com.happypuppy.simpledig.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.TimeUtils
import com.happypuppy.simpledig.sim.DigConstants
import com.happypuppy.simpledig.sim.DigEvent
import com.happypuppy.simpledig.sim.GamePhase
import kotlin.random.Random

enum class MusicTrack {
    NONE,
    MINE_THEME,
    BONUS_CHASE,
    DEATH_DIRGE,
}

interface DigAudioBackend {
    fun loadSound(path: String): Boolean
    fun playSound(name: String, volume: Float, pitch: Float, pan: Float)
    fun stopAllSounds()
    fun loadMusicTracks()
    fun setActiveMusic(track: MusicTrack)
    fun vibrate(ms: Int)
    fun nowMs(): Long
    fun dispose()
}

private class GdxDigAudioBackend : DigAudioBackend {
    private val sounds = HashMap<String, Sound>(24)
    private var mineTheme: Music? = null
    private var bonusChase: Music? = null
    private var deathDirge: Music? = null
    private var currentTrack: MusicTrack = MusicTrack.NONE

    override fun loadSound(path: String): Boolean {
        val file = Gdx.files.internal(path)
        if (!file.exists()) return false
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        sounds[name] = Gdx.audio.newSound(file)
        return true
    }

    override fun playSound(name: String, volume: Float, pitch: Float, pan: Float) {
        val sound = sounds[name] ?: return
        sound.play(volume, pitch.coerceIn(0.5f, 2.0f), pan.coerceIn(-1f, 1f))
    }

    override fun stopAllSounds() {
        for (sound in sounds.values) {
            sound.stop()
        }
    }

    override fun loadMusicTracks() {
        mineTheme = loadMusicFile("music/mine_theme.wav", looping = true, volume = 0.42f)
        bonusChase = loadMusicFile("music/bonus_chase.wav", looping = true, volume = 0.46f)
        deathDirge = loadMusicFile("music/death_dirge.wav", looping = false, volume = 0.50f)
    }

    private fun loadMusicFile(path: String, looping: Boolean, volume: Float): Music? {
        val file = Gdx.files.internal(path)
        if (!file.exists()) return null
        return Gdx.audio.newMusic(file).apply {
            isLooping = looping
            this.volume = volume
        }
    }

    override fun setActiveMusic(track: MusicTrack) {
        if (track == currentTrack) {
            // Keep looping tracks playing if stopped externally
            val active = musicFor(track)
            if (active != null && track != MusicTrack.DEATH_DIRGE && !active.isPlaying) {
                active.play()
            }
            return
        }
        musicFor(currentTrack)?.let { prev ->
            if (currentTrack == MusicTrack.DEATH_DIRGE) prev.stop() else prev.pause()
        }
        currentTrack = track
        musicFor(track)?.let { next ->
            if (track == MusicTrack.DEATH_DIRGE) {
                next.stop()
                next.play()
            } else if (!next.isPlaying) {
                next.play()
            }
        }
    }

    private fun musicFor(track: MusicTrack): Music? = when (track) {
        MusicTrack.MINE_THEME -> mineTheme
        MusicTrack.BONUS_CHASE -> bonusChase
        MusicTrack.DEATH_DIRGE -> deathDirge
        MusicTrack.NONE -> null
    }

    override fun vibrate(ms: Int) {
        try {
            Gdx.input.vibrate(ms)
        } catch (_: Exception) {
            // Emulator or device without vibrator
        }
    }

    override fun nowMs(): Long = TimeUtils.millis()

    override fun dispose() {
        for (sound in sounds.values) {
            sound.dispose()
        }
        sounds.clear()
        mineTheme?.dispose()
        bonusChase?.dispose()
        deathDirge?.dispose()
        mineTheme = null
        bonusChase = null
        deathDirge = null
    }
}

/**
 * Cooldown-throttled 21-SFX WAV pool, 3-track BGM switcher, haptics, and trauma screen shake.
 */
class DigAudioController(
    private val backend: DigAudioBackend,
    private val rng: Random = Random(1983),
) {
    constructor() : this(GdxDigAudioBackend(), Random(1983))

    private val loadedSounds = HashSet<String>(24)
    private val lastPlayedMs = HashMap<String, Long>(24)

    var soundEnabled: Boolean = true
    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) {
                backend.setActiveMusic(MusicTrack.NONE)
            }
        }
    var hapticsEnabled: Boolean = true
    var reducedMotion: Boolean = false

    private var trauma = 0f

    fun load() {
        loadedSounds.clear()
        for (name in REQUIRED_SFX_NAMES) {
            if (backend.loadSound("sfx/$name.wav")) {
                loadedSounds.add(name)
            }
        }
        backend.loadMusicTracks()
    }

    fun updateMusicForState(
        phase: GamePhase,
        bonusActive: Boolean,
        startBonusTimeLeft: Int,
        modalOpen: Boolean,
    ) {
        if (!musicEnabled || modalOpen) {
            backend.setActiveMusic(MusicTrack.NONE)
            return
        }
        val track = when (phase) {
            GamePhase.PLAYER_DYING -> MusicTrack.DEATH_DIRGE
            GamePhase.PLAYING -> when {
                bonusActive && startBonusTimeLeft > 0 -> MusicTrack.NONE // Brief fanfare gap before William Tell
                bonusActive -> MusicTrack.BONUS_CHASE
                else -> MusicTrack.MINE_THEME
            }
            else -> MusicTrack.NONE
        }
        backend.setActiveMusic(track)
    }

    fun handleEvents(events: List<DigEvent>) {
        for (ev in events) {
            when (ev) {
                is DigEvent.EmeraldCollected -> {
                    val noteIdx = (ev.chainIndex + 1).coerceIn(1, 8)
                    play("emerald_$noteIdx", volume = 0.88f, cooldownMs = 35L, pan = gridHToPan(ev.h))
                    if (ev.octaveBonus) {
                        play("octave_bonus", volume = 0.96f, cooldownMs = 80L, pan = 0f)
                        vibrate(25)
                    }
                }
                is DigEvent.GoldCollected -> {
                    play("gold_pickup", volume = 0.95f, cooldownMs = 50L, pan = gridHToPan(ev.h))
                    vibrate(24)
                }
                is DigEvent.BagWobble -> {
                    play("bag_wobble", volume = 0.72f, cooldownMs = 90L, pitchJitter = 0.05f, pan = gridHToPan(ev.h))
                }
                is DigEvent.BagFall -> {
                    play("bag_fall", volume = 0.84f, cooldownMs = 80L, pan = gridHToPan(ev.h))
                }
                is DigEvent.BagBreak -> {
                    play("bag_break", volume = 0.95f, cooldownMs = 60L, pitchJitter = 0.04f, pan = gridHToPan(ev.h))
                    addTrauma(0.38f)
                    vibrate(32)
                }
                is DigEvent.FireShot -> {
                    play("fire_shoot", volume = 0.90f, cooldownMs = 60L, pitchJitter = 0.04f, pan = logicalXToPan(ev.x))
                    vibrate(14)
                }
                is DigEvent.FireExplode -> {
                    play("fire_explode", volume = 0.82f, cooldownMs = 50L, pitchJitter = 0.06f, pan = logicalXToPan(ev.x))
                }
                is DigEvent.EnemyKilled -> {
                    play("enemy_kill", volume = 0.94f, cooldownMs = 55L, pitchJitter = 0.04f, pan = logicalXToPan(ev.x))
                    addTrauma(0.32f)
                    vibrate(28)
                }
                is DigEvent.EnemyEatenBonus -> {
                    play("enemy_eat_bonus", volume = 0.96f, cooldownMs = 55L, pan = logicalXToPan(ev.x))
                    vibrate(30)
                }
                is DigEvent.BonusActivated -> {
                    play("bonus_pickup", volume = 0.98f, cooldownMs = 100L, pan = 0f)
                    vibrate(35)
                }
                is DigEvent.StageCleared -> {
                    play("stage_clear", volume = 0.98f, cooldownMs = 120L, pan = 0f)
                    vibrate(40)
                }
                is DigEvent.PlayerDied -> {
                    play("player_die", volume = 0.96f, cooldownMs = 100L, pan = logicalXToPan(ev.x))
                    addTrauma(0.75f)
                    vibrate(70)
                }
                is DigEvent.GameOver -> {
                    backend.setActiveMusic(MusicTrack.NONE)
                }
                is DigEvent.BonusCherrySpawned, is DigEvent.ExtraLifeAwarded -> Unit
            }
        }
    }

    fun stopAll() {
        backend.stopAllSounds()
        backend.setActiveMusic(MusicTrack.NONE)
    }

    fun updateShake(dt: Float, outOffset: FloatArray) {
        if (reducedMotion || trauma <= 0.001f) {
            trauma = 0f
            outOffset[0] = 0f
            outOffset[1] = 0f
            return
        }
        val mag = trauma * trauma * 10f
        outOffset[0] = (rng.nextFloat() * 2f - 1f) * mag
        outOffset[1] = (rng.nextFloat() * 2f - 1f) * mag
        trauma = (trauma - dt * 2.5f).coerceAtLeast(0f)
    }

    fun playUiClick() {
        play("ui_click", volume = 0.78f, cooldownMs = 35L, pitchJitter = 0.03f, pan = 0f)
    }

    private fun play(
        name: String,
        volume: Float,
        cooldownMs: Long,
        pitchJitter: Float = 0f,
        pan: Float = 0f,
    ) {
        if (!soundEnabled) return
        if (name !in loadedSounds) return
        val now = backend.nowMs()
        val prev = lastPlayedMs[name]
        if (prev != null && now - prev < cooldownMs) return
        lastPlayedMs[name] = now
        val pitch = if (pitchJitter > 0f) {
            (1f + (rng.nextFloat() * 2f - 1f) * pitchJitter).coerceIn(0.5f, 2.0f)
        } else {
            1f
        }
        backend.playSound(name, volume, pitch, pan.coerceIn(-1f, 1f))
    }

    private fun addTrauma(amount: Float) {
        if (!reducedMotion) {
            trauma = (trauma + amount).coerceAtMost(1f)
        }
    }

    private fun vibrate(ms: Int) {
        if (hapticsEnabled) {
            backend.vibrate(ms)
        }
    }

    fun dispose() {
        loadedSounds.clear()
        backend.dispose()
    }

    companion object {
        val REQUIRED_SFX_NAMES: List<String> = listOf(
            "emerald_1", "emerald_2", "emerald_3", "emerald_4",
            "emerald_5", "emerald_6", "emerald_7", "emerald_8",
            "octave_bonus",
            "gold_pickup",
            "bag_wobble",
            "bag_fall",
            "bag_break",
            "fire_shoot",
            "fire_explode",
            "enemy_kill",
            "enemy_eat_bonus",
            "bonus_pickup",
            "stage_clear",
            "player_die",
            "ui_click",
        )

        private fun gridHToPan(h: Int): Float =
            ((h.toFloat() / (DigConstants.MWIDTH - 1).toFloat()).coerceIn(0f, 1f) * 2f - 1f) * 0.45f

        private fun logicalXToPan(lx: Int): Float =
            ((lx.toFloat() / DigConstants.MAX_X.toFloat()).coerceIn(0f, 1f) * 2f - 1f) * 0.45f
    }
}
