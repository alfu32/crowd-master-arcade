package com.crowdmasterarcade.view.gfx

import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.utils.GdxRuntimeException

/** GLSL ES 1.00 sources, valid on desktop compatibility contexts and OpenGL ES 3. */
object Shaders {
    private const val PRECISION = """
#ifdef GL_ES
precision highp float;
#endif
"""

    /** Instance attributes: place and yaw; scale, stride phase, swing, flash; colour; pitch, roll, glow, length. */
    private const val MODEL_VERTEX = PRECISION + """
attribute vec3 a_position;
attribute vec3 a_normal;
attribute vec4 a_color;
attribute vec4 a_anim;
attribute vec4 i_place;
attribute vec4 i_motion;
attribute vec4 i_color;
attribute vec4 i_tilt;
uniform mat4 u_projView;
uniform float u_wind;
varying vec3 v_world;
varying vec3 v_normal;
varying vec3 v_color;
varying float v_glow;
varying float v_flash;
varying float v_depth;

vec3 rotX(vec3 p, float a) { float c = cos(a), s = sin(a); return vec3(p.x, c * p.y - s * p.z, s * p.y + c * p.z); }
vec3 rotY(vec3 p, float a) { float c = cos(a), s = sin(a); return vec3(c * p.x + s * p.z, p.y, c * p.z - s * p.x); }
vec3 rotZ(vec3 p, float a) { float c = cos(a), s = sin(a); return vec3(c * p.x - s * p.y, s * p.x + c * p.y, p.z); }

void main() {
    vec3 p = a_position;
    vec3 n = a_normal;
    float part = floor(a_anim.y * 255.0 + 0.5);
    float pivot = a_anim.z * 255.0 / 64.0;
    float swing = max(i_motion.z, 0.0);
    // A negative swing marks a plant: the wind bends it more the higher it goes.
    float bend = max(-i_motion.z, 0.0);
    if (part > 0.5 && part < 2.5) {
        float angle = sin(i_motion.y + (part > 1.5 ? 3.14159 : 0.0)) * swing;
        p = rotX(p - vec3(0.0, pivot, 0.0), angle) + vec3(0.0, pivot, 0.0);
        n = rotX(n, angle);
    }
    p *= i_motion.x;
    if (bend > 0.0) {
        float gust = sin(u_wind * 1.6 + i_motion.y) + 0.35 * sin(u_wind * 4.3 + i_motion.y * 2.0 + p.y * 3.0);
        p.xz += vec2(gust, gust * 0.4) * bend * p.y * p.y;
    }
    p.z *= i_tilt.w;
    p = rotY(rotZ(rotX(p, i_tilt.x), i_tilt.y), i_place.w);
    n = rotY(rotZ(rotX(n, i_tilt.x), i_tilt.y), i_place.w);
    p += i_place.xyz;
    p.y += abs(sin(i_motion.y)) * swing * 0.09;
    float team = a_anim.x;
    float shade = 0.55 + 0.45 * dot(a_color.rgb, vec3(0.333));
    v_color = mix(a_color.rgb, i_color.rgb * mix(shade, 1.0, i_color.a), max(team, 0.0));
    v_glow = max(part > 2.5 ? 1.0 : 0.0, i_tilt.z);
    v_flash = i_motion.w;
    v_world = p;
    v_normal = n;
    gl_Position = u_projView * vec4(p, 1.0);
    v_depth = gl_Position.z / gl_Position.w * 0.5 + 0.5;
}
"""

