#!/usr/bin/env python3
"""Rigenera il resource pack di Scirocca: icone, menu, HUD, oggetti e ATM 3D.

Uso (dalla radice del progetto, serve Pillow):
    python3 tools/pack.py                      # riscrive resource-pack/
    python3 tools/pack.py --anteprima a.png    # in piu' salva un'immagine di anteprima

I file generati sono gia' nel repository: lo script serve solo per modificarli.
"""
import json
import random
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import hud
import rig3d
import menu  # noqa: E402  (grafica dei menu, nella stessa cartella)
import stile
import vest

ROOT = Path(__file__).resolve().parent.parent / "resource-pack"
ASSETS = ROOT / "assets" / "scirocca"

CORAL = "#FF6B4A"
AMBER = "#FFB547"
TEAL = "#2EE6C5"
SAND = "#F2E3C6"
NIGHT = "#161A2B"
NAVY = "#252B45"
STEEL = "#3A4266"
LIGHT = "#8A93B8"
WHITE = "#FFFFFF"
BLUE = "#4D8DFF"
RED = "#FF3B5C"
YELLOW = "#FFE14D"
PURPLE = "#C58CFF"


def rgba(color, factor=1.0):
    value = color.lstrip("#")
    return tuple(min(255, int(int(value[i:i + 2], 16) * factor)) for i in (0, 2, 4)) + (255,)


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def save(image, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, optimize=True)


# ---------------------------------------------------------------- icone del font

# Targhette dei lavori: id, scritta, colore del fondo. L'ordine fissa i codici di Theme.java.
ROLE_TAGS = [
    ("cittadino", "PLEBEO", "#7A6A55", "nessuno"),
    ("re", "RE", "#D4A017", "corona"),
    ("regina", "REGINA", "#C9A227", "corona"),
    ("principe", "PRINCIPE", "#B8860B", "corona"),
    ("duca", "DUCA", "#7B3FA0", "corona"),
    ("conte", "CONTE", "#8E4FB5", "corona"),
    ("barone", "BARONE", "#6A4C93", "corona"),
    ("lord", "LORD", "#5B4B8A", "corona"),
    ("cancelliere", "CANCELLIERE", "#2C6E6A", "corona"),
    ("consigliere", "CONSIGLIERE", "#4A5D8F", "corona"),
    ("guardia_reale", "REALE", "#A32638", "scudo"),
    ("guardia_civile", "CIVILE", "#3E5C8A", "scudo"),
    ("capitano", "CAPITANO", "#7A1F2B", "scudo"),
    ("cavaliere", "CAVALIERE", "#5E6A7D", "scudo"),
    ("soldato", "SOLDATO", "#566573", "scudo"),
    ("arciere", "ARCIERE", "#3F6B3A", "scudo"),
    ("boia", "BOIA", "#2B2B2B", "scudo"),
    ("carceriere", "CARCERIERE", "#4B4E54", "scudo"),
    ("giudice", "GIUDICE", "#8C2F39", "scudo"),
    ("vescovo", "VESCOVO", "#E8E0D0", "croce"),
    ("sacerdote", "PRETE", "#D8CFBA", "croce"),
    ("monaco", "MONACO", "#8B6B4A", "croce"),
    ("guaritore", "GUARITORE", "#2E8B57", "croce"),
    ("coltivatore", "COLTIVATORE", "#6E8F23", "moneta"),
    ("allevatore", "ALLEVATORE", "#9C7A3C", "moneta"),
    ("pescatore", "PESCATORE", "#1F86AD", "moneta"),
    ("cacciatore", "CACCIATORE", "#5A6B2E", "moneta"),
    ("boscaiolo", "BOSCAIOLO", "#6A4226", "moneta"),
    ("minatore", "MINATORE", "#474B55", "moneta"),
    ("fabbro", "FABBRO", "#B5541C", "moneta"),
    ("armaiolo", "ARMAIOLO", "#6B7280", "moneta"),
    ("fornaio", "FORNAIO", "#D9A441", "moneta"),
    ("macellaio", "MACELLAIO", "#A83232", "moneta"),
    ("oste", "OSTE", "#B8722C", "moneta"),
    ("mercante", "MERCANTE", "#C79A2A", "moneta"),
    ("taverniere", "TAVERNIERE", "#9B5A2E", "moneta"),
    ("sarto", "SARTO", "#B04A7A", "moneta"),
    ("stalliere", "STALLIERE", "#7B5B3A", "moneta"),
    ("ladro", "LADRO", "#3A3A46", "pugnale"),
    ("bandito", "BANDITO", "#4A2C2C", "pugnale"),
    ("contrabbandiere", "TRAFFICANTE", "#2F4F4F", "pugnale"),
    ("mercenario", "MERCENARIO", "#6B2D2D", "pugnale"),
    ("mendicante", "MENDICANTE", "#6B6B5A", "nessuno"),
    ("vagabondo", "VAGABONDO", "#5F6B5A", "nessuno"),
    # Staff e suffissi: sempre in coda, i codici dei lavori non cambiano.
    ("staff_founder", "FOUNDER", "#FFB62E", "staff"),
    ("staff_owner", "OWNER", "#E03A3A", "staff"),
    ("staff_sradmin", "SRADMIN", "#D645A8", "staff"),
    ("staff_admin", "ADMIN", "#3B7CF0", "staff"),
    ("staff_srmod", "SRMOD", "#1FBFB0", "staff"),
    ("staff_mod", "MOD", "#45C455", "staff"),
    ("staff_helper", "HELPER", "#58C7F5", "staff"),
    ("staff_trainee", "TRAINEE", "#B5BCC6", "staff"),
    ("tag_youtuber", "YOUTUBER", "#F03030", "suffisso"),
    ("tag_media", "MEDIA", "#B66DEB", "suffisso"),
    ("tag_partner", "PARTNER", "#FF8AD0", "suffisso"),
]
VIP = ["bronzo", "argento", "oro", "platino", "ametista", "zaffiro", "smeraldo", "rubino"]
TAG_LETTERS = {
    "A": ("010", "101", "111", "101", "101"), "B": ("110", "101", "110", "101", "110"),
    "C": ("011", "100", "100", "100", "011"), "D": ("110", "101", "101", "101", "110"),
    "E": ("111", "100", "110", "100", "111"), "F": ("111", "100", "110", "100", "100"),
    "G": ("011", "100", "101", "101", "011"), "I": ("111", "010", "010", "010", "111"),
    "L": ("100", "100", "100", "100", "111"), "M": ("10001", "11011", "10101", "10001", "10001"),
    "N": ("1001", "1101", "1011", "1001", "1001"), "O": ("010", "101", "101", "101", "010"),
    "P": ("110", "101", "110", "100", "100"), "R": ("110", "101", "110", "101", "101"),
    "S": ("011", "100", "010", "001", "110"), "T": ("111", "010", "010", "010", "010"),
    "U": ("101", "101", "101", "101", "111"), "V": ("101", "101", "101", "010", "010"),
    "X": ("101", "101", "010", "101", "101"),
}

