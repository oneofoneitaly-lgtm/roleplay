"""Skin originali (64x64) per gli NPC di Scirocca: una per mestiere, dipinta a mano con una palette sobria.

Uso:  python3 tools/skin_npc.py       -> resource-pack/assets/scirocca/textures/entity/npc/<tipo>.png
                                         e anteprime/anteprima-skin-npc.png
Il nome del file e' quello del campo `skin:` in npc.yml.
"""
import random
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resource-pack" / "assets" / "scirocca" / "textures" / "entity" / "npc"

# rettangoli (x, y, w, h) di ogni faccia: {parte: {faccia: rect}}; la faccia "front" e' quella che guarda avanti.
HEAD = {"top": (8, 0, 8, 8), "bottom": (16, 0, 8, 8), "right": (0, 8, 8, 8), "front": (8, 8, 8, 8),
        "left": (16, 8, 8, 8), "back": (24, 8, 8, 8)}
HAT = {k: (x + 32, y, w, h) for k, (x, y, w, h) in HEAD.items()}
BODY = {"top": (20, 16, 8, 4), "bottom": (28, 16, 8, 4), "right": (16, 20, 4, 12), "front": (20, 20, 8, 12),
        "left": (28, 20, 4, 12), "back": (32, 20, 8, 12)}
R_ARM = {"top": (44, 16, 4, 4), "bottom": (48, 16, 4, 4), "right": (40, 20, 4, 12), "front": (44, 20, 4, 12),
         "left": (48, 20, 4, 12), "back": (52, 20, 4, 12)}
L_ARM = {"top": (36, 48, 4, 4), "bottom": (40, 48, 4, 4), "right": (32, 52, 4, 12), "front": (36, 52, 4, 12),
         "left": (40, 52, 4, 12), "back": (44, 52, 4, 12)}
R_LEG = {"top": (4, 16, 4, 4), "bottom": (8, 16, 4, 4), "right": (0, 20, 4, 12), "front": (4, 20, 4, 12),
         "left": (8, 20, 4, 12), "back": (12, 20, 4, 12)}
L_LEG = {"top": (20, 48, 4, 4), "bottom": (24, 48, 4, 4), "right": (16, 52, 4, 12), "front": (20, 52, 4, 12),
         "left": (24, 52, 4, 12), "back": (28, 52, 4, 12)}


def shade(color, f):
    return tuple(max(0, min(255, int(c * f))) for c in color[:3]) + (255,)


def fill(img, rect, color, grain=0, seed=0):
    x, y, w, h = rect
    rng = random.Random(seed + x * 7 + y * 13)
    for j in range(h):
        for i in range(w):
            f = 1 + (rng.uniform(-grain, grain) if grain else 0)
            img.putpixel((x + i, y + j), shade(color, f))


def px(img, rect, i, j, color):
    x, y, w, h = rect
    if 0 <= i < w and 0 <= j < h:
        img.putpixel((x + i, y + j), color if len(color) == 4 else tuple(color) + (255,))


