#!/usr/bin/env python3
"""Modelli 3D medievali per la resource pack di Scirocca.

Genera (dalla radice del progetto, serve Pillow e numpy):
  - la texture a tessere  assets/scirocca/textures/item/medievale.png
  - i modelli 3D          assets/scirocca/models/item/*.json
  - le definizioni degli oggetti: spade di legno e ferro, scudo, arco e armature di ferro
    sostituiscono quelli di Minecraft; moneta, lingotto e sacchetto sono oggetti di Scirocca
  - le texture indossate dell'armatura di ferro (stile medievale)

    python3 tools/medievale.py                   # riscrive i file della pack
    python3 tools/medievale.py --anteprima a.png # in piu' salva una scheda di anteprima

Tutti i modelli sono scatole (cuboidi) con una tessera della texture ciascuna.
"""
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent / "resource-pack" / "assets"
SC = ROOT / "scirocca"
MC = ROOT / "minecraft"
TEX = "scirocca:item/medievale"
ATLAS = 64  # larghezza della texture a tessere (4 colonne da 16)
ATLAS_H = 128  # altezza (8 righe)

# ------------------------------------------------------------------ tessere

TILES = ["lama", "acciaio", "ferro_scuro", "ottone", "cuoio", "legno_chiaro", "legno_scuro", "rosso",
         "oro", "corda", "lama_legno", "argento", "moneta", "lingotto", "tela", "borchia", "cuoio_liscio",
         "lama_diamante", "diamante", "pietra", "carbone", "carbone_vegetale", "ferro_grezzo", "oro_grezzo",
         "rame_grezzo", "lingotto_ferro", "lingotto_oro", "lingotto_rame", "smeraldo", "lapislazzuli",
         "polvere_rossa"]


EXTRA_TILES = {"pietra", "carbone", "carbone_vegetale", "ferro_grezzo", "oro_grezzo", "rame_grezzo", "lingotto_ferro",
               "lingotto_oro", "lingotto_rame", "smeraldo", "lapislazzuli", "polvere_rossa"}


def tile_region(name):
    index = TILES.index(name)
    column, row = index % 4, index // 4
    return [column * 16, row * 16, column * 16 + 16, row * 16 + 16]


def json_uv(region):
    """Minecraft ignora texture_size: le uv dei modelli sono sempre nello spazio 0-16 dell'intera texture."""
    x0, y0, x1, y1 = region
    return [round(x0 * 16 / ATLAS, 4), round(y0 * 16 / ATLAS_H, 4), round(x1 * 16 / ATLAS, 4), round(y1 * 16 / ATLAS_H, 4)]


def _noise(seed):
    return random.Random(seed)


def _fill(image, base, spread, seed, vertical=False, streak=0):
    rng = _noise(seed)
    for y in range(16):
        for x in range(16):
            delta = rng.randint(-spread, spread)
            if streak:
                delta += (x if vertical else y) % streak * 2 - streak
            image.putpixel((x, y), tuple(max(0, min(255, c + delta)) for c in base) + (255,))


def make_tile(name):
    if name in EXTRA_TILES:
        return make_extra_tile(name)
    image = Image.new("RGBA", (16, 16))
    px = image.putpixel
    if name == "lama":
        # profilo: filo chiaro, smusso, scanalatura scura al centro
        profile = [214, 204, 186, 168, 150, 126, 110, 100, 100, 110, 126, 150, 168, 186, 204, 214]
        rng = _noise(1)
        for y in range(16):
            for x in range(16):
                v = profile[x] + rng.randint(-5, 5) + (6 if y < 3 else 0)
                px((x, y), (v, v + 4, v + 12, 255))
    elif name == "acciaio":
        _fill(image, (156, 162, 174), 9, 2, vertical=True, streak=4)
        d = ImageDraw.Draw(image)
        d.line([(0, 0), (15, 0)], fill=(206, 212, 222, 255))
        d.line([(0, 15), (15, 15)], fill=(96, 100, 112, 255))
    elif name == "ferro_scuro":
        _fill(image, (84, 88, 98), 8, 3, vertical=True, streak=3)
    elif name == "ottone":
        _fill(image, (176, 138, 56), 10, 4)
        d = ImageDraw.Draw(image)
        d.line([(0, 0), (15, 0)], fill=(224, 188, 96, 255))
        d.line([(0, 15), (15, 15)], fill=(110, 82, 30, 255))
    elif name == "cuoio":
        _fill(image, (112, 74, 44), 9, 5, streak=4)
        d = ImageDraw.Draw(image)
        for y in (3, 7, 11, 15):
            d.line([(0, y), (15, y)], fill=(70, 44, 24, 255))
    elif name == "legno_chiaro":
        _fill(image, (176, 132, 78), 8, 6, vertical=True, streak=5)
        d = ImageDraw.Draw(image)
        for x in (5, 10):
            d.line([(x, 0), (x, 15)], fill=(112, 78, 40, 255))
    elif name == "legno_scuro":
        _fill(image, (104, 70, 40), 8, 7, vertical=True, streak=5)
        d = ImageDraw.Draw(image)
        d.line([(7, 0), (7, 15)], fill=(64, 40, 22, 255))
    elif name == "rosso":
        _fill(image, (150, 36, 36), 7, 8, vertical=True, streak=4)
        d = ImageDraw.Draw(image)
        d.rectangle([0, 0, 15, 15], outline=(106, 22, 24, 255))
    elif name == "oro":
        _fill(image, (232, 182, 52), 9, 9)
        d = ImageDraw.Draw(image)
        d.line([(0, 0), (15, 0)], fill=(255, 226, 120, 255))
        d.line([(0, 15), (15, 15)], fill=(160, 112, 20, 255))
    elif name == "corda":
        _fill(image, (206, 190, 150), 8, 10, vertical=True, streak=2)
    elif name == "lama_legno":
        profile = [150, 140, 130, 120, 112, 104, 98, 94, 94, 98, 104, 112, 120, 130, 140, 150]
        rng = _noise(11)
        for y in range(16):
            for x in range(16):
                v = profile[x] + rng.randint(-5, 5)
                px((x, y), (min(255, v + 44), min(255, v + 8), max(0, v - 52), 255))
    elif name == "argento":
        _fill(image, (206, 210, 220), 6, 12)
    elif name == "moneta":
        _fill(image, (232, 182, 52), 8, 13)
        d = ImageDraw.Draw(image)
        d.ellipse([1, 1, 14, 14], outline=(160, 112, 20, 255))
        d.ellipse([3, 3, 12, 12], outline=(255, 226, 120, 255))
        d.rectangle([7, 4, 8, 11], fill=(190, 138, 30, 255))
        d.rectangle([4, 7, 11, 8], fill=(190, 138, 30, 255))
    elif name == "lingotto":
        _fill(image, (236, 190, 60), 8, 14)
        d = ImageDraw.Draw(image)
        d.rectangle([2, 3, 13, 12], outline=(170, 120, 24, 255))
        d.line([(4, 5), (11, 5)], fill=(255, 232, 130, 255))
        d.line([(4, 10), (11, 10)], fill=(170, 120, 24, 255))
        d.rectangle([6, 6, 9, 9], fill=(206, 154, 36, 255))
    elif name == "tela":
        _fill(image, (130, 98, 62), 8, 15, streak=3)
    elif name == "cuoio_liscio":
        _fill(image, (118, 80, 48), 7, 17)
        d = ImageDraw.Draw(image)
        d.line([(0, 15), (15, 15)], fill=(78, 50, 28, 255))
    elif name == "lama_diamante":
        # come la lama di ferro, ma azzurro diamante con la scanalatura piu' scura
        profile = [214, 204, 186, 168, 150, 126, 110, 100, 100, 110, 126, 150, 168, 186, 204, 214]
        rng = _noise(21)
        for y in range(16):
            for x in range(16):
                v = profile[x] + rng.randint(-5, 5) + (6 if y < 3 else 0)
                px((x, y), (max(0, v - 130 + 40), min(255, v - 20 + 30), min(255, v + 10 + 20), 255))
    elif name == "diamante":
        _fill(image, (96, 214, 224), 10, 22, vertical=True, streak=4)
        d = ImageDraw.Draw(image)
        d.line([(0, 0), (15, 0)], fill=(200, 250, 255, 255))
        d.line([(0, 15), (15, 15)], fill=(40, 140, 160, 255))
    elif name == "borchia":
        _fill(image, (96, 100, 112), 6, 16)
        d = ImageDraw.Draw(image)
        d.ellipse([3, 3, 12, 12], fill=(206, 212, 222, 255), outline=(60, 62, 70, 255))
    return image


