"""Modelli 3D a pezzi (cavalli dei VIP e cosmetici medievali): geometria, texture dipinte a mano e anteprima.

Ogni rig e' un insieme di PEZZI. Un pezzo e' un modello d'oggetto Minecraft (`models/rig/<rig>_<pezzo>.json`) con il suo
perno nel punto (8,8,8) del modello: il plugin lo mostra con un ItemDisplay e lo ruota attorno al perno (gambe, collo, coda,
mantello). Le coordinate qui sono in "pixel" (16 pixel = 1 blocco), origine ai piedi, il davanti e' +Z, la sinistra +X.

Uso:  python3 tools/rig3d.py                       -> scrive il resource pack e le anteprime
"""
import json
import zlib
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resource-pack" / "assets" / "scirocca"
TS = 2  # texel per pixel di modello (i modelli sembrano Minecraft, ma con piu' dettaglio)
FACES = ("north", "south", "east", "west", "up", "down")


# ------------------------------------------------------------------ geometria

class Box:
    def __init__(self, a, b, mat, rot=None, **faces):
        self.a, self.b, self.mat, self.rot, self.faces = a, b, mat, rot, faces

    def size(self):
        return tuple(abs(self.b[i] - self.a[i]) for i in range(3))

    def face_size(self, face):
        dx, dy, dz = self.size()
        return {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy),
                "up": (dx, dz), "down": (dx, dz)}[face]

    def mat_of(self, face):
        return self.faces.get(face, self.mat)


def B(a, b, mat, rot=None, **faces):
    return Box(a, b, mat, rot, **faces)


def corners(box, face):
    x0, y0, z0 = box.a
    x1, y1, z1 = box.b
    return {
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }[face]


def rot_axis(p, axis, angle, origin):
    a = math.radians(angle)
    c, s = math.cos(a), math.sin(a)
    x, y, z = (p[0] - origin[0], p[1] - origin[1], p[2] - origin[2])
    if axis == "x":
        y, z = y * c - z * s, y * s + z * c
    elif axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


# ------------------------------------------------------------------ atlante

class Atlas:
    """Assegna a ogni faccia un rettangolo di texel (impacchettamento a righe)."""

    def __init__(self, rig):
        self.rects = {}
        items = []
        for pname, part in rig["parts"].items():
            for bi, box in enumerate(part["boxes"]):
                for face in FACES:
                    w, h = box.face_size(face)
                    items.append(((pname, bi, face), max(2, round(w * TS)), max(2, round(h * TS))))
        items.sort(key=lambda it: -it[2])
        for size in (128, 256, 512, 1024):
            if self._pack(items, size):
                self.size = size
                return
        raise RuntimeError("atlante troppo grande")

    def _pack(self, items, size):
        x = y = row = 0
        rects = {}
        for key, w, h in items:
            if x + w + 1 > size:
                x, y, row = 0, y + row + 1, 0
            if y + h + 1 > size:
                return False
            rects[key] = (x, y, w, h)
            x += w + 1
            row = max(row, h)
        self.rects = rects
        return True


# ------------------------------------------------------------------ pittura

def clamp(a):
    return np.clip(a, 0, 255)


def shade_color(c, f):
    return tuple(int(max(0, min(255, v * f))) for v in c[:3])


def noise(w, h, seed, amount):
    rng = np.random.default_rng(seed)
    return rng.normal(0, amount, (h, w, 1))


def gradient(w, h, top, bottom):
    t = np.linspace(0, 1, h).reshape(h, 1, 1)
    top, bottom = np.array(top, float).reshape(1, 1, 3), np.array(bottom, float).reshape(1, 1, 3)
    return np.broadcast_to(top * (1 - t) + bottom * t, (h, w, 3)).copy()


def to_image(arr):
    h, w = arr.shape[:2]
    out = np.zeros((h, w, 4), "uint8")
    out[..., :3] = clamp(arr[..., :3])
    out[..., 3] = 255
    return Image.fromarray(out, "RGBA")


