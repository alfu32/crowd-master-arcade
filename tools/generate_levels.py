#!/usr/bin/env python3
"""Writes the battle and season campaigns, and keeps the original levels as the Gauntlet.

Run once from the repository root after changing the tables below. The autopilot test
(CampaignBalanceTest) proves every written level can be won.
"""
import hashlib
import random
import re
import subprocess
from pathlib import Path

LEVELS = Path("core/src/main/resources/levels")
AGES = ["ancient", "classical", "medieval", "gunpowder", "enlightenment", "industrial", "modern",
        "information", "automation", "fusion", "expansion", "starfaring", "abundance", "galactic"]

# age -> [(campaign, season, enemy host, commander)]
BATTLES = {
    "ancient": [("Battle of Megiddo", "spring", "Canaanite", "The Lord of Kadesh"),
                ("Battle of Kadesh", "summer", "Hittite", "The Great King")],
    "classical": [("Battle of Marathon", "summer", "Persian", "The Satrap"),
                  ("Battle of Gaugamela", "autumn", "Immortal", "The King of Kings")],
    "medieval": [("Battle of Hastings", "autumn", "Shieldwall", "The Last Earl"),
                 ("Battle of Agincourt", "autumn", "Armoured", "The Constable")],
    "gunpowder": [("Siege of Constantinople", "spring", "Rampart", "The Warden of the Walls"),
                  ("Battle of Sekigahara", "autumn", "Western", "The Daimyo")],
    "enlightenment": [("Battle of Austerlitz", "winter", "Coalition", "The Field Marshal"),
                      ("Battle of Waterloo", "summer", "Imperial", "The Old Guard")],
    "industrial": [("Battle of Gettysburg", "summer", "Charging", "The General"),
                   ("Battle of Verdun", "winter", "Trench", "The Iron Crown")],
    "modern": [("Battle of Stalingrad", "winter", "Frozen Front", "The Steel Column"),
               ("Normandy Landings", "summer", "Bunker", "The Atlantic Battery")],
    "information": [("Battle of 73 Easting", "winter", "Desert Armour", "The Armoured Spearhead"),
                    ("The Silent Grid", "spring", "Network", "The Jammer")],
    "automation": [("The Foundry Uprising", "summer", "Foundry", "The Overseer"),
                   ("The Drone Harvest", "autumn", "Swarm", "The Hive Mind")],
    "fusion": [("Siege of Helios Station", "summer", "Helios", "The Sun Warden"),
               ("The Long Night of Luna", "winter", "Lunar", "The Night Marshal")],
    "expansion": [("The Ceres Blockade", "autumn", "Belt", "The Blockade Master"),
                  ("Europa Ice Shelf", "winter", "Ice Shelf", "The Glacier King")],
    "starfaring": [("Assault on Olympus Mons", "summer", "Red Legion", "The Summit Lord"),
                   ("The Titan Shore", "spring", "Methane", "The Tide Admiral")],
    "abundance": [("War of the Garden Worlds", "spring", "Verdant", "The Gardener"),
                  ("The Golden Ring", "autumn", "Gilded", "The Ringmaster")],
    "galactic": [("The Andromeda Gate", "winter", "Andromedan", "The Gatekeeper"),
                 ("The Last Horizon", "summer", "Horizon", "The Final Sovereign")],
}
STAGES = ["Vanguard", "Clash", "Last Stand"]

