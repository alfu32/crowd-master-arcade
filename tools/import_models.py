#!/usr/bin/env python3
"""Bakes Ascension .octd models into the game's compact .cmm meshes.

usage: import_models.py <ascension>/app/art/models <out dir>

.cmm (big endian): b"CMM1", int32 vertex count, then per vertex
position 3f, normal 3f, rgb 3 bytes, pad 1 byte, anim 3 bytes (team, part, pivot*64), pad 1 byte.
Parts: 0 rigid, 1 left leg, 2 right leg, 3 glow.
"""
import json
import math
import struct
import sys
from pathlib import Path

AGES = {
    "ancient": ["spearman", "slinger", "scout"],
    "classical": ["hoplite", "archer", "cataphract", "catapult"],
    "medieval": ["pikeman", "crossbowman", "knight", "trebuchet"],
    "gunpowder": ["musketeer", "arquebusier", "hussar", "cuirassier", "bombard"],
    "enlightenment": ["fusilier", "ranger", "lancer", "cannon"],
    "industrial": ["rifleman", "machine_gunner", "field_gun", "light_tank"],
    "modern": ["infantry", "bazooka_team", "heavy_machine_gunner", "tank"],
    "information": ["assault_infantry", "missile_team", "gun_drone", "main_battle_tank"],
    "automation": ["combat_robot", "drone_fighter", "robot_tank"],
    "fusion": ["exo_trooper", "pulse_gunner", "railgun_team", "fusion_tank"],
    "expansion": ["beam_trooper", "grav_tank", "space_frigate"],
    "starfaring": ["marine", "grav_skimmer", "orbital_fighter"],
    "abundance": ["shock_marine", "space_cruiser"],
    "galactic": ["battleship"],
}
BUILDINGS = ["barracks", "city", "tower", "temple", "market", "farm", "fort", "bunker", "factory",
             "library", "citadel", "fusion_plant", "spaceport", "ground_battery", "bastion", "star_fort", "defence_turret", "fortress"]
# Support, aircraft, defences and period troops, borrowed across ages.
EXTRA = """medic@industrial priest@classical scholar@classical merchant@ancient caravan@classical
supply_wagon@medieval freight_wagon@enlightenment supply_truck@industrial lorry@modern cargo_drone@automation
space_freighter@starfaring citizen@any biplane@industrial fighter@modern bomber@modern jet_fighter@information
drone_bomber@automation interceptor@fusion anti_tank_rifleman@industrial armoured_car@industrial
flak_gun@modern missile_launcher@information laser_battery@fusion horseman@classical light_cavalry@medieval
dragoon@enlightenment light_infantry@enlightenment scout_car@modern howitzer@modern hover_frigate@fusion
carrier@starfaring rocket_artillery@information drone_cruiser@automation""".split()


def add(a, b):
    return [a[0] + b[0], a[1] + b[1], a[2] + b[2]]


def vec(o):
    return [o.get("x", 0.0), o.get("y", 0.0), o.get("z", 0.0)]


def apply(frame, p):
    u, v, w, o = frame
    return [o[i] + u[i] * p[0] + v[i] * p[1] + w[i] * p[2] for i in range(3)]


def turn(frame, d):
    u, v, w, _ = frame
    return [u[i] * d[0] + v[i] * d[1] + w[i] * d[2] for i in range(3)]


def then(outer, inner):
    u, v, w, o = inner
    return (turn(outer, u), turn(outer, v), turn(outer, w), apply(outer, o))


def props(instance):
    return {k: p["value"] for k, p in instance.get("ifcProperties", {}).get("Rise of Man", {}).items()}


