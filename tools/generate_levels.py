#!/usr/bin/env python3
"""Writes the battle and season campaigns.

    python3 tools/generate_levels.py
    ./gradlew :core:balanceLevels      # tunes every written level by playing it

A level is a chain of beats: a wall of gates, then the waves, lieutenants and strongpoints beyond
it. The numbers written here are only shapes; the balancer scales them until a competent player
can win and a careless one cannot.
"""
import random
import re
from pathlib import Path

LEVELS = Path("core/src/main/resources/levels")
AGES = ["ancient", "classical", "medieval", "gunpowder", "enlightenment", "industrial", "modern",
        "information", "automation", "fusion", "expansion", "starfaring", "abundance", "galactic"]

# Who fights in each age: foot soldiers, fast troops that charge, lieutenants, commanders, the
# last commander, the special units a gate may offer, and the enemy's flying defences.
ARMIES = {
    "ancient": dict(foot=["spearman", "slinger"], fast=["scout"], mini=["scout"], big=["spearman"],
                    ultra="scout", offer=["marksman", "gunner", "champion"]),
    "classical": dict(foot=["hoplite", "archer"], fast=["horseman", "cataphract"], mini=["cataphract"],
                      big=["cataphract", "catapult"], ultra="catapult", offer=["marksman", "gunner", "siege", "champion"]),
    "medieval": dict(foot=["pikeman", "crossbowman"], fast=["light_cavalry@medieval", "knight"], mini=["knight"],
                     big=["knight", "trebuchet"], ultra="trebuchet", offer=["marksman", "siege", "champion"]),
    "gunpowder": dict(foot=["arquebusier"], fast=["hussar"], mini=["cuirassier"], big=["bombard", "cuirassier"],
                      ultra="bombard", offer=["marksman", "gunner", "siege", "champion"]),
    "enlightenment": dict(foot=["fusilier", "light_infantry@enlightenment"], fast=["dragoon@enlightenment", "lancer"],
                          mini=["lancer"], big=["cannon", "lancer"], ultra="cannon",
                          offer=["marksman", "gunner", "siege", "champion"]),
    "industrial": dict(foot=["rifleman", "machine_gunner"], fast=["cuirassier@gunpowder"], mini=["field_gun"],
                       big=["field_gun", "cuirassier@gunpowder"], ultra="field_gun",
                       offer=["marksman", "gunner", "siege", "champion"]),
    "modern": dict(foot=["infantry", "bazooka_team"], fast=["scout_car@modern"], mini=["scout_car@modern", "tank"],
                   big=["tank", "howitzer@modern"], ultra="tank", offer=["gunner", "siege", "champion", "air"]),
    "information": dict(foot=["assault_infantry", "missile_team"], fast=["gun_drone"], mini=["main_battle_tank"],
                        big=["main_battle_tank", "rocket_artillery"], ultra="main_battle_tank",
                        offer=["gunner", "siege", "champion", "air"]),
    "automation": dict(foot=["combat_robot"], fast=["drone_fighter"], mini=["robot_tank"],
                       big=["robot_tank", "drone_cruiser"], ultra="robot_tank", offer=["gunner", "siege", "air"]),
    "fusion": dict(foot=["exo_trooper", "railgun_team"], fast=["pulse_gunner"], mini=["fusion_tank"],
                   big=["fusion_tank", "hover_frigate@fusion"], ultra="hover_frigate@fusion",
                   offer=["marksman", "gunner", "siege", "air"]),
    "expansion": dict(foot=["beam_trooper"], fast=["beam_trooper"], mini=["grav_tank"],
                      big=["grav_tank", "space_frigate"], ultra="space_frigate", offer=["gunner", "siege", "air"]),
    "starfaring": dict(foot=["marine"], fast=["grav_skimmer"], mini=["grav_skimmer"],
                       big=["grav_skimmer", "orbital_fighter"], ultra="carrier@starfaring", offer=["gunner", "siege", "air"]),
    "abundance": dict(foot=["shock_marine"], fast=["shock_marine"], mini=["space_cruiser"], big=["space_cruiser"],
                      ultra="space_cruiser", offer=["siege", "air"]),
    "galactic": dict(foot=["shock_marine"], fast=["shock_marine"], mini=["battleship"], big=["battleship"],
                     ultra="battleship", offer=["siege", "air"]),
}