def _speckle(image, color, count, seed):
    rng = _noise(seed)
    for _ in range(count):
        x, y = rng.randint(1, 14), rng.randint(1, 14)
        image.putpixel((x, y), color + (255,))
        if rng.random() < 0.5 and x < 15:
            image.putpixel((x + 1, y), color + (255,))


def _ingot_tile(image, base, light, dark):
    _fill(image, base, 8, 31)
    d = ImageDraw.Draw(image)
    d.rectangle([2, 3, 13, 12], outline=dark + (255,))
    d.line([(4, 5), (11, 5)], fill=light + (255,))
    d.line([(4, 10), (11, 10)], fill=dark + (255,))
    d.rectangle([6, 6, 9, 9], fill=tuple(int(c * 0.88) for c in base) + (255,))


def make_extra_tile(name):
    image = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(image)
    if name == "pietra":
        _fill(image, (126, 126, 130), 10, 41, streak=3)
        d.line([(2, 4), (8, 6)], fill=(84, 84, 90, 255))
        d.line([(9, 11), (14, 9)], fill=(84, 84, 90, 255))
        _speckle(image, (170, 170, 176), 10, 42)
    elif name == "carbone":
        _fill(image, (34, 34, 40), 7, 43)
        _speckle(image, (96, 98, 110), 14, 44)
        d.line([(0, 0), (15, 0)], fill=(70, 72, 84, 255))
    elif name == "carbone_vegetale":
        _fill(image, (56, 44, 42), 7, 45, vertical=True, streak=4)
        _speckle(image, (110, 90, 82), 10, 46)
        d.line([(3, 0), (3, 15)], fill=(32, 26, 26, 255))
        d.line([(10, 0), (10, 15)], fill=(32, 26, 26, 255))
    elif name == "ferro_grezzo":
        _fill(image, (122, 114, 108), 9, 47)
        _speckle(image, (224, 168, 128), 22, 48)
    elif name == "oro_grezzo":
        _fill(image, (122, 114, 108), 9, 49)
        _speckle(image, (252, 222, 70), 24, 50)
    elif name == "rame_grezzo":
        _fill(image, (122, 114, 108), 9, 51)
        _speckle(image, (214, 112, 64), 18, 52)
        _speckle(image, (84, 188, 150), 6, 53)
    elif name == "lingotto_ferro":
        _ingot_tile(image, (206, 210, 220), (248, 250, 255), (120, 126, 140))
    elif name == "lingotto_oro":
        _ingot_tile(image, (240, 194, 60), (255, 238, 140), (170, 120, 24))
    elif name == "lingotto_rame":
        _ingot_tile(image, (210, 118, 74), (250, 178, 130), (130, 66, 38))
    elif name == "smeraldo":
        _fill(image, (38, 188, 92), 10, 54, vertical=True, streak=3)
        d.line([(0, 0), (15, 0)], fill=(190, 255, 210, 255))
        d.line([(0, 15), (15, 15)], fill=(18, 110, 52, 255))
        d.line([(4, 3), (4, 12)], fill=(120, 240, 160, 255))
    elif name == "lapislazzuli":
        _fill(image, (36, 66, 168), 12, 55)
        _speckle(image, (206, 224, 255), 12, 56)
        d.line([(0, 15), (15, 15)], fill=(20, 36, 110, 255))
    elif name == "polvere_rossa":
        _fill(image, (190, 22, 22), 10, 57)
        _speckle(image, (255, 96, 70), 20, 58)
    return image


def build_atlas():
    atlas = Image.new("RGBA", (ATLAS, ATLAS_H), (0, 0, 0, 0))
    for name in TILES:
        left, top, _, _ = tile_region(name)
        atlas.paste(make_tile(name), (left, top))
    return atlas


# ------------------------------------------------------------------ elementi

GLOBAL_ANGLE = -45  # le armi disegnate in piedi vengono girate in diagonale, come gli sprite


def _rot(angle, x, y):
    c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
    return c * x - s * y, s * x + c * y


def box(x0, y0, z0, x1, y1, z1, tile, sides=None, spin=0, pivot=None, diagonal=False):
    """Una scatola. {tile} e' la tessera di tutte le facce; {sides} ne cambia alcune.
    Con {diagonal} tutta l'arma viene girata di -45 gradi attorno al centro (8,8); {spin} e' una rotazione
    in piu' della sola scatola attorno a {pivot} (centro della scatola se omesso), multiplo di 22,5."""
    faces = {}
    for face in ("north", "south", "east", "west", "up", "down"):
        name = (sides or {}).get(face, tile)
        if name is None:
            continue
        faces[face] = {"uv": json_uv(tile_region(name)), "texture": "#0"}
    element = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}
    angle = spin + (GLOBAL_ANGLE if diagonal else 0)
    if angle:
        if diagonal:
            local = pivot or ((x0 + x1) / 2, (y0 + y1) / 2)
            # composizione di due rotazioni piane: una sola rotazione di (spin + globale) attorno a un punto
            total = spin + GLOBAL_ANGLE
            ct, st = math.cos(math.radians(total)), math.sin(math.radians(total))
            lx, ly = local
            cx, cy = 8.0, 8.0
            ax, ay = _rot(spin, lx, ly)
            # traslazione t = Cg + R(g) (Cl - R(a) Cl - Cg)
            dx, dy = lx - ax - cx, ly - ay - cy
            gx, gy = _rot(GLOBAL_ANGLE, dx, dy)
            tx, ty = cx + gx, cy + gy
            # punto fisso: (I - A) p = t
            m00, m01, m10, m11 = 1 - ct, st, -st, 1 - ct
            det = m00 * m11 - m01 * m10
            if abs(det) < 1e-9:
                origin = [cx, cy]
            else:
                origin = [(tx * m11 - m01 * ty) / det, (m00 * ty - m10 * tx) / det]
        else:
            origin = list(pivot or ((x0 + x1) / 2, (y0 + y1) / 2))
        element["rotation"] = {"angle": total if diagonal else angle, "axis": "z",
                               "origin": [round(origin[0], 4), round(origin[1], 4), 8]}
    return element


