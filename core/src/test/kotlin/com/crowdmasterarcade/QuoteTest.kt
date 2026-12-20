package com.crowdmasterarcade

import com.crowdmasterarcade.audio.Quote
import com.crowdmasterarcade.model.Age
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class QuoteTest {
    @Test
    fun everyAgeHasSpokenWordsToEndOn() {
        val audio = File("src/main/resources/audio")
        val quotes = Quote.parse(audio.resolve("quotes.txt").readText())
        quotes.forEach { assertTrue(audio.resolve("quotes/${it.id}.ogg").isFile, it.id) }
        Age.entries.forEach { age -> assertTrue(Quote.choose(quotes, age, 7).words.isNotBlank()) }
    }
}
