#!/usr/bin/env python3
"""Speaks core/src/main/resources/audio/quotes.txt into audio/quotes/<id>.ogg with Kokoro-82M (Apache-2.0).

Needs kokoro, soundfile, numpy and ffmpeg; see Ascension's tools/sounds/README.md for the environment.
The voices are synthetic and imitate nobody.
"""
import subprocess
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf
from kokoro import KPipeline

AUDIO = Path(__file__).resolve().parent.parent / "core/src/main/resources/audio"
(AUDIO / "quotes").mkdir(exist_ok=True)
pipes = {}
for line in (AUDIO / "quotes.txt").read_text().splitlines():
    if not line or line.startswith("#"):
        continue
    name, _, voice, _, words = line.split("|")
    language = voice[0]
    pipe = pipes.setdefault(language, KPipeline(lang_code=language, repo_id="hexgrad/Kokoro-82M"))
    speech = np.concatenate([np.asarray(chunk[2]) for chunk in pipe(words, voice=voice, speed=0.9)])
    with tempfile.NamedTemporaryFile(suffix=".wav") as wav:
        sf.write(wav.name, speech / (np.max(np.abs(speech)) or 1) * 0.89, 24000)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav.name, "-c:a", "libvorbis", "-q:a", "3",
                        "-map_metadata", "-1", str(AUDIO / "quotes" / f"{name}.ogg")], check=True)
    print(f"{name:12s} {len(speech) / 24000:5.2f}s {words}")