    private const val MODEL_FRAGMENT = PRECISION + """
uniform vec3 u_sunDir;
uniform vec3 u_sunColor;
uniform vec3 u_skyColor;
uniform vec3 u_groundColor;
uniform vec3 u_fogColor;
uniform vec3 u_eye;
uniform vec2 u_fog;
uniform mat4 u_shadowProj;
uniform sampler2D u_shadowMap;
uniform float u_shadowTexel;
uniform int u_surface;
uniform vec3 u_accent;
uniform float u_scroll;
uniform float u_roadHalf;
uniform float u_time;
varying vec3 v_world;
varying vec3 v_normal;
varying vec3 v_color;
varying float v_glow;
varying float v_flash;

float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}
float unpack(vec4 c) { return dot(c, vec4(1.0, 1.0 / 255.0, 1.0 / 65025.0, 1.0 / 16581375.0)); }

float shadow() {
    vec4 s = u_shadowProj * vec4(v_world + normalize(v_normal) * 0.06, 1.0);
    vec3 c = s.xyz / s.w * 0.5 + 0.5;
    if (c.x < 0.0 || c.x > 1.0 || c.y < 0.0 || c.y > 1.0 || c.z > 1.0) return 1.0;
    float lit = 0.0;
    for (int x = 0; x < 2; x++) {
        for (int y = 0; y < 2; y++) {
            vec2 offset = (vec2(float(x), float(y)) - 0.5) * u_shadowTexel * 1.5;
            lit += step(c.z - 0.0022, unpack(texture2D(u_shadowMap, c.xy + offset)));
        }
    }
    return lit * 0.25;
}

void main() {
    vec3 base = v_color;
    float glow = v_glow;
    vec2 ground = vec2(v_world.x, v_world.z + u_scroll);
    if (u_surface == 1) {
        float n = noise(ground * 0.18) * 0.65 + noise(ground * 0.9) * 0.35;
        base = mix(v_color, u_accent, smoothstep(0.35, 0.72, n)) * (0.9 + 0.2 * noise(ground * 4.0));
    } else if (u_surface == 2) {
        base = v_color * (0.88 + 0.22 * noise(ground * 1.7)) * (0.95 + 0.1 * noise(ground * 9.0));
    } else if (u_surface == 3) {
        vec2 cell = ground * vec2(1.6, 1.9);
        cell.x += 0.5 * mod(floor(cell.y), 2.0);
        vec2 f = abs(fract(cell) - 0.5);
        float joint = smoothstep(0.40, 0.48, max(f.x, f.y));
        base = v_color * (0.82 + 0.36 * hash(floor(cell))) * (1.0 - 0.35 * joint);
    } else if (u_surface == 4) {
        base = v_color * (0.9 + 0.2 * noise(ground * 6.0));
        float lane = step(abs(abs(v_world.x) - u_roadHalf * 0.5), 0.09) * step(fract(ground.y * 0.22), 0.55);
        float edge = step(abs(abs(v_world.x) - (u_roadHalf - 0.35)), 0.09);
        base = mix(base, vec3(0.92, 0.9, 0.82), max(lane, edge));
    } else if (u_surface == 5) {
        vec2 f = abs(fract(ground * 0.35) - 0.5);
        float seam = smoothstep(0.47, 0.495, max(f.x, f.y));
        base = v_color * (0.9 + 0.15 * hash(floor(ground * 0.35)));
        float pulse = step(abs(abs(v_world.x) - u_roadHalf * 0.5), 0.07) * (0.55 + 0.45 * sin(ground.y * 0.8 - u_time * 6.0));
        float strip = max(pulse, seam * 0.45);
        base = mix(base, u_accent, strip);
        glow = max(glow, strip);
    }
    vec3 n = normalize(v_normal);
    vec3 view = normalize(u_eye - v_world);
    float sun = max(dot(n, u_sunDir), 0.0) * shadow();
    vec3 ambient = mix(u_groundColor, u_skyColor, n.y * 0.5 + 0.5);
    float rim = pow(1.0 - max(dot(n, view), 0.0), 3.0) * (u_surface == 0 ? 0.35 : 0.0);
    vec3 color = base * (ambient + u_sunColor * sun) + u_skyColor * rim;
    color = mix(color, base * 1.35, glow);
    color = mix(color, vec3(1.0), v_flash);
    float fog = smoothstep(u_fog.x, u_fog.y, distance(u_eye, v_world));
    gl_FragColor = vec4(mix(color, u_fogColor, fog), 1.0);
}
"""

