#!/usr/bin/env python3
"""Builds core/src/main/resources/audio from the sibling projects and tools/voices (needs ffmpeg).

    python3 tools/make_audio.py [../ascension-hd] [../rise-of-man]
"""
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
HD = Path(sys.argv[1] if len(sys.argv) > 1 else ROOT.parent / "ascension-hd") / "assets/sound"
ROM = Path(sys.argv[2] if len(sys.argv) > 2 else ROOT.parent / "rise-of-man") / "app/assets"
OUT = ROOT / "core/src/main/resources/audio"
AGES = ["ancient", "classical", "medieval", "gunpowder", "enlightenment", "industrial", "modern",
        "information", "automation", "fusion", "expansion", "abundance", "starfaring", "galactic"]


def rom(stem):
    return ROM / "sounds" / f"{stem}.ogg"


# Game sound -> its variants: a file, or (file, start, length) for a cut.
SOUNDS = {
    "sling": [rom(f"unit.slinger.fire.{i}") for i in (1, 2, 3)],
    "bow": [HD / "bow.1.ogg", HD / "bow.2.ogg"],
    "crossbow": [HD / "crossbow.1.ogg", HD / "crossbow.2.ogg"],
    "musket": [HD / f"musket.{i}.ogg" for i in (1, 2, 3)],
    "rifle": [HD / f"rifle.{i}.ogg" for i in (1, 2, 3)],
    "machine_gun": [HD / f"machine_gun.{i}.ogg" for i in (1, 2, 3)],
    "autocannon": [HD / "autocannon.1.ogg", HD / "autocannon.2.ogg"],
    "laser": [HD / f"laser.{i}.ogg" for i in (1, 2, 3)],
    "plasma": [HD / f"plasma.{i}.ogg" for i in (1, 2, 3)],
    "catapult": [rom("unit.catapult.fire.1"), rom("unit.catapult.fire.2"),
                 rom("unit.trebuchet.fire.1"), rom("unit.trebuchet.fire.2")],
    "cannon": [HD / "cannon.1.ogg", HD / "cannon.2.ogg"],
    "tank_gun": [HD / "tank_gun.1.ogg", HD / "tank_gun.2.ogg"],
    "artillery": [HD / f"artillery.{i}.ogg" for i in (1, 2, 3)],
    "rocket": [HD / f"rocket.{i}.ogg" for i in (1, 2, 3)],
    "blast_small": [rom(f"act.explosion_small.{i}") for i in (1, 2, 3)],
    "blast_large": [HD / "explosion.1.ogg", HD / "explosion.2.ogg",
                    rom("act.explosion_large.1"), rom("act.explosion_large.2")],
    "collapse": [rom("act.drop_impact.1"), rom("act.drop_impact.2")],
    "incoming": [HD / "bomb.1.ogg"],
    "jet": [HD / "jet.ogg"],
    "propeller": [HD / "propeller.ogg"],
    "gate_good": [rom("ui.research_finished")],
    "gate_bad": [rom("ui.error")],
    "victory": [rom("ui.age_reached")],
    "defeat": [rom("ui.curfew_start")],
    "click": [rom("ui.click.1")],
}
# Voices: CC0 recordings from freesound.org, by sound id.
VOICES = {
    "grunt": [("464486", 0, 0.57), ("413186", 0, 0.38), ("547209", 0, 0.32),
              ("474651", 0, 0.58), ("474651", 1.31, 0.4), ("474651", 2.42, 0.31), ("474651", 3.49, 0.64)],
    "death": [("416838", 0.15, 0.65), ("416839", 0, 1.03), ("554443", 0, 1.0),
              ("577033", 0, 1.6), ("396801", 0, 1.37)],
    "war_cry": [("621352", 0.3, 3.6)],
}


def encode(source, target, start=0.0, length=None, level=False):
    """Mono, so that it can be panned. Voices are brought to a common peak and faded out."""
    command = ["ffmpeg", "-v", "error", "-y", "-ss", str(start), "-i", str(source)]
    filters = []
    if length:
        command += ["-t", str(length)]
    if level:
        peak = subprocess.run(command + ["-af", "volumedetect", "-f", "null", "-", "-v", "info"],
                              capture_output=True, text=True, check=True).stderr
        gain = -4.0 - float(peak.split("max_volume:")[1].split()[0])
        filters += [f"volume={gain:.1f}dB", f"afade=t=out:st={max(0.0, length - 0.08):.2f}:d=0.08"]
    if filters:
        command += ["-af", ",".join(filters)]
    subprocess.run(command + ["-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "3",
                              "-map_metadata", "-1", str(target)], check=True)


shutil.rmtree(OUT, ignore_errors=True)
(OUT / "sfx").mkdir(parents=True)
(OUT / "music").mkdir()
index = []
for name, variants in SOUNDS.items():
    for number, source in enumerate(variants, 1):
        encode(source, OUT / "sfx" / f"{name}.{number}.ogg")
        index.append(f"sfx/{name}.{number}.ogg")
for name, variants in VOICES.items():
    for number, (sound, start, length) in enumerate(variants, 1):
        encode(ROOT / "tools/voices" / f"{sound}.ogg", OUT / "sfx" / f"{name}.{number}.ogg", start, length, level=True)
        index.append(f"sfx/{name}.{number}.ogg")
for stem in ["title"] + [f"{age}.{kind}" for age in AGES for kind in ("theme", "interlude")]:
    shutil.copy(ROM / "music" / f"{stem}.ogg", OUT / "music" / f"{stem}.ogg")
(OUT / "index.txt").write_text("\n".join(index) + "\n")
print(len(index), "sounds")
