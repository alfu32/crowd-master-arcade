package com.crowdmasterarcade.view

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.model.GameEvent
import com.crowdmasterarcade.model.ProjectileStyle
import com.crowdmasterarcade.model.Rgb
import kotlin.math.abs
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
    var life: Float,
    val scale: Float = 0.82f
) {
    var pitch = 0f
}

/** Something passing overhead to deliver a strike: an aircraft, a boulder or an arrow. */
class Flyer(val position: Vector3, val velocity: Vector3, val gravity: Float, var life: Float)

class FloatingText(val position: Vector3, val text: String, val color: Rgb, val size: Float, var life: Float)

/** Turns simulation events into particles, tumbling bodies, shake and pop-up words. */
class Effects {
    val particles = ArrayList<Particle>()
    val corpses = ArrayList<Corpse>()
    val texts = ArrayList<FloatingText>()
    val flyers = ArrayList<Flyer>()
    /** Whether the age can fly its strikes in. */
    var airborne = false
    /** Seconds since the last commander fell; negative while the battle goes on. */
    var finale = -1f
        private set
    private var finaleAt = Vector3()
    private var finaleSize = 1f
    private var nextBurst = 0f
    var shake = 0f
        private set
    var style = ProjectileStyle.TRACER
    private val random = Random(7)

