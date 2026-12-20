package com.crowdmasterarcade.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import com.badlogic.gdx.utils.Timer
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
    private var hushed = false
    /** Loaded as each is first needed. */
    private val quotes = object {
        val loaded = HashMap<String, Sound>()
        operator fun get(id: String): Sound? = loaded[id]
            ?: runCatching { Gdx.audio.newSound(Gdx.files.internal("audio/quotes/$id.ogg")) }
                .onFailure { Gdx.app.error("audio", "No quote $id", it) }
                .getOrNull()?.also { loaded[id] = it }
    }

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
        hush(false)
    }

    /** Called every frame of a game, before the view takes the events away. */
    fun follow(model: AppModel) {
        if (battle !== model) {
            battle = model
            state = model.gameState
            music(SoundPlan.music(model.age))
            hush(false)
        }
        model.events.forEach { handle(model, it) }
        if (state != model.gameState) {
            state = model.gameState
            if (state == GameState.WON) {
                play("victory", 0.5f)
                speak(Quote.forBattle(model.age, model.levelData.levelNumber))
            }
            if (state == GameState.LOST) play("defeat", 0.8f)
        }
    }

    /** A short grunt, then the commander's words, over music turned down and after the fanfare has sounded. */
    private fun speak(quote: Quote) {
        if (!soundOn) return
        hush(true)
        Timer.schedule(object : Timer.Task() {
            override fun run() {
                if (stillWon()) play("heave", 0.9f)
            }
        }, 1.2f)
        Timer.schedule(object : Timer.Task() {
            override fun run() {
                if (stillWon()) quotes[quote.id]?.play(1f)
            }
        }, 1.8f)
    }

    private fun stillWon() = state == GameState.WON && battle != null && soundOn

    private fun hush(quiet: Boolean) {
        hushed = quiet
        music?.volume = if (quiet) MUSIC_VOLUME * 0.35f else MUSIC_VOLUME
    }

    private fun handle(model: AppModel, event: GameEvent) {
        val style = model.age.projectile
        when (event) {
            is GameEvent.Shot -> fire(SoundPlan.weapon(style, event.unitClass), 0.3f, event.position, 110)
            is GameEvent.EnemyFire -> fire(SoundPlan.artillery(style), 0.6f, event.from, 180)
            is GameEvent.Explosion ->
                if (event.radius < 1.5f) play("blast_small", 0.45f, event.position, 90)
                else play("blast_large", 0.7f, event.position, 220)
            is GameEvent.BossDown -> {
                play("blast_large", 1f, event.position)
                if (event.building) play("collapse", 1f, event.position)
                // Only a commander cries out; the rank and file fall silently.
                else play("death", 1f, event.position)
                if (event.building && event.rank == BossRank.ULTRA) play("blast_large", 1f)
            }
            is GameEvent.Gate -> play(if (event.good) "gate_good" else "gate_bad", 0.55f)
            is GameEvent.StrikeCalled -> {
                val heavy = SoundPlan.artillery(style)
                play(if (heavy == "catapult") heavy else "incoming", 0.8f)
            }
            is GameEvent.FlyOver -> play(SoundPlan.flyOver(model.age), 0.7f, spacing = 800)
            is GameEvent.Fallen -> play("collapse", 0.9f, event.position, 150)
            // A foe cut down at arm's length: the effort of the blow is heard, never the fallen.
            is GameEvent.Death ->
                if (!event.friendly && event.position.z < front(model) + MELEE_REACH) {
                    play("heave", 0.5f, event.position, 450)
                }
            is GameEvent.Impact, is GameEvent.Healed, is GameEvent.Notice -> Unit
        }
    }

    /** Slings and siege engines are worked by hand, and it shows. */
    private fun fire(weapon: String, volume: Float, at: Vector3, spacing: Int) {
        play(weapon, volume, at, spacing)
        if (weapon == "sling" || weapon == "catapult") play("heave", volume, at, 1600)
    }

    private fun front(model: AppModel): Float = model.player.soldiers.maxOfOrNull { it.worldPosition.z } ?: 0f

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
            volume = if (hushed) MUSIC_VOLUME * 0.35f else MUSIC_VOLUME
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
        quotes.loaded.values.forEach(Sound::dispose)
        sounds.values.forEach { variants -> variants.forEach(Sound::dispose) }
    }

    private companion object {
        const val MUSIC_VOLUME = 0.7f
        const val MELEE_REACH = 1.5f
    }
}