def model(elements, display, light="front"):
    return {"textures": {"0": TEX, "particle": TEX},
            "gui_light": light, "elements": elements, "display": display}


# ------------------------------------------------------------------ transformazioni di visualizzazione

HAND_SWORD = {
    "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]},
    "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13],
                              "scale": [0.68, 0.68, 0.68]},
    "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13],
                             "scale": [0.68, 0.68, 0.68]},
    "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
}

HAND_BOW = {
    "thirdperson_righthand": {"rotation": [-80, 260, -40], "translation": [-1, -2, 2.5],
                              "scale": [0.9, 0.9, 0.9]},
    "thirdperson_lefthand": {"rotation": [-80, -280, 40], "translation": [-1, -2, 2.5],
                             "scale": [0.9, 0.9, 0.9]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13],
                              "scale": [0.68, 0.68, 0.68]},
    "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13],
                             "scale": [0.68, 0.68, 0.68]},
    "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
}

# Oggetti "da blocco": stessi valori dei blocchi di Minecraft.
BLOCKLIKE = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 13, 0], "scale": [1, 1, 1]},
}

# Scudo, tenuto come uno scudo: la faccia decorata davanti, in piedi, vicino al corpo (rotazione [90,0,180] in terza
# persona: senza, il piatto restava orizzontale e sporgeva in avanti come un vassoio). Destra e sinistra uguali.
_SHIELD_BASE = {
    "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
}
_TP = {"rotation": [90, 0, 180], "translation": [0, 5, 1], "scale": [0.9, 0.9, 0.9]}
_FP = {"rotation": [0, 180, 0], "translation": [0, 3, 0], "scale": [0.8, 0.8, 0.8]}
_FP_BLOCK = {"rotation": [0, 180, 0], "translation": [0, 7, 0], "scale": [0.9, 0.9, 0.9]}
SHIELD_DISPLAY = {**_SHIELD_BASE, "thirdperson_righthand": _TP, "thirdperson_lefthand": _TP,
                  "firstperson_righthand": _FP, "firstperson_lefthand": _FP}
SHIELD_BLOCK_DISPLAY = {**_SHIELD_BASE, "thirdperson_righthand": _TP, "thirdperson_lefthand": _TP,
                        "firstperson_righthand": _FP_BLOCK, "firstperson_lefthand": _FP_BLOCK}


# ------------------------------------------------------------------ armi

def sword_wood():
    d = True
    sides = {"east": "legno_chiaro", "west": "legno_chiaro", "up": "legno_chiaro", "down": "legno_scuro"}
    return [
        box(7.1, -1.6, 7.1, 8.9, 0.2, 8.9, "ottone", diagonal=d),                           # pomo
        box(7.3, 0.2, 7.3, 8.7, 4.4, 8.7, "cuoio", diagonal=d),                            # impugnatura
        box(3.8, 4.4, 7.0, 12.2, 5.6, 9.0, "legno_scuro", diagonal=d),                      # elsa
        box(3.2, 4.2, 7.1, 3.8, 5.8, 8.9, "ottone", diagonal=d),
        box(12.2, 4.2, 7.1, 12.8, 5.8, 8.9, "ottone", diagonal=d),
        box(7.0, 5.6, 7.5, 9.0, 10.4, 8.5, "lama_legno", sides=sides, diagonal=d),
        box(7.1, 10.4, 7.55, 8.9, 14.0, 8.45, "lama_legno", sides=sides, diagonal=d),
        box(7.35, 14.0, 7.7, 8.65, 16.0, 8.3, "lama_legno", sides=sides, diagonal=d),
        box(7.6, 16.0, 7.8, 8.4, 17.2, 8.2, "lama_legno", sides=sides, diagonal=d),
        box(6.9, 6.2, 7.4, 9.1, 6.8, 8.6, "cuoio", diagonal=d),                              # legatura
    ]


def sword_iron():
    d = True
    sides = {"east": "argento", "west": "argento", "up": "argento", "down": "ferro_scuro"}
    return [
        box(6.8, -2.0, 6.8, 9.2, 0.2, 9.2, "ottone", diagonal=d),                           # pomo
        box(7.2, 0.2, 7.2, 8.8, 4.8, 8.8, "cuoio", diagonal=d),                             # impugnatura
        box(3.4, 4.8, 6.7, 12.6, 6.0, 9.3, "ferro_scuro", diagonal=d),                      # elsa
        box(2.8, 4.2, 7.0, 3.4, 5.6, 9.0, "acciaio", diagonal=d),                           # volute
        box(12.6, 4.2, 7.0, 13.2, 5.6, 9.0, "acciaio", diagonal=d),
        box(7.3, 5.9, 6.9, 8.7, 6.5, 9.1, "ottone", diagonal=d),                            # fregio
        box(6.9, 6.0, 7.35, 9.1, 10.0, 8.65, "lama", sides=sides, diagonal=d),              # lama a scalini sottili
        box(7.0, 10.0, 7.4, 9.0, 13.4, 8.6, "lama", sides=sides, diagonal=d),
        box(7.2, 13.4, 7.5, 8.8, 16.2, 8.5, "lama", sides=sides, diagonal=d),
        box(7.5, 16.2, 7.7, 8.5, 17.6, 8.3, "lama", sides=sides, diagonal=d),
        box(7.7, 17.6, 7.85, 8.3, 18.4, 8.15, "lama", sides=sides, diagonal=d),
    ]


def sword_diamond():
    d = True
    sides = {"east": "diamante", "west": "diamante", "up": "diamante", "down": "ferro_scuro"}
    return [
        box(6.8, -2.0, 6.8, 9.2, 0.2, 9.2, "oro", diagonal=d),                              # pomo
        box(7.2, 0.2, 7.2, 8.8, 4.8, 8.8, "cuoio", diagonal=d),                             # impugnatura
        box(3.4, 4.8, 6.7, 12.6, 6.0, 9.3, "ottone", diagonal=d),                           # elsa dorata
        box(2.8, 4.2, 7.0, 3.4, 5.6, 9.0, "oro", diagonal=d),                               # volute
        box(12.6, 4.2, 7.0, 13.2, 5.6, 9.0, "oro", diagonal=d),
        box(7.3, 5.9, 6.9, 8.7, 6.5, 9.1, "diamante", diagonal=d),                          # gemma
        box(6.9, 6.0, 7.35, 9.1, 10.0, 8.65, "lama_diamante", sides=sides, diagonal=d),
        box(7.0, 10.0, 7.4, 9.0, 13.4, 8.6, "lama_diamante", sides=sides, diagonal=d),
        box(7.2, 13.4, 7.5, 8.8, 16.2, 8.5, "lama_diamante", sides=sides, diagonal=d),
        box(7.5, 16.2, 7.7, 8.5, 17.6, 8.3, "lama_diamante", sides=sides, diagonal=d),
        box(7.7, 17.6, 7.85, 8.3, 18.4, 8.15, "lama_diamante", sides=sides, diagonal=d),
    ]