# season -> [(battle, age, enemy host, commander)], in order of age
SEASONS = {
    "spring": [("Battle of the Granicus", "classical", "River Guard", "The River Satrap"),
               ("Battle of Legnano", "medieval", "Imperial Lance", "The Red Emperor"),
               ("Battle of Culloden", "enlightenment", "Moor", "The Highland Chief"),
               ("Battle of Shiloh", "industrial", "Orchard", "The Dawn General")],
    "summer": [("Battle of Cannae", "classical", "Legion", "The Consul"),
               ("Horns of Hattin", "medieval", "Dune", "The Sultan's Shield"),
               ("Battle of Blenheim", "enlightenment", "Riverline", "The Marshal of the Danube"),
               ("Battle of Kursk", "modern", "Wheatfield", "The Iron Wedge")],
    "autumn": [("Battle of Zama", "classical", "Elephant Line", "The Shofet"),
               ("Battle of Breitenfeld", "gunpowder", "Tercio", "The Old Count"),
               ("Battle of Saratoga", "enlightenment", "Redwood", "The Gentleman General"),
               ("Battle of El Alamein", "modern", "Minefield", "The Desert Fox Hunter")],
    "winter": [("Battle of the Trebia", "classical", "Frostwater", "The Cold Consul"),
               ("Battle of Towton", "medieval", "Snowfield", "The Winter Duke"),
               ("Battle of Eylau", "enlightenment", "Blizzard", "The White Marshal"),
               ("The Ardennes Offensive", "modern", "Forest Front", "The Fog Column")],
}

ENEMY_COLORS = ["#C0392BFF", "#D35400FF", "#8E44ADFF", "#B03A5BFF", "#A93226FF", "#7D3C98FF"]


def gate(op, param, val, x, z, extra=""):
    return f"  - op: {op}, param: {param}, val: {val}, x: {x}, z: {z}{extra}\n"


def level(name, campaign, age, season, host, commander, stage, difficulty, unlocked, seed):
    """One battle. difficulty runs 0..1 over the campaign; stage 0..2 within a battle."""
    rng = random.Random(seed)
    soldiers = 14 + int(difficulty * 14) + stage * 3
    rate = round(3 + difficulty * 3, 1)
    brigades = 3 + stage + int(difficulty * 2)
    strength = 12 + int(difficulty * 11)
    length = 70 + brigades * 40
    gates, enemies = "", ""
    unit_classes = ["marksman", "gunner", "siege", "champion"]
    perks = ["explosive", "pierce", "multishot", "shield"]
    z = 16
    offers = []
    for i in range(brigades):
        # A pair of gates: the player picks a side. One of the pair is always worth taking.
        side = rng.choice([-1, 1])
        x = 4 * side
        if i == 0:
            offers.append((gate("plus", "manpower", 12 + stage * 4, x, z), gate("plus", "firepower", 1, -x, z)))
        elif i == 1:
            unit = unit_classes[(seed + stage) % 4]
            offers.append((gate("plus", "unit", 2 + stage, x, z, f", unit: {unit}"),
                           gate("minus", "manpower", 8, -x, z)))
        elif i == 2:
            perk = perks[(seed + stage) % 4]
            offers.append((gate("plus", "weapon", 1, x, z, f", weapon: {perk}"),
                           gate("div", "firepower", 2, -x, z)))
        else:
            good = rng.choice([
                gate("times", "manpower", 2, x, z),
                gate("plus", "bulletpower", 6, x, z),
                gate("plus", "unit", 2, x, z, f", unit: {rng.choice(unit_classes)}"),
                gate("plus", "weapon", 1, x, z, f", weapon: {rng.choice(perks)}"),
            ])
            other = rng.choice([
                gate("plus", "soldierlife", 8, -x, z),
                gate("plus", "bulletrange", 15, -x, z),
                gate("minus", "manpower", 12, -x, z),
            ])
            if i == 3:
                good = gate("times", "manpower", 2, x, z)
            offers.append((good, other))
        z += 40
    for i, (a, b) in enumerate(offers):
        gates += a + b
        count = int(28 + i * 20 + difficulty * 45 + stage * 10)
        label = f"{host.lower()} {['scouts', 'line', 'phalanx', 'guard', 'host', 'reserve', 'veterans'][i % 7]}"
        enemies += (f"  - name: {label}, effective: {count}, strength: {strength}, "
                    f"x: {rng.choice([-4, -2, 0, 2, 4])}, z: {36 + i * 40}, color: {ENEMY_COLORS[i % 6]}\n")
    end = 36 + brigades * 40
    boss_power = int((2200 + difficulty * 21000) * (1 + stage * 0.5))
    bosses = f"  - name: {commander}, power: {boss_power}, x: 0, z: {end + 20}\n"
    if stage == 2:
        bosses = (f"  - name: {host} Champion, power: {int(boss_power * 0.35)}, x: -3, z: {end + 10}\n"
                  f"  - name: {commander}, power: {boss_power}, x: 2, z: {end + 44}\n")
    return (f"name: {name}\nage: {age}\nseason: {season}\ncampaign: {campaign}\n"
            + ("unlocked: true\n" if unlocked else "")
            + f"road_length: {end + 90}\nroad_width: 16\nstarting_soldiers: {soldiers}\n"
              f"fire_rate: {rate}\nmax_fire_rate: 40\nprojectile_pool: 3000\n"
              f"projectile_length: {45 + int(difficulty * 20)}\n"
              "player_color: #1F8FEBFF\nenemy_color: #C0392BFF\nboss_color: #7D3C98FF\n"
              f"\ncards:\n{gates}\nenemy_brigades:\n{enemies}\nbosses:\n{bosses}")