def collect(doc, far):
    """Triangles of the near or far version as (points, rgb, team, shape, material)."""
    prototypes = {p["id"]: p for p in doc["prototypes"]}
    identity = ([1, 0, 0], [0, 1, 0], [0, 0, 1], [0, 0, 0])
    root = doc["rootInstance"]
    parts = {}
    out = []

    def frame_of(i):
        return (vec(i["instanceAxisU"]), vec(i["instanceAxisV"]), vec(i["instanceAxisW"]), vec(i["instanceOrigin"]))

    def walk(instance, frame):
        name = prototypes[instance["prototypeId"]]["name"]
        setting = props(instance)
        if setting.get("role") == "guide" or setting.get("material") == "mat.flash":
            return
        world = then(frame, frame_of(instance))
        base = name.replace(" (far)", "")
        if not far:
            parts[base] = setting
        setting = parts.get(base, setting)
        for face in prototypes[instance["prototypeId"]]["faces"]:
            c = face["color"]
            out.append(([apply(world, vec(face[k])) for k in "abc"], (c["r"], c["g"], c["b"]),
                        bool(setting.get("team")), setting.get("shape", ""), setting.get("material", "")))
        for child in instance.get("children", []):
            walk(child, world)

    near_children = [c for c in root.get("children", []) if props(c).get("role") != "far"]
    far_sets = [c for c in root.get("children", []) if props(c).get("role") == "far"]
    for child in near_children:
        walk(child, identity)
    if not far:
        return out
    out.clear()
    for far_set in far_sets:
        # The far set sits beside the model in the editor; its children are in model space.
        for child in far_set.get("children", []):
            walk(child, identity)
    return out


def normal(a, b, c):
    e = [b[i] - a[i] for i in range(3)]
    f = [c[i] - a[i] for i in range(3)]
    n = [e[1] * f[2] - e[2] * f[1], e[2] * f[0] - e[0] * f[2], e[0] * f[1] - e[1] * f[0]]
    length = math.sqrt(sum(x * x for x in n))
    return [x / length for x in n] if length > 1e-12 else None


def write(path, triangles):
    body = bytearray()
    count = 0
    # Hip heights of the walking figures, from the figure and quadruped parts.
    tops = {}
    for points, _, _, shape, _ in triangles:
        if shape in ("figure", "quadruped"):
            ys = [p[1] for p in points]
            low, high = tops.get(shape, (min(ys), max(ys)))
            tops[shape] = (min(low, *ys), max(high, *ys))
    for points, rgb, team, shape, material in triangles:
        n = normal(*points)
        if n is None:
            continue
        cx = sum(p[0] for p in points) / 3
        cz = sum(p[2] for p in points) / 3
        cy = sum(p[1] for p in points) / 3
        part, pivot = 0, 0.0
        if shape in ("figure", "quadruped"):
            low, high = tops[shape]
            hip = low + (high - low) * (0.42 if shape == "figure" else 0.5)
            if cy < hip:
                pivot = hip
                if shape == "figure":
                    part = 1 if cx < 0 else 2
                else:  # diagonal pairs of a trot
                    part = 1 if (cx < 0) == (cz < 0) else 2
        glow = material in ("mat.glow", "mat.plasma", "mat.laser", "mat.light_strip", "mat.grow_light")
        if glow:
            part = 3
        color = bytes(max(0, min(255, round(v * 255))) for v in rgb)
        for p in points:
            body += struct.pack(">6f", *p, *n) + color + b"\0"
            body += bytes((255 if team else 0, part, max(0, min(255, round(pivot * 64))), 0))
            count += 1
    path.write_bytes(b"CMM1" + struct.pack(">i", count) + body)
    return count


def main():
    source, out = Path(sys.argv[1]), Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    keys = [(f"unit.{u}@{age}", True) for age, units in AGES.items() for u in units]
    keys += [(f"unit.{u}", True) for u in EXTRA if (f"unit.{u}", True) not in keys]
    for age in AGES:
        keys += [(f"bld.{b}@{age}", False) for b in BUILDINGS if (source / f"bld.{b}@{age}.octd").exists()]
    total = 0
    for key, far_too in keys:
        file = source / f"{key}.octd"
        if not file.exists():
            sys.exit(f"missing model {file}")
        doc = json.loads(file.read_text())
        near = write(out / f"{key}.cmm", collect(doc, far=False))
        far = 0
        if far_too:
            triangles = collect(doc, far=True)
            if triangles:
                far = write(out / f"{key}.far.cmm", triangles)
        if near == 0:
            sys.exit(f"empty model {key}")
        total += near + far
    print(f"{len(keys)} models, {total // 3} triangles")


if __name__ == "__main__":
    main()