def shield():
    return [
        box(3, 8, 7, 13, 15, 9, "rosso", sides={"east": "legno_scuro", "west": "legno_scuro", "up": "legno_scuro",
                                                 "down": "legno_scuro", "south": "rosso", "north": "legno_chiaro"}),
        box(3.8, 5, 7, 12.2, 8, 9, "rosso", sides={"east": "legno_scuro", "west": "legno_scuro",
                                                    "down": "legno_scuro", "north": "legno_chiaro"}),
        box(5, 2.8, 7, 11, 5, 9, "rosso", sides={"east": "legno_scuro", "west": "legno_scuro",
                                                  "down": "legno_scuro", "north": "legno_chiaro"}),
        box(6.5, 1.2, 7, 9.5, 2.8, 9, "rosso", sides={"east": "legno_scuro", "west": "legno_scuro",
                                                       "down": "legno_scuro", "north": "legno_chiaro"}),
        box(7.3, 0.2, 7.2, 8.7, 1.2, 8.8, "ferro_scuro"),
        # bordo di ferro
        box(2.6, 15, 6.6, 13.4, 15.9, 9.4, "acciaio"),
        box(2.6, 8, 6.6, 3.4, 15, 9.4, "acciaio"),
        box(12.6, 8, 6.6, 13.4, 15, 9.4, "acciaio"),
        box(3.4, 5, 6.7, 4.2, 8, 9.3, "acciaio"),
        box(11.8, 5, 6.7, 12.6, 8, 9.3, "acciaio"),
        box(4.4, 2.8, 6.7, 5.2, 5, 9.3, "acciaio"),
        box(10.8, 2.8, 6.7, 11.6, 5, 9.3, "acciaio"),
        # croce d'oro e bugna
        box(7.4, 3.2, 9, 8.6, 14.6, 9.25, "oro"),
        box(3.8, 10.8, 9, 12.2, 12, 9.25, "oro"),
        box(6.0, 8.2, 9.2, 10.0, 12.4, 9.6, "ottone"),
        box(6.6, 8.8, 9.5, 9.4, 11.8, 10.4, "argento"),
        # dietro: cinghie e maniglia
        box(5, 9.2, 6.2, 11, 10.2, 7, "cuoio"),
        box(5, 6.0, 6.2, 11, 7.0, 7, "cuoio"),
        box(7.2, 6.8, 5.6, 8.8, 9.6, 6.4, "legno_scuro"),
    ]


def bow(reach):
    """Arco in piedi (poi girato in diagonale): la pancia al centro, le punte piegate verso la corda."""
    d = True
    curve = 2.4
    parts = [box(7.1, 6.2, 7.1, 8.9, 9.8, 8.9, "cuoio", diagonal=d)]       # impugnatura
    tips = []
    for sign in (1, -1):
        for index in range(7):
            t0, t1 = index / 7.0, (index + 1) / 7.0
            y_a = 9.8 + t0 * 6.2
            y_b = 9.8 + t1 * 6.2
            shift = curve * ((t0 + t1) / 2) ** 2
            half = 0.85 - 0.3 * t0
            z = 0.7 - 0.25 * t0
            lo, hi = (y_a, y_b) if sign == 1 else (16 - y_b, 16 - y_a)
            parts.append(box(8 - half + shift, lo, 8 - z, 8 + half + shift, hi, 8 + z, "legno_chiaro",
                             sides={"east": "legno_scuro", "west": "legno_scuro"}, diagonal=d))
        tip_x = 8 + curve
        tip_y = 16.0 if sign == 1 else 0.0
        tips.append((tip_x, tip_y))
        parts.append(box(tip_x - 0.45, (tip_y - 0.2) if sign == 1 else tip_y - 0.2 + 0.0, 7.55,
                         tip_x + 0.45, tip_y + 0.4, 8.45, "ottone", diagonal=d))
    # corda: dritta a riposo, a "V" verso l'arciere quando e' tesa (piccoli cubi lungo il percorso)
    mid_x, mid_y = tips[0][0] + reach, 8.0
    for tip_x, tip_y in tips:
        steps = 12
        for k in range(steps + 1):
            f = k / steps
            x = tip_x + (mid_x - tip_x) * f
            y = tip_y + (mid_y - tip_y) * f
            parts.append(box(x - 0.17, y - 0.17, 7.83, x + 0.17, y + 0.17, 8.17, "corda", diagonal=d))
    return parts


# ------------------------------------------------------------------ armature (simmetriche davanti/dietro)

def helmet():
    return [
        box(4.5, 2, 4.8, 11.5, 8, 11.2, "acciaio"),
        box(4.2, 5.2, 4.4, 11.8, 6.4, 11.6, "ferro_scuro"),                # fascia
        box(5.0, 8, 5.4, 11.0, 11.4, 10.6, "acciaio"),
        box(6.0, 11.4, 6.4, 10.0, 12.8, 9.6, "acciaio"),
        box(7.5, 12.4, 5.0, 8.5, 14, 11, "ottone"),                         # cresta
        box(7.4, 2.4, 4.2, 8.6, 7.2, 4.6, "argento"),                       # nasale davanti
        box(7.4, 2.4, 11.4, 8.6, 7.2, 11.8, "argento"),
        box(3.6, 2, 5.4, 4.5, 6.2, 10.6, "ferro_scuro"),                    # guanciali
        box(11.5, 2, 5.4, 12.4, 6.2, 10.6, "ferro_scuro"),
        box(5.2, 6.6, 4.3, 6.6, 7.4, 4.7, "borchia"), box(9.4, 6.6, 4.3, 10.8, 7.4, 4.7, "borchia"),
        box(5.2, 6.6, 11.3, 6.6, 7.4, 11.7, "borchia"), box(9.4, 6.6, 11.3, 10.8, 7.4, 11.7, "borchia"),
    ]


