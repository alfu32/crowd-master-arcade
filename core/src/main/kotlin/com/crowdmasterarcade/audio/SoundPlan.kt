package com.crowdmasterarcade.audio

import com.crowdmasterarcade.model.Age
import com.crowdmasterarcade.model.ProjectileStyle
import com.crowdmasterarcade.model.UnitClass

/** Which recording each age and troop type is heard with. */
object SoundPlan {
    fun weapon(style: ProjectileStyle, unit: UnitClass): String {
        val sidearm = when (style) {
            ProjectileStyle.SPEAR -> "sling"
            ProjectileStyle.ARROW -> "bow"
            ProjectileStyle.BOLT -> "crossbow"
            ProjectileStyle.BALL -> "musket"
            ProjectileStyle.TRACER -> "rifle"
            ProjectileStyle.ENERGY -> "laser"
        }
        val modern = style == ProjectileStyle.TRACER
        val future = style == ProjectileStyle.ENERGY
        return when (unit) {
            UnitClass.TROOPER, UnitClass.MARKSMAN -> sidearm
            UnitClass.GUNNER -> if (modern) "machine_gun" else if (future) "plasma" else sidearm
            UnitClass.SIEGE -> if (style == ProjectileStyle.SPEAR) sidearm else artillery(style)
            UnitClass.CHAMPION -> if (modern) "tank_gun" else if (future) "plasma" else sidearm
            UnitClass.AIR -> if (modern) "autocannon" else if (future) "plasma" else sidearm
        }
    }

    /** The heavy pieces: enemy towers, siege crews and supporting fire. */
    fun artillery(style: ProjectileStyle): String = when (style) {
        ProjectileStyle.SPEAR, ProjectileStyle.ARROW, ProjectileStyle.BOLT -> "catapult"
        ProjectileStyle.BALL -> "cannon"
        ProjectileStyle.TRACER -> "artillery"
        ProjectileStyle.ENERGY -> "plasma"
    }

    fun flyOver(age: Age): String = if (age == Age.INDUSTRIAL || age == Age.MODERN) "propeller" else "jet"

    /** An age's theme and its interlude take turns. */
    fun music(age: Age): List<String> = age.name.lowercase().let { listOf("$it.theme", "$it.interlude") }

    val MENU_MUSIC = listOf("title")
}
