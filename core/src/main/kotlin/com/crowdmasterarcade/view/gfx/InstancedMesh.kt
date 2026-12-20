package com.crowdmasterarcade.view.gfx

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.utils.Disposable

/** One model and the instances of it gathered for this frame, drawn in a single call. */
class InstancedMesh(val data: MeshData, private var capacity: Int = 16) : Disposable {
    private var mesh: Mesh? = null
    private var instances = FloatArray(capacity * STRIDE)
    var count = 0
        private set

    /**
     * Adds an instance. [tintAll] replaces team colour outright (1) instead of shading it by the
     * model's own colour (0).
     */
    fun add(
        x: Float, y: Float, z: Float, yaw: Float, scale: Float,
        r: Float = 1f, g: Float = 1f, b: Float = 1f, tintAll: Float = 0f,
        phase: Float = 0f, swing: Float = 0f, flash: Float = 0f,
        pitch: Float = 0f, roll: Float = 0f, glow: Float = 0f, length: Float = 1f
    ) {
        if ((count + 1) * STRIDE > instances.size) instances = instances.copyOf(instances.size * 2)
        var o = count * STRIDE
        val d = instances
        d[o++] = x; d[o++] = y; d[o++] = z; d[o++] = yaw
        d[o++] = scale; d[o++] = phase; d[o++] = swing; d[o++] = flash
        d[o++] = r; d[o++] = g; d[o++] = b; d[o++] = tintAll
        d[o++] = pitch; d[o++] = roll; d[o++] = glow; d[o] = length
        count++
    }

    /** Sends the gathered instances to the GPU; call once before the passes that draw them. */
    fun upload() {
        if (count == 0 || data.vertexCount == 0) return
        var target = mesh
        if (target == null || count > capacity) {
            while (capacity < count) capacity *= 2
            target?.dispose()
            target = Mesh(
                true, data.vertexCount, 0,
                VertexAttribute(Usage.Position, 3, "a_position"),
                VertexAttribute(Usage.Normal, 3, "a_normal"),
                VertexAttribute(Usage.ColorPacked, 4, GL20.GL_UNSIGNED_BYTE, true, "a_color"),
                VertexAttribute(Usage.Generic, 4, GL20.GL_UNSIGNED_BYTE, true, "a_anim")
            )
            target.setVertices(data.vertices)
            target.enableInstancedRendering(
                false, capacity,
                VertexAttribute(Usage.Generic, 4, "i_place"),
                VertexAttribute(Usage.Generic, 4, "i_motion"),
                VertexAttribute(Usage.Generic, 4, "i_color"),
                VertexAttribute(Usage.Generic, 4, "i_tilt")
            )
            mesh = target
        }
        target.setInstanceData(instances, 0, count * STRIDE)
    }

    fun draw(shader: ShaderProgram) {
        if (count == 0) return
        mesh?.render(shader, GL20.GL_TRIANGLES)
    }

    fun clear() {
        count = 0
    }

    override fun dispose() {
        mesh?.dispose()
        mesh = null
    }

    private companion object {
        const val STRIDE = 16
    }
}