def chestplate():
    return [
        box(4, 3.4, 5.4, 12, 12, 10.6, "acciaio"),
        box(7.5, 3.8, 5.1, 8.5, 11.6, 5.4, "argento"), box(7.5, 3.8, 10.6, 8.5, 11.6, 10.9, "argento"),
        box(4.4, 2.2, 5.6, 11.6, 3.4, 10.4, "cuoio"),                       # cintura
        box(7.2, 2.1, 5.3, 8.8, 3.5, 5.6, "ottone"), box(7.2, 2.1, 10.4, 8.8, 3.5, 10.7, "ottone"),
        box(4.8, 0.8, 5.8, 11.2, 2.2, 10.2, "ferro_scuro"),                 # falde
        box(5.0, 12, 6.2, 11, 13.2, 9.8, "ferro_scuro"),                    # gorgiera
        box(0.8, 9.6, 5, 4.4, 12.4, 11, "acciaio"), box(11.6, 9.6, 5, 15.2, 12.4, 11, "acciaio"),     # spalline
        box(1.2, 8.2, 5.4, 4.0, 9.6, 10.6, "ferro_scuro"), box(12, 8.2, 5.4, 14.8, 9.6, 10.6, "ferro_scuro"),
        box(1.6, 6.0, 5.8, 3.6, 8.2, 10.2, "tela"), box(12.4, 6.0, 5.8, 14.4, 8.2, 10.2, "tela"),        # maniche di maglia
        box(2.0, 11.9, 6.8, 3.2, 12.5, 9.2, "borchia"), box(12.8, 11.9, 6.8, 14, 12.5, 9.2, "borchia"),
    ]


def leggings():
    parts = [box(3.4, 12, 5.6, 12.6, 13.8, 10.4, "cuoio"),
             box(7.4, 11.9, 5.3, 8.6, 13.9, 5.6, "ottone"), box(7.4, 11.9, 10.4, 8.6, 13.9, 10.7, "ottone")]
    for left in (3.6, 8.4):
        right = left + 4.0
        parts += [
            box(left, 6.8, 5.8, right, 12, 10.2, "acciaio"),                # coscia
            box(left - 0.3, 5.2, 5.4, right + 0.3, 6.8, 10.6, "argento"),   # ginocchio
            box(left + 0.2, 1.2, 6.0, right - 0.2, 5.2, 10.0, "ferro_scuro"),  # schiniere
            box(left + 1.4, 6.9, 5.5, left + 2.6, 11.8, 5.8, "ferro_scuro"),
        ]
    return parts


def boots():
    parts = []
    for left in (3.4, 8.6):
        right = left + 4.0
        parts += [
            box(left + 0.3, 4.2, 6.0, right - 0.3, 9, 10.0, "ferro_scuro"),          # gambale
            box(left, 2, 4.4, right, 4.4, 11.6, "acciaio"),                           # piede
            box(left + 0.2, 4.0, 5.6, right - 0.2, 5.0, 10.4, "cuoio"),               # cinturino
            box(left + 1.4, 4.1, 5.4, left + 2.6, 5.0, 5.7, "ottone"),
            box(left, 1.4, 3.8, right, 2, 12.2, "ferro_scuro"),                       # suola
        ]
    return parts


# ------------------------------------------------------------------ oggetti di Scirocca

def coin():
    return [
        box(5, 6, 7.5, 11, 10, 8.5, "moneta", sides={"east": "oro", "west": "oro", "up": "oro", "down": "oro"}),
        box(6, 5, 7.5, 10, 11, 8.5, "moneta", sides={"east": "oro", "west": "oro", "up": "oro", "down": "oro"}),
        box(5.4, 5.4, 7.5, 10.6, 10.6, 8.5, "moneta", sides={"east": "oro", "west": "oro", "up": "oro", "down": "oro"}),
    ]


def ingot():
    return [
        box(3, 4, 5.5, 13, 8, 10.5, "lingotto", sides={"up": "oro", "down": "oro", "east": "oro", "west": "oro"}),
        box(4.2, 8, 6.2, 11.8, 9.6, 9.8, "oro", sides={"south": "lingotto", "north": "lingotto"}),
    ]


def pouch():
    smooth = "cuoio_liscio"
    return [
        box(5.0, 1.5, 5.0, 11.0, 2.5, 11.0, smooth),
        box(4.0, 2.5, 4.0, 12.0, 4.0, 12.0, smooth),
        box(3.4, 4.0, 3.4, 12.6, 6.0, 12.6, smooth),
        box(4.0, 6.0, 4.0, 12.0, 7.5, 12.0, smooth),
        box(5.0, 7.5, 5.0, 11.0, 9.0, 11.0, smooth),
        box(6.4, 9.0, 6.4, 9.6, 10.4, 9.6, smooth),
        box(5.6, 10.0, 5.6, 10.4, 10.9, 10.4, "corda"),
        box(5.2, 10.9, 5.2, 10.8, 12.2, 10.8, smooth),
        box(6.2, 12.0, 6.2, 9.8, 12.8, 9.8, "oro"),
    ]


# ------------------------------------------------------------------ piccone, ascia e materiali

def _handle(wood="legno_scuro", bright="legno_chiaro"):
    sides = {"east": bright, "west": bright, "up": bright, "down": wood}
    d = True
    return [
        box(6.8, -2.2, 6.8, 9.2, 0.4, 9.2, "ottone", diagonal=d),                             # pomo
        box(7.1, 0.4, 7.1, 8.9, 4.8, 8.9, "cuoio", diagonal=d),                              # impugnatura
        box(7.2, 4.8, 7.3, 8.8, 12.8, 8.7, wood, sides=sides, diagonal=d),                    # manico
        box(6.9, 5.0, 6.95, 9.1, 5.7, 9.05, "cuoio", diagonal=d),                            # legatura
    ]


def pickaxe(head, edge, bright):
    d = True
    sides = {"east": bright, "west": bright, "up": bright, "down": edge}
    return _handle() + [
        box(6.6, 12.0, 6.9, 9.4, 14.2, 9.1, "ferro_scuro", diagonal=d),                      # bocchetta
        box(5.0, 13.0, 7.1, 11.0, 15.0, 8.9, head, sides=sides, diagonal=d),                 # testa centrale
        box(3.2, 12.2, 7.2, 5.0, 14.4, 8.8, head, sides=sides, diagonal=d),                  # bracci che scendono
        box(11.0, 12.2, 7.2, 12.8, 14.4, 8.8, head, sides=sides, diagonal=d),
        box(2.0, 10.6, 7.3, 3.4, 12.8, 8.7, head, sides=sides, diagonal=d),
        box(12.6, 10.6, 7.3, 14.0, 12.8, 8.7, head, sides=sides, diagonal=d),
        box(1.4, 9.0, 7.45, 2.4, 11.0, 8.55, edge, diagonal=d),                              # punte
        box(13.6, 9.0, 7.45, 14.6, 11.0, 8.55, edge, diagonal=d),
        box(6.9, 14.9, 7.4, 9.1, 15.5, 8.6, "ottone", diagonal=d),                           # fregio
    ]


def axe(head, edge, bright):
    d = True
    sides = {"east": bright, "west": bright, "up": bright, "down": edge}
    return _handle() + [
        box(6.6, 10.6, 6.9, 9.4, 14.6, 9.1, "ferro_scuro", diagonal=d),                      # bocchetta
        box(9.4, 11.2, 7.25, 12.2, 15.2, 8.75, head, sides=sides, diagonal=d),                # corpo della lama
        box(12.2, 9.8, 7.4, 13.6, 16.8, 8.6, edge, sides={"east": edge, "west": edge}, diagonal=d),  # filo
        box(13.6, 10.4, 7.5, 14.2, 16.0, 8.5, edge, diagonal=d),
        box(5.0, 11.6, 7.15, 6.6, 14.0, 8.85, "ferro_scuro", diagonal=d),                    # dorso
        box(6.9, 14.6, 7.4, 9.1, 15.4, 8.6, "ottone", diagonal=d),
    ]