def paint(role):
    c = role
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    skin, hair = c["skin"], c["hair"]
    # --- testa ---
    for face, rect in HEAD.items():
        fill(img, rect, skin, 0.03, 1)
    style = c.get("hair_style", "short")
    top, front, back, right, left = (HEAD[k] for k in ("top", "front", "back", "right", "left"))
    if style != "bald":
        fill(img, top, hair, 0.08, 2)
        fill(img, back, hair, 0.08, 3)
        for side in (right, left):
            fill(img, (side[0], side[1], 8, 3 if style == "short" else 8), hair, 0.08, 4)
        fill(img, (front[0], front[1], 8, 2), hair, 0.08, 5)
        if style == "long":
            for side in (right, left):
                fill(img, (side[0] + (0 if side is right else 5), side[1], 3, 8), hair, 0.08, 6)
            fill(img, (front[0], front[1], 1, 5), hair)
            fill(img, (front[0] + 7, front[1], 1, 5), hair)
        else:
            px(img, front, 0, 2, shade(hair, 1.0))
            px(img, front, 7, 2, shade(hair, 1.0))
            px(img, front, 3, 2, shade(hair, 1.0))
            px(img, front, 4, 2, shade(hair, 1.0))
    else:
        fill(img, top, shade(skin, 0.96), 0.02, 2)
        fill(img, (back[0], back[1], 8, 2), shade(hair, 0.9), 0.05, 3)
    # occhi, naso, bocca
    eye = c.get("eye", (44, 70, 120))
    for ex in (1, 5):
        px(img, front, ex, 4, (250, 250, 250))
        px(img, front, ex + 1, 4, eye)
        px(img, front, ex, 3, shade(hair, 0.8) if c.get("brows", True) and style != "bald" else shade(skin, 0.85))
        px(img, front, ex + 1, 3, shade(hair, 0.8) if c.get("brows", True) and style != "bald" else shade(skin, 0.85))
    px(img, front, 3, 5, shade(skin, 0.88))
    px(img, front, 4, 5, shade(skin, 0.88))
    mouth = (150, 78, 70)
    px(img, front, 3, 6, mouth)
    px(img, front, 4, 6, mouth)
    if c.get("beard"):
        beard = c["beard"]
        full = c.get("beard_full", True)
        for j in range(5 if full else 6, 8):
            for i in range(8):
                if full or j >= 7:
                    px(img, front, i, j, shade(beard, 1 + 0.05 * ((i + j) % 2)))
        if full:
            px(img, front, 3, 6, mouth)
            px(img, front, 4, 6, mouth)
            for i in (0, 1, 6, 7):
                px(img, front, i, 4, shade(beard, 1.0))
        fill(img, (right[0], right[1] + 5, 8, 3), beard, 0.05, 8)
        fill(img, (left[0], left[1] + 5, 8, 3), beard, 0.05, 9)
        fill(img, (back[0], back[1] + 6, 8, 2), beard, 0.05, 10)
    if c.get("mustache"):
        for i in (2, 3, 4, 5):
            px(img, front, i, 5, shade(c["mustache"], 1.0))
    if c.get("glasses"):
        for i in (0, 1, 2, 4, 5, 6, 7):
            px(img, front, i, 4, (46, 40, 36))
        px(img, front, 3, 4, (46, 40, 36))
        px(img, front, 1, 4, (216, 226, 236))
        px(img, front, 5, 4, (216, 226, 236))
        px(img, front, 2, 4, eye)
        px(img, front, 6, 4, eye)
    if c.get("monocle"):
        px(img, front, 5, 3, (232, 196, 80))
        px(img, front, 6, 3, (232, 196, 80))
        px(img, front, 7, 3, (232, 196, 80))
        px(img, front, 7, 4, (232, 196, 80))
        px(img, front, 7, 5, (232, 196, 80))
    # cappello: livello esterno della testa
    hat = c.get("hat")
    if hat:
        col, trim = hat["color"], hat.get("trim", shade(hat["color"], 0.7))
        kind = hat["kind"]
        for face in ("top", "right", "left", "back", "front"):
            rect = HAT[face]
            if kind == "cap":
                rows = 3 if face != "front" else 3
            elif kind == "straw":
                rows = 4
            elif kind == "hood":
                rows = 8 if face != "front" else 8
            elif kind == "crown":
                rows = 2
            elif kind == "beret":
                rows = 2
            else:
                rows = 3
            rows = 8 if face == "top" else rows
            for j in range(rows):
                for i in range(8):
                    if kind == "hood" and face == "front" and 1 < i < 6 and j >= 1:
                        continue
                    if kind == "hood" and face in ("right", "left") and i < 0:
                        continue
                    f = 1.05 if (i + j) % 3 == 0 else 0.95
                    px(img, rect, i, j, shade(col, f))
            if kind in ("cap", "straw", "crown", "beret", "hood"):
                for i in range(8):
                    if face != "top":
                        px(img, rect, i, rows - 1, trim)
        if kind == "crown":
            for i in range(0, 8, 2):
                px(img, HAT["front"], i, 0, (255, 222, 90))
                px(img, HAT["back"], i, 0, (255, 222, 90))
            px(img, HAT["front"], 3, 1, (210, 40, 60))
            px(img, HAT["front"], 4, 1, (210, 40, 60))
        if kind == "straw":
            # falda piu' larga: la riga bassa del cappello in giallo paglia e una banda scura
            for face in ("front", "right", "left", "back"):
                for i in range(8):
                    px(img, HAT[face], i, 3, shade(col, 0.82))
    # --- corpo ---
    tunic, tunic2, pants, boots = c["tunic"], c.get("tunic2", c["tunic"]), c["pants"], c["boots"]
    for face, rect in BODY.items():
        fill(img, rect, tunic, 0.04, 20)
    bf, bb = BODY["front"], BODY["back"]
    belt = c.get("belt")
    if belt:
        for rect in (bf, bb, BODY["right"], BODY["left"]):
            fill(img, (rect[0], rect[1] + 9, rect[2], 1), belt)
        px(img, bf, 3, 9, (232, 196, 80))
        px(img, bf, 4, 9, (232, 196, 80))
    if c.get("apron"):
        ap = c["apron"]
        for j in range(2, 12):
            for i in range(1, 7):
                px(img, bf, i, j, shade(ap, 1 + 0.04 * ((i + j) % 2)))
        for i in (1, 6):
            px(img, bf, i, 0, shade(ap, 0.85))
            px(img, bf, i, 1, shade(ap, 0.85))
        for i in range(8):
            px(img, bb, i, 9, shade(ap, 0.85))
    if c.get("vest"):
        vc = c["vest"]
        for j in range(0, 10):
            for i in (0, 1, 6, 7):
                px(img, bf, i, j, shade(vc, 1.0))
        fill(img, (bb[0], bb[1], 8, 10), vc, 0.04, 24)
    if c.get("trim"):
        tr = c["trim"]
        for j in range(12):
            px(img, bf, 3, j, tr)
            px(img, bf, 4, j, tr)
        for i in range(8):
            px(img, bf, i, 0, tr)
            px(img, bf, i, 11, tr)
            px(img, bb, i, 11, tr)
    if c.get("collar"):
        col = c["collar"]
        for i in range(8):
            px(img, bf, i, 0, col)
        for i in (2, 3, 4, 5):
            px(img, bf, i, 1, col)
    if c.get("chain"):
        for i in (2, 3, 4, 5):
            px(img, bf, i, 1 + (0 if i in (2, 5) else 1), (240, 200, 70))
    if c.get("emblem"):
        e, ec = c["emblem"], c["emblem_color"]
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (0, 2)):
            px(img, bf, 5 + dx - 1, 3 + dy, ec)
    # --- braccia ---
    sleeve = c.get("sleeve", tunic)
    short = c.get("short_sleeves", False)
    for arm in (R_ARM, L_ARM):
        for face, rect in arm.items():
            fill(img, rect, sleeve, 0.04, 30)
        for face in ("front", "back", "right", "left"):
            x, y, w, h = arm[face]
            for j in range(h):
                if j >= (5 if short else 9):
                    for i in range(w):
                        px(img, arm[face], i, j, shade(skin, 1 + 0.02 * (j % 2)))
            if c.get("cuffs") and not short:
                for i in range(w):
                    px(img, arm[face], i, 8, c["cuffs"])
        fill(img, arm["bottom"], skin)
    if c.get("gloves"):
        for arm in (R_ARM, L_ARM):
            for face in ("front", "back", "right", "left"):
                for j in range(9, 12):
                    for i in range(4):
                        px(img, arm[face], i, j, c["gloves"])
    # --- gambe ---
    for leg in (R_LEG, L_LEG):
        for face, rect in leg.items():
            fill(img, rect, pants, 0.04, 40)
        for face in ("front", "back", "right", "left"):
            for j in range(8, 12):
                for i in range(4):
                    px(img, leg[face], i, j, shade(boots, 1 + 0.03 * ((i + j) % 2)))
            for i in range(4):
                px(img, leg[face], i, 8, shade(boots, 1.25))
        fill(img, leg["bottom"], shade(boots, 0.7))
    return img


