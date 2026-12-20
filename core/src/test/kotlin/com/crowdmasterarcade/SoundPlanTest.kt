package com.crowdmasterarcade

import com.crowdmasterarcade.audio.SoundPlan
import com.crowdmasterarcade.model.Age
import com.crowdmasterarcade.model.ProjectileStyle
import com.crowdmasterarcade.model.UnitClass
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class SoundPlanTest {
    private val audio = File("src/main/resources/audio")

    @Test
    fun everySoundAndTrackTheGameAsksForIsPackaged() {
        val index = audio.resolve("index.txt").readLines().filter { it.isNotBlank() }
        index.forEach { assertTrue(audio.resolve(it).isFile, it) }
        val names = index.map { it.substringAfterLast('/').substringBefore('.') }.toSet()
        val wanted = ProjectileStyle.entries.flatMap { style ->
            UnitClass.entries.map { SoundPlan.weapon(style, it) } + SoundPlan.artillery(style)
        } + Age.entries.map(SoundPlan::flyOver) + listOf(
            "blast_small", "blast_large", "collapse", "incoming", "grunt", "death", "war_cry",
            "gate_good", "gate_bad", "victory", "defeat"
        )
        wanted.forEach { assertTrue(it in names, it) }
        (Age.entries.flatMap(SoundPlan::music) + SoundPlan.MENU_MUSIC).forEach {
            assertTrue(audio.resolve("music/$it.ogg").isFile, it)
        }
    }
}