    private const val DEPTH_FRAGMENT = PRECISION + """
varying float v_depth;
void main() {
    vec4 c = fract(v_depth * vec4(1.0, 255.0, 65025.0, 16581375.0));
    gl_FragColor = c - c.yzww * vec4(1.0 / 255.0, 1.0 / 255.0, 1.0 / 255.0, 0.0);
}
"""

    private const val FX_VERTEX = PRECISION + """
attribute vec3 a_position;
attribute vec4 a_color;
attribute vec2 a_texCoord0;
attribute float a_kind;
uniform mat4 u_projView;
varying vec4 v_color;
varying vec2 v_uv;
varying float v_kind;
void main() {
    v_color = a_color;
    v_uv = a_texCoord0;
    v_kind = a_kind;
    gl_Position = u_projView * vec4(a_position, 1.0);
}
"""

    /** Kinds: 0 soft disc, 1 ring, 2 gate panel, 3 streak, 4 solid. */
    private const val FX_FRAGMENT = PRECISION + """
uniform float u_time;
varying vec4 v_color;
varying vec2 v_uv;
varying float v_kind;
void main() {
    float alpha = v_color.a;
    vec3 color = v_color.rgb;
    float r = length(v_uv);
    if (v_kind < 0.5) {
        alpha *= smoothstep(1.0, 0.15, r);
    } else if (v_kind < 1.5) {
        alpha *= smoothstep(1.0, 0.9, r) * smoothstep(0.62, 0.9, r);
    } else if (v_kind < 2.5) {
        vec2 a = abs(v_uv);
        float edge = smoothstep(0.82, 0.99, max(a.x, a.y));
        float sheen = smoothstep(0.12, 0.0, abs(fract((v_uv.x + v_uv.y) * 0.35 - u_time * 0.45) - 0.5));
        float lines = 0.5 + 0.5 * sin(v_uv.y * 38.0 - u_time * 5.0);
        alpha *= 0.30 + 0.62 * edge + 0.22 * sheen + 0.05 * lines + 0.12 * (v_uv.y * 0.5 + 0.5);
        color = mix(color, vec3(1.0), edge * 0.45 + sheen * 0.5);
    } else if (v_kind < 3.5) {
        alpha *= smoothstep(1.0, 0.0, abs(v_uv.x)) * smoothstep(-1.0, 0.6, v_uv.y);
    }
    gl_FragColor = vec4(color, alpha);
}
"""

    private const val SKY_VERTEX = PRECISION + """
attribute vec3 a_position;
varying vec2 v_pos;
void main() { v_pos = a_position.xy; gl_Position = vec4(a_position.xy, 0.0, 1.0); }
"""

    private const val SKY_FRAGMENT = PRECISION + """
uniform vec3 u_top;
uniform vec3 u_horizon;
uniform float u_horizonY;
uniform float u_stars;
varying vec2 v_pos;
float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
    float t = clamp((v_pos.y - u_horizonY) / max(1.0 - u_horizonY, 0.05), 0.0, 1.0);
    vec3 color = mix(u_horizon, u_top, pow(t, 0.7));
    vec2 cell = floor(v_pos * vec2(220.0, 130.0));
    color += vec3(step(0.996, hash(cell)) * u_stars * t);
    gl_FragColor = vec4(color, 1.0);
}
"""

    fun model() = compile(MODEL_VERTEX, MODEL_FRAGMENT)
    fun depth() = compile(MODEL_VERTEX, DEPTH_FRAGMENT)
    fun fx() = compile(FX_VERTEX, FX_FRAGMENT)
    fun sky() = compile(SKY_VERTEX, SKY_FRAGMENT)

    private fun compile(vertex: String, fragment: String): ShaderProgram {
        val program = ShaderProgram(vertex, fragment)
        if (!program.isCompiled) throw GdxRuntimeException("Shader failed: ${program.log}")
        return program
    }
}
