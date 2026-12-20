package com.crowdmasterarcade.view.gfx

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.NumberUtils
import java.io.DataInputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Triangles of one model: per vertex position, normal, packed colour and packed animation data
 * (team flag, part, hip height).
 */
class MeshData(val vertices: FloatArray) {
    val vertexCount get() = vertices.size / STRIDE
    var minX = 0f; private set
    var maxX = 0f; private set
    var minY = 0f; private set
    var maxY = 0f; private set
    var minZ = 0f; private set
    var maxZ = 0f; private set

    init {
        if (vertices.isNotEmpty()) {
            minX = Float.MAX_VALUE; minY = Float.MAX_VALUE; minZ = Float.MAX_VALUE
            maxX = -Float.MAX_VALUE; maxY = -Float.MAX_VALUE; maxZ = -Float.MAX_VALUE
            for (i in vertices.indices step STRIDE) {
                minX = min(minX, vertices[i]); maxX = max(maxX, vertices[i])
                minY = min(minY, vertices[i + 1]); maxY = max(maxY, vertices[i + 1])
                minZ = min(minZ, vertices[i + 2]); maxZ = max(maxZ, vertices[i + 2])
            }
        }
    }

    val width get() = maxX - minX
    val height get() = maxY - minY
    val depth get() = maxZ - minZ

    companion object {
        const val STRIDE = 8

        /** Reads a baked `.cmm` model (see tools/import_models.py). */
        fun readBaked(file: FileHandle): MeshData {
            DataInputStream(file.read().buffered()).use { input ->
                require(input.readInt() == 0x434D4D31) { "Not a baked model: ${file.path()}" }
                val count = input.readInt()
                val data = FloatArray(count * STRIDE)
                var o = 0
                repeat(count) {
                    repeat(6) { data[o++] = input.readFloat() }
                    val color = input.readInt()
                    data[o++] = packed(color ushr 24, color ushr 16 and 0xFF, color ushr 8 and 0xFF, 255)
                    val anim = input.readInt()
                    data[o++] = packed(anim ushr 24, anim ushr 16 and 0xFF, anim ushr 8 and 0xFF, 0)
                }
                return MeshData(data)
            }
        }

        /** Bytes r, g, b, a as the float a normalized unsigned byte attribute reads. */
        fun packed(r: Int, g: Int, b: Int, a: Int): Float =
            NumberUtils.intToFloatColor((a shl 24) or (b shl 16) or (g shl 8) or r)

        /**
         * A plain OBJ (positions and faces) as used by user-made level assets: centred on x and z,
         * standing on the ground, white and fully tinted by the instance colour.
         */
        fun readObj(file: FileHandle): MeshData {
            val points = mutableListOf<Vector3>()
            val builder = MeshBuilder()
            val space = Regex("\\s+")
            file.readString("UTF-8").lineSequence().forEach { line ->
                val parts = line.trim().split(space)
                if (parts[0] == "v" && parts.size >= 4) {
                    points += Vector3(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat())
                } else if (parts[0] == "f" && parts.size >= 4) {
                    val face = parts.drop(1).mapNotNull { token ->
                        val raw = token.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                        points.getOrNull(if (raw > 0) raw - 1 else points.size + raw)
                    }
                    for (i in 1 until face.size - 1) builder.triangle(face[0], face[i], face[i + 1], Paint.TEAM)
                }
            }
            val data = builder.build()
            val cx = (data.minX + data.maxX) / 2
            val cz = (data.minZ + data.maxZ) / 2
            for (i in data.vertices.indices step STRIDE) {
                data.vertices[i] -= cx
                data.vertices[i + 1] -= data.minY
                data.vertices[i + 2] -= cz
            }
            return MeshData(data.vertices)
        }
    }
}

/** A vertex colour; [team] takes the instance colour instead, [glow] is unlit. */
data class Paint(val r: Float, val g: Float, val b: Float, val team: Boolean = false, val glow: Boolean = false) {
    companion object {
        val TEAM = Paint(1f, 1f, 1f, team = true)
        fun hex(value: Int, glow: Boolean = false) =
            Paint((value shr 16 and 0xFF) / 255f, (value shr 8 and 0xFF) / 255f, (value and 0xFF) / 255f, glow = glow)
    }
}

/** Builds the small procedural meshes: props, gate frames, arrows and ground. */
class MeshBuilder {
    private var data = FloatArray(1024)
    private var size = 0

    private fun vertex(p: Vector3, n: Vector3, paint: Paint) {
        if (size + MeshData.STRIDE > data.size) data = data.copyOf(data.size * 2)
        data[size++] = p.x; data[size++] = p.y; data[size++] = p.z
        data[size++] = n.x; data[size++] = n.y; data[size++] = n.z
        data[size++] = MeshData.packed((paint.r * 255).toInt(), (paint.g * 255).toInt(), (paint.b * 255).toInt(), 255)
        data[size++] = MeshData.packed(if (paint.team) 255 else 0, if (paint.glow) 3 else 0, 0, 0)
    }

    fun triangle(a: Vector3, b: Vector3, c: Vector3, paint: Paint) {
        val normal = Vector3(b).sub(a).crs(Vector3(c).sub(a)).nor()
        vertex(a, normal, paint); vertex(b, normal, paint); vertex(c, normal, paint)
    }

    fun quad(a: Vector3, b: Vector3, c: Vector3, d: Vector3, paint: Paint) {
        triangle(a, b, c, paint); triangle(a, c, d, paint)
    }

    fun box(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, paint: Paint): MeshBuilder {
        val x0 = x - w / 2; val x1 = x + w / 2; val y0 = y; val y1 = y + h; val z0 = z - d / 2; val z1 = z + d / 2
        fun v(a: Float, b: Float, c: Float) = Vector3(a, b, c)
        quad(v(x0, y1, z0), v(x0, y1, z1), v(x1, y1, z1), v(x1, y1, z0), paint)
        quad(v(x0, y0, z0), v(x1, y0, z0), v(x1, y0, z1), v(x0, y0, z1), paint)
        quad(v(x0, y0, z0), v(x0, y1, z0), v(x1, y1, z0), v(x1, y0, z0), paint)
        quad(v(x0, y0, z1), v(x1, y0, z1), v(x1, y1, z1), v(x0, y1, z1), paint)
        quad(v(x0, y0, z0), v(x0, y0, z1), v(x0, y1, z1), v(x0, y1, z0), paint)
        quad(v(x1, y0, z0), v(x1, y1, z0), v(x1, y1, z1), v(x1, y0, z1), paint)
        return this
    }

    /** A cylinder, cone (top radius 0) or frustum standing at (x, y, z). */
    fun cone(x: Float, y: Float, z: Float, bottom: Float, top: Float, height: Float, sides: Int, paint: Paint): MeshBuilder {
        fun at(i: Int, radius: Float, h: Float): Vector3 {
            val angle = i * 2f * PI.toFloat() / sides
            return Vector3(x + cos(angle) * radius, y + h, z + sin(angle) * radius)
        }
        for (i in 0 until sides) {
            triangle(at(i, bottom, 0f), at(i, top, height), at(i + 1, bottom, 0f), paint)
            if (top > 0f) {
                triangle(at(i + 1, bottom, 0f), at(i, top, height), at(i + 1, top, height), paint)
                triangle(Vector3(x, y + height, z), at(i + 1, top, height), at(i, top, height), paint)
            }
        }
        return this
    }

    fun build() = MeshData(data.copyOf(size))
}