# What a particular battle actually fielded. `names` renames a unit gate, `models` changes what the
# unit looks like, `offer` limits the gates, `sky` False grounds every aircraft.
ROSTERS = {
    "Battle of Megiddo": dict(offer=["marksman", "gunner", "champion"],
                              names=dict(marksman="Slinger", gunner="Archer", champion="Charioteer")),
    "Battle of Kadesh": dict(offer=["marksman", "gunner", "champion"],
                             names=dict(marksman="Slinger", gunner="Archer", champion="Charioteer")),
    "Battle of Marathon": dict(offer=["marksman", "gunner"], names=dict(marksman="Archer", gunner="Javelin thrower"),
                               mini=["cataphract"], big=["cataphract"], ultra="cataphract"),
    "Battle of Gaugamela": dict(offer=["marksman", "gunner", "champion"], names=dict(champion="Companion cavalry", gunner="Javelin thrower"),
                                big=["cataphract"], ultra="cataphract"),
    "Battle of the Granicus": dict(offer=["marksman", "champion"], names=dict(champion="Companion cavalry"),
                                   big=["cataphract"], ultra="cataphract"),
    "Battle of the Trebia": dict(offer=["marksman", "gunner", "champion"], names=dict(champion="Cavalry", gunner="Javelin thrower"),
                                 big=["cataphract"], ultra="cataphract"),
    "Battle of Cannae": dict(offer=["marksman", "gunner", "champion"], names=dict(champion="Cavalry", gunner="Javelin thrower"),
                             big=["cataphract"], ultra="cataphract"),
    "Battle of Zama": dict(offer=["marksman", "gunner", "champion"], names=dict(champion="Cavalry", gunner="Javelin thrower"),
                           big=["cataphract"], ultra="cataphract"),
    "Battle of Hastings": dict(offer=["marksman", "champion"], names=dict(marksman="Archer"),
                               big=["knight"], ultra="knight"),
    "Battle of Agincourt": dict(offer=["marksman", "champion"], names=dict(marksman="Longbowman"),
                                big=["knight"], ultra="knight"),
    "Battle of Legnano": dict(offer=["marksman", "champion"], big=["knight"], ultra="knight"),
    "Horns of Hattin": dict(offer=["marksman", "champion"], big=["knight"], ultra="knight"),
    "Battle of Towton": dict(offer=["marksman", "champion"], names=dict(marksman="Longbowman"), big=["knight"], ultra="knight"),
    "Siege of Constantinople": dict(offer=["marksman", "siege"], names=dict(siege="Great bombard"), fast=["arquebusier"]),
    "Battle of Sekigahara": dict(offer=["marksman", "champion", "siege"], names=dict(marksman="Ashigaru gunner", champion="Mounted samurai")),
    "Battle of Gettysburg": dict(offer=["marksman", "gunner", "siege", "champion"], sky=False,
                                 names=dict(marksman="Sharpshooter", gunner="Gatling crew", champion="Cavalry")),
    "Battle of Shiloh": dict(offer=["marksman", "siege", "champion"], sky=False,
                             names=dict(marksman="Sharpshooter", champion="Cavalry")),
    "Battle of Verdun": dict(offer=["marksman", "gunner", "siege", "champion", "air"],
                             names=dict(marksman="Sharpshooter", champion="Armoured car"),
                             models=dict(champion="armoured_car@industrial"),
                             fast=["cuirassier@gunpowder", "armoured_car"], big=["armoured_car", "field_gun"]),
}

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
FLYING_AGES = AGES[AGES.index("industrial"):]
SCENERY = ["forest", "village", "plains", "rocks"]
TIMES = ["dawn", "noon", "noon", "dusk", "night"]
PERKS = ["explosive", "pierce", "multishot", "shield"]
BEAT = 34

