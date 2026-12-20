package com.crowdmasterarcade.view.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.utils.Disposable
import com.crowdmasterarcade.model.Flora
import com.crowdmasterarcade.model.ResourceHome
import java.io.File

/** Every mesh the game draws, loaded or built on first use. */
class Models : Disposable {
    private val meshes = LinkedHashMap<String, InstancedMesh>()

    /** A baked unit or building, such as `unit.hoplite@classical`; far is the low-poly version. */
    fun baked(key: String, far: Boolean = false): InstancedMesh {
        val name = if (far) "$key.far" else key
        return meshes.getOrPut(name) {
            var file = ResourceHome.resolve("assets/models/$name.cmm")
            if (!file.exists() && far) file = ResourceHome.resolve("assets/models/$key.cmm")
            InstancedMesh(if (file.exists()) MeshData.readBaked(file) else fallback())
        }
    }

    /** A user's own OBJ asset named by a level. */
    fun obj(path: String): InstancedMesh =
        meshes.getOrPut("obj:$path") {
            val external = File(path)
            val file = if (external.isAbsolute && external.exists()) Gdx.files.absolute(path) else ResourceHome.resolve(path)
            val data = runCatching { if (file.exists()) MeshData.readObj(file) else null }.getOrNull()
            InstancedMesh(data ?: fallback())
        }

    fun prop(name: String, build: MeshBuilder.() -> Unit): InstancedMesh =
        meshes.getOrPut("prop:$name") { InstancedMesh(MeshBuilder().apply(build).build()) }

    private fun fallback() = MeshBuilder().box(0f, 0f, 0f, 0.6f, 1.2f, 0.6f, Paint.TEAM).build()

    fun tree(flora: Flora): InstancedMesh = prop("tree-$flora") {
        val trunk = Paint.hex(0x6B4A2F)
        when (flora) {
            Flora.BROADLEAF -> {
                cone(0f, 0f, 0f, 0.16f, 0.12f, 0.9f, 6, trunk)
                cone(0f, 0.7f, 0f, 0.55f, 0.95f, 0.5f, 7, Paint.TEAM)
                cone(0f, 1.2f, 0f, 0.95f, 0.65f, 0.6f, 7, Paint.TEAM)
                cone(0f, 1.8f, 0f, 0.65f, 0f, 0.55f, 7, Paint.TEAM)
            }
            Flora.CYPRESS -> {
                cone(0f, 0f, 0f, 0.1f, 0.1f, 0.4f, 5, trunk)
                cone(0f, 0.3f, 0f, 0.28f, 0.45f, 0.8f, 7, Paint.TEAM)
                cone(0f, 1.1f, 0f, 0.45f, 0f, 1.9f, 7, Paint.TEAM)
            }
            Flora.PINE -> {
                cone(0f, 0f, 0f, 0.14f, 0.12f, 0.6f, 5, trunk)
                cone(0f, 0.45f, 0f, 0.95f, 0f, 1.1f, 7, Paint.TEAM)
                cone(0f, 1.1f, 0f, 0.75f, 0f, 1.0f, 7, Paint.TEAM)
                cone(0f, 1.75f, 0f, 0.5f, 0f, 0.85f, 7, Paint.TEAM)
            }
            Flora.CRYSTAL -> {
                cone(0f, 0f, 0f, 0.3f, 0.45f, 0.8f, 5, Paint.TEAM)
                cone(0f, 0.8f, 0f, 0.45f, 0f, 1.3f, 5, Paint.TEAM)
                cone(0.6f, 0f, 0.2f, 0.2f, 0f, 1.1f, 5, Paint.TEAM)
                cone(-0.5f, 0f, -0.3f, 0.18f, 0f, 0.8f, 5, Paint.TEAM)
            }
        }
    }

    fun rock() = prop("rock") {
        cone(0f, 0f, 0f, 0.7f, 0.45f, 0.35f, 6, Paint.TEAM)
        cone(0f, 0.35f, 0f, 0.45f, 0f, 0.3f, 6, Paint.TEAM)
    }

    fun tuft() = prop("tuft") {
        cone(0f, 0f, 0f, 0.12f, 0f, 0.35f, 4, Paint.TEAM)
        cone(0.18f, 0f, 0.08f, 0.09f, 0f, 0.25f, 4, Paint.TEAM)
        cone(-0.15f, 0f, -0.1f, 0.09f, 0f, 0.22f, 4, Paint.TEAM)
    }

    /** A flat unit square on the ground, stretched by scale and length. */
    fun plane() = prop("plane") { box(0f, -0.02f, 0f, 1f, 0.02f, 1f, Paint.TEAM) }

    /** A round post of height 1, scaled whole. */
    fun gatePost() = prop("gate-post") {
        cone(0f, 0f, 0f, 0.13f, 0.11f, 2.4f, 8, Paint.TEAM)
        cone(0f, 0f, 0f, 0.24f, 0.2f, 0.18f, 8, Paint.hex(0x2A3048))
        cone(0f, 2.4f, 0f, 0.19f, 0f, 0.26f, 8, Paint.hex(0xFFFFFF, glow = true))
    }

    /** Beams and banners run along z, so an instance's length stretches them without thickening. */
    fun beam() = prop("beam") { box(0f, 0f, 0f, 0.3f, 0.26f, 1f, Paint.TEAM) }

    fun banner() = prop("banner") { box(0f, 0f, 0f, 0.1f, 0.7f, 1f, Paint.TEAM) }

    fun rail() = prop("rail") {
        box(0f, 0f, 0f, 0.22f, 0.22f, 1f, Paint.TEAM)
        box(0f, 0.22f, 0f, 0.1f, 0.05f, 1f, Paint.hex(0xF6E7B0))
    }

    fun pillar() = prop("pillar") { box(0f, 0f, 0f, 0.5f, 0.55f, 0.5f, Paint.TEAM) }

    fun arrow() = prop("arrow") {
        box(0f, -0.02f, 0f, 0.04f, 0.04f, 0.7f, Paint.hex(0x6B4A2F))
        box(0f, -0.04f, 0.4f, 0.09f, 0.08f, 0.14f, Paint.hex(0xD8DCE4))
        box(0f, -0.06f, -0.3f, 0.02f, 0.12f, 0.16f, Paint.TEAM)
    }

    fun shell() = prop("shell") {
        cone(0f, -0.14f, 0f, 0.08f, 0.16f, 0.14f, 7, Paint.TEAM)
        cone(0f, 0f, 0f, 0.16f, 0.07f, 0.14f, 7, Paint.TEAM)
    }

    fun uploadAll() = meshes.values.forEach { it.upload() }
    fun drawAll(filter: (InstancedMesh) -> Boolean, draw: (InstancedMesh) -> Unit) =
        meshes.values.forEach { if (filter(it)) draw(it) }
    fun clearAll() = meshes.values.forEach { it.clear() }

    override fun dispose() {
        meshes.values.forEach { it.dispose() }
        meshes.clear()
    }
}