def slug(text):
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


def gauntlet():
    """The original levels, spread over the ages, with a unit gate and a weapon gate added."""
    old = sorted(LEVELS.glob("0*.level"))
    if not old:
        return sorted(p.name for p in LEVELS.glob("9*.level"))
    retired = "".join(f"{hashlib.sha256(p.read_bytes()).hexdigest()} {p.name}\n" for p in old)
    (LEVELS / "retired.sha256").write_text(retired)
    names = []
    for index, path in enumerate(old):
        text = path.read_text()
        age = AGES[index * len(AGES) // len(old)]
        head = f"age: {age}\ncampaign: The Gauntlet\n" + ("unlocked: true\n" if index == 0 else "")
        text = re.sub(r"(?m)^(name:.*\n)", lambda m: m.group(1) + head, text, count=1)
        used = [int(z) for z in re.findall(r"(?m)^\s*- op:.*z: (\d+)", text)]
        extra = ""
        for start, param, tail, value in ((30, "unit", f"unit: {['marksman', 'gunner', 'siege', 'champion'][index % 4]}", 2),
                                          (110, "weapon", f"weapon: {['explosive', 'pierce', 'multishot', 'shield'][index % 4]}", 1)):
            z = start
            while any(abs(z - u) < 6 for u in used):
                z += 1
            used.append(z)
            extra += f"  - op: plus, param: {param}, val: {value}, x: {-6 if index % 2 else 6}, z: {z}, {tail}\n"
        text = re.sub(r"(?m)^cards:\n", lambda m: m.group(0) + extra, text, count=1)
        name = f"9{path.name[1:]}"
        (LEVELS / name).write_text(text)
        path.unlink()
        names.append(name)
    return names


def main():
    classic = gauntlet()
    for path in list(LEVELS.glob("[12]*.level")):
        path.unlink()
    names = []
    number = 101
    for age_index, age in enumerate(AGES):
        for battle_index, (battle, season, host, commander) in enumerate(BATTLES[age]):
            for stage, title in enumerate(STAGES):
                difficulty = (age_index * 6 + battle_index * 3 + stage) / 83
                name = f"{number}-{slug(battle)}-{stage + 1}.level"
                (LEVELS / name).write_text(level(f"{battle}: {title}", battle, age, season, host, commander,
                                                 stage, difficulty, False, number))
                names.append(name)
                number += 1
    number = 201
    for season, battles in SEASONS.items():
        for index, (battle, age, host, commander) in enumerate(battles):
            difficulty = 0.1 + index * 0.2
            name = f"{number}-{season}-{slug(battle)}.level"
            (LEVELS / name).write_text(level(battle, f"{season.title()} Campaign", age, season, host, commander,
                                             index % 3, difficulty, index == 0, number))
            names.append(name)
            number += 1
    (LEVELS / "index.txt").write_text("\n".join(names + classic) + "\n")
    print(f"{len(names)} campaign levels, {len(classic)} gauntlet levels")


if __name__ == "__main__":
    main()