def lump(tile, light=None):
    top = {"up": light or tile}
    return [
        box(3.4, 2.6, 4.0, 9.4, 8.2, 9.8, tile, sides=top),
        box(8.0, 2.6, 6.0, 13.0, 7.2, 11.6, tile, sides=top),
        box(5.2, 7.0, 6.4, 10.6, 11.6, 11.8, tile, sides=top),
        box(7.2, 5.8, 3.6, 11.6, 9.6, 8.4, tile, sides=top),
        box(2.8, 2.6, 8.4, 6.8, 5.8, 12.4, tile, sides=top),
    ]


def ingot_of(tile):
    return [
        box(3, 3.5, 5.5, 13, 7, 10.5, tile),
        box(4.2, 7, 6.3, 11.8, 8.8, 9.7, tile),
    ]


def diamond_gem(tile, light):
    return [
        box(6.6, 1.8, 6.9, 9.4, 3.2, 9.1, tile),
        box(5.4, 3.2, 6.7, 10.6, 5.2, 9.3, tile),
        box(4.0, 5.2, 6.5, 12.0, 8.2, 9.5, tile),
        box(3.0, 8.2, 6.5, 13.0, 10.0, 9.5, tile, sides={"up": light}),
        box(4.6, 10.0, 6.6, 11.4, 11.6, 9.4, light),
        box(6.0, 11.6, 6.8, 10.0, 12.4, 9.2, light),
    ]


def emerald_gem():
    return [
        box(5.6, 2.2, 6.8, 10.4, 3.4, 9.2, "smeraldo"),
        box(4.6, 3.4, 6.6, 11.4, 12.6, 9.4, "smeraldo"),
        box(5.6, 12.6, 6.8, 10.4, 13.8, 9.2, "smeraldo"),
        box(6.4, 5.0, 9.4, 9.6, 11.0, 9.7, "smeraldo", sides={"south": "diamante"}),
    ]


def lapis_nugget():
    return [
        box(3.6, 2.4, 4.4, 8.6, 6.6, 9.4, "lapislazzuli"),
        box(7.8, 2.4, 6.4, 12.6, 5.8, 11.2, "lapislazzuli"),
        box(5.2, 6.4, 6.0, 9.8, 10.2, 10.6, "lapislazzuli"),
        box(9.0, 5.4, 4.0, 12.4, 8.4, 7.4, "lapislazzuli"),
    ]


def redstone_pile():
    t = "polvere_rossa"
    return [
        box(3.0, 1.6, 4.0, 8.0, 3.0, 8.4, t),
        box(7.0, 1.6, 6.0, 13.0, 3.4, 10.8, t),
        box(4.4, 1.6, 8.0, 9.4, 3.8, 12.2, t),
        box(5.8, 3.0, 6.2, 9.4, 5.2, 9.2, t),
        box(8.6, 3.2, 8.0, 11.6, 4.6, 10.6, t),
        box(9.4, 1.6, 3.4, 12.6, 2.8, 6.8, t),
    ]


TOOL_HEADS = {
    "wooden": ("legno_chiaro", "legno_scuro", "legno_chiaro"),
    "stone": ("pietra", "ferro_scuro", "pietra"),
    "iron": ("argento", "acciaio", "argento"),
    "golden": ("oro", "ottone", "oro"),
    "diamond": ("diamante", "lama_diamante", "diamante"),
}


# ------------------------------------------------------------------ definizioni degli oggetti

def item_def(name, namespace="scirocca"):
    return {"model": {"type": "minecraft:model", "model": f"{namespace}:item/{name}"}}


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


MODELS = {
    "spada_legno": (sword_wood, HAND_SWORD, "front"),
    "spada_ferro": (sword_iron, HAND_SWORD, "front"),
    "spada_diamante": (sword_diamond, HAND_SWORD, "front"),
    "scudo": (shield, SHIELD_DISPLAY, "front"),
    "scudo_parata": (shield, SHIELD_BLOCK_DISPLAY, "front"),
    "arco": (lambda: bow(0), HAND_BOW, "front"),
    "arco_teso_0": (lambda: bow(0.8), HAND_BOW, "front"),
    "arco_teso_1": (lambda: bow(1.9), HAND_BOW, "front"),
    "arco_teso_2": (lambda: bow(3.0), HAND_BOW, "front"),
    "elmo_ferro": (helmet, BLOCKLIKE, "side"),
    "corazza_ferro": (chestplate, BLOCKLIKE, "side"),
    "gambali_ferro": (leggings, BLOCKLIKE, "side"),
    "schinieri_ferro": (boots, BLOCKLIKE, "side"),
    "moneta": (coin, BLOCKLIKE, "side"),
    "lingotto": (ingot, BLOCKLIKE, "side"),
    "sacchetto": (pouch, BLOCKLIKE, "side"),
}
for _name, (_head, _edge, _bright) in TOOL_HEADS.items():
    MODELS[f"piccone_{_name}"] = (lambda h=_head, e=_edge, b=_bright: pickaxe(h, e, b), HAND_SWORD, "front")
    MODELS[f"ascia_{_name}"] = (lambda h=_head, e=_edge, b=_bright: axe(h, e, b), HAND_SWORD, "front")
MATERIALS = {
    "coal": ("carbone_pezzo", lambda: lump("carbone", "carbone_vegetale")),
    "charcoal": ("carbone_vegetale", lambda: lump("carbone_vegetale", "carbone")),
    "raw_iron": ("ferro_grezzo", lambda: lump("ferro_grezzo")),
    "raw_gold": ("oro_grezzo", lambda: lump("oro_grezzo")),
    "raw_copper": ("rame_grezzo", lambda: lump("rame_grezzo")),
    "iron_ingot": ("ferro_lingotto", lambda: ingot_of("lingotto_ferro")),
    "gold_ingot": ("oro_lingotto", lambda: ingot_of("lingotto_oro")),
    "copper_ingot": ("rame_lingotto", lambda: ingot_of("lingotto_rame")),
    "diamond": ("diamante_gemma", lambda: diamond_gem("diamante", "lama_diamante")),
    "emerald": ("smeraldo_gemma", emerald_gem),
    "lapis_lazuli": ("lapislazzuli_pezzo", lapis_nugget),
    "redstone": ("polvere_rossa_mucchio", redstone_pile),
}
for _vanilla, (_name, _builder) in MATERIALS.items():
    MODELS[_name] = (_builder, BLOCKLIKE, "side")