    fun clear() {
        particles.clear(); corpses.clear(); texts.clear(); flyers.clear()
        finale = -1f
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
                        if (event.friendly) 0f else Math.PI.toFloat(), spread(9f), 2.1f + random.nextFloat() * 0.8f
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
                val big = event.rank != BossRank.MINI
                repeat(if (big) 9 else 3) {
                    val at = Vector3(event.position).add(spread(event.size), random.nextFloat() * 2f, spread(event.size))
                    explosion(at, 1.4f + random.nextFloat() * if (big) 1.4f else 0.8f)
                }
                debris(event.position, if (big) 60 else 24, if (big) 9f else 6f)
                column(event.position, if (big) 26 else 10)
                // Masonry comes down with it.
                if (event.building) debris(event.position, if (big) 70 else 30, if (big) 7f else 5f)
                shake = if (big) 1f else 0.6f
                if (event.rank == BossRank.ULTRA) {
                    finale = 0f
                    finaleAt = event.position.cpy()
                    finaleSize = event.size.coerceAtLeast(2f)
                    nextBurst = 0.15f
                }
            }
            is GameEvent.EnemyFire -> {
                val at = event.from
                particle(at.x, at.y, at.z, 0.1f, 0.6f, 1.1f, 1f, 0.6f, 0.3f)?.additive = true
                smoke(at.x, at.y, at.z, 0.8f, 0.6f, 0.5f)
            }
            is GameEvent.StrikeCalled ->
                texts += FloatingText(Vector3(0f, 3.2f, 9f), "${event.name}!", Rgb(1f, 0.85f, 0.3f), 1.5f, 1.6f)
            is GameEvent.FlyOver -> launch(event.centerX)
            is GameEvent.Fallen -> {
                val at = event.position
                repeat(5) { explosion(Vector3(at).add(spread(1.2f), random.nextFloat() * 2.5f, spread(1.2f)), 1.3f + random.nextFloat()) }
                debris(at, 36, 7f)
                column(at, 16)
                texts += FloatingText(Vector3(at.x * 0.6f, 3.5f, at.z), "destroyed", Rgb(1f, 0.85f, 0.3f), 0.9f, 1.3f)
            }
            is GameEvent.Healed -> {
                repeat(18) {
                    particle(event.position.x + spread(2.5f), 0.4f + random.nextFloat(), event.position.z + spread(2f),
                        0.7f + random.nextFloat() * 0.5f, 0.11f, 0.03f, 0.35f, 1f, 0.45f)?.apply { vy = 1.6f; additive = true }
                }
            }
            is GameEvent.Notice -> texts += FloatingText(event.position.cpy(), event.text, Rgb(1f, 0.85f, 0.3f), 0.9f, 1.5f)
        }
    }

    /** Wreckage thrown high, trailing fire. */
    private fun debris(at: Vector3, count: Int, speed: Float) {
        repeat(count) {
            val burning = random.nextFloat() < 0.35f
            particle(at.x, 0.8f, at.z, 1f + random.nextFloat() * 1.2f, 0.16f, 0.1f,
                if (burning) 1f else 0.2f, if (burning) 0.55f else 0.17f, if (burning) 0.12f else 0.15f)?.apply {
                vx = spread(speed); vy = speed * (0.4f + random.nextFloat()); vz = spread(speed)
                gravity = 11f; kind = if (burning) 0 else 4; additive = burning
            }
        }
    }

    private fun column(at: Vector3, puffs: Int) {
        repeat(puffs) {
            particle(at.x + spread(0.8f), 0.5f + random.nextFloat() * 2f, at.z + spread(0.8f),
                1.6f + random.nextFloat() * 1.8f, 0.6f, 2.2f, 0.16f, 0.14f, 0.13f, 0.55f)?.apply {
                vy = 0.8f + random.nextFloat() * 2.4f; vx = spread(0.5f); drag = 0.5f
            }
        }
    }

    private fun launch(centerX: Float) {
        repeat(if (airborne) 5 else 28) { i ->
            flyers += if (airborne) {
                Flyer(Vector3(centerX + (i - 2) * 2.6f, 5.5f + abs(i - 2) * 0.3f, -16f - abs(i - 2) * 2f), Vector3(0f, 0f, 26f), 0f, 2.6f)
            } else {
                // Lobbed from behind the column to come down ahead of it.
                val flight = 0.95f + random.nextFloat() * 0.35f
                val start = Vector3(centerX + spread(4f), 1f, -9f + spread(2f))
                val landing = Vector3(spread(5f), 0f, 8f + random.nextFloat() * 26f)
                Flyer(start, Vector3((landing.x - start.x) / flight, 9f * flight, (landing.z - start.z) / flight), 18f, flight)
            }
        }
    }

    /** The last commander goes up in a chain of ever larger blasts, then embers rain down. */
    private fun finaleStep(delta: Float) {
        finale += delta
        nextBurst -= delta
        if (finale < 3.2f && nextBurst <= 0f) {
            nextBurst = (0.34f - finale * 0.06f).coerceAtLeast(0.11f)
            val reach = finaleSize * (0.6f + finale * 0.5f)
            val at = Vector3(finaleAt).add(spread(reach), random.nextFloat() * (1f + finale), spread(reach))
            explosion(at, 1.4f + random.nextFloat() * 1.2f + finale * 0.3f)
            debris(at, 10, 7f + finale)
            ring(finaleAt, 1f + finale * 2f, 1f, 0.7f, 0.3f)
            shake = max(shake, 0.45f + finale * 0.1f)
            // Rockets of light burst overhead.
            val high = Vector3(finaleAt).add(spread(6f), 4f + random.nextFloat() * 4f, spread(4f))
            val red = random.nextInt(3)
            sparks(high, 40, 5f, if (red == 0) 1f else 0.4f, if (red == 1) 1f else 0.6f, if (red == 2) 1f else 0.3f, 0.14f)
        }
        if (finale - delta < 3.2f && finale >= 3.2f) {
            // The last blast.
            val heart = Vector3(finaleAt).add(0f, 1.5f, 0f)
            particle(heart.x, heart.y, heart.z, 0.7f, finaleSize * 2f, finaleSize * 9f, 1f, 0.95f, 0.8f)?.additive = true
            particle(heart.x, heart.y, heart.z, 2.2f, finaleSize, finaleSize * 4.5f, 1f, 0.45f, 0.1f, 0.8f)?.additive = true
            repeat(3) { ring(finaleAt, 5f + it * 4f, 1f, 0.85f - it * 0.2f, 0.5f) }
            repeat(6) { explosion(Vector3(finaleAt).add(spread(finaleSize * 2f), random.nextFloat() * 3f, spread(finaleSize * 2f)), 3f) }
            debris(heart, 220, 14f)
            column(heart, 60)
            shake = 1.3f
        }
        if (finale in 3.2f..7.2f) {
            repeat(3) {
                particle(finaleAt.x + spread(7f), 6f + random.nextFloat() * 3f, finaleAt.z + spread(6f),
                    1.6f + random.nextFloat(), 0.09f, 0.02f, 1f, 0.5f + random.nextFloat() * 0.3f, 0.15f)?.apply {
                    vy = -1.5f; vx = spread(0.6f); additive = true
                }
            }
        }
    }

    private fun ring(at: Vector3, reach: Float, r: Float, g: Float, b: Float) {
        particle(at.x, 0.08f, at.z, 0.8f, 0.5f, reach, r, g, b)?.apply { kind = 1; flat = true; additive = true }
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
        if (finale >= 0f) finaleStep(delta)
        flyers.forEach {
            it.life -= delta
            it.velocity.y -= it.gravity * delta
            it.position.mulAdd(it.velocity, delta)
        }
        flyers.removeAll { it.life <= 0f }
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
        const val MAX_PARTICLES = 4200
        const val MAX_CORPSES = 620
    }
}
