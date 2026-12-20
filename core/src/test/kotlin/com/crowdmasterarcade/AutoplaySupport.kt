package com.crowdmasterarcade

import com.crowdmasterarcade.controller.Autopilot
import com.crowdmasterarcade.controller.GameController
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.InputState

/** Plays a level headless to its end and says how it went. */
fun autoplay(model: AppModel, maxSteps: Int = 6000): GameState {
    val controller = GameController()
    val input = InputState()
    var steps = 0
    while (model.gameState == GameState.RUNNING && steps++ < maxSteps) {
        Autopilot.steer(model, input)
        controller.changeAppModelState(model, input, 1f / 30f)
        model.events.clear()
    }
    return model.gameState
}