def write_models():
    for name, (builder, display, light) in MODELS.items():
        write_json(SC / "models" / "item" / f"{name}.json", model(builder(), display, light))
    # oggetti di Minecraft sostituiti
    overrides = {"wooden_sword": "spada_legno", "iron_sword": "spada_ferro", "diamond_sword": "spada_diamante", "iron_helmet": "elmo_ferro",
                 "iron_chestplate": "corazza_ferro", "iron_leggings": "gambali_ferro",
                 "iron_boots": "schinieri_ferro"}
    for kind, ours_kind in (("pickaxe", "piccone"), ("axe", "ascia")):
        for material in TOOL_HEADS:
            overrides[f"{material}_{kind}"] = f"{ours_kind}_{material}"
    for vanilla, (ours, _) in MATERIALS.items():
        overrides[vanilla] = ours
    for vanilla, ours in overrides.items():
        write_json(MC / "items" / f"{vanilla}.json", item_def(ours))
    # scudo (anche in parata)
    write_json(MC / "items" / "shield.json", {"model": {
        "type": "minecraft:condition", "property": "minecraft:using_item",
        "on_false": {"type": "minecraft:model", "model": "scirocca:item/scudo"},
        "on_true": {"type": "minecraft:model", "model": "scirocca:item/scudo_parata"}}})
    # arco: a riposo e tre fasi di tensione
    write_json(MC / "items" / "bow.json", {"model": {
        "type": "minecraft:condition", "property": "minecraft:using_item",
        "on_false": {"type": "minecraft:model", "model": "scirocca:item/arco"},
        "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 0.05,
                    "entries": [
                        {"threshold": 0.65, "model": {"type": "minecraft:model", "model": "scirocca:item/arco_teso_1"}},
                        {"threshold": 0.9, "model": {"type": "minecraft:model", "model": "scirocca:item/arco_teso_2"}},
                    ],
                    "fallback": {"type": "minecraft:model", "model": "scirocca:item/arco_teso_0"}}}})
    # oggetti di Scirocca
    for name in ("moneta", "lingotto", "sacchetto"):
        write_json(SC / "items" / f"{name}.json", item_def(name))


# ------------------------------------------------------------------ armatura indossata

IRON = (146, 152, 164)
IRON_L = (200, 206, 216)
IRON_D = (88, 92, 102)
IRON_X = (54, 57, 65)
LEATHER = (104, 70, 42)
LEATHER_D = (64, 42, 24)
BRASS = (186, 146, 62)
RIVET = (226, 230, 238)
MAIL_A = (122, 128, 140)
MAIL_B = (82, 86, 98)


class Armor:
    """Texture 64x32 disegnata al doppio (128x64): le coordinate sono quelle del layout classico."""

    def __init__(self):
        self.image = Image.new("RGBA", (128, 64), (0, 0, 0, 0))
        self.rng = random.Random(21)

    def px(self, x, y, color):
        for dx in range(2):
            for dy in range(2):
                self.image.putpixel((x * 2 + dx, y * 2 + dy), tuple(color) + (255,))

    def rect(self, x0, y0, x1, y1, color, grain=7):
        for y in range(y0, y1):
            for x in range(x0, x1):
                d = self.rng.randint(-grain, grain)
                self.px(x, y, tuple(max(0, min(255, c + d)) for c in color))

    def mail(self, x0, y0, x1, y1):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.px(x, y, MAIL_A if (x + y) % 2 == 0 else MAIL_B)

    def hline(self, x0, x1, y, color):
        for x in range(x0, x1):
            self.px(x, y, color)

    def vline(self, x, y0, y1, color):
        for y in range(y0, y1):
            self.px(x, y, color)

    def plate(self, x0, y0, x1, y1, color=IRON):
        self.rect(x0, y0, x1, y1, color)
        self.hline(x0, x1, y0, IRON_L)
        self.vline(x0, y0, y1, tuple(min(255, c + 22) for c in color))
        self.hline(x0, x1, y1 - 1, IRON_D)
        self.vline(x1 - 1, y0, y1, IRON_D)

    def rivet(self, x, y):
        self.px(x, y, RIVET)

    def save(self, path):
        path.parent.mkdir(parents=True, exist_ok=True)
        self.image.save(path, optimize=True)


def armor_layer1():
    a = Armor()
    # ELMO (testa 0,0): cupola d'acciaio con nasale e camaglio
    a.plate(8, 0, 16, 8)                           # sopra
    a.vline(11, 1, 7, IRON_L), a.vline(12, 1, 7, IRON_D)
    a.plate(16, 0, 24, 8, IRON_D)                  # sotto
    for x0 in (0, 16, 24):                         # lati e dietro: piastra sopra, camaglio sotto
        a.plate(x0, 8, x0 + 8, 13)
        a.mail(x0, 13, x0 + 8, 16)
    a.plate(8, 8, 16, 13)                          # fronte
    a.hline(8, 16, 12, IRON_X)
    a.vline(11, 8, 14, IRON_L), a.vline(12, 8, 14, IRON_L)   # nasale
    for x in (8, 15):
        a.rivet(x, 11)
    # CORAZZA (busto 16,16)
    a.plate(20, 16, 28, 20), a.plate(28, 16, 36, 20, IRON_D)
    a.plate(20, 20, 28, 29)                         # petto
    a.vline(23, 21, 29, IRON_L), a.vline(24, 21, 29, IRON_D)
    a.hline(20, 28, 24, IRON_D)
    a.rect(20, 29, 28, 32, LEATHER, 5), a.hline(20, 28, 29, LEATHER_D)       # cintura
    a.rect(23, 29, 25, 32, BRASS, 4)
    a.plate(32, 20, 40, 29)                         # schiena
    a.vline(35, 21, 29, IRON_D), a.vline(36, 21, 29, IRON_D)
    a.rect(32, 29, 40, 32, LEATHER, 5)
    for x0, x1 in ((16, 20), (28, 32)):             # fianchi
        a.plate(x0, 20, x1, 29)
        a.rect(x0, 29, x1, 32, LEATHER, 5)
    for x, y in ((21, 21), (26, 21), (21, 27), (26, 27), (33, 21), (38, 21)):
        a.rivet(x, y)
    # BRACCIA (braccio destro 40,16): spallina, maglia, bracciale
    a.plate(44, 16, 48, 20), a.plate(48, 16, 52, 20, IRON_D)
    for x0 in (40, 44, 48, 52):
        a.plate(x0, 20, x0 + 4, 24)                 # spallina
        a.mail(x0, 24, x0 + 4, 30)
        a.plate(x0, 30, x0 + 4, 32, IRON_D)         # bracciale
        a.rivet(x0 + 1, 21)
    # STIVALI (gamba 0,16): sotto solo la parte bassa
    a.plate(4, 16, 8, 20, IRON_D), a.plate(8, 16, 12, 20, IRON_D)
    for x0 in (0, 4, 8, 12):
        a.plate(x0, 26, x0 + 4, 32)
        a.rect(x0, 25, x0 + 4, 26, LEATHER, 4)      # risvolto di cuoio
        a.hline(x0, x0 + 4, 30, IRON_D)
    a.rivet(5, 28), a.rivet(6, 28)
    return a


