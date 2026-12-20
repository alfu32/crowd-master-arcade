package com.crowdmasterarcade.model

import com.badlogic.gdx.math.Vector3

/** What happened in a simulation step, for the view to show. Positions are copies. */
sealed class GameEvent {
    data class Shot(val position: Vector3, val unitClass: UnitClass) : GameEvent()
    data class Impact(val position: Vector3) : GameEvent()
    data class Explosion(val position: Vector3, val radius: Float) : GameEvent()
    data class Death(
        val position: Vector3,
        val modelKey: String,
        val color: LevelColor,
        val friendly: Boolean,
        val impulse: Vector3
    ) : GameEvent()
    data class Gate(val position: Vector3, val label: String, val title: String, val good: Boolean) : GameEvent()
    data class BossDown(val position: Vector3, val size: Float, val rank: BossRank, val building: Boolean = false) : GameEvent()
    data class EnemyFire(val from: Vector3) : GameEvent()
    data class StrikeCalled(val name: String) : GameEvent()
    /** An aircraft or a flight of missiles passing over to deliver a strike. */
    data class FlyOver(val centerX: Float) : GameEvent()
    data class Fallen(val position: Vector3, val kind: EmplacementKind) : GameEvent()
    data class Healed(val position: Vector3) : GameEvent()
    data class Notice(val position: Vector3, val text: String) : GameEvent()
}

private const val MAX_PENDING_EVENTS = 1500

fun AppModel.emit(event: GameEvent) {
    if (events.size < MAX_PENDING_EVENTS) events += event
}