def paint(mat, w, h, face, pal, seed):
    """Disegna una faccia vista da fuori. mat e' il materiale (o un disegno speciale)."""
    rng = random.Random(seed)
    under = face == "down"
    if mat == "coat":
        base = gradient(w, h, pal["coat_light"], pal["coat"]) if face != "up" else gradient(w, h, pal["coat"], pal["coat"])
        if under:
            base *= 0.7
        arr = base + noise(w, h, seed, 5)
        for _ in range(max(2, w * h // 14)):  # peli corti
            x, y = rng.randrange(w), rng.randrange(h)
            arr[y, x] *= rng.choice((0.9, 1.08))
        if pal.get("dapple"):
            for _ in range(max(1, w * h // 60)):
                x, y = rng.randrange(w), rng.randrange(h)
                arr[max(0, y - 1):y + 1, max(0, x - 1):x + 1] *= 1.16
        return to_image(arr)
    if mat == "mane":
        arr = np.zeros((h, w, 3)) + np.array(pal["mane"], float)
        for x in range(w):
            arr[:, x] *= rng.choice((0.78, 0.9, 1.0, 1.12, 1.25))
        arr += noise(w, h, seed, 4)
        return to_image(arr)
    if mat == "hoof":
        return to_image(gradient(w, h, (74, 66, 62), (28, 24, 24)) + noise(w, h, seed, 3))
    if mat == "sock":
        return to_image(gradient(w, h, pal["sock"], shade_color(pal["sock"], 0.85)) + noise(w, h, seed, 4))
    if mat in ("cloth", "cloth_side"):
        arr = gradient(w, h, shade_color(pal["cloth"], 1.12), shade_color(pal["cloth"], 0.82))
        # losanghe araldiche: reticolo dorato sottile con un puntino al centro di ogni losanga
        for y in range(h):
            for x in range(w):
                if (x + y) % 8 == 0 or (x - y) % 8 == 0:
                    arr[y, x] = np.array(pal["cloth2"], float) * 0.85
                elif (x % 8 == 4 and y % 8 == 0) or (x % 8 == 0 and y % 8 == 4):
                    arr[y, x] = np.array(pal["trim"], float) * 0.95
        # bordo dorato
        t = np.array(pal["trim"], float)
        arr[0, :] = t
        arr[h - 1, :] = t * 0.8
        arr[:, 0] = t
        arr[:, w - 1] = t * 0.9
        if h > 6:
            arr[1, :] = t * 0.65
        if mat == "cloth_side" and w >= 12 and h >= 12:  # stemma al centro
            cx, cy = w // 2, h // 2
            arr[cy - 3:cy + 4, cx - 2:cx + 3] = np.array(pal["trim"], float) * 0.9
            arr[cy - 2:cy + 3, cx - 1:cx + 2] = np.array(pal["cloth"], float) * 0.7
            arr[cy - 1:cy + 2, cx:cx + 1] = np.array(pal["trim"], float)
        return to_image(arr + noise(w, h, seed, 2))
    if mat == "steel":
        arr = gradient(w, h, shade_color(pal["steel"], 1.3), shade_color(pal["steel"], 0.72))
        arr[0, :] = shade_color(pal["steel"], 1.5)
        arr[h - 1, :] = shade_color(pal["steel"], 0.5)
        if w >= 6 and h >= 6:
            for x, y in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
                arr[y, x] = pal["trim"]
        if w > 16 and h > 10:
            arr[h // 2, 2:w - 2] = np.array(pal["trim"], float) * 0.85
        return to_image(arr + noise(w, h, seed, 3))
    if mat == "gold":
        return to_image(gradient(w, h, (255, 226, 120), (176, 124, 30)) + noise(w, h, seed, 3))
    if mat == "gem":
        arr = gradient(w, h, shade_color(pal["gem"], 1.4), shade_color(pal["gem"], 0.7))
        arr[0:1, :] = (255, 255, 255)
        return to_image(arr)
    if mat == "plume":
        arr = np.zeros((h, w, 3)) + np.array(pal["plume"], float)
        for y in range(h):
            arr[y] *= 1.18 - 0.5 * (y / max(1, h))
        for x in range(0, w, 3):
            arr[:, x] *= 0.82
        return to_image(arr + noise(w, h, seed, 5))
    if mat == "leather":
        arr = gradient(w, h, (122, 80, 48), (84, 54, 30)) + noise(w, h, seed, 4)
        if w > 5 and h > 5:
            arr[1, 1:w - 1] *= 0.7
            arr[h - 2, 1:w - 1] *= 0.7
            for x in range(2, w - 2, 2):
                arr[1, x] = (200, 160, 100)
                arr[h - 2, x] = (200, 160, 100)
        return to_image(arr)
    if mat == "leather_dark":
        return to_image(gradient(w, h, (84, 56, 34), (52, 34, 20)) + noise(w, h, seed, 3))
    if mat == "felt":
        return to_image(gradient(w, h, shade_color(pal.get("felt", (98, 60, 40)), 1.15),
                                 shade_color(pal.get("felt", (98, 60, 40)), 0.75)) + noise(w, h, seed, 5))
    if mat == "wool":
        arr = gradient(w, h, shade_color(pal.get("wool", (126, 88, 70)), 1.1), shade_color(pal.get("wool", (126, 88, 70)), 0.8))
        for x in range(0, w, 2):
            arr[:, x] *= 0.93
        return to_image(arr + noise(w, h, seed, 5))
    if mat == "linen":
        return to_image(gradient(w, h, (232, 218, 188), (190, 172, 140)) + noise(w, h, seed, 4))
    if mat == "feather":
        arr = gradient(w, h, shade_color(pal.get("feather", (190, 50, 50)), 1.25), shade_color(pal.get("feather", (190, 50, 50)), 0.8))
        arr[:, w // 2] *= 0.7
        return to_image(arr)
    if mat == "wood":
        arr = gradient(w, h, (150, 104, 62), (108, 72, 40))
        for y in range(0, h, 3):
            arr[y] *= 0.88
        return to_image(arr + noise(w, h, seed, 4))
    if mat == "fur":
        arr = gradient(w, h, (240, 236, 228), (196, 190, 180))
        for _ in range(max(2, w * h // 5)):
            arr[rng.randrange(h), rng.randrange(w)] *= rng.choice((0.8, 1.05))
        return to_image(arr)
    if mat == "iron":
        return to_image(gradient(w, h, (170, 176, 188), (92, 98, 110)) + noise(w, h, seed, 3))
    if mat == "face_front":  # muso: narici
        arr = gradient(w, h, pal["coat_light"], pal["coat"]) + noise(w, h, seed, 4)
        cy = int(h * 0.7)
        for nx in (int(w * 0.25), int(w * 0.75)):
            arr[max(0, cy - 1):cy + 1, max(0, nx - 1):nx + 1] = (36, 26, 24)
        return to_image(arr)
    if mat == "face_side":  # occhio
        arr = gradient(w, h, pal["coat_light"], pal["coat"]) + noise(w, h, seed, 4)
        ex, ey = max(1, int(w * 0.28)), max(1, int(h * 0.38))
        arr[ey:ey + 2, ex:ex + 2] = (22, 16, 14)
        arr[ey:ey + 1, ex:ex + 1] = (250, 250, 250)
        return to_image(arr)
    raise KeyError(mat)


def render_atlas(rig, atlas, pal, seed):
    image = Image.new("RGBA", (atlas.size, atlas.size), (0, 0, 0, 0))
    for (pname, bi, face), (x, y, w, h) in atlas.rects.items():
        box = rig["parts"][pname]["boxes"][bi]
        face_seed = zlib.crc32(f"{seed}-{pname}-{bi}-{face}".encode())
        image.paste(paint(box.mat_of(face), w, h, face, pal, face_seed), (x, y))
    return image


# ------------------------------------------------------------------ modelli JSON

def model_json(rig, pname, atlas, texture, gui_y=0.0):
    part = rig["parts"][pname]
    px, py, pz = part["pivot"]
    shift = (8 - px, 8 - py, 8 - pz)
    elements = []
    for bi, box in enumerate(part["boxes"]):
        lo = [min(box.a[i], box.b[i]) + shift[i] for i in range(3)]
        hi = [max(box.a[i], box.b[i]) + shift[i] for i in range(3)]
        element = {"from": [round(v, 4) for v in lo], "to": [round(v, 4) for v in hi], "faces": {}}
        if box.rot:
            axis, angle, origin = box.rot
            element["rotation"] = {"angle": angle, "axis": axis,
                                   "origin": [round(origin[i] + shift[i], 4) for i in range(3)]}
        for face in FACES:
            x, y, w, h = atlas.rects[(pname, bi, face)]
            s = 16.0 / atlas.size
            element["faces"][face] = {"uv": [round(x * s, 4), round(y * s, 4), round((x + w) * s, 4),
                                             round((y + h) * s, 4)], "texture": "#0"}
        elements.append(element)
    return {"textures": {"0": texture, "particle": texture}, "elements": elements,
            "display": {"gui": {"rotation": [20, 150, 0], "translation": [0, gui_y, 0], "scale": [0.4, 0.4, 0.4]}}}


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def write_rig(rig_id, rig, skins, gui_y=0.0):
    """skins: {nome_skin: palette}. Per ogni skin: texture, un modello e una definizione d'oggetto per pezzo."""
    atlas = Atlas(rig)
    for skin, pal in skins.items():
        image = render_atlas(rig, atlas, pal, zlib.crc32(skin.encode()))
        path = ASSETS / "textures" / "rig" / f"{rig_id}_{skin}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        image.save(path, optimize=True)
        for pname in rig["parts"]:
            name = f"{rig_id}_{skin}_{pname}"
            write_json(ASSETS / "models" / "rig" / f"{name}.json",
                       model_json(rig, pname, atlas, f"scirocca:rig/{rig_id}_{skin}", gui_y))
            write_json(ASSETS / "items" / "rig" / f"{name}.json",
                       {"model": {"type": "minecraft:model", "model": f"scirocca:rig/{name}"}})
    return atlas


# ------------------------------------------------------------------ il cavallo destriero

def horse_rig(plume_tall):
    """Destriero da battaglia: criniera, sella, gualdrappa araldica, testiera d'acciaio e pennacchio."""
    P = {}
    # --- corpo (perno al centro) ---
    body = [
        B((-5.5, 10, 2), (5.5, 21.5, 12), "coat"),
        B((-5, 10.5, -4), (5, 20.5, 2), "coat"),
        B((-5.75, 10.5, -12.5), (5.75, 21.5, -4), "coat"),
        # sella
        B((-4, 21.5, -6), (4, 22.7, 3), "leather"),
        B((-4, 22.7, -7.2), (4, 24.6, -5.6), "leather_dark"),
        B((-1.2, 22.7, 3), (1.2, 24.3, 4.2), "leather_dark"),
        B((-0.7, 24.3, 3.2), (0.7, 25.1, 4.0), "gold"),
        # sottosella e gualdrappa sul dorso
        B((-5.4, 21.4, -12.9), (5.4, 21.9, -6.2), "cloth"),
        B((-5.4, 21.9, -5.6), (-4.1, 22.1, 3), "cloth"),
        B((4.1, 21.9, -5.6), (5.4, 22.1, 3), "cloth"),
        # gualdrappa sui fianchi: un solo drappo per lato con l'orlo a punte
        B((5.7, 9.2, -9.5), (6.3, 20.5, 9), "cloth_side", north="cloth", south="cloth", up="cloth", down="cloth"),
        B((-6.3, 9.2, -9.5), (-5.7, 20.5, 9), "cloth_side", north="cloth", south="cloth", up="cloth", down="cloth"),
        B((5.7, 7.4, -8.2), (6.3, 9.2, -4.6), "cloth", north="cloth", south="cloth"),
        B((5.7, 7.4, -1.8), (6.3, 9.2, 1.8), "cloth"),
        B((5.7, 7.4, 4.6), (6.3, 9.2, 8.2), "cloth"),
        B((-6.3, 7.4, -8.2), (-5.7, 9.2, -4.6), "cloth"),
        B((-6.3, 7.4, -1.8), (-5.7, 9.2, 1.8), "cloth"),
        B((-6.3, 7.4, 4.6), (-5.7, 9.2, 8.2), "cloth"),
        B((5.65, 9.0, -9.5), (6.35, 9.9, 9), "gold"),
        B((-6.35, 9.0, -9.5), (-5.65, 9.9, 9), "gold"),
        # pettorale
        B((-5.9, 11.5, 12), (5.9, 20.5, 13.2), "cloth"),
        B((-5.9, 19.6, 12), (5.9, 20.5, 13.4), "steel"),
        B((-0.9, 15.3, 13.2), (0.9, 17.1, 13.7), "gem"),
        # staffe
        B((5.9, 12.5, -1.6), (6.5, 19.5, -0.8), "leather_dark"),
        B((-6.5, 12.5, -1.6), (-5.9, 19.5, -0.8), "leather_dark"),
        B((5.9, 11.6, -2.6), (7.0, 12.5, 0.2), "steel"),
        B((-7.0, 11.6, -2.6), (-5.9, 12.5, 0.2), "steel"),
    ]
    P["corpo"] = {"pivot": (0, 16, 0), "boxes": body}
    # --- collo e testa (perno alla base del collo) ---
    n = (0, 19, 11)
    neck_rot = ("x", 22.5, n)
    head_origin = (0, 30.2, 15.2)
    head_rot = ("x", 22.5, head_origin)
    hy, hz = head_origin[1], head_origin[2]
    neck = [
        B((-2.6, 19, 9.2), (2.6, 31, 14), "coat", rot=neck_rot),
        B((-0.6, 19, 8.6), (0.6, 31.2, 9.5), "mane", rot=neck_rot),
        # collare di maglia sul collo
        B((-2.9, 19.5, 9.4), (2.9, 24.5, 14.3), "steel", rot=neck_rot, north="steel", south="steel"),
        # testa
        B((-2.4, hy - 4.8, hz - 2.4), (2.4, hy + 1.4, hz + 8), "coat", rot=head_rot, south="face_front", east="face_side", west="face_side"),
        B((-2.0, hy - 5.4, hz + 7.6), (2.0, hy - 1.2, hz + 12.8), "coat", rot=head_rot, south="face_front"),
        B((-2.7, hy + 1.4, hz - 2.2), (2.7, hy + 2.0, hz + 8.5), "steel", rot=head_rot),
        B((-2.7, hy - 3.6, hz - 0.2), (-2.35, hy - 0.4, hz + 6.4), "steel", rot=head_rot),
        B((2.35, hy - 3.6, hz - 0.2), (2.7, hy - 0.4, hz + 6.4), "steel", rot=head_rot),
        B((-0.7, hy + 2.0, hz + 6.6), (0.7, hy + 3.0, hz + 8.0), "gem", rot=head_rot),
        # orecchie
        B((-2.1, hy + 1.4, hz - 2.4), (-1.0, hy + 4.6, hz - 1.0), "coat", rot=head_rot),
        B((1.0, hy + 1.4, hz - 2.4), (2.1, hy + 4.6, hz - 1.0), "coat", rot=head_rot),
        # pennacchio
        B((-0.9, hy + 2.0, hz - 3.4), (0.9, hy + 2.8 + plume_tall, hz - 1.6), "plume", rot=("x", -22.5, (0, hy + 2.0, hz - 2.5))),
        B((-1.4, hy + 1.9, hz - 3.6), (1.4, hy + 3.1, hz - 1.4), "gold", rot=head_rot),
        # frangia sulla fronte
        B((-1.1, hy - 0.2, hz + 0.2), (1.1, hy + 1.4, hz + 2.2), "mane", rot=head_rot),
    ]
    P["testa"] = {"pivot": n, "boxes": neck}
    # --- coda (perno alla base) ---
    t = (0, 20.5, -12.5)
    P["coda"] = {"pivot": t, "boxes": [
        B((-1.0, 16.5, -13.6), (1.0, 20.5, -12.2), "mane", rot=("x", 22.5, t)),
        B((-1.5, 9.5, -14.6), (1.5, 16.8, -12.4), "mane", rot=("x", 22.5, t)),
        B((-1.1, 5.0, -15.4), (1.1, 10.0, -13.4), "mane", rot=("x", 22.5, t)),
    ]}
    # --- gambe (perno in alto) ---
    for key, x, z in (("gamba_sd", -4, 8.5), ("gamba_ss", 4, 8.5), ("gamba_pd", -4, -8.5), ("gamba_ps", 4, -8.5)):
        top = (x, 10.5, z)
        P[key] = {"pivot": top, "boxes": [
            B((x - 2.2, 5.6, z - 2.2), (x + 2.2, 10.5, z + 2.2), "coat"),
            B((x - 1.5, 2.2, z - 1.5), (x + 1.5, 5.8, z + 1.5), "coat"),
            B((x - 1.7, 2.4, z - 1.7), (x + 1.7, 4.0, z + 1.7), "sock"),
            B((x - 2.0, 0, z - 2.0), (x + 2.0, 2.4, z + 2.0), "hoof"),
            B((x - 2.5, 8.2, z - 2.5), (x + 2.5, 9.0, z + 2.5), "gold"),
        ]}
    return {"parts": P}


# ------------------------------------------------------------------ tinte dei gradi VIP

def pal(coat, coat_l, mane, cloth, cloth2, trim, steel, plume, gem, sock=(236, 232, 224), dapple=False):
    return {"coat": coat, "coat_light": coat_l, "mane": mane, "cloth": cloth, "cloth2": cloth2, "trim": trim,
            "steel": steel, "plume": plume, "gem": gem, "sock": sock, "dapple": dapple}


HORSE_SKINS = {
    "bronzo": pal((118, 72, 40), (146, 94, 56), (46, 30, 20), (150, 92, 40), (118, 68, 28), (232, 176, 80), (156, 114, 78), (200, 110, 40), (232, 150, 70), (200, 170, 130)),
    "argento": pal((140, 144, 150), (176, 180, 186), (74, 78, 86), (110, 120, 136), (80, 90, 106), (220, 224, 232), (186, 192, 204), (210, 216, 230), (190, 210, 240), dapple=True),
    "oro": pal((190, 140, 70), (222, 172, 96), (240, 220, 170), (180, 36, 40), (130, 24, 28), (255, 214, 90), (214, 182, 90), (240, 190, 40), (255, 90, 80)),
    "platino": pal((232, 232, 236), (250, 250, 252), (200, 206, 216), (70, 120, 140), (44, 84, 104), (200, 240, 244), (196, 216, 226), (110, 224, 232), (110, 230, 240), (250, 250, 250)),
    "ametista": pal((34, 30, 38), (58, 52, 64), (22, 18, 28), (92, 50, 140), (62, 30, 104), (226, 190, 255), (150, 120, 190), (190, 110, 240), (210, 130, 250), (60, 54, 66)),
    "zaffiro": pal((70, 48, 36), (96, 68, 50), (28, 22, 20), (34, 64, 150), (22, 42, 108), (230, 210, 130), (150, 170, 214), (60, 110, 240), (80, 140, 255)),
    "smeraldo": pal((126, 84, 50), (154, 106, 66), (50, 32, 22), (28, 120, 70), (18, 84, 48), (236, 214, 120), (156, 204, 170), (50, 200, 110), (60, 230, 130)),
    "rubino": pal((24, 22, 24), (44, 40, 42), (18, 14, 16), (170, 20, 60), (118, 12, 40), (255, 210, 120), (190, 150, 150), (240, 30, 90), (255, 60, 110), (36, 32, 34)),
}
PLUME = {"bronzo": 3, "argento": 3, "oro": 4, "platino": 5, "ametista": 6, "zaffiro": 6, "smeraldo": 7, "rubino": 7}


# ------------------------------------------------------------------ cosmetici medievali

def cosmetic_rigs():
    """Ogni cosmetico e' un rig. Perno e geometria sono relativi al punto d'aggancio sul personaggio:
    testa = sopra la testa (la testa e' un cubo di 8 pixel sotto lo zero), schiena = sulle spalle, dietro la schiena (-Z)."""
    rigs = {}
    # cappello piumato
    rigs["cappello"] = {"parts": {"cappello": {"pivot": (0, 0, 0), "boxes": [
        B((-6.4, -0.4, -6.4), (6.4, 0.6, 6.4), "felt"),
        B((-6.0, 0.6, -6.0), (6.0, 1.0, 6.0), "felt"),
        B((-3.9, 0.6, -3.9), (3.9, 5.8, 3.9), "felt"),
        B((-4.1, 0.6, -4.1), (4.1, 1.8, 4.1), "leather_dark"),
        B((-1.1, 0.7, 4.1), (1.1, 1.7, 4.4), "gold"),
        B((-3.4, 5.8, -3.4), (3.4, 6.2, 3.4), "felt"),
        B((-0.7, 3.6, -7.8), (0.7, 5.0, -3.6), "feather", rot=("x", 22.5, (0, 4, -3.6))),
        B((-0.7, 2.6, -11.2), (0.7, 4.0, -7.4), "feather", rot=("x", 45, (0, 3.2, -7.4))),
        B((3.9, 2.6, -1.2), (4.8, 6.6, 1.2), "feather", rot=("z", -22.5, (4, 2.6, 0))),
    ]}}}
    # cappuccio da viandante
    rigs["cappuccio"] = {"parts": {"cappuccio": {"pivot": (0, 0, 0), "boxes": [
        B((-4.9, -9, -5.0), (4.9, 0.6, 5.0), "wool", south="wool", up="wool"),
        B((-4.9, -9, -5.0), (-4.2, -1.2, 5.0), "wool"),
        B((4.2, -9, -5.0), (4.9, -1.2, 5.0), "wool"),
        B((-4.2, -1.6, 3.6), (4.2, 0.6, 5.2), "wool"),
        B((-3.0, -2.5, -7.6), (3.0, 1.4, -4.6), "wool", rot=("x", 22.5, (0, 0, -5))),
        B((-1.4, -1.0, -10.0), (1.4, 1.5, -7.0), "wool", rot=("x", 45, (0, 0, -7))),
        B((-5.2, -9.2, 4.2), (5.2, -8.2, 5.4), "leather_dark"),
        B((-4.6, -8.5, -4.6), (4.6, -3.0, -3.4), "leather_dark"),
        B((-0.9, -8.9, 5.0), (0.9, -7.8, 5.6), "gold"),
    ]}}}
    # elmo a nasale
    rigs["elmo"] = {"parts": {"elmo": {"pivot": (0, 0, 0), "boxes": [
        B((-4.7, -3.0, -4.7), (4.7, 1.0, 4.7), "steel"),
        B((-4.2, 1.0, -4.2), (4.2, 3.4, 4.2), "steel"),
        B((-3.0, 3.4, -3.0), (3.0, 4.6, 3.0), "steel"),
        B((-1.4, 4.6, -1.4), (1.4, 5.4, 1.4), "gold"),
        B((-4.9, -9.0, -4.9), (4.9, -3.0, -3.7), "steel"),
        B((-4.9, -9.0, 3.7), (4.9, -3.0, 4.9), "steel"),
        B((-4.9, -9.0, -3.7), (-3.7, -3.0, 3.7), "steel"),
        B((3.7, -9.0, -3.7), (4.9, -3.0, 3.7), "steel"),
        B((-0.7, -8.2, 4.7), (0.7, -1.0, 5.6), "steel"),
        B((-4.8, -3.4, -4.8), (4.8, -2.4, 4.8), "gold"),
        B((-0.6, 4.6, -4.2), (0.6, 5.6, 4.2), "feather", north="feather", south="feather"),
    ]}}}
    # mantello: collo + due lembi che oscillano
    rigs["mantello"] = {"parts": {
        "alto": {"pivot": (0, 0, -3.0), "boxes": [
            B((-5.4, -11, -3.6), (5.4, 0.2, -2.4), "wool"),
            B((-5.4, -11, -3.6), (-4.8, 0.2, 2.4), "wool"),
            B((4.8, -11, -3.6), (5.4, 0.2, 2.4), "wool"),
            B((-5.6, -1.6, -3.8), (5.6, 1.0, 3.0), "fur"),
            B((-1.0, -2.6, 3.0), (1.0, -0.4, 3.6), "gold"),
            B((-5.6, -1.0, -3.8), (5.6, 0.0, -2.2), "leather_dark"),
        ]},
        "basso": {"pivot": (0, -11, -3.0), "boxes": [
            B((-5.4, -23, -3.4), (5.4, -11, -2.4), "wool"),
            B((-5.4, -23.6, -3.6), (5.4, -22.2, -2.2), "leather_dark"),
        ]}}}
    # faretra con frecce
    rigs["faretra"] = {"parts": {"faretra": {"pivot": (0, 0, -3.0), "boxes": [
        B((-2.1, -15, -5.4), (2.1, -2, -2.4), "leather", rot=("z", 22.5, (0, -8, -3.5))),
        B((-2.3, -4.2, -5.7), (2.3, -2.6, -2.1), "leather_dark", rot=("z", 22.5, (0, -8, -3.5))),
        B((-0.9, -2.6, -4.6), (0.1, 3.0, -3.8), "wood", rot=("z", 22.5, (0, -8, -3.5))),
        B((-1.4, 2.4, -4.9), (0.6, 4.2, -3.5), "feather", rot=("z", 22.5, (0, -8, -3.5))),
        B((0.3, -2.8, -4.6), (1.3, 2.4, -3.8), "wood", rot=("z", 22.5, (0, -8, -3.5))),
        B((-0.2, 1.8, -4.9), (1.8, 3.6, -3.5), "feather", rot=("z", 22.5, (0, -8, -3.5))),
        B((-4.4, -9, -2.9), (4.4, -7.6, 2.6), "leather_dark", rot=("z", -22.5, (0, -8, 0))),
        B((-2.6, -13, -5.6), (2.6, -12, -2.6), "gold", rot=("z", 22.5, (0, -8, -3.5))),
    ]}}}
    # zaino da viaggio
    rigs["zaino"] = {"parts": {"zaino": {"pivot": (0, 0, -3.0), "boxes": [
        B((-4.0, -15.5, -8.6), (4.0, -2.5, -2.4), "leather"),
        B((-4.2, -4.6, -8.9), (4.2, -1.6, -2.2), "leather_dark"),
        B((-1.0, -6.6, -9.2), (1.0, -4.0, -8.6), "gold"),
        B((-4.8, -11.5, -8.0), (-4.0, -4.5, -3.0), "leather_dark"),
        B((4.0, -11.5, -8.0), (4.8, -4.5, -3.0), "leather_dark"),
        B((-4.8, -1.8, -8.0), (4.8, 1.6, -4.6), "linen", rot=None),
        B((-4.9, -0.2, -8.1), (4.9, 0.4, -4.5), "leather_dark"),
        B((-3.2, -13.6, -2.4), (-2.0, -1.0, 2.6), "leather_dark"),
        B((2.0, -13.6, -2.4), (3.2, -1.0, 2.6), "leather_dark"),
        B((-3.6, -16.4, -8.0), (3.6, -15.5, -3.0), "wood"),
    ]}}}
    return rigs


COSMETIC_SKINS = {"base": {"steel": (172, 178, 190), "trim": (214, 172, 70), "felt": (92, 56, 36), "wool": (96, 64, 52),
                           "feather": (196, 48, 48)}}
COSMETIC_VARIANTS = {
    "cappello": {"felt": (92, 56, 36), "feather": (196, 48, 48)},
    "cappuccio": {"wool": (64, 78, 62)},
    "elmo": {"steel": (170, 176, 188), "feather": (150, 30, 30)},
    "mantello": {"wool": (128, 36, 48)},
    "faretra": {"feather": (230, 226, 210)},
    "zaino": {"wool": (110, 80, 60)},
}


# ------------------------------------------------------------------ posa e anteprima

def horse_pose(phase, speed):
    """Angoli in gradi per pezzo: (rx, rz) e spostamento verticale del corpo in pixel. Stesso calcolo del plugin."""
    amp = 36.0 * speed
    return {
        "gamba_sd": (amp * math.sin(phase), 0), "gamba_pd": (amp * math.sin(phase + math.pi), 0),
        "gamba_ss": (amp * math.sin(phase + math.pi), 0), "gamba_ps": (amp * math.sin(phase), 0),
        "testa": (4.0 * speed * math.sin(2 * phase) + 1.5 * math.sin(phase * 0.5), 0),
        "coda": (8.0 * speed + 5.0 * speed * math.sin(phase * 1.5), 6.0 * math.sin(phase)),
        "corpo": (0, 0),
    }, 0.7 * speed * abs(math.sin(phase))


def rotate_x(p, deg, pivot):
    return rot_axis(p, "x", deg, pivot)


def draw_rig(rig, atlas_img, atlas, size, view_yaw, view_pitch, pose=None, lift=0.0, scale=7.0, base=0.62):
    """Disegna il rig con proiezione ortogonale. Restituisce un'immagine RGBA."""
    pose = pose or {}
    cam_yaw, cam_pitch = math.radians(view_yaw), math.radians(view_pitch)
    quads = []
    for pname, part in rig["parts"].items():
        rx, rz = pose.get(pname, (0, 0))
        pivot = part["pivot"]
        for bi, box in enumerate(part["boxes"]):
            for face in FACES:
                pts = []
                for c in corners(box, face):
                    if box.rot:
                        c = rot_axis(c, box.rot[0], box.rot[1], box.rot[2])
                    if rx:
                        c = rot_axis(c, "x", rx, pivot)
                    if rz:
                        c = rot_axis(c, "z", rz, pivot)
                    c = (c[0], c[1] + lift, c[2])
                    # camera: ruota attorno a Y poi inclina
                    x = c[0] * math.cos(cam_yaw) + c[2] * math.sin(cam_yaw)
                    z = -c[0] * math.sin(cam_yaw) + c[2] * math.cos(cam_yaw)
                    y = c[1]
                    y, z = y * math.cos(cam_pitch) - z * math.sin(cam_pitch), y * math.sin(cam_pitch) + z * math.cos(cam_pitch)
                    pts.append((x, y, z))
                a = np.array(pts[1]) - np.array(pts[0])
                b = np.array(pts[3]) - np.array(pts[0])
                normal = np.cross(a, b)
                n = np.linalg.norm(normal)
                if n < 1e-9:
                    continue
                normal /= n
                if normal[2] <= 0:
                    continue
                quads.append((sum(p[2] for p in pts) / 4, pts, normal, (pname, bi, face)))
    quads.sort(key=lambda q: q[0])
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    light = np.array([-0.4, 0.8, 0.5])
    light /= np.linalg.norm(light)
    for depth, pts, normal, key in quads:
        x, y, w, h = atlas.rects[key]
        tile = atlas_img.crop((x, y, x + w, y + h))
        k = 4
        tile = tile.resize((w * k, h * k), Image.NEAREST)
        arr = np.array(tile).astype(float)
        arr[..., :3] *= 0.55 + 0.45 * max(0.0, float(np.dot(normal, light)))
        tile = Image.fromarray(arr.clip(0, 255).astype("uint8"), "RGBA")
        sp = [(p[0] * scale + size / 2, size * base - p[1] * scale) for p in pts]
        tl, tr, bl = sp[0], sp[1], sp[3]
        m = np.array([[(tr[0] - tl[0]) / (w * k), (bl[0] - tl[0]) / (h * k)],
                      [(tr[1] - tl[1]) / (w * k), (bl[1] - tl[1]) / (h * k)]])
        if abs(np.linalg.det(m)) < 1e-9:
            continue
        inv = np.linalg.inv(m)
        xs, ys = [p[0] for p in sp], [p[1] for p in sp]
        x0, y0 = int(math.floor(min(xs))) - 1, int(math.floor(min(ys))) - 1
        x1, y1 = int(math.ceil(max(xs))) + 1, int(math.ceil(max(ys))) + 1
        bw, bh = max(1, x1 - x0), max(1, y1 - y0)
        ox, oy = x0 - tl[0], y0 - tl[1]
        coeffs = (inv[0, 0], inv[0, 1], inv[0, 0] * ox + inv[0, 1] * oy,
                  inv[1, 0], inv[1, 1], inv[1, 0] * ox + inv[1, 1] * oy)
        warped = tile.transform((bw, bh), Image.AFFINE, coeffs, resample=Image.NEAREST)
        mask = Image.new("L", (bw, bh), 0)
        ImageDraw.Draw(mask).polygon([(p[0] - x0, p[1] - y0) for p in sp], fill=255)
        alpha = Image.fromarray(np.minimum(np.array(mask), np.array(warped.split()[3])).astype("uint8"))
        canvas.paste(warped, (x0, y0), alpha)
    return canvas


def backdrop(w, h, label=None, color=(236, 214, 150)):
    img = Image.new("RGBA", (w, h))
    px = np.zeros((h, w, 4), "uint8")
    top, bottom = np.array((58, 70, 96)), np.array((120, 140, 150))
    for y in range(h):
        px[y, :, :3] = top * (1 - y / h) + bottom * (y / h)
    px[int(h * 0.62):, :, :3] = (82, 98, 64)
    px[..., 3] = 255
    img = Image.fromarray(px, "RGBA")
    if label:
        d = ImageDraw.Draw(img)
        try:
            font = ImageFont.truetype("DejaVuSans-Bold.ttf", 15)
        except OSError:
            font = ImageFont.load_default()
        d.text((12, h - 26), label, fill=color, font=font)
    return img


def preview_horses(out_sheet, out_gif):
    rig = horse_rig(6)
    skins = HORSE_SKINS
    cell = 360
    sheet = Image.new("RGBA", (cell * 4, cell * 2), (0, 0, 0, 255))
    for i, (skin, palette) in enumerate(skins.items()):
        rig = horse_rig(PLUME[skin])
        atlas = Atlas(rig)
        img = render_atlas(rig, atlas, palette, zlib.crc32(skin.encode()))
        pose, lift = horse_pose(0.6, 0.0)
        scene = backdrop(cell, cell, f"VIP {skin.capitalize()}", tuple(palette["trim"]))
        scene.alpha_composite(draw_rig(rig, img, atlas, cell, -128, 14, pose, lift, scale=5.6, base=0.8))
        sheet.alpha_composite(scene, ((i % 4) * cell, (i // 4) * cell))
    sheet.convert("RGB").save(out_sheet)
    # galoppo di un cavallo (Rubino), con la telecamera che gira lentamente
    skin = "rubino"
    rig = horse_rig(PLUME[skin])
    atlas = Atlas(rig)
    img = render_atlas(rig, atlas, skins[skin], zlib.crc32(skin.encode()))
    frames = []
    count = 24
    for f in range(count):
        phase = f / count * 2 * math.pi
        pose, lift = horse_pose(phase, 1.0)
        scene = backdrop(420, 420, "VIP Rubino - al trotto", tuple(skins[skin]["trim"]))
        scene.alpha_composite(draw_rig(rig, img, atlas, 420, -105 - 40 * math.sin(f / count * 2 * math.pi), 12, pose,
                                       lift, scale=6.6, base=0.8))
        frames.append(scene.convert("P", palette=Image.ADAPTIVE))
    frames[0].save(out_gif, save_all=True, append_images=frames[1:], duration=60, loop=0, disposal=2)


def preview_cosmetics(out_sheet):
    rigs = cosmetic_rigs()
    names = list(rigs)
    cell = 300
    sheet = Image.new("RGBA", (cell * 3, cell * 2), (0, 0, 0, 255))
    for i, name in enumerate(names):
        rig = rigs[name]
        palette = {**COSMETIC_SKINS["base"], **COSMETIC_VARIANTS[name]}
        atlas = Atlas(rig)
        img = render_atlas(rig, atlas, palette, 7)
        scene = backdrop(cell, cell, name.capitalize())
        # mini personaggio di riferimento: testa 8x8x8 e corpo, per capire dove sta il cosmetico
        figure = {"parts": {"fig": {"pivot": (0, 0, 0), "boxes": [
            B((-4, -8, -4), (4, 0, 4), "fur", south="fur"),
            B((-4, -20, -2), (4, -8, 2), "linen"),
            B((-4, -32, -2), (-0.1, -20, 2), "wool"), B((0.1, -32, -2), (4, -20, 2), "wool"),
        ]}}}
        fatlas = Atlas(figure)
        fimg = render_atlas(figure, fatlas, {}, 3)
        yaw = 28 if name in ("cappello", "cappuccio", "elmo") else 205
        dummy = draw_rig(figure, fimg, fatlas, cell, yaw, 10, scale=8.0, base=0.5)
        scene.alpha_composite(dummy)
        scene.alpha_composite(draw_rig(rig, img, atlas, cell, yaw, 10, scale=8.0, base=0.5))
        sheet.alpha_composite(scene, ((i % 3) * cell, (i // 3) * cell))
    sheet.convert("RGB").save(out_sheet)


def build(preview_dir=None):
    """Scrive modelli, texture e definizioni nel resource pack."""
    pivots = {}
    for skin, palette in HORSE_SKINS.items():
        horse = horse_rig(PLUME[skin])
        write_rig("cavallo", horse, {skin: palette})
        pivots["cavallo"] = {k: v["pivot"] for k, v in horse["parts"].items()}
    for name, rig in cosmetic_rigs().items():
        write_rig(f"cosm_{name}", rig, {"base": {**COSMETIC_SKINS["base"], **COSMETIC_VARIANTS[name]}},
                  3.0 if name in ("mantello", "faretra", "zaino") else 0.0)
        pivots[f"cosm_{name}"] = {k: v["pivot"] for k, v in rig["parts"].items()}
    lines = ["# Generato da tools/rig3d.py: perni (in pixel) dei pezzi di ogni modello 3D. Non modificare a mano."]
    for rig_id, parts in pivots.items():
        lines.append(f"{rig_id}:")
        for part, (x, y, z) in parts.items():
            lines.append(f"  {part}: [{x}, {y}, {z}]")
    (ROOT / "scirocca-core" / "src" / "main" / "resources" / "rig3d.yml").write_text("\n".join(lines) + "\n", encoding="utf-8")
    # sella trasparente: la sella vera del cavallo invisibile non deve vedersi
    blank = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for layer in ("horse_saddle", "donkey_saddle"):
        path = ASSETS / "textures" / "entity" / "equipment" / layer / "trasparente.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        blank.save(path)
    write_json(ASSETS / "equipment" / "trasparente.json", {"layers": {
        "horse_saddle": [{"texture": "scirocca:trasparente"}],
        "donkey_saddle": [{"texture": "scirocca:trasparente"}]}})


if __name__ == "__main__":
    build()
    out = ROOT / "anteprime"
    out.mkdir(exist_ok=True)
    preview_horses(out / "anteprima-cavalli-3d.png", out / "anteprima-cavallo-3d.gif")
    preview_cosmetics(out / "anteprima-cosmetici-3d.png")
    print("fatto")