def armor_layer2():
    a = Armor()
    # busto sotto la corazza: cintura e falde
    for x0, x1 in ((20, 28), (32, 40), (16, 20), (28, 32)):
        a.rect(x0, 26, x1, 28, LEATHER, 5)
        a.plate(x0, 28, x1, 32, IRON_D)
        a.hline(x0, x1, 30, IRON_X)
    a.plate(20, 16, 28, 20, IRON_D), a.plate(28, 16, 36, 20, IRON_D)
    a.rect(23, 26, 25, 28, BRASS, 4)
    # gambe (0,16): cosciale di maglia, ginocchiera, schiniere
    a.plate(4, 16, 8, 20), a.plate(8, 16, 12, 20, IRON_D)
    for x0 in (0, 4, 8, 12):
        a.mail(x0, 20, x0 + 4, 26)
        a.plate(x0, 26, x0 + 4, 28, IRON_L)         # ginocchio
        a.rivet(x0 + 1, 27), a.rivet(x0 + 2, 27)
        a.plate(x0, 28, x0 + 4, 32, IRON)           # stinco
        a.vline(x0 + 1, 28, 32, IRON_L)
    return a


# ------------------------------------------------------------------ anteprima

def _face_corners(name, x0, y0, z0, x1, y1, z1):
    return {
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }[name]


def _rotate(point, rx, ry, rz, center=(8, 8, 8)):
    x, y, z = (point[0] - center[0], point[1] - center[1], point[2] - center[2])
    a, b = math.radians(rx), math.radians(ry)
    c = math.radians(rz)
    y, z = y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)
    x, z = x * math.cos(b) + z * math.sin(b), -x * math.sin(b) + z * math.cos(b)
    x, y = x * math.cos(c) - y * math.sin(c), x * math.sin(c) + y * math.cos(c)
    return (x + center[0], y + center[1], z + center[2])


def render(model_json, atlas, rotation=(0, 0, 0), scale=24, size=18):
    """Disegna il modello da davanti (osservatore su +z), con ombreggiatura semplice."""
    side = size * scale
    canvas = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    faces = []
    for element in model_json["elements"]:
        x0, y0, z0 = element["from"]
        x1, y1, z1 = element["to"]
        rot = element.get("rotation")
        for fname, face in element["faces"].items():
            corners = []
            for corner in _face_corners(fname, x0, y0, z0, x1, y1, z1):
                p = corner
                if rot:
                    ox, oy, oz = rot["origin"]
                    p = _rotate(p, 0, 0, rot["angle"], (ox, oy, oz))
                p = _rotate(p, *rotation)
                corners.append(p)
            a = np.array(corners[1]) - np.array(corners[0])
            b = np.array(corners[3]) - np.array(corners[0])
            normal = np.cross(a, b)
            length = np.linalg.norm(normal)
            if length < 1e-9:
                continue
            normal = normal / length
            if normal[2] <= 0:
                continue
            depth = sum(c[2] for c in corners) / 4
            faces.append((depth, corners, normal, face["uv"]))
    faces.sort(key=lambda item: item[0])
    light = np.array([-0.35, 0.75, 0.55])
    light = light / np.linalg.norm(light)
    for depth, corners, normal, uv in faces:
        uv = [uv[0] * ATLAS / 16, uv[1] * ATLAS_H / 16, uv[2] * ATLAS / 16, uv[3] * ATLAS_H / 16]
        pts = [((c[0] - 8) * scale + side / 2, (8 - c[1]) * scale + side / 2) for c in corners]
        tile = atlas.crop(tuple(int(round(v)) for v in uv)).resize((16, 16), Image.NEAREST)
        shade = 0.55 + 0.45 * max(0.0, float(np.dot(normal, light)))
        array = np.array(tile).astype(float)
        array[..., :3] *= shade
        tile = Image.fromarray(array.clip(0, 255).astype("uint8"), "RGBA")
        tl, tr, bl = pts[0], pts[1], pts[3]
        m = np.array([[(tr[0] - tl[0]) / 16, (bl[0] - tl[0]) / 16], [(tr[1] - tl[1]) / 16, (bl[1] - tl[1]) / 16]])
        if abs(np.linalg.det(m)) < 1e-6:
            continue
        inv = np.linalg.inv(m)
        c = -(inv[0, 0] * tl[0] + inv[0, 1] * tl[1])
        f = -(inv[1, 0] * tl[0] + inv[1, 1] * tl[1])
        warped = tile.transform((side, side), Image.AFFINE, (inv[0, 0], inv[0, 1], c, inv[1, 0], inv[1, 1], f),
                                resample=Image.NEAREST)
        mask = Image.new("L", (side, side), 0)
        ImageDraw.Draw(mask).polygon(pts, fill=255)
        r, g, bl_, al = warped.split()
        mask = Image.fromarray(np.minimum(np.array(mask), np.array(al)).astype("uint8"))
        canvas.paste(warped, (0, 0), mask)
    return canvas


def preview(path):
    atlas = build_atlas()
    cells = [
        ("spada_legno", (0, 0, 0)), ("spada_ferro", (0, 0, 0)), ("scudo", (0, 0, 0)), ("arco", (0, 0, 0)),
        ("arco_teso_2", (0, 0, 0)), ("elmo_ferro", (20, -35, 0)), ("corazza_ferro", (20, -35, 0)),
        ("gambali_ferro", (20, -35, 0)), ("schinieri_ferro", (20, -35, 0)), ("moneta", (20, -30, 0)),
        ("lingotto", (25, -35, 0)), ("sacchetto", (20, -35, 0)),
    ]
    cell = 320
    sheet = Image.new("RGBA", (cell * 4, (cell + 26) * 3), (58, 44, 34, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, rot) in enumerate(cells):
        builder, display, light = MODELS[name]
        image = render(model(builder(), display, light), atlas, rot, scale=18, size=18)
        image = image.resize((cell, cell), Image.LANCZOS)
        x, y = (i % 4) * cell, (i // 4) * (cell + 26)
        sheet.alpha_composite(image, (x, y + 26))
        d.text((x + 8, y + 6), name, fill=(240, 224, 190, 255))
    # armatura indossata: i due strati affiancati
    sheet.convert("RGB").save(path)
    layer1 = armor_layer1().image.convert("RGBA")
    layer2 = armor_layer2().image.convert("RGBA")
    both = Image.new("RGBA", (128 * 2 + 12, 64), (58, 44, 34, 255))
    both.alpha_composite(layer1, (0, 0))
    both.alpha_composite(layer2, (128 + 12, 0))
    both = both.resize((both.width * 3, both.height * 3), Image.NEAREST)
    both.convert("RGB").save(str(path).replace(".png", "-armatura.png"))


def main():
    save = lambda image, path: (path.parent.mkdir(parents=True, exist_ok=True), image.save(path, optimize=True))
    save(build_atlas(), SC / "textures" / "item" / "medievale.png")
    write_models()
    armor_layer1().save(MC / "textures" / "entity" / "equipment" / "humanoid" / "iron.png")
    armor_layer2().save(MC / "textures" / "entity" / "equipment" / "humanoid_leggings" / "iron.png")
    if "--anteprima" in sys.argv:
        preview(sys.argv[sys.argv.index("--anteprima") + 1])
    print("Pack medievale generata.")


if __name__ == "__main__":
    main()