# Icone 9x9 dell'interfaccia: lettere = colori della palette.
PALETTE = {"C": CORAL, "A": AMBER, "T": TEAL, "S": SAND, "B": BLUE, "R": RED, "W": WHITE, "N": NIGHT}
UI_ART = {
    "logo": ("...CCC...", "..CCCCC..", ".CCCCCCC.", ".CCCCCCC.", ".........",
             "AAAAAAA..", ".........", "..AAAAAAA", "........."),
    "bank": ("....T....", "..TTTTT..", "TTTTTTTTT", ".S..S..S.", ".S..S..S.",
             ".S..S..S.", ".S..S..S.", "TTTTTTTTT", "........."),
    "person": ("...SSS...", "..SSSSS..", "..SSSSS..", "...SSS...", ".........",
               "..CCCCC..", ".CCCCCCC.", "CCCCCCCCC", "........."),
    "market": (".......CC", ".......CC", "....TT.CC", "....TT.CC", ".AA.TT.CC",
               ".AA.TT.CC", ".AA.TT.CC", "SSSSSSSSS", "........."),
    "police": ("BB.BBB.BB", "BBBBBBBBB", "BBBBWBBBB", "BBWWWWWBB", "BBBWWWBBB",
               ".BWBBBWB.", "..BBBBB..", "...BBB...", "....B...."),
    "medic": (".RR...RR.", "RRRR.RRRR", "RRRRRRRRR", "RRRRWRRRR", "WWWRWRWWW",
              ".RRRRWRR.", "..RRRRR..", "...RRR...", "....R...."),
    "gang": ("..SSSSS..", ".SSSSSSS.", "SSSSSSSSS", "SNNSSSNNS", "SNNSSSNNS",
             "SSSSNSSSS", ".SSSSSSS.", "..S.S.S..", "..S.S.S.."),
    "job": ("...AAA...", "...A.A...", "AAAAAAAAA", "AAAAAAAAA", "NNNNSNNNN",
            "AAAAAAAAA", "AAAAAAAAA", "AAAAAAAAA", "........."),
}
UI_ORDER = ["logo", "bank", "person", "market", "police", "medic", "gang", "job"]
import ruoli_art
from PIL import ImageFont
BADGE_FONT = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf", 13)
TITLE_FONT = ImageFont.truetype("/usr/share/fonts/truetype/google-fonts/ofl/archivoblack/ArchivoBlack-Regular.ttf", 10)


_MAXW = []


def max_text_width():
    if not _MAXW:
        probe = ImageDraw.Draw(Image.new("L", (400, 30), 0))
        probe.fontmode = "1"
        _MAXW.append(max(title_mask(tx).size[0] + 2
                         for _, tx, _, _ in ROLE_TAGS))
    return _MAXW[0]