def role(**kw):
    return kw


SKIN_LIGHT = (232, 190, 160)
SKIN_TAN = (206, 154, 116)
SKIN_DARK = (150, 104, 74)
SKIN_PALE = (240, 208, 184)

ROLES = {
    "fabbro": role(skin=SKIN_TAN, hair=(58, 36, 24), hair_style="short", beard=(104, 52, 30), tunic=(98, 98, 106),
                   sleeve=(150, 120, 90), short_sleeves=True, apron=(48, 38, 34), pants=(70, 58, 50),
                   boots=(40, 32, 28), belt=(52, 34, 22), gloves=(70, 48, 30)),
    "attrezzi": role(skin=SKIN_LIGHT, hair=(126, 84, 40), tunic=(74, 132, 78), tunic2=(54, 100, 58),
                     belt=(96, 62, 34), pants=(112, 84, 54), boots=(70, 48, 30),
                     hat=dict(kind="cap", color=(98, 70, 40), trim=(70, 48, 28)), cuffs=(54, 100, 58)),
    "oste": role(skin=SKIN_PALE, hair=(150, 70, 30), hair_style="short", mustache=(150, 70, 30),
                 tunic=(238, 226, 200), apron=(176, 48, 44), pants=(86, 66, 50), boots=(54, 38, 26),
                 sleeve=(238, 226, 200), short_sleeves=True),
    "contadino": role(skin=SKIN_TAN, hair=(90, 60, 30), tunic=(196, 170, 112), pants=(74, 96, 150),
                      boots=(80, 56, 34), vest=(74, 96, 150), belt=(120, 90, 50), cuffs=(150, 126, 80),
                      hat=dict(kind="straw", color=(222, 196, 104), trim=(168, 130, 56))),
    "stalliere": role(skin=SKIN_LIGHT, hair=(70, 48, 30), beard=(70, 48, 30), beard_full=False,
                      tunic=(168, 132, 90), vest=(110, 70, 40), belt=(70, 44, 26), pants=(92, 74, 56),
                      boots=(52, 36, 24), hat=dict(kind="cap", color=(120, 84, 48), trim=(80, 54, 30))),
    "stalliere-noleggio": role(skin=SKIN_DARK, hair=(30, 22, 18), tunic=(52, 96, 150), tunic2=(40, 74, 120),
                               belt=(180, 150, 70), pants=(54, 54, 64), boots=(44, 34, 28), trim=(230, 214, 160),
                               hat=dict(kind="cap", color=(52, 96, 150), trim=(230, 214, 160)),
                               cuffs=(230, 214, 160)),
    "banchiere": role(skin=SKIN_PALE, hair=(190, 190, 196), hair_style="short", beard=(200, 200, 206),
                      tunic=(78, 40, 110), trim=(236, 200, 80), belt=(236, 200, 80), pants=(40, 30, 58),
                      boots=(30, 24, 30), monocle=True, chain=True, cuffs=(236, 200, 80)),
    "guida": role(skin=SKIN_LIGHT, hair=(70, 50, 36), hair_style="long", tunic=(226, 230, 238),
                  trim=(60, 120, 190), belt=(60, 120, 190), pants=(60, 100, 150), boots=(84, 66, 50),
                  collar=(60, 120, 190), cuffs=(60, 120, 190)),
    "notaio": role(skin=SKIN_PALE, hair=(140, 140, 146), hair_style="short", tunic=(36, 34, 40),
                   collar=(240, 240, 244), pants=(30, 28, 34), boots=(24, 22, 24), glasses=True,
                   belt=(80, 62, 40), cuffs=(240, 240, 244)),
    "anagrafe": role(skin=SKIN_TAN, hair=(40, 30, 28), hair_style="short", tunic=(96, 110, 128),
                     collar=(232, 232, 236), pants=(54, 60, 74), boots=(36, 34, 36), glasses=True,
                     belt=(60, 60, 70), cuffs=(232, 232, 236)),
    "vip": role(skin=SKIN_LIGHT, hair=(30, 28, 32), hair_style="short", tunic=(24, 24, 30), trim=(240, 200, 70),
                belt=(240, 200, 70), pants=(24, 24, 30), boots=(240, 200, 70), chain=True, mustache=(30, 28, 32),
                hat=dict(kind="crown", color=(240, 200, 70), trim=(190, 140, 40)), cuffs=(240, 200, 70)),
    "sarto": role(skin=SKIN_LIGHT, hair=(110, 70, 90), hair_style="long", tunic=(150, 60, 110),
                  apron=(236, 226, 206), pants=(70, 50, 80), boots=(60, 40, 50), belt=(236, 226, 206)),
    "maestro": role(skin=SKIN_TAN, hair=(60, 40, 30), tunic=(150, 100, 40), trim=(240, 210, 120),
                    belt=(80, 50, 24), pants=(72, 58, 46), boots=(50, 38, 28), mustache=(60, 40, 30),
                    hat=dict(kind="beret", color=(150, 100, 40), trim=(110, 70, 28)), cuffs=(240, 210, 120)),
}


