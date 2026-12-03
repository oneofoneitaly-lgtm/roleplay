"""Hotbar e inventario in stile medievale: legno e pergamena.

Sostituisce texture del gioco (assets/minecraft): nasconde cuori, cibo, armatura e barra
dell'esperienza (li ridisegna la HUD di Scirocca), ridisegna la hotbar a riquadri separati e
le schermate di inventario, bauli e banco da lavoro. Le posizioni dei riquadri sono quelle
del gioco: cambia solo l'aspetto.
"""
from PIL import Image, ImageDraw

import random

CLEAR = (0, 0, 0, 0)
# hotbar: tavolette di legno
BOX = (74, 48, 26, 225)
BOX_EDGE = (176, 134, 82, 255)
SELECTED = (236, 190, 74, 255)
MARKER = (150, 28, 28, 255)

# schermate: cornice di legno e pergamena
WOOD = (92, 58, 30, 255)
WOOD_DARK = (58, 35, 17, 255)
WOOD_LIGHT = (132, 88, 48, 255)
PARCH = (222, 201, 160, 255)
PARCH_DARK = (200, 174, 128, 255)
PANEL = PARCH
PANEL_EDGE = WOOD_DARK
ACCENT = WOOD_LIGHT
SLOT = (192, 164, 116, 255)
SLOT_EDGE = (238, 222, 186, 255)
SLOT_SHADE = (96, 66, 36, 255)
CHIP = (236, 221, 184, 255)
INK = (110, 72, 38, 255)
_RNG = random.Random(7)


def canvas(width, height):
    return Image.new("RGBA", (width, height), CLEAR)


# ---------------------------------------------------------------- HUD del gioco

def heart_files():
    names = ["container", "container_blinking", "container_hardcore",
             "container_hardcore_blinking"]
    for kind in ("", "poisoned_", "withered_", "absorbing_", "frozen_"):
        for hardcore in ("", "hardcore_"):
            for size in ("full", "half"):
                for blink in ("", "_blinking"):
                    names.append(f"{kind}{hardcore}{size}{blink}")
    return names


def hidden():
    """Percorso (sotto gui/sprites/hud) e dimensione delle immagini da rendere invisibili."""
    files = [(f"heart/{name}", (9, 9)) for name in heart_files()]
    files += [(f"food_{size}{hunger}", (9, 9))
              for size in ("empty", "half", "full") for hunger in ("", "_hunger")]
    files += [(f"armor_{size}", (9, 9)) for size in ("empty", "half", "full")]
    files += [(name, (182, 5)) for name in (
        "experience_bar_background", "experience_bar_progress", "locator_bar_background")]
    return files


def hotbar():
    image = canvas(182, 22)
    draw = ImageDraw.Draw(image)
    for slot in range(9):
        left = 2 + slot * 20
        draw.rectangle([left, 2, left + 17, 19], fill=BOX, outline=WOOD_DARK)
        draw.line([(left + 1, 3), (left + 16, 3)], fill=BOX_EDGE)
        draw.line([(left + 1, 3), (left + 1, 18)], fill=BOX_EDGE)
    return image


def selection():
    """Cornice del riquadro scelto con il triangolo azzurro sopra."""
    image = canvas(24, 23)
    draw = ImageDraw.Draw(image)
    draw.rectangle([3, 3, 20, 20], outline=SELECTED)
    draw.rectangle([2, 2, 21, 21], outline=WOOD_DARK)
    for row in range(3):
        draw.line([(9 + row, row), (14 - row, row)], fill=MARKER)
    return image


def offhand(left):
    image = canvas(29, 24)
    x = 2 if left else 9
    ImageDraw.Draw(image).rectangle([x, 3, x + 17, 20], fill=BOX, outline=WOOD_DARK)
    return image


# ---------------------------------------------------------------- schermate

