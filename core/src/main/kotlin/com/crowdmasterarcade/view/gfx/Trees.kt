package com.crowdmasterarcade.view.gfx

import com.badlogic.gdx.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Trees grown from a seed, the way Meshcraft builds them: a trunk that forks into limbs, with
 * clumps of leaves on the ends. Leaves take the instance colour, shaded clump by clump.
 */
object Trees {
    enum class Species { OAK, BIRCH, POPLAR, CYPRESS, PINE, FIR, PALM, BLOSSOM, DEAD, CRYSTAL }

    const val VARIANTS = 4
    private val bark = Paint.hex(0x6B4A2F)
    private val darkBark = Paint.hex(0x4E382A)
    private val birchBark = Paint.hex(0xD9D4C6)
    private const val TAU = (2.0 * PI).toFloat()

    fun build(species: Species, variant: Int): MeshData {
        val random = Random(species.ordinal * 31 + variant)
        val mesh = MeshBuilder()
        fun between(a: Float, b: Float) = a + random.nextFloat() * (b - a)
        fun leaves(shade: Float) = Paint(shade, shade, shade, team = true)

        /** Forks [count] limbs off [from] and returns where they end. */
        fun fork(from: Vector3, count: Int, reach: Float, rise: Float, thickness: Float, paint: Paint): List<Vector3> {
            val turn = between(0f, TAU)
            return (0 until count).map { i ->
                val angle = turn + i * TAU / count + between(-0.4f, 0.4f)
                val far = reach * between(0.7f, 1.2f)
                val end = Vector3(from.x + cos(angle) * far, from.y + rise * between(0.7f, 1.3f), from.z + sin(angle) * far)
                mesh.limb(from, end, thickness, thickness * 0.45f, 5, paint)
                end
            }
        }

        when (species) {
            Species.OAK, Species.BLOSSOM, Species.BIRCH -> {
                val birch = species == Species.BIRCH
                val paint = if (birch) birchBark else bark
                val top = Vector3(between(-0.1f, 0.1f), if (birch) between(1.4f, 1.8f) else between(0.8f, 1.2f), between(-0.1f, 0.1f))
                mesh.limb(Vector3.Zero, top, if (birch) 0.1f else 0.17f, if (birch) 0.07f else 0.11f, 7, paint)
                val ends = fork(top, 3 + variant % 3, if (birch) 0.4f else 0.65f, if (birch) 0.55f else 0.7f, 0.08f, paint)
                for (end in ends + Vector3(top.x, top.y + if (birch) 1.0f else 1.15f, top.z)) {
                    val size = if (birch) between(0.3f, 0.42f) else between(0.45f, 0.65f)
                    mesh.blob(end, size, size * between(0.7f, 1f), size, leaves(between(0.55f, 1f)), random, 0.22f)
                    if (!birch && random.nextBoolean()) {
                        val side = Vector3(end).add(between(-0.35f, 0.35f), between(0.1f, 0.35f), between(-0.35f, 0.35f))
                        mesh.blob(side, size * 0.65f, size * 0.55f, size * 0.65f, leaves(between(0.7f, 1f)), random, 0.25f)
                    }
                }
            }
            Species.POPLAR, Species.CYPRESS -> {
                val slim = species == Species.CYPRESS
                mesh.limb(Vector3.Zero, Vector3(0f, 0.6f, 0f), 0.1f, 0.08f, 5, bark)
                val height = between(2.2f, 3.1f)
                val clumps = 7
                for (i in 0 until clumps) {
                    val t = i / (clumps - 1f)
                    val girth = (if (slim) 0.3f else 0.45f) * (0.55f + sin(t * PI.toFloat() * 0.85f + 0.3f))
                    mesh.blob(
                        Vector3(between(-0.07f, 0.07f), 0.55f + t * height, between(-0.07f, 0.07f)),
                        girth * 0.75f, height / clumps * 1.1f, girth * 0.75f, leaves(between(0.55f, 1f)), random, 0.18f
                    )
                }
            }
            Species.PINE, Species.FIR -> {
                val fir = species == Species.FIR
                val height = between(2.3f, 3.0f)
                mesh.limb(Vector3.Zero, Vector3(0f, height * 0.85f, 0f), 0.14f, 0.05f, 6, darkBark)
                val tiers = if (fir) 6 else 4
                for (i in 0 until tiers) {
                    val t = i / tiers.toFloat()
                    val radius = (if (fir) 0.95f else 0.85f) * (1f - t * 0.75f) * between(0.85f, 1.1f)
                    mesh.skirt(
                        Vector3(0f, 0.45f + t * height, 0f), radius, height / tiers * 1.55f, 9,
                        leaves(0.55f + 0.45f * ((i + variant) % 2)), between(0f, TAU)
                    )
                }
            }
            Species.PALM -> {
                var at = Vector3.Zero.cpy()
                val lean = between(-0.25f, 0.25f)
                repeat(5) { i ->
                    val next = Vector3(at.x + lean * i / 5f, at.y + 0.5f, at.z + lean * 0.3f * i / 5f)
                    mesh.limb(at, next, 0.13f - i * 0.012f, 0.11f - i * 0.012f, 6, bark)
                    at = next
                }
                val fronds = 7 + variant % 2
                for (i in 0 until fronds) {
                    val angle = i * TAU / fronds + between(-0.2f, 0.2f)
                    val dx = cos(angle)
                    val dz = sin(angle)
                    val mid = Vector3(at.x + dx * 0.7f, at.y + between(0.15f, 0.4f), at.z + dz * 0.7f)
                    val tip = Vector3(at.x + dx * 1.45f, at.y - between(0.15f, 0.55f), at.z + dz * 1.45f)
                    val side = Vector3(-dz * 0.22f, 0f, dx * 0.22f)
                    val shade = leaves(between(0.6f, 1f))
                    mesh.triangle(at, Vector3(mid).add(side), mid, shade)
                    mesh.triangle(at, mid, Vector3(mid).sub(side), shade)
                    mesh.triangle(mid, Vector3(mid).add(side), tip, shade)
                    mesh.triangle(mid, tip, Vector3(mid).sub(side), shade)
                }
            }
            Species.DEAD -> {
                val top = Vector3(between(-0.15f, 0.15f), between(1.1f, 1.6f), between(-0.15f, 0.15f))
                mesh.limb(Vector3.Zero, top, 0.16f, 0.09f, 6, darkBark)
                for (end in fork(top, 3 + variant % 2, 0.55f, 0.6f, 0.07f, darkBark)) fork(end, 2, 0.3f, 0.35f, 0.03f, darkBark)
            }
            Species.CRYSTAL -> {
                repeat(3 + variant) { i ->
                    val x = if (i == 0) 0f else between(-0.7f, 0.7f)
                    val z = if (i == 0) 0f else between(-0.7f, 0.7f)
                    val height = if (i == 0) between(1.8f, 2.6f) else between(0.6f, 1.4f)
                    mesh.cone(x, 0f, z, 0.18f, 0.28f, height * 0.4f, 5, leaves(0.6f))
                    mesh.cone(x, height * 0.4f, z, 0.28f, 0f, height * 0.6f, 5, leaves(between(0.8f, 1f)))
                }
            }
        }
        return mesh.build()
    }
}