def front_view(skin_img, scale=8):
    """Davanti e dietro: testa, corpo, braccia e gambe dalla texture, affiancati."""
    def crop(rect):
        x, y, w, h = rect
        return skin_img.crop((x, y, x + w, y + h))

    def figure(side):
        canvas = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
        head_rect, hat_rect = HEAD[side], HAT[side]
        canvas.alpha_composite(crop(head_rect), (4, 0))
        canvas.alpha_composite(crop(hat_rect), (4, 0))
        canvas.alpha_composite(crop(BODY[side]), (4, 8))
        if side == "front":
            canvas.alpha_composite(crop(R_ARM["front"]), (0, 8))
            canvas.alpha_composite(crop(L_ARM["front"]), (12, 8))
            canvas.alpha_composite(crop(R_LEG["front"]), (4, 20))
            canvas.alpha_composite(crop(L_LEG["front"]), (8, 20))
        else:
            canvas.alpha_composite(crop(R_ARM["back"]), (12, 8))
            canvas.alpha_composite(crop(L_ARM["back"]), (0, 8))
            canvas.alpha_composite(crop(R_LEG["back"]), (8, 20))
            canvas.alpha_composite(crop(L_LEG["back"]), (4, 20))
        return canvas.resize((16 * scale, 32 * scale), Image.NEAREST)
    return figure("front"), figure("back")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    images = {}
    for name, cfg in ROLES.items():
        image = paint(cfg)
        image.save(OUT / f"{name}.png", optimize=True)
        images[name] = image
    cols = 6
    cell_w, cell_h = 16 * 6 * 2 + 24, 32 * 6 + 44
    rows = (len(images) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell_w, rows * cell_h), (48, 58, 52, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, image) in enumerate(images.items()):
        front, back = front_view(image, 6)
        x, y = (i % cols) * cell_w, (i // cols) * cell_h
        sheet.alpha_composite(front, (x + 8, y + 34))
        sheet.alpha_composite(back, (x + 16 + 16 * 6, y + 34))
        d.text((x + 10, y + 10), name, fill=(240, 224, 190, 255))
    out = ROOT / "anteprime"
    out.mkdir(exist_ok=True)
    sheet.convert("RGB").save(out / "anteprima-skin-npc.png")
    print(len(images), "skin")


if __name__ == "__main__":
    main()
