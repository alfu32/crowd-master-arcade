package com.crowdmasterarcade.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.GameState
import kotlin.random.Random

/** Turns what happens in a battle into sound, and keeps the right music playing. */
class AudioDirector : Disposable {
    private val preferences = Gdx.app.getPreferences("crowd-master-arcade-audio")
    private val sounds: Map<String, List<Sound>> = load()
    private val lastPlayed = HashMap<String, Long>()
    private var tracks: List<String> = emptyList()
    private var track = 0
    private var music: Music? = null
    private var battle: AppModel? = null
    private var state = GameState.RUNNING

    var musicOn: Boolean = preferences.getBoolean("music", true)
        set(value) {
            field = value
            preferences.putBoolean("music", value).flush()
            if (value) music?.play() else music?.pause()
        }

    var soundOn: Boolean = preferences.getBoolean("sound", true)
        set(value) {
            field = value
            preferences.putBoolean("sound", value).flush()
            if (!value) sounds.values.forEach { variants -> variants.forEach(Sound::stop) }
        }

    /** The menu and the editor. */
    fun menu() {
        battle = null
        music(SoundPlan.MENU_MUSIC)
    }

    /** Called every frame of a game, before the view takes the events away. */
    fun follow(model: AppModel) {
        if (battle !== model) {
            battle = model
            state = model.gameState
            music(SoundPlan.music(model.age))
            play("war_cry", 0.6f)
        }
        model.events.forEach { handle(model, it) }
        if (state != model.gameState) {
            state = model.gameState
            if (state == GameState.WON) play("victory", 0.8f)
            if (state == GameState.LOST) play("defeat", 0.8f)
        }
    }

    private fun handle(model: AppModel, event: GameEvent) {
        val style = model.age.projectile
        when (event) {
            is GameEvent.Shot -> play(SoundPlan.weapon(style, event.unitClass), 0.3f, event.position, 110)
            is GameEvent.EnemyFire -> play(SoundPlan.artillery(style), 0.6f, event.from, 180)
            is GameEvent.Explosion ->
                if (event.radius < 1.5f) play("blast_small", 0.45f, event.position, 90)
                else play("blast_large", 0.7f, event.position, 220)
            is GameEvent.Death ->
                // Not every casualty cries out; the rest only grunt.
                if (Random.nextInt(if (event.friendly) 2 else 4) == 0) play("death", 0.7f, event.position, 260)
                else play("grunt", 0.6f, event.position, 120)
            is GameEvent.BossDown -> {
                play("blast_large", 1f, event.position)
                if (event.rank == BossRank.ULTRA) {
                    play("collapse", 1f, event.position)
                    play("war_cry", 0.9f)
                } else {
                    play("death", 1f, event.position)
                }
            }
            is GameEvent.Gate -> play(if (event.good) "gate_good" else "gate_bad", 0.55f)
            is GameEvent.StrikeCalled -> {
                val heavy = SoundPlan.artillery(style)
                play(if (heavy == "catapult") heavy else "incoming", 0.8f)
            }
            is GameEvent.FlyOver -> play(SoundPlan.flyOver(model.age), 0.7f, spacing = 800)
            is GameEvent.Fallen -> play("collapse", 0.9f, event.position, 150)
            is GameEvent.Impact, is GameEvent.Healed, is GameEvent.Notice -> Unit
        }
    }

    /**
     * Plays one of a sound's recordings, fainter the farther off it happens. A sound asked for again
     * within [spacing] milliseconds is dropped, so a volley of hundreds is not a wall of noise.
     */
    fun play(name: String, volume: Float, at: Vector3? = null, spacing: Int = 0) {
        if (!soundOn) return
        val variants = sounds[name] ?: return
        val now = System.currentTimeMillis()
        if (now - (lastPlayed[name] ?: 0L) < spacing) return
        lastPlayed[name] = now
        val distance = at?.let { 1f / (1f + it.z.coerceAtLeast(0f) / 45f) } ?: 1f
        // The camera looks up the road, so a positive x is on the left.
        val pan = at?.let { (-it.x / 12f).coerceIn(-0.8f, 0.8f) } ?: 0f
        variants[Random.nextInt(variants.size)].play(volume * distance, 0.93f + Random.nextFloat() * 0.14f, pan)
    }

    private fun music(wanted: List<String>) {
        if (wanted == tracks) return
        tracks = wanted
        track = 0
        startTrack()
    }

    private fun startTrack() {
        music?.dispose()
        music = runCatching { Gdx.audio.newMusic(Gdx.files.internal("audio/music/${tracks[track]}.ogg")) }
            .onFailure { Gdx.app.error("audio", "No music ${tracks[track]}", it) }
            .getOrNull()
        music?.apply {
            volume = MUSIC_VOLUME
            isLooping = tracks.size == 1
            setOnCompletionListener {
                // Not from inside the callback: the next frame may dispose this one safely.
                Gdx.app.postRunnable {
                    track = (track + 1) % tracks.size
                    startTrack()
                }
            }
            if (musicOn) play()
        }
    }

    private fun load(): Map<String, List<Sound>> =
        Gdx.files.internal("audio/index.txt").readString("UTF-8").lines().filter { it.isNotBlank() }
            .mapNotNull { file ->
                runCatching { file.substringAfterLast('/').substringBefore('.') to Gdx.audio.newSound(Gdx.files.internal("audio/$file")) }
                    .onFailure { Gdx.app.error("audio", "No sound $file", it) }
                    .getOrNull()
            }
            .groupBy({ it.first }, { it.second })

    override fun dispose() {
        music?.dispose()
        sounds.values.forEach { variants -> variants.forEach(Sound::dispose) }
    }

    private companion object {
        const val MUSIC_VOLUME = 0.7f
    }
}
