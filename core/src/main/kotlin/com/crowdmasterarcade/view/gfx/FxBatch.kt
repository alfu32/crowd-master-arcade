package com.crowdmasterarcade.view.gfx

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable

/** Soft particles, rings, streaks and panels, gathered as quads and drawn in one call. */
class FxBatch(private val maxQuads: Int = 8000) : Disposable {
    private val mesh = Mesh(
        false, maxQuads * 6, 0,
        VertexAttribute(Usage.Position, 3, "a_position"),
        VertexAttribute(Usage.ColorPacked, 4, GL20.GL_UNSIGNED_BYTE, true, "a_color"),
        VertexAttribute(Usage.TextureCoordinates, 2, "a_texCoord0"),
        VertexAttribute(Usage.Generic, 1, "a_kind")
    )
    private val data = FloatArray(maxQuads * 6 * 7)
    private var size = 0

    private fun vertex(x: Float, y: Float, z: Float, color: Float, u: Float, v: Float, kind: Float) {
        data[size++] = x; data[size++] = y; data[size++] = z
        data[size++] = color
        data[size++] = u; data[size++] = v
        data[size++] = kind
    }

    /** A quad centred at (x, y, z) spanned by the half vectors [a] (u) and [b] (v). */
    fun quad(
        x: Float, y: Float, z: Float, a: Vector3, b: Vector3, halfA: Float, halfB: Float,
        r: Float, g: Float, bl: Float, alpha: Float, kind: Int
    ) {
        if (size + 42 > data.size || alpha <= 0.01f) return
        val color = MeshData.packed(
            (r.coerceIn(0f, 1f) * 255).toInt(), (g.coerceIn(0f, 1f) * 255).toInt(),
            (bl.coerceIn(0f, 1f) * 255).toInt(), (alpha.coerceIn(0f, 1f) * 255).toInt()
        )
        val ax = a.x * halfA; val ay = a.y * halfA; val az = a.z * halfA
        val bx = b.x * halfB; val by = b.y * halfB; val bz = b.z * halfB
        val k = kind.toFloat()
        vertex(x - ax - bx, y - ay - by, z - az - bz, color, -1f, -1f, k)
        vertex(x + ax - bx, y + ay - by, z + az - bz, color, 1f, -1f, k)
        vertex(x + ax + bx, y + ay + by, z + az + bz, color, 1f, 1f, k)
        vertex(x - ax - bx, y - ay - by, z - az - bz, color, -1f, -1f, k)
        vertex(x + ax + bx, y + ay + by, z + az + bz, color, 1f, 1f, k)
        vertex(x - ax + bx, y - ay + by, z - az + bz, color, -1f, 1f, k)
    }

    fun flush(shader: ShaderProgram) {
        if (size == 0) return
        mesh.setVertices(data, 0, size)
        mesh.render(shader, GL20.GL_TRIANGLES, 0, size / 7)
        size = 0
    }

    override fun dispose() = mesh.dispose()
}
