"""Suoni dei passi e d'ambiente: taglia i file originali (mp3) in singoli passi e li scrive in ogg per la resource pack.

Uso:  python3 tools/suoni.py <cartella-con-gli-mp3>      (di solito /mnt/user-data/uploads)
Scrive resource-pack/assets/scirocca/sounds/..., sounds.json (scirocca) e assets/minecraft/sounds.json (passi sui blocchi).
"""
import json
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import find_peaks

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resource-pack" / "assets"
SR = 44100

# nome del gruppo -> (frammento del nome file, quanti passi al massimo, guadagno, tipo)
SOURCES = {
    "pietra": ("concrete-footsteps", 6, 1.0, "step"),
    "erba": ("running-in-grass", 4, 1.0, "step"),
    "neve": ("snow-step", 1, 1.0, "step"),
    "sabbia": ("sand_step", 1, 1.0, "step"),
    "legno": ("step_soundwav", 6, 1.0, "step"),
    "foresta": ("going-on-a-forest-road", 0, 1.0, "ambient"),
    "lupo": ("ululato_del_lupo", 0, 1.0, "ambient"),
}

# eventi di Minecraft che si sostituiscono (passi) -> gruppo
STEP_EVENTS = {
    "block.stone.step": "pietra", "block.deepslate.step": "pietra", "block.deepslate_bricks.step": "pietra",
    "block.deepslate_tiles.step": "pietra", "block.tuff.step": "pietra", "block.tuff_bricks.step": "pietra",
    "block.basalt.step": "pietra", "block.nether_bricks.step": "pietra", "block.mud_bricks.step": "pietra",
    "block.calcite.step": "pietra", "block.polished_deepslate.step": "pietra", "block.stone_bricks.step": "pietra",
    "block.grass.step": "erba", "block.moss.step": "erba", "block.moss_carpet.step": "erba",
    "block.snow.step": "neve", "block.powder_snow.step": "neve",
    "block.sand.step": "sabbia",
    "block.wood.step": "legno", "block.bamboo_wood.step": "legno", "block.cherry_wood.step": "legno",
    "block.nether_wood.step": "legno",
}


def decode(path):
    with tempfile.TemporaryDirectory() as tmp:
        out = Path(tmp) / "a.wav"
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(SR), str(out)], check=True)
        sr, data = wavfile.read(out)
    data = data.astype(np.float32)
    if data.dtype != np.float32 or np.abs(data).max() > 1.5:
        data = data / 32768.0
    return data


def smooth(x, n):
    k = np.ones(n) / n
    return np.convolve(x, k, mode="same")


def split_steps(data, count):
    """Trova i colpi (passi) con l'inviluppo del segnale e ritaglia un clip per ciascuno."""
    if count <= 1:
        return [trim(data, 0.45)]
    env = smooth(np.abs(data), int(SR * 0.006))
    peaks, props = find_peaks(env, height=env.max() * 0.30, distance=int(SR * 0.20), prominence=env.max() * 0.12)
    clips = []
    for i, p in enumerate(peaks):
        start = max(0, p - int(SR * 0.035))
        limit = peaks[i + 1] - int(SR * 0.03) if i + 1 < len(peaks) else len(data)
        end = min(start + int(SR * 0.42), limit, len(data))
        if end - start < SR * 0.08:
            continue
        clips.append((props["peak_heights"][i], fade(data[start:end])))
    clips.sort(key=lambda c: -c[0])  # i piu' forti e puliti
    chosen = [c[1] for c in clips[:count]]
    return chosen or [trim(data, 0.45)]


def trim(data, seconds):
    env = smooth(np.abs(data), int(SR * 0.004))
    above = np.where(env > env.max() * 0.08)[0]
    start = max(0, (above[0] if len(above) else 0) - int(SR * 0.01))
    end = min(len(data), start + int(SR * seconds))
    return fade(data[start:end])


def fade(clip, attack=0.004, release=0.05):
    clip = clip.copy()
    a, r = int(SR * attack), int(SR * release)
    clip[:a] *= np.linspace(0, 1, a)
    clip[-r:] *= np.linspace(1, 0, min(r, len(clip)))[: len(clip[-r:])]
    return clip


def normalize(clip, peak=0.85):
    top = np.abs(clip).max()
    return clip * (peak / top) if top > 0 else clip


def write_ogg(clip, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        wav = Path(tmp) / "c.wav"
        wavfile.write(wav, SR, (np.clip(clip, -1, 1) * 32767).astype(np.int16))
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "4", str(path)], check=True)


def find_file(folder, fragment):
    for p in sorted(Path(folder).glob("*.mp3")):
        if fragment in p.name:
            return p
    raise SystemExit(f"manca il file che contiene '{fragment}' in {folder}")


def build(folder, preview=None):
    sounds = ASSETS / "scirocca" / "sounds"
    made = {}
    for group, (fragment, count, gain, kind) in SOURCES.items():
        data = decode(find_file(folder, fragment))
        if kind == "step":
            clips = [normalize(c) * gain for c in split_steps(data, count)]
            names = []
            for i, clip in enumerate(clips, 1):
                write_ogg(clip, sounds / "step" / f"{group}{i}.ogg")
                names.append(f"scirocca:step/{group}{i}")
            made[group] = (names, clips)
        else:
            clip = normalize(data) * gain
            if group == "lupo":
                clip = fade(clip, 0.05, 1.5)
            else:  # il camminare nel bosco gira in continuazione: dissolvenza agli estremi
                clip = fade(clip, 0.6, 0.6)
            write_ogg(clip, sounds / "ambient" / f"{group}.ogg")
            made[group] = ([f"scirocca:ambient/{group}"], [clip])
    # eventi propri del plugin (ambiente)
    own = {
        "ambient.foresta": {"sounds": [{"name": "scirocca:ambient/foresta", "stream": True}]},
        "ambient.lupo": {"sounds": [{"name": "scirocca:ambient/lupo", "stream": True}]},
    }
    (ASSETS / "scirocca").mkdir(parents=True, exist_ok=True)
    (ASSETS / "scirocca" / "sounds.json").write_text(json.dumps(own, indent=2) + "\n", encoding="utf-8")
    # passi di Minecraft sostituiti
    vanilla = {}
    for event, group in STEP_EVENTS.items():
        vanilla[event] = {"replace": True, "subtitle": "subtitles.block.generic.footsteps",
                          "sounds": [{"name": n, "volume": 1.0} for n in made[group][0]]}
    (ASSETS / "minecraft").mkdir(parents=True, exist_ok=True)
    (ASSETS / "minecraft" / "sounds.json").write_text(json.dumps(vanilla, indent=2) + "\n", encoding="utf-8")
    return made


if __name__ == "__main__":
    folder = sys.argv[1] if len(sys.argv) > 1 else "/mnt/user-data/uploads"
    made = build(folder)
    for group, (names, clips) in made.items():
        print(group, len(clips), [round(len(c) / SR, 2) for c in clips])