# What a level is mostly about. Each stage of a battle gets a different one.
THEMES = ["horde", "cavalry", "strongholds", "lieutenants", "crossroads"]


def card(op, param, val, extra=""):
    return dict(op=op, param=param, val=val, extra=extra)


def gate_wall(cards, z):
    """Gates abreast. A centred column passes between a pair of choices, but not between two banes."""
    bad = all(c["op"] in ("minus", "div") for c in cards)
    spots = [-6, 0, 6] if len(cards) == 3 else ([-3.5, 3.5] if bad else [-6, 6])
    return "".join(
        f"  - op: {c['op']}, param: {c['param']}, val: {c['val']}, x: {x}, z: {z}{c['extra']}\n"
        for c, x in zip(cards, spots))


class Level:
    def __init__(self, seed, age, roster, difficulty, stage):
        self.rng = random.Random(seed * 7919)
        self.age = age
        self.army = {**ARMIES[age], **roster}
        self.d = difficulty
        self.stage = stage
        self.theme = THEMES[(seed + stage * 2) % len(THEMES)]
        self.sky = age in FLYING_AGES and self.army.get("sky", True)

    def unit_gate(self, count):
        unit = self.rng.choice(self.army["offer"])
        if unit == "air" and not self.sky:
            unit = "marksman"
        return card("plus", "unit", count, f", unit: {unit}")

    def boon(self, beat):
        """A gate worth having."""
        r = self.rng
        return r.choice([
            card("plus", "manpower", r.choice([10, 14, 18, 25])),
            card("plus", "manpower", r.choice([20, 30, 40])),
            card("times", "manpower", 2),
            card("plus", "firepower", 1),
            card("plus", "bulletpower", r.choice([3, 4, 6])),
            card("plus", "soldierlife", r.choice([4, 6])),
            self.unit_gate(r.choice([2, 3])),
            card("plus", "weapon", 1, f", weapon: {r.choice(PERKS)}"),
        ] + ([card("plus", "medic", 1), card("plus", "priest", 1), card("plus", "supply", 1)] if beat > 1 else []))

    def bane(self):
        r = self.rng
        return r.choice([
            card("minus", "manpower", r.choice([8, 14, 20])),
            card("div", "manpower", 2),
            card("div", "firepower", 2),
            card("minus", "bulletpower", 3),
            card("minus", "soldierlife", 3),
        ])

    def wall(self, beat, strike_due):
        r = self.rng
        if beat == 0:
            cards = [card("plus", "manpower", 14), card("plus", "firepower", 1)]
        elif strike_due:
            # Support in hand, or strength now?
            cards = [card("plus", "strike", 2 if self.d > 0.4 else 1), r.choice(
                [card("times", "manpower", 2), card("plus", "manpower", 30), self.unit_gate(3)])]
        else:
            roll = r.random()
            forced = 0.05 + 0.22 * self.d + (0.12 if self.theme == "crossroads" else 0)
            if beat > 2 and roll < forced:
                cards = [self.bane(), self.bane()]
            elif roll < 0.55:
                cards = [self.boon(beat), self.bane()]
            else:
                cards = [self.boon(beat), self.boon(beat)]
            if self.theme == "crossroads" and r.random() < 0.6 or r.random() < 0.15:
                cards.append(self.bane() if r.random() < 0.5 else self.boon(beat))
        r.shuffle(cards)
        return cards

    def brigade(self, label, unit, count, x, z, extra=""):
        color = self.rng.choice(ENEMY_COLORS)
        strength = 10 + round(self.d * 16)
        return (f"  - name: {label}, effective: {max(4, count)}, strength: {strength}, x: {x}, z: {z}, "
                f"unit: {unit}, color: {color}{extra}\n")

    def waves(self, host, beat, progress, z):
        r = self.rng
        base = 16 + progress * 40 + self.d * 30
        foot = r.choice(self.army["foot"])
        kinds = ["line", "columns", "wedge", "loose", "charge", "double"]
        weights = {"horde": [3, 1, 1, 3, 1, 3], "cavalry": [1, 1, 3, 1, 5, 1]}.get(self.theme, [3, 2, 2, 2, 2, 2])
        kind = "line" if beat == 0 else r.choices(kinds, weights)[0]
        x = r.choice([-4, -2, 0, 2, 4])
        name = host.lower()
        if kind == "columns":
            return (self.brigade(f"{name} left column", foot, int(base * 0.6), -5, z, ", shape: column")
                    + self.brigade(f"{name} right column", foot, int(base * 0.6), 5, z + 2, ", shape: column"))
        if kind == "wedge":
            return self.brigade(f"{name} wedge", foot, int(base), x, z, ", shape: wedge")
        if kind == "loose":
            return self.brigade(f"{name} skirmishers", foot, int(base * 0.8), 0, z, ", shape: loose")
        if kind == "charge":
            fast = r.choice(self.army["fast"])
            return self.brigade(f"{name} chargers", fast, int(base * 0.55), x, z + 6,
                                f", shape: wedge, charge: {r.choice([2, 2.5, 3])}")
        if kind == "double":
            return (self.brigade(f"{name} van", foot, int(base * 0.65), x, z)
                    + self.brigade(f"{name} rear", r.choice(self.army["foot"]), int(base * 0.65), -x, z + 11))
        return self.brigade(f"{name} line", foot, int(base), x, z)


