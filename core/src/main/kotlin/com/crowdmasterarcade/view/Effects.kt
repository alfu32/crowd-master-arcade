package com.crowdmasterarcade.view

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.ProjectileStyle
import com.crowdmasterarcade.model.Rgb
import kotlin.math.max
import kotlin.random.Random

/** A short-lived sprite; [flat] ones lie on the ground (scorch marks and shock waves). */
class Particle {
    var x = 0f; var y = 0f; var z = 0f
    var vx = 0f; var vy = 0f; var vz = 0f
    var life = 0f; var span = 1f
    var from = 0.1f; var to = 0.1f
    var r = 1f; var g = 1f; var b = 1f; var a = 1f
    var gravity = 0f; var drag = 0f
    var kind = 0
    var additive = false
    var flat = false
}

/** A fallen or flung figure, tumbling until it sinks away. */
class Corpse(
    val modelKey: String,
    val friendly: Boolean,
    val position: Vector3,
    val velocity: Vector3,
    val color: Rgb,
    val yaw: Float,
    val spin: Float,
    var life: Float
) {
    var pitch = 0f
}

class FloatingText(val position: Vector3, val text: String, val color: Rgb, val size: Float, var life: Float)

/** Turns simulation events into particles, tumbling bodies, shake and pop-up words. */
class Effects {
    val particles = ArrayList<Particle>()
    val corpses = ArrayList<Corpse>()
    val texts = ArrayList<FloatingText>()
    var shake = 0f
        private set
    var style = ProjectileStyle.TRACER
    private val random = Random(7)

    fun clear() {
        particles.clear(); corpses.clear(); texts.clear()
        shake = 0f
    }

    private fun spread(range: Float) = (random.nextFloat() - 0.5f) * 2f * range

    fun particle(x: Float, y: Float, z: Float, life: Float, from: Float, to: Float, r: Float, g: Float, b: Float, a: Float = 1f): Particle? {
        if (particles.size >= MAX_PARTICLES) return null
        val p = Particle()
        p.x = x; p.y = y; p.z = z
        p.life = life; p.span = life
        p.from = from; p.to = to
        p.r = r; p.g = g; p.b = b; p.a = a
        particles += p
        return p
    }

    private fun sparks(at: Vector3, count: Int, speed: Float, r: Float, g: Float, b: Float, size: Float = 0.07f) {
        repeat(count) {
            particle(at.x, at.y, at.z, 0.25f + random.nextFloat() * 0.35f, size, size * 0.3f, r, g, b)?.apply {
                vx = spread(speed); vy = random.nextFloat() * speed; vz = spread(speed)
                gravity = 9f; additive = true
            }
        }
    }

    private fun smoke(x: Float, y: Float, z: Float, size: Float, shade: Float, alpha: Float) {
        particle(x, y, z, 0.7f + random.nextFloat() * 0.7f, size * 0.5f, size * 1.8f, shade, shade, shade, alpha)?.apply {
            vx = spread(0.4f); vy = 0.5f + random.nextFloat() * 0.8f; vz = spread(0.4f); drag = 1.5f
        }
    }

    fun handle(event: GameEvent) {
        when (event) {
            is GameEvent.Shot -> muzzle(event.position, event.unitClass.splashRadius > 0f)
            is GameEvent.Impact -> {
                val at = event.position
                particle(at.x, at.y, at.z, 0.12f, 0.15f, 0.45f, 1f, 0.85f, 0.5f)?.additive = true
                if (style == ProjectileStyle.ENERGY) sparks(at, 4, 3f, 0.4f, 0.9f, 1f) else sparks(at, 3, 2.6f, 1f, 0.75f, 0.35f)
            }
            is GameEvent.Explosion -> explosion(event.position, event.radius)
            is GameEvent.Death -> {
                if (corpses.size < MAX_CORPSES) {
                    val velocity = Vector3(event.impulse).add(spread(1.2f), spread(0.8f), spread(1.2f))
                    val color = Rgb(event.color.red, event.color.green, event.color.blue)
                    corpses += Corpse(
                        event.modelKey, event.friendly, event.position, velocity, color,
                        if (event.friendly) 0f else Math.PI.toFloat(), spread(9f), 1.3f + random.nextFloat() * 0.5f
                    )
                }
                sparks(event.position.cpy().add(0f, 0.4f, 0f), 2, 2.2f, event.color.red, event.color.green, event.color.blue, 0.09f)
            }
            is GameEvent.Gate -> {
                val color = if (event.good) Rgb(0.35f, 0.85f, 1f) else Rgb(1f, 0.35f, 0.3f)
                val at = Vector3(event.position.x, 1.4f, event.position.z)
                sparks(at, 46, 5.5f, color.r, color.g, color.b, 0.13f)
                particle(at.x, 0.05f, at.z, 0.5f, 0.4f, 3.2f, color.r, color.g, color.b)?.apply {
                    kind = 1; flat = true; additive = true
                }
                texts += FloatingText(Vector3(at.x, 2.6f, at.z + 1.5f), "${event.label} ${event.title}", color, 1.1f, 1.4f)
                if (!event.good) shake = max(shake, 0.25f)
            }
            is GameEvent.BossDown -> {
                repeat(7) {
                    val at = Vector3(event.position).add(spread(event.size), random.nextFloat() * 2f, spread(event.size))
                    explosion(at, 1.6f + random.nextFloat())
                }
                shake = 0.9f
            }
        }
    }

