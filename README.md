# Crowd Master Arcade

![img.png](documentation/img.png)


A Kotlin/libGDX prototype for the crowd defense runner described in `SPEC.md`.




[![Get it from the Snap Store](https://snapcraft.io/en/dark/install.svg)](https://snapcraft.io/crowd-master-arcade)


## Support

If you enjoy the game, you can [buy me a coffee](https://buymeacoffee.com/alfu32). The same button sits in the top right corner of the menu. The Microsoft Store package leaves it out, as
the Store allows tips there only through its own commerce.

## Run

```bash
GRADLE_USER_HOME=.gradle-user gradle :lwjgl3:run
```

Run with external textual levels:

```bash
GRADLE_USER_HOME=.gradle-user gradle :lwjgl3:run -Dlevels.dir=/path/to/levels
```

## Test

```bash
GRADLE_USER_HOME=.gradle-user gradle test
```

## Campaigns, ages and gates

Fourteen ages run from the Ancient to the Galactic. Each has two battle campaigns of three levels
inspired by a famous (or, later on, imagined) engagement; four season campaigns and The Gauntlet
(the original levels) sit beside them.

A level names its place with `age:`, `season:`, `campaign:` and, for a level playable without
winning the one before, `unlocked: true`. Without `age:` the age follows from the level's place
in the list. Two kinds of gate join the others:

```yaml
cards:
  - op: plus, param: unit, val: 2, x: -4, z: 40, unit: siege        # marksman, gunner, siege, champion
  - op: plus, param: weapon, val: 1, x: 4, z: 40, weapon: explosive  # explosive, pierce, multishot, shield
```

## Sound

Each age has its own theme and interlude, with weapons, artillery and explosions to match. Soldiers
grunt with effort; only bosses cry out when they fall. A victory ends on a commander's saying,
spoken by a synthetic voice (`audio/quotes.txt`, made by `tools/make_quotes.py`).
`M` or the menu button switches the music, `N` the sound effects. `python3 tools/make_audio.py`
rebuilds the recordings from the sibling projects and `tools/voices` (sources and licences in
`tools/voices/SOURCES.md`).

## Strongpoints, support and difficulty

Every gate has the same width. It is taken as soon as any soldier of your column touches it, and only
the gates you touch are taken, so a wide column can take two of a row at once.
Towers, redoubts and air defences stand beside the road, where small arms cannot reach them. Call in
the age's artillery or air support with `Space`, `F` or the button, or send aircraft. Air defences
draw a strike onto themselves. Healers, priests and supply wagons join through gates.

```yaml
cards:
  - op: plus, param: strike, val: 1, x: -6, z: 60             # also medic, priest, supply
emplacements:
  - kind: tower, x: -10, z: 90, health: 1, power: 12           # tower, redoubt, air_defence
bosses:
  - name: Lieutenant, power: 900, x: 0, z: 120, rank: mini, unit: knight   # mini, big, ultra
```

`python3 tools/generate_levels.py` writes the battle and season campaigns, then
`./gradlew :core:balanceLevels` plays every level headless and scales it so that a competent player
can win and a careless one usually cannot (`-Plevels=101-,142-` for some of them).

### Buildings on the road

A boss with `structure: tower`, `turret`, `bunker`, `fort` or `citadel` is a building that stands
on the road. It shells the army from range until it is brought down. Campaign levels get theirs
from `tools/generate_levels.py`, and each "Last Stand" ends at a citadel.

## Assets and packaging

- `tools/import_models.py <ascension>/app/art/models core/src/main/resources/assets/models` bakes the models.
- `tools/generate_levels.py` writes the battle and season campaigns.
- `tools/make_icons.sh` and `tools/make_font.py` render the icons and the display font.
- `./gradlew :lwjgl3:bundleLinuxAppImage` builds the AppImage, its `.zsync` update file and checksum
  (needs `appimagetool`, or set `APPIMAGETOOL`).
- Screenshots: run the jar with `-Dcma.capture=<folder> -Dcma.level=<name part> -Dcma.frames=600`.
- Store texts and screenshots are in `store/`.

The game needs OpenGL 3 (OpenGL ES 3 on Android).

Controls:

- `W` / `S`: march faster / slower
- `A` / left arrow: move left
- `D` / right arrow: move right
- mouse/touch drag: steer horizontally
- `Space` / `F`: call in a strike
- `C`: continue after a victory
- `R`: restart
- `Esc`: quit

## Level Format

Levels are text files with a small YAML-like format. Bundled levels live in
`core/src/main/resources/levels` and are listed in `levels/index.txt`.

```yaml
name: The Raven's Bend
road_length: 220
road_width: 8
starting_soldiers: 10
fire_rate: 1.2
projectile_pool: 768
projectile_length: 80
soldier_model: assets/default-soldier.obj
boss_model: assets/default-boss.obj
manpower_card_model: assets/default-manpower-card.obj
firepower_card_model: assets/default-firepower-card.obj

cards:
  - op: plus, param: manpower, val: 10, x: -2, z: 28
  - op: minus, param: manpower, val: 5, x: 2, z: 44
  - op: times, param: firepower, val: 2, x: -1.5, z: 60
  - op: div, param: manpower, val: 2, x: 1.5, z: 76
  - op: times, param: firepower, val: 3, x: 0, z: 96

decorations:
  - name: triumphal arch, power 999999, x: 0, z: 95, model: assets/triumphal-arch.obj

enemy_brigades:
  - name: vanguard, effective: 20, strength: 10, x: 0, z: 88
  - effective: 20, strength: 12, x: 1.4, z: 132

bosses:
  - name: General Raven, power: 400, x: 0, z: 190
  - power: 400, x: 0, z: 380
```

Default OBJ assets live in `core/src/main/resources/assets`. They are centered
reference boxes with explicit bounding boxes in comments, so replacement models
can be authored to the same dimensions without hidden scaling.

`projectile_length` controls how far bullets travel before expiring. Enemy
`strength` controls each enemy unit's health. Boss and brigade names are
optional; defaults are `General N` and `brigade N`.

Decorations are visual scenery only. They are transparent to projectiles and
characters, do not shield units, and do not affect gameplay collisions. Missing
decoration models fall back to a cube.