def panel(draw, width, height):
    """Cornice di legno a venature, dentro pergamena macchiata."""
    draw.rectangle([0, 0, width - 1, height - 1], fill=WOOD)
    for y in range(height):
        for x in range(width):
            r = _RNG.random()
            if (y + x // 9) % 4 == 0 and r < 0.5:
                draw.point((x, y), fill=WOOD_DARK)
            elif r < 0.07:
                draw.point((x, y), fill=WOOD_LIGHT)
    draw.rectangle([0, 0, width - 1, height - 1], outline=WOOD_DARK)
    draw.line([(1, 1), (width - 2, 1)], fill=WOOD_LIGHT)
    draw.line([(1, 1), (1, height - 2)], fill=WOOD_LIGHT)
    draw.rectangle([3, 3, width - 4, height - 4], fill=PARCH)
    for y in range(4, height - 4):
        for x in range(4, width - 4):
            r = _RNG.random()
            if r < 0.10:
                draw.point((x, y), fill=PARCH_DARK)
            elif r < 0.13:
                draw.point((x, y), fill=(236, 220, 184, 255))
    draw.rectangle([3, 3, width - 4, height - 4], outline=WOOD_DARK)
    for (x, y) in ((1, 1), (width - 2, 1), (1, height - 2), (width - 2, height - 2)):
        draw.point((x, y), fill=(196, 160, 70, 255))


def slot(draw, x, y, size=18):
    """Casella incassata nella pergamena: ombra in alto a sinistra, luce in basso a destra."""
    edge = (size - 16) // 2
    left, top = x - edge, y - edge
    right, bottom = left + size - 1, top + size - 1
    draw.rectangle([left, top, right, bottom], fill=SLOT)
    draw.line([(left, top), (right, top)], fill=SLOT_SHADE)
    draw.line([(left, top), (left, bottom)], fill=SLOT_SHADE)
    draw.line([(left + 1, bottom), (right, bottom)], fill=SLOT_EDGE)
    draw.line([(right, top + 1), (right, bottom)], fill=SLOT_EDGE)


def chip(draw, left, top, right, bottom):
    """Nastro di pergamena chiara dietro ai titoli."""
    draw.rectangle([left, top, right, bottom], fill=CHIP)
    draw.line([(left, bottom), (right, bottom)], fill=PARCH_DARK)


def arrow(draw, x, y):
    draw.rectangle([x, y + 5, x + 12, y + 7], fill=INK)
    for step in range(7):
        draw.line([(x + 12 + step, y + step), (x + 12 + step, y + 12 - step)], fill=INK)


def own_slots(draw, top, hotbar_top):
    for row in range(3):
        for column in range(9):
            slot(draw, 8 + column * 18, top + row * 18)
    for column in range(9):
        slot(draw, 8 + column * 18, hotbar_top)


def inventory():
    sheet = canvas(256, 256)
    draw = ImageDraw.Draw(sheet)
    panel(draw, 176, 166)
    for y in (8, 26, 44, 62):
        slot(draw, 8, y)
    draw.rectangle([26, 8, 75, 78], fill=(150, 118, 76, 255), outline=SLOT_SHADE)
    slot(draw, 77, 62)
    for x in (98, 116):
        for y in (18, 36):
            slot(draw, x, y)
    arrow(draw, 134, 29)
    slot(draw, 154, 28)
    chip(draw, 95, 4, 167, 15)
    own_slots(draw, 84, 142)
    return sheet


def chest():
    """Bauli fino a sei righe: il gioco prende la parte alta e poi quella da y=126."""
    sheet = canvas(256, 256)
    draw = ImageDraw.Draw(sheet)
    panel(draw, 176, 222)
    for row in range(6):
        for column in range(9):
            slot(draw, 8 + column * 18, 18 + row * 18)
    chip(draw, 6, 4, 170, 15)
    chip(draw, 6, 127, 62, 138)
    own_slots(draw, 140, 198)
    return sheet


def crafting():
    sheet = canvas(256, 256)
    draw = ImageDraw.Draw(sheet)
    panel(draw, 176, 166)
    for row in range(3):
        for column in range(3):
            slot(draw, 30 + column * 18, 17 + row * 18)
    arrow(draw, 90, 35)
    slot(draw, 124, 35, 26)
    chip(draw, 6, 4, 170, 15)
    chip(draw, 6, 70, 62, 81)
    own_slots(draw, 84, 142)
    return sheet


def build(root, save):
    textures = root / "assets" / "minecraft" / "textures" / "gui"
    hud = textures / "sprites" / "hud"
    for name, size in hidden():
        save(canvas(*size), hud / f"{name}.png")
    save(hotbar(), hud / "hotbar.png")
    save(selection(), hud / "hotbar_selection.png")
    save(offhand(True), hud / "hotbar_offhand_left.png")
    save(offhand(False), hud / "hotbar_offhand_right.png")
    save(inventory(), textures / "container" / "inventory.png")
    save(chest(), textures / "container" / "generic_54.png")
    save(crafting(), textures / "container" / "crafting_table.png")
