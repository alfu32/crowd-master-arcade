package com.crowdmasterarcade.audio

import com.badlogic.gdx.Gdx
import com.crowdmasterarcade.model.Age

/** A commander's saying, spoken and shown when a battle is won. */
data class Quote(val id: String, val age: Age?, val speaker: String, val words: String) {
    companion object {
        fun parse(text: String): List<Quote> =
            text.lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
                val (id, age, _, speaker, words) = line.split("|")
                Quote(id, Age.parse(age), speaker, words)
            }

        /** The same battle always ends on the same words; neighbours in a campaign differ. */
        fun choose(quotes: List<Quote>, age: Age, battle: Int): Quote {
            val own = quotes.filter { it.age == age }.ifEmpty { quotes.filter { it.age == null } }
            return own[battle.mod(own.size)]
        }

        private val packaged by lazy { parse(Gdx.files.internal("audio/quotes.txt").readString("UTF-8")) }

        fun forBattle(age: Age, battle: Int): Quote = choose(packaged, age, battle)
    }
}