def _lighten(color, minimum=120):
    r, g, b = color[:3]
    lum = 0.3 * r + 0.6 * g + 0.1 * b
    if lum >= minimum:
        return (r, g, b, 255)
    t = (minimum - lum) / (255 - lum) + 0.15
    return tuple(int(c + (255 - c) * t) for c in (r, g, b)) + (255,)


FONT57 = {
    "A": ("01110", "10001", "10001", "11111", "10001", "10001", "10001"),
    "B": ("11110", "10001", "10001", "11110", "10001", "10001", "11110"),
    "C": ("01110", "10001", "10000", "10000", "10000", "10001", "01110"),
    "D": ("11110", "10001", "10001", "10001", "10001", "10001", "11110"),
    "E": ("11111", "10000", "10000", "11110", "10000", "10000", "11111"),
    "F": ("11111", "10000", "10000", "11110", "10000", "10000", "10000"),
    "G": ("01110", "10001", "10000", "10111", "10001", "10001", "01111"),
    "H": ("10001", "10001", "10001", "11111", "10001", "10001", "10001"),
    "I": ("111", "010", "010", "010", "010", "010", "111"),
    "L": ("10000", "10000", "10000", "10000", "10000", "10000", "11111"),
    "M": ("1000001", "1100011", "1010101", "1001001", "1000001", "1000001", "1000001"),
    "N": ("10001", "11001", "10101", "10011", "10001", "10001", "10001"),
    "O": ("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    "P": ("11110", "10001", "10001", "11110", "10000", "10000", "10000"),
    "R": ("11110", "10001", "10001", "11110", "10100", "10010", "10001"),
    "S": ("01111", "10000", "10000", "01110", "00001", "00001", "11110"),
    "T": ("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
    "U": ("10001", "10001", "10001", "10001", "10001", "10001", "01110"),
    "V": ("10001", "10001", "10001", "10001", "10001", "01010", "00100"),
    "W": ("10001", "10001", "10001", "10101", "10101", "11011", "10001"),
    "X": ("10001", "10001", "01010", "00100", "01010", "10001", "10001"),
    "Y": ("10001", "10001", "01010", "00100", "00100", "00100", "00100"),
    "Z": ("11111", "00001", "00010", "00100", "01000", "10000", "11111"),
    " ": ("000", "000", "000", "000", "000", "000", "000"),
}


def title_mask(text):
    """Scritta in pixel font 5x7, ingrossata a tratto doppio: ritorna una maschera L pulita senza antialias."""
    cols = []
    for ch in text:
        glyph = FONT57.get(ch, FONT57[" "])
        cols.append(glyph)
    width = sum(len(g[0]) + 2 for g in cols) + 1
    mask = Image.new("L", (width, 8), 0)
    x = 0
    for g in cols:
        for y, row in enumerate(g):
            for dx, bit in enumerate(row):
                if bit == "1":
                    for ox in (0, 1):
                        for oy in (0, 1):
                            if x + dx + ox < width and y + oy < 8:
                                mask.putpixel((x + dx + ox, y + oy), 255)
        x += len(g[0]) + 2
    return mask.crop(mask.getbbox())


N = 8


def detailed_icon(art, accent):
    """Icona 7x7 portata a 10x10 con sfumatura, riflesso e bordo scuro: sta in 12x12 (la placca nera)."""
    pal = {"X": _lighten(accent, 120), "o": (255, 214, 107, 255), "D": (30, 32, 42, 255)}
    base = Image.new("RGBA", (7, 7), (0, 0, 0, 0))
    for ay, row in enumerate(art):
        for ax, key in enumerate(row):
            if key != ".":
                base.putpixel((ax, ay), pal[key])
    big = base.resize((N, N), Image.BICUBIC)
    out = Image.new("RGBA", (N + 2, N + 2), (0, 0, 0, 0))
    solid = [[big.getpixel((x, y))[3] > 110 for x in range(N)] for y in range(N)]
    for y in range(-1, N + 1):
        for x in range(-1, N + 1):
            inside = 0 <= x < N and 0 <= y < N and solid[y][x]
            if inside:
                r, g, b, _ = big.getpixel((x, y))
                above = y == 0 or not solid[y - 1][x]
                left = x == 0 or not solid[y][x - 1]
                below = y == N - 1 or not solid[y + 1][x]
                right = x == N - 1 or not solid[y][x + 1]
                k = 1.0
                if above or left:
                    k = 1.28
                elif below or right:
                    k = 0.68
                else:
                    k = 1.0 - 0.28 * (y / (N - 1.0)) + 0.1
                out.putpixel((x + 1, y + 1), (min(255, int(r * k)), min(255, int(g * k)), min(255, int(b * k)), 255))
            else:
                near = any(0 <= x + dx < N and 0 <= y + dy < N and solid[y + dy][x + dx]
                           for dx in (-1, 0, 1) for dy in (-1, 0, 1))
                if near and 0 <= x + 1 < N + 2 and 0 <= y + 1 < N + 2:
                    out.putpixel((x + 1, y + 1), (12, 12, 20, 255))
    return out


def role_badge(text, color, role="nessuno", scale=2):
    """Targhetta medievale a risoluzione doppia (18 px, mostrata alta 9): barra di legno a mattoni,
    icona in una cornice d'acciaio a sinistra, gemma, nome nel colore del rank con bordo scuro."""
    accent = rgba(color)
    text_color = _lighten(accent)
    outline = (34, 18, 8, 255)
    probe = Image.new("L", (400, 30), 0)
    draw = ImageDraw.Draw(probe)
    draw.fontmode = "1"
    box = draw.textbbox((0, 0), text, font=BADGE_FONT)
    text_w = box[2] - box[0] + 1
    art = ruoli_art.ART.get(role)
    frame_w = 16
    width = frame_w + 6 + 3 + max_text_width() + 3
    height = 8 * scale
    image = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    steel_w = frame_w + 6   # cornice dell'icona + tratto d'acciaio con la gemma, poi subito i mattoni
    # barra di mattoni (comincia dove finisce l'acciaio)
    rng = random.Random(7)
    for y in range(height):
        for x in range(steel_w - 1, width):
            if x >= width - 1 and (y < 2 or y >= height - 2):
                continue
            row = y // 6
            offset = 6 if row % 2 else 0
            in_bricks = False
            mortar = in_bricks and ((y % 6 == 5) or ((x + offset) % 12 == 11))
            base = (204, 140, 66) if not mortar else (150, 92, 42)
            if not in_bricks and y % 5 == 2:
                base = (190, 126, 58)   # venatura dell'asse
            d = rng.randint(-5, 5)
            top = 22 if y < 2 else (-30 if y >= height - 2 else 0)
            image.putpixel((x, y), tuple(max(0, min(255, c + d + top)) for c in base) + (255,))
    # acciaio: cornice dell'icona e tratto verso i mattoni
    for y in range(height):
        for x in range(steel_w):
            if x == 0 and y in (0, height - 1):
                continue
            edge = x == 0 or y in (0, height - 1)
            light = (x == 1 or y == 1) and not edge
            shade = y >= height - 2 and not edge
            image.putpixel((x, y), (60, 66, 78, 255) if edge else ((176, 184, 198, 255) if light else ((104, 112, 126, 255) if shade else (132, 140, 154, 255))))
    for y in range(height):          # separatore scuro tra l'icona e la gemma
        image.putpixel((frame_w - 1, y), (60, 66, 78, 255))
    for y in range(3, height - 3):
        for x in range(3, frame_w - 3):
            image.putpixel((x, y), (30, 34, 44, 255))
    if art:
        image.alpha_composite(detailed_icon(art, accent), (3, 3))
    # gemma incastonata nel tratto d'acciaio, a meta' altezza
    gx, gy = frame_w + 1, height // 2 - 2
    for dy in range(4):
        for dx in range(4):
            if (dx in (0, 3) and dy in (0, 3)):
                continue
            ring = dx in (0, 3) or dy in (0, 3)
            image.putpixel((gx + dx, gy + dy), (48, 52, 62, 255) if ring else accent)
    image.putpixel((gx + 1, gy + 1), (255, 255, 255, 255))
    # nome: lettere grosse, sfumatura chiara in alto, bordo scuro; centrato nella barra e sull'icona
    area_x0, area_x1 = steel_w + 2, width - 3
    mask = title_mask(text)
    bbox = (0, 0) + mask.size
    glyphs = mask.crop(bbox)
    gw, gh = glyphs.size
    left = area_x0 + (area_x1 - area_x0 - gw) // 2
    top = (height - gh) // 2
    layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    ink = glyphs.load()
    for oy, ox in ((-1, -1), (-1, 0), (-1, 1), (0, -1), (0, 1), (1, -1), (1, 0), (1, 1), (2, 0)):
        for y in range(gh):
            for x in range(gw):
                if ink[x, y]:
                    X, Y = left + x + ox, top + y + oy
                    if 0 <= X < width and 0 <= Y < height:
                        layer.putpixel((X, Y), outline)
    for y in range(gh):
        k = 1.12 if y < gh // 2 else (0.9 if y < gh - 2 else 0.68)
        fill = tuple(max(0, min(255, int(c * k))) for c in text_color[:3]) + (255,)
        for x in range(gw):
            if ink[x, y]:
                X, Y = left + x, top + y
                if 0 <= X < width and 0 <= Y < height:
                    layer.putpixel((X, Y), fill)
    image.alpha_composite(layer)
    return image


def ui_icon(name):
    image = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    for y, row in enumerate(UI_ART[name]):
        for x, key in enumerate(row):
            if key != ".":
                image.putpixel((x, y), rgba(PALETTE[key]))
    return image


def build_font():
    providers = [{"type": "space", "advances": {" ": 4}}]
    # I codici devono coincidere con quelli di Theme.java.
    glyphs = [(name, 0xE001 + i, ui_icon(name)) for i, name in enumerate(UI_ORDER)]
    glyphs += [("ruolo_" + role, 0xE010 + i, role_badge(text, color, role))
               for i, (role, text, color, emblem) in enumerate(ROLE_TAGS)]
    for name, code, image in glyphs:
        save(image, ASSETS / "textures" / "font" / f"{name}.png")
        providers.append({"type": "bitmap", "file": f"scirocca:font/{name}.png",
                          "ascent": 7 if name.startswith("ruolo_") else 8,
                          "height": 8 if name.startswith("ruolo_") else 9, "chars": [chr(code)]})
    # icone VIP (tools/vip.py le ritaglia da tools/arte/vip.png): 16x16, alte come una riga di testo
    for i, name in enumerate(VIP):
        providers.append({"type": "bitmap", "file": f"scirocca:font/vip_{name}.png",
                          "ascent": 7, "height": 8, "chars": [chr(0xE047 + i)]})
    write_json(ASSETS / "font" / "icons.json", {"providers": providers})


# ---------------------------------------------------------------- testo a pixel

LETTERS = {
    "A": ("111", "101", "111", "101", "101"), "C": ("011", "100", "100", "100", "011"),
    "D": ("110", "101", "101", "101", "110"), "E": ("111", "100", "110", "100", "111"),
    "I": ("111", "010", "010", "010", "111"), "M": ("101", "111", "111", "101", "101"),
    "N": ("110", "101", "101", "101", "101"), "O": ("010", "101", "101", "101", "010"),
    "R": ("110", "101", "110", "101", "101"), "S": ("011", "100", "010", "001", "110"),
    "T": ("111", "010", "010", "010", "010"), " ": ("000",) * 5,
}


def text_width(text, scale=1):
    return (len(text) * 4 - 1) * scale


def pixel_text(draw, x, y, text, color, scale=1):
    for index, letter in enumerate(text):
        for row, bits in enumerate(LETTERS[letter]):
            for column, bit in enumerate(bits):
                if bit == "1":
                    left = x + (index * 4 + column) * scale
                    top = y + row * scale
                    draw.rectangle([left, top, left + scale - 1, top + scale - 1], fill=color)


# ---------------------------------------------------------------- oggetti 32x32

def card_texture():
    image = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle([1, 7, 30, 25], radius=3, fill=rgba(NIGHT))
    draw.rounded_rectangle([1, 6, 30, 24], radius=3, fill=rgba(NAVY), outline=rgba(CORAL))
    for i in range(10):
        draw.line([(19 + i, 7), (12 + i, 23)], fill=rgba(CORAL if i < 5 else AMBER, 0.85))
    draw.rectangle([4, 11, 10, 16], fill=rgba(AMBER), outline=rgba(AMBER, 0.7))
    draw.line([(4, 13), (10, 13)], fill=rgba(AMBER, 0.6))
    draw.line([(7, 11), (7, 16)], fill=rgba(AMBER, 0.6))
    pixel_text(draw, 4, 18, "SC", rgba(WHITE))
    for x in range(4, 24, 5):
        draw.line([(x, 8), (x + 2, 8)], fill=rgba(TEAL))
    return image


def document_texture():
    image = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle([1, 7, 30, 26], radius=2, fill=rgba(NIGHT))
    draw.rounded_rectangle([1, 5, 30, 24], radius=2, fill=rgba(SAND), outline=rgba(SAND, 0.65))
    draw.rectangle([2, 6, 29, 9], fill=rgba(TEAL))
    draw.rectangle([4, 11, 12, 21], fill=rgba(STEEL))
    draw.ellipse([6, 12, 10, 16], fill=rgba(SAND))
    draw.rectangle([5, 18, 11, 21], fill=rgba(CORAL))
    for y, end in ((12, 27), (15, 24), (18, 26), (21, 20)):
        draw.line([(15, y), (end, y)], fill=rgba(NAVY))
    return image


def handcuffs_texture():
    image = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    for box in ((2, 12, 16, 27), (15, 5, 29, 20)):
        draw.ellipse(box, outline=rgba(NIGHT), width=5)
        draw.ellipse([box[0] + 1, box[1] + 1, box[2] - 1, box[3] - 1], outline=rgba(LIGHT), width=3)
        draw.arc([box[0] + 1, box[1] + 1, box[2] - 1, box[3] - 1], 190, 290, fill=rgba(WHITE), width=1)
    for x, y in ((13, 14), (15, 12), (17, 17), (14, 18)):
        draw.rectangle([x, y, x + 2, y + 2], fill=rgba(STEEL), outline=rgba(NIGHT))
    return image


def medkit_texture():
    image = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle([10, 3, 21, 11], radius=3, outline=rgba(STEEL), width=2)
    draw.rounded_rectangle([2, 8, 29, 28], radius=4, fill=rgba(RED, 0.65))
    draw.rounded_rectangle([2, 8, 29, 25], radius=4, fill=rgba(RED))
    draw.rounded_rectangle([5, 11, 26, 22], radius=3, fill=rgba(WHITE))
    # Linea del battito: niente croce rossa, che e' un emblema protetto.
    draw.line([(6, 17), (11, 17), (13, 13), (16, 21), (19, 15), (20, 17), (25, 17)],
              fill=rgba(RED), width=2)
    return image


def build_items():
    for name, image in (("carta", card_texture()), ("documento", document_texture()),
                        ("manette", handcuffs_texture()), ("medkit", medkit_texture())):
        save(image, ASSETS / "textures" / "item" / f"{name}.png")
        write_json(ASSETS / "models" / "item" / f"{name}.json",
                   {"parent": "minecraft:item/generated",
                    "textures": {"layer0": f"scirocca:item/{name}"}})
        item_definition(name)


def build_gang():
    menu.gui_font(save, write_json, ASSETS)
    menu.small_font(save, write_json, ASSETS)
    # Stesso aspetto del font normale, ma il plugin non lo converte in maiuscoletto (nomi dei personaggi in chat).
    write_json(ASSETS / "font" / "normal.json", {"providers": [{"type": "reference", "id": "minecraft:default"}]})
    hud.build(save, write_json, ASSETS.parents[1])
    # Cavalli VIP 3D animati e cosmetici medievali (modelli a pezzi, texture, perni in rig3d.yml).
    rig3d.build()
    # Oggetto invisibile: copre i riquadri disegnati nei menu.
    write_json(ASSETS / "items" / "vuoto.json", {"model": {"type": "minecraft:empty"}})
    save(menu.contact_skin(), ASSETS / "textures" / "entity" / "contatto.png")


def item_definition(name):
    write_json(ASSETS / "items" / f"{name}.json",
               {"model": {"type": "minecraft:model", "model": f"scirocca:item/{name}"}})


# ---------------------------------------------------------------- ATM 3D

# Texture 128x128, 4 pixel per unita' del modello: 1 unita' UV = 8 pixel.
ATLAS = 128
REGIONS = {  # nome: (x, y, larghezza, altezza) in pixel
    "sign": (0, 0, 56, 16),
    "screen": (60, 0, 40, 32),
    "lower": (0, 36, 48, 44),
    "keypad": (52, 36, 52, 20),
    "cash": (52, 60, 32, 8),
    "card": (88, 60, 16, 6),
    "body": (0, 84, 48, 44),
    "dark": (52, 84, 32, 32),
    "coral": (88, 84, 32, 32),
    "steel": (88, 70, 32, 12),
}


def panel(draw, region, fill, edge=None):
    x, y, w, h = REGIONS[region]
    draw.rectangle([x, y, x + w - 1, y + h - 1], fill=rgba(fill))
    if edge:
        draw.rectangle([x, y, x + w - 1, y + h - 1], outline=rgba(edge))
    return x, y, w, h


def atm_texture():
    image = Image.new("RGBA", (ATLAS, ATLAS), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)

    x, y, w, h = panel(draw, "sign", CORAL, AMBER)
    pixel_text(draw, x + (w - text_width("ATM", 2)) // 2 + 1, y + 4, "ATM", rgba(NIGHT, 0.9), 2)
    pixel_text(draw, x + (w - text_width("ATM", 2)) // 2, y + 3, "ATM", rgba(WHITE), 2)

    x, y, w, h = panel(draw, "screen", NIGHT, TEAL)
    draw.rectangle([x + 2, y + 2, x + w - 3, y + h - 3], fill=rgba("#0E3B45"))
    for row, (text, color) in enumerate((("SCIROCCA", AMBER), ("INSERISCI", WHITE), ("CARTA", TEAL))):
        pixel_text(draw, x + (w - text_width(text)) // 2, y + 6 + row * 8, text, rgba(color))

    x, y, w, h = panel(draw, "lower", NAVY, STEEL)
    draw.ellipse([x + 17, y + 22, x + 30, y + 35], fill=rgba(CORAL))
    draw.rectangle([x + 10, y + 30, x + 37, y + 43 - 4], fill=rgba(NAVY))
    draw.line([(x + 12, y + 31), (x + 32, y + 31)], fill=rgba(AMBER), width=2)
    draw.line([(x + 16, y + 35), (x + 36, y + 35)], fill=rgba(AMBER), width=2)

    x, y, w, h = panel(draw, "keypad", STEEL, LIGHT)
    for row in range(4):
        for column in range(3):
            left, top = x + 5 + column * 8, y + 2 + row * 4
            draw.rectangle([left, top, left + 5, top + 2], fill=rgba(SAND))
    for row, color in enumerate((RED, AMBER, TEAL)):
        draw.rectangle([x + 36, y + 3 + row * 5, x + 45, y + 6 + row * 5], fill=rgba(color))

    x, y, w, h = panel(draw, "cash", LIGHT, STEEL)
    draw.rectangle([x + 3, y + 3, x + w - 4, y + 4], fill=rgba(NIGHT))

    x, y, w, h = panel(draw, "card", LIGHT, TEAL)
    draw.rectangle([x + 2, y + 2, x + 10, y + 3], fill=rgba(NIGHT))
    draw.rectangle([x + 12, y + 2, x + 13, y + 3], fill=rgba(TEAL))

    x, y, w, h = panel(draw, "body", NAVY, STEEL)
    draw.line([(x + 4, y + 3), (x + 4, y + h - 4)], fill=rgba(CORAL))
    draw.line([(x + 6, y + 3), (x + 6, y + h - 4)], fill=rgba(AMBER))

    panel(draw, "dark", NIGHT, NAVY)
    panel(draw, "coral", CORAL, AMBER)
    panel(draw, "steel", STEEL, LIGHT)
    return image


def uv(region, width=None, height=None):
    """UV di una regione, eventualmente limitata alle prime unita' richieste."""
    x, y, w, h = REGIONS[region]
    if width is not None:
        w = min(w, width * 4)
    if height is not None:
        h = min(h, height * 4)
    return [x / 8, y / 8, (x + w) / 8, (y + h) / 8]


def element(name, start, end, region, front=None, top=None, top_rotation=0):
    """Un parallelepipedo; front e' la regione della faccia nord (il davanti dell'ATM)."""
    dx, dy, dz = (end[i] - start[i] for i in range(3))
    sizes = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy),
             "up": (dx, dz), "down": (dx, dz)}
    faces = {}
    for face, (width, height) in sizes.items():
        faces[face] = {"uv": uv(region, width, height), "texture": "#atm"}
    if front:
        faces["north"]["uv"] = uv(front)
    if top:
        faces["up"]["uv"] = uv(top)
        if top_rotation:
            faces["up"]["rotation"] = top_rotation
    return {"name": name, "from": list(start), "to": list(end), "faces": faces}


# Davanti = nord (z basso). Altezza totale 31 unita', quasi due blocchi.
ATM_ELEMENTS = [
    element("basamento", (1, 0, 2), (15, 2, 15), "dark"),
    element("corpo_basso", (2, 2, 4), (14, 13, 14), "body", front="lower"),
    element("fessura_contanti", (4, 9, 3.5), (12, 11, 4), "steel", front="cash"),
    element("mensola", (1.5, 13, 1), (14.5, 15, 6), "steel", top="keypad", top_rotation=180),
    element("corpo_alto", (2, 15, 5), (14, 27, 14), "body", front="dark"),
    element("schermo", (3, 17.5, 4.6), (13, 25.5, 5), "dark", front="screen"),
    element("lettore_carta", (8.5, 15.5, 4.4), (12.5, 17, 5), "steel", front="card"),
    element("montante_sinistro", (1.5, 15, 3), (2.5, 27, 6), "coral"),
    element("montante_destro", (13.5, 15, 3), (14.5, 27, 6), "coral"),
    element("tettoia", (2.5, 26, 2.5), (13.5, 27, 5), "dark"),
    element("insegna", (1, 27, 2.5), (15, 31, 14.5), "dark", front="sign"),
    element("tetto", (2, 31, 4), (14, 31.5, 13), "coral"),
]


def build_atm():
    save(atm_texture(), ASSETS / "textures" / "item" / "atm.png")
    write_json(ASSETS / "models" / "item" / "atm.json", {
        "textures": {"atm": "scirocca:item/atm", "particle": "scirocca:item/atm"},
        "elements": ATM_ELEMENTS,
        "display": {
            "gui": {"rotation": [20, 145, 0], "translation": [0, -2, 0], "scale": [0.45, 0.45, 0.45]},
            "ground": {"translation": [0, 2, 0], "scale": [0.25, 0.25, 0.25]},
        },
    })
    item_definition("atm")


# ---------------------------------------------------------------- pacchetto

def build_meta():
    write_json(ROOT / "pack.mcmeta", {"pack": {
        "description": "Scirocca - citta', ruoli e ATM",
        "min_format": [75, 0], "max_format": [75, 0]}})
    icon = Image.new("RGBA", (16, 16), rgba(NIGHT))
    icon.alpha_composite(ui_icon("logo"), (3, 4))
    save(icon.resize((128, 128), Image.NEAREST), ROOT / "pack.png")


# ---------------------------------------------------------------- anteprima

def face_frame(face, start, end):
    """Angolo in alto a sinistra (visto da fuori), vettore a destra e vettore in basso."""
    x1, y1, z1 = start
    x2, y2, z2 = end
    dx, dy, dz = x2 - x1, y2 - y1, z2 - z1
    return {
        "north": ((x2, y2, z1), (-dx, 0, 0), (0, -dy, 0), 0.92),
        "west": ((x1, y2, z1), (0, 0, dz), (0, -dy, 0), 0.7),
        "east": ((x2, y2, z2), (0, 0, -dz), (0, -dy, 0), 0.7),
        "up": ((x1, y2, z1), (dx, 0, 0), (0, 0, dz), 1.1),
    }[face]


def render_atm(scale=14, yaw=28, pitch=18):
    """Proiezione ortografica del modello, per controllarlo senza aprire il gioco."""
    texture = Image.open(ASSETS / "textures" / "item" / "atm.png").convert("RGBA")
    a, b = math.radians(yaw), math.radians(pitch)
    forward = (-math.sin(a) * math.cos(b), -math.sin(b), math.cos(a) * math.cos(b))

    def cross(p, q):
        return (p[1] * q[2] - p[2] * q[1], p[2] * q[0] - p[0] * q[2], p[0] * q[1] - p[1] * q[0])

    right = cross(forward, (0, 1, 0))
    length = math.sqrt(sum(c * c for c in right))
    right = tuple(c / length for c in right)
    up = cross(right, forward)

    def dot(p, q):
        return sum(i * j for i, j in zip(p, q))

    visible = ["north", "up", "west" if forward[0] > 0 else "east"]
    quads = []
    for part in ATM_ELEMENTS:
        for face in visible:
            origin, across, down, shade = face_frame(face, part["from"], part["to"])
            u1, v1, u2, v2 = (c * 8 for c in part["faces"][face]["uv"])
            turned = part["faces"][face].get("rotation") == 180
            columns = max(1, round(abs(sum(across)) * 4))
            rows = max(1, round(abs(sum(down)) * 4))
            for row in range(rows):
                for column in range(columns):
                    s, t = (column + 0.5) / columns, (row + 0.5) / rows
                    if turned:
                        s, t = 1 - s, 1 - t
                    pixel = texture.getpixel((min(127, int(u1 + s * (u2 - u1))),
                                              min(127, int(v1 + t * (v2 - v1)))))
                    corners = []
                    for ci, ri in ((0, 0), (1, 0), (1, 1), (0, 1)):
                        point = tuple(origin[k] + across[k] * (column + ci) / columns
                                      + down[k] * (row + ri) / rows for k in range(3))
                        corners.append(point)
                    depth = sum(dot(p, forward) for p in corners) / 4
                    color = tuple(min(255, int(c * shade)) for c in pixel[:3]) + (255,)
                    quads.append((depth, [(dot(p, right), -dot(p, up)) for p in corners], color))
    xs = [p[0] for q in quads for p in q[1]]
    ys = [p[1] for q in quads for p in q[1]]
    left, top = min(xs), min(ys)
    image = Image.new("RGBA", (int((max(xs) - left) * scale) + 20,
                               int((max(ys) - top) * scale) + 20), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    for _, corners, color in sorted(quads, key=lambda q: -q[0]):
        draw.polygon([((x - left) * scale + 10, (y - top) * scale + 10) for x, y in corners],
                     fill=color, outline=color)
    return image


def preview(path):
    sheet = Image.new("RGBA", (1100, 640), rgba("#7A8AA0", 0.55))
    draw = ImageDraw.Draw(sheet)
    atm = render_atm()
    sheet.alpha_composite(atm, (30, (640 - atm.height) // 2))
    left = 400
    for i, (rid, text, color, emb) in enumerate(ROLE_TAGS):
        tag = role_badge(text, color, rid)
        sheet.alpha_composite(tag.resize((tag.width * 3 // 2, 27), Image.NEAREST),
                              (left + (i % 4) * 170, 20 + (i // 4) * 44))
    for i, name in enumerate(UI_ORDER):
        sheet.alpha_composite(ui_icon(name).resize((63, 63), Image.NEAREST), (left + i * 84, 305))
        draw.text((left + i * 84 + 2, 374), name, fill=(255, 255, 255, 255))
    for i, name in enumerate(("carta", "documento", "manette", "medkit")):
        texture = Image.open(ASSETS / "textures" / "item" / f"{name}.png").convert("RGBA")
        sheet.alpha_composite(texture.resize((160, 160), Image.NEAREST), (left + i * 170, 425))
        draw.text((left + i * 170 + 2, 595), name, fill=(255, 255, 255, 255))
    sheet.convert("RGB").save(path)


if __name__ == "__main__":
    build_meta()
    build_font()
    build_items()
    build_atm()
    build_gang()
    vest.build(ASSETS, save, write_json)
    stile.build(ROOT, save)
    if len(sys.argv) == 3 and sys.argv[1] == "--anteprima":
        preview(sys.argv[2])
    print("resource pack rigenerato in", ROOT)
