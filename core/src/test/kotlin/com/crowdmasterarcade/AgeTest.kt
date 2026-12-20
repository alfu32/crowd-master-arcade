package com.crowdmasterarcade

import com.crowdmasterarcade.model.Age
import com.crowdmasterarcade.model.UnitClass
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class AgeTest {
    @Test
    fun everyModelAnAgeUsesIsBaked() {
        val missing = Age.entries.flatMap { age ->
            UnitClass.entries.map { age.unit(it).key } +
                age.enemyKey +
                age.bosses.map(age::modelKey) +
                age.buildings.map(age::buildingKey)
        }.distinct().filterNot { File("src/main/resources/assets/models/$it.cmm").exists() }

        assertEquals(emptyList(), missing)
    }

    @Test
    fun unnamedLevelsMarchThroughTheAgesInOrder() {
        assertEquals(Age.ANCIENT, Age.forLevel(1, 28))
        assertEquals(Age.GALACTIC, Age.forLevel(28, 28))
        assertEquals(Age.CLASSICAL, Age.forLevel(3, 28))
    }
}