def level(name, campaign, age, season, host, commander, stage, difficulty, unlocked, seed):
    """One battle. difficulty runs 0..1 over the campaign; stage 0..2 within a battle."""
    build = Level(seed, age, ROSTERS.get(campaign if campaign in ROSTERS else name, {}), difficulty, stage)
    rng, army = build.rng, build.army
    beats = 8 + round(difficulty * 11) + stage
    cards, enemies, bosses, posts = "", "", "", ""
    boss_base = 700 + difficulty * 9000

    def boss(title, unit, power, rank, x, z):
        return f"  - name: {title}, power: {int(power)}, x: {x}, z: {z}, rank: {rank}, unit: {unit}\n"

    def post(kind, side, z):
        health = {"tower": 1, "redoubt": 2, "air_defence": 1}[kind]
        shot = {"tower": 11, "redoubt": 16, "air_defence": 14}[kind] + round(difficulty * 9)
        return f"  - kind: {kind}, x: {side * 10}, z: {z}, health: {health}, power: {shot}\n"

    # Strongpoints: none at the very start of the campaign, then towers, then redoubts and defences.
    plan = {}
    if difficulty > 0.015 or stage > 0:
        heavy = 1.8 if build.theme == "strongholds" else 1.0
        for _ in range(int((1 + difficulty * 4) * heavy)):
            beat = rng.randrange(2, beats - 1)
            plan.setdefault(beat, []).append("tower")
        if stage + difficulty * 3 >= 1.5:
            for i in range(1 + (difficulty > 0.6) + (build.theme == "strongholds")):
                plan.setdefault(beats - 2 - i * 4, []).append("redoubt")
        if build.sky:
            for _ in range(1 + (difficulty > 0.6)):
                plan.setdefault(rng.randrange(3, beats - 1), []).append("air_defence")

    needed = 0
    given = 0
    for beat in range(beats):
        z = 18 + beat * BEAT
        progress = beat / beats
        # A charge of support is offered ahead of the strongpoints that will want it.
        ahead = sum(2 if k == "redoubt" else 1 for b in (beat, beat + 1, beat + 2) for k in plan.get(b, []))
        strike_due = beat > 0 and ahead + needed > given and rng.random() < 0.8
        wall = build.wall(beat, strike_due)
        if strike_due:
            given += 2 if difficulty > 0.4 else 1
        cards += gate_wall(wall, z)
        enemies += build.waves(host, beat, progress, z + 13)
        if beat > 2 and rng.random() < 0.25 + difficulty * 0.35:
            enemies += build.waves(host, beat, progress * 0.6, z + 24)
        for i, kind in enumerate(plan.get(beat, [])):
            side = -1 if (beat + i) % 2 else 1
            posts += post(kind, side, z + 20 + i * 7)
            needed += 2 if kind == "redoubt" else 1
        every = 2 if build.theme == "lieutenants" else 4
        if beat >= 3 and beat % every == 3 % every and beat < beats - 1:
            unit = rng.choice(army["mini"])
            bosses += boss(f"{host} Lieutenant", unit, boss_base * (0.35 + progress * 0.5), "mini",
                           rng.choice([-4, 0, 4]), z + 26)
        if beat == beats // 2 and (stage > 0 or difficulty > 0.2):
            unit = rng.choice(army["big"])
            bosses += boss(f"{host} Champion", unit, boss_base * 1.3, "big", rng.choice([-3, 3]), z + 30)

    end = 18 + beats * BEAT
    # The last stretch: the household guard, then the commander.
    enemies += build.brigade(f"{host.lower()} household guard", rng.choice(army["foot"]), int(50 + difficulty * 90),
                             0, end + 6)
    bosses += boss(commander, army["ultra"], boss_base * (2.2 + stage * 0.5), "ultra", 0, end + 24)

    soldiers = 16 + int(difficulty * 14) + stage * 2
    extra = "".join(f"{unit}_name: {title}\n" for unit, title in army.get("names", {}).items())
    extra += "".join(f"{unit}_model_key: {key}\n" for unit, key in army.get("models", {}).items())
    if age in FLYING_AGES and not build.sky:
        extra += "aircraft: none\n"
    return (f"name: {name}\nage: {age}\nseason: {season}\ncampaign: {campaign}\n"
            + ("unlocked: true\n" if unlocked else "")
            + f"scenery: {SCENERY[(seed + stage) % 4]}\ntime: {TIMES[(seed * 3 + stage) % 5]}\n{extra}"
            + f"road_length: {end + 90}\nroad_width: 16\nstarting_soldiers: {soldiers}\n"
              f"fire_rate: {round(3 + difficulty * 2, 1)}\nmax_fire_rate: 14\nprojectile_pool: 3000\n"
              f"projectile_length: {34 + int(difficulty * 10)}\n"
              "player_color: #1F8FEBFF\nenemy_color: #C0392BFF\nboss_color: #7D3C98FF\n"
              f"\ncards:\n{cards}\nenemy_brigades:\n{enemies}\nbosses:\n{bosses}"
            + (f"\nemplacements:\n{posts}" if posts else ""))