    private fun muzzle(at: Vector3, heavy: Boolean) {
        val size = if (heavy) 0.55f else 0.22f
        when (style) {
            ProjectileStyle.ARROW, ProjectileStyle.BOLT, ProjectileStyle.SPEAR ->
                if (heavy) smoke(at.x, at.y, at.z, 0.4f, 0.75f, 0.45f)
            ProjectileStyle.BALL -> {
                particle(at.x, at.y, at.z + 0.2f, 0.09f, size, size * 1.6f, 1f, 0.75f, 0.35f)?.additive = true
                smoke(at.x, at.y, at.z + 0.2f, if (heavy) 0.7f else 0.3f, 0.85f, 0.55f)
            }
            ProjectileStyle.TRACER -> particle(at.x, at.y, at.z + 0.2f, 0.07f, size, size * 1.5f, 1f, 0.8f, 0.4f)?.additive = true
            ProjectileStyle.ENERGY -> particle(at.x, at.y, at.z + 0.2f, 0.1f, size, size * 1.8f, 0.45f, 0.85f, 1f)?.additive = true
        }
    }

    private fun explosion(at: Vector3, radius: Float) {
        val energy = style == ProjectileStyle.ENERGY
        val y = max(at.y, 0.45f)
        particle(at.x, y, at.z, 0.16f, radius * 0.7f, radius * 1.7f, 1f, 0.95f, 0.8f)?.additive = true
        repeat((6 + radius * 4).toInt()) {
            val r = if (energy) 0.35f + random.nextFloat() * 0.3f else 1f
            val g = if (energy) 0.6f + random.nextFloat() * 0.3f else 0.3f + random.nextFloat() * 0.45f
            val b = if (energy) 1f else 0.08f
            particle(at.x + spread(radius * 0.4f), y + spread(0.3f), at.z + spread(radius * 0.4f), 0.25f + random.nextFloat() * 0.3f,
                radius * 0.25f, radius * 0.75f, r, g, b)?.apply {
                vx = spread(radius * 2f); vy = random.nextFloat() * radius * 2f; vz = spread(radius * 2f)
                drag = 3f; additive = true
            }
        }
        repeat((3 + radius * 3).toInt()) {
            smoke(at.x + spread(radius * 0.6f), y, at.z + spread(radius * 0.6f), radius * 0.55f, 0.22f + random.nextFloat() * 0.2f, 0.6f)
        }
        sparks(Vector3(at.x, y, at.z), (8 + radius * 6).toInt(), 4f + radius * 2f, 1f, 0.7f, 0.3f, 0.09f)
        repeat((4 + radius * 3).toInt()) {
            particle(at.x, 0.3f, at.z, 0.7f, 0.09f, 0.07f, 0.25f, 0.18f, 0.12f)?.apply {
                vx = spread(3.5f); vy = 2.5f + random.nextFloat() * 3.5f; vz = spread(3.5f); gravity = 12f; kind = 4
            }
        }
        particle(at.x, 0.06f, at.z, 0.35f, radius * 0.3f, radius * 1.8f, 1f, 0.85f, 0.6f, 0.9f)?.apply {
            kind = 1; flat = true; additive = true
        }
        particle(at.x, 0.03f, at.z, 3f, radius * 0.8f, radius * 0.9f, 0.05f, 0.04f, 0.03f, 0.55f)?.flat = true
        shake = max(shake, (radius * 0.09f).coerceAtMost(0.35f))
    }

    /** [scroll] is how far the ground moved toward the player in this step. */
    fun update(delta: Float, scroll: Float) {
        shake = max(0f, shake - delta * 1.6f)
        var i = 0
        while (i < particles.size) {
            val p = particles[i]
            p.life -= delta
            if (p.life <= 0f) {
                particles[i] = particles[particles.lastIndex]
                particles.removeAt(particles.lastIndex)
                continue
            }
            p.vy -= p.gravity * delta
            val slow = (1f - p.drag * delta).coerceAtLeast(0f)
            p.vx *= slow; p.vy *= slow; p.vz *= slow
            p.x += p.vx * delta; p.y += p.vy * delta; p.z += p.vz * delta - scroll
            if (p.gravity > 0f && p.y < 0.04f) {
                p.y = 0.04f; p.vy = -p.vy * 0.3f
            }
            i++
        }
        corpses.forEach { c ->
            c.life -= delta
            c.velocity.y -= 14f * delta
            c.position.mulAdd(c.velocity, delta)
            c.position.z -= scroll
            if (c.position.y < 0.1f && c.velocity.y < 0f) {
                c.position.y = 0.1f
                c.velocity.y = -c.velocity.y * 0.25f
                c.velocity.x *= 0.6f; c.velocity.z *= 0.6f
                c.pitch = if (c.spin > 0f) 1.57f else -1.57f
            } else if (c.position.y > 0.12f) {
                c.pitch += c.spin * delta
            }
            // Sink into the ground before vanishing.
            if (c.life < 0.4f) c.position.y = 0.1f - (0.4f - c.life)
        }
        corpses.removeAll { it.life <= 0f }
        texts.forEach {
            it.life -= delta
            it.position.y += delta * 1.1f
        }
        texts.removeAll { it.life <= 0f }
    }

    private companion object {
        const val MAX_PARTICLES = 2600
        const val MAX_CORPSES = 260
    }
}
