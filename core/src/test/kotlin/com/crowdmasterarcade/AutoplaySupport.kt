package com.crowdmasterarcade

import com.crowdmasterarcade.controller.Autopilot
import com.crowdmasterarcade.controller.GameController
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.CampaignLevelContext
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.LevelDefinition
import com.crowdmasterarcade.model.LevelTextParser
import kotlin.random.Random

/**
 * Plays a level headless to its end and says how it went. A careless player takes gates at random
 * and never calls for support.
 */
fun autoplay(model: AppModel, careless: Int? = null, maxSteps: Int = 40000): GameState {
    val controller = GameController()
    val input = InputState()
    var steps = 0
    var row = Float.NaN
    var side = 0f
    // The same steps as the game takes at sixty frames a second and its usual pace.
    model.runtimeConfig.gameSpeed = 1f
    while (model.gameState == GameState.RUNNING && steps++ < maxSteps) {
        Autopilot.steer(model, input)
        if (careless != null) {
            input.strike = false
            val gate = model.cards.filter { it.active && it.position.z > -0.5f && it.position.z < 16f }
                .minByOrNull { it.position.z }
            if (gate != null) {
                // One blind choice per wall of gates.
                val index = model.cards.indexOfFirst { it === gate }
                if (row != index.toFloat()) {
                    row = index.toFloat()
                    side = if (Random(careless * 1000 + index).nextBoolean()) 4f else -4f
                }
                input.moveX = ((side - model.player.position.x) * 1.5f).coerceIn(-1f, 1f)
            }
        }
        controller.changeAppModelState(model, input, 1f / 30f)
        model.events.clear()
    }
    return model.gameState
}

fun modelFor(text: String, index: Int = 0, total: Int = 1): AppModel = modelFor(LevelTextParser.parse(text), index, total)

fun modelFor(level: LevelDefinition, index: Int = 0, total: Int = 1): AppModel =
    AppModelFactory.initAppModel(
        level,
        CampaignLevelContext(index + 1, total, CampaignLevelContext.possiblePoints(level), 0f, 0f)
    )