def reinforce(path, index, total):
    """The Gauntlet keeps its hand-made layouts and gains strongpoints, support and lieutenants."""
    text = path.read_text()
    if "emplacements:" in text:
        return
    rng = random.Random(9000 + index)
    d = index / max(1, total - 1)
    age = re.search(r"(?m)^age: (\w+)", text).group(1)
    army = ARMIES[age]
    lines = text.rstrip("\n").split("\n")
    bosses = lines.index("bosses:")
    rows = [i for i in range(bosses + 1, len(lines)) if lines[i].lstrip().startswith("- ")]
    lines[max(rows, key=lambda i: int(re.search(r"z: (\d+)", lines[i]).group(1)))] += ", rank: ultra"
    end = min(int(re.search(r"z: (\d+)", lines[i]).group(1)) for i in rows)
    used = [int(z) for z in re.findall(r"(?m)^\s*- op:.*z: (\d+)", text)]

    def free(z):
        while any(abs(z - u) < 6 for u in used):
            z += 1
        used.append(z)
        return z

    posts, cards = [], []
    count = 1 + int(d * 5)
    for i in range(count):
        z = int(40 + (end - 60) * (i + 0.5) / count)
        kind = "redoubt" if i == count - 1 and d > 0.3 else "tower"
        if age in FLYING_AGES and i == count // 2 and d > 0.4:
            kind = "air_defence"
        power = {"tower": 11, "redoubt": 16, "air_defence": 14}[kind] + round(d * 9)
        posts.append(f"  - kind: {kind}, x: {10 if i % 2 else -10}, z: {z}, health: {2 if kind == 'redoubt' else 1}, power: {power}")
        cards.append(f"  - op: plus, param: strike, val: {2 if kind == 'redoubt' else 1}, x: {rng.choice([-5, 5])}, z: {free(max(14, z - 30))}")
    for i, param in enumerate(["medic", "priest", "supply"][: 1 + int(d * 3)]):
        cards.append(f"  - op: plus, param: {param}, val: 1, x: {rng.choice([-5, 0, 5])}, z: {free(70 + i * 90)}")
    for i in range(1 + int(d * 2)):
        lines.append(f"  - name: Lieutenant, power: {int(800 + d * 9000)}, x: {rng.choice([-4, 0, 4])}, "
                     f"z: {int(end * (i + 1) / (2 + int(d * 2)))}, rank: mini, unit: {rng.choice(army['mini'])}")
    at = lines.index("cards:") + 1
    lines[at:at] = cards
    path.write_text("\n".join(lines) + "\n\nemplacements:\n" + "\n".join(posts) + "\n")


def fortify(path, number):
    """Bars the road with buildings: a few along the way, and a citadel to end a battle."""
    text = path.read_text()
    if "structure:" in text:
        return
    rng = random.Random(4000 + number)
    if number >= 900:
        d, last = (number - 901) / 47, (number - 901) % 4 == 3
    elif number >= 200:
        d, last = (number - 201) % 4 * 0.22 + 0.1, (number - 201) % 4 == 3
    else:
        d, last = (number - 101) / 83, (number - 101) % 3 == 2
    lines = text.rstrip("\n").split("\n")
    first = lines.index("bosses:") + 1
    stop = next((i for i in range(first, len(lines)) if not lines[i].lstrip().startswith("- ")), len(lines))
    rows = range(first, stop)
    at = lambda line: float(re.search(r"z: ([\d.]+)", line).group(1))
    ultra = max((i for i in rows if "rank: ultra" in lines[i]), key=lambda i: at(lines[i]))
    taken = [at(lines[i]) for i in rows]
    gates = [float(z) for z in re.findall(r"(?m)^\s*- op:.*z: ([\d.]+)", text)]
    end = at(lines[ultra])
    kinds = ["tower"] if d < 0.2 else ["tower", "turret", "bunker"] if d < 0.5 else ["turret", "bunker", "fort"]
    count = 1 + int(d * 2.5)
    added = []
    for i in range(count):
        z = int(60 + (end - 110) * (i + rng.random() * 0.6 + 0.2) / count)
        for _ in range(60):
            if all(abs(z - other) >= 16 for other in taken) and all(abs(z - g) >= 7 for g in gates):
                break
            z += 3
        if z > end - 30:
            continue
        taken.append(z)
        kind = kinds[(i + number) % len(kinds)]
        rank = "big" if kind in ("bunker", "fort") else "mini"
        # In proportion to the commander, whose strength the balancer has already set.
        power = max(100, int(float(re.search(r"power: (\d+)", lines[ultra]).group(1)) * (0.4 if rank == "big" else 0.18)))
        x = rng.choice([-3, 3]) if rank == "big" else rng.choice([-4, 0, 4])
        added.append(f"  - name: {kind.title()}, power: {power}, x: {x}, z: {z}, rank: {rank}, structure: {kind}")
    if last:
        lines[ultra] = re.sub(r"name: ([^,]+)", r"name: Citadel of \1", lines[ultra]) + ", structure: citadel"
    lines[stop:stop] = added
    path.write_text("\n".join(lines) + "\n")


def slug(text):
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


def main():
    classic = sorted(p.name for p in LEVELS.glob("9*.level"))
    for index, filename in enumerate(classic):
        reinforce(LEVELS / filename, index, len(classic))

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
            difficulty = 0.08 + index * 0.18
            text = level(battle, f"{season.title()} Campaign", age, season, host, commander,
                         index % 3, difficulty, index == 0, number)
            name = f"{number}-{season}-{slug(battle)}.level"
            (LEVELS / name).write_text(text)
            names.append(name)
            number += 1
    for name in names + classic:
        fortify(LEVELS / name, int(name.split("-")[0]))
    (LEVELS / "index.txt").write_text("\n".join(names + classic) + "\n")
    print(f"{len(names)} campaign levels, {len(classic)} gauntlet levels")


if __name__ == "__main__":
    main()
