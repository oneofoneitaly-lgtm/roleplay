"""Il giubbotto antiproiettile delle gang: texture indossata, icona e definizioni.

Un solo colore (nero opaco) per tutte le gang. La texture indossata e' al doppio della
risoluzione di quella del gioco (128x64) e usa la stessa disposizione: contano solo le
facce del busto.
"""
import random

from PIL import Image, ImageDraw

BASE = (35, 38, 44, 255)
LIGHT = (58, 63, 73, 255)
EDGE = (80, 86, 98, 255)
DARK = (22, 24, 29, 255)
DEEP = (11, 12, 15, 255)
BUCKLE = (118, 124, 136, 255)
CLEAR = (0, 0, 0, 0)


def fabric(image, box, color=BASE, seed=1):
    """Tessuto: tinta piena con una leggera grana, sempre uguale a ogni rigenerazione."""
    noise = random.Random(seed)
    for y in range(box[1], box[3] + 1):
        for x in range(box[0], box[2] + 1):
            delta = noise.choice((-3, -1, 0, 0, 1, 3))
            image.putpixel((x, y), tuple(max(0, c + delta) for c in color[:3]) + (255,))


def block(image, box, color=BASE, seed=1):
    """Un elemento in rilievo: luce in alto, ombra in basso e a destra."""
    fabric(image, box, color, seed)
    draw = ImageDraw.Draw(image)
    left, top, right, bottom = box
    draw.line([(left, top), (right, top)], fill=EDGE)
    draw.line([(left, top + 1), (left, bottom)], fill=LIGHT)
    draw.line([(right, top + 1), (right, bottom)], fill=DARK)
    draw.line([(left, bottom), (right, bottom)], fill=DEEP)


def webbing(image, left, right, y):
    """Una fettuccia MOLLE con le cuciture."""
    for x in range(left, right + 1):
        image.putpixel((x, y), DEEP if (x - left) % 4 == 3 else LIGHT)
        image.putpixel((x, y + 1), DARK)


def front():
    face = Image.new("RGBA", (16, 24), CLEAR)
    for left in (1, 11):
        block(face, (left, 0, left + 3, 5), DARK, left)
        face.putpixel((left + 1, 3), BUCKLE)
        face.putpixel((left + 2, 3), BUCKLE)
    block(face, (1, 4, 14, 20), BASE, 3)
    # Riquadro in velcro sul petto.
    block(face, (4, 5, 11, 8), DARK, 4)
    ImageDraw.Draw(face).line([(5, 7), (10, 7)], fill=EDGE)
    webbing(face, 2, 13, 10)
    # Tre portacaricatori con aletta e linguetta.
    for index, left in enumerate((1, 6, 11)):
        block(face, (left, 13, left + 3, 20), BASE, 10 + index)
        block(face, (left, 13, left + 3, 15), DARK, 20 + index)
        face.putpixel((left + 1, 16), BUCKLE)
        face.putpixel((left + 2, 16), DEEP)
    block(face, (0, 20, 15, 22), DARK, 5)
    for x in (7, 8):
        face.putpixel((x, 21), BUCKLE)
    return face


def back():
    face = Image.new("RGBA", (16, 24), CLEAR)
    for left in (1, 11):
        block(face, (left, 0, left + 3, 5), DARK, 30 + left)
    block(face, (1, 3, 14, 20), BASE, 6)
    # Maniglia di trascinamento.
    block(face, (5, 4, 10, 6), DEEP, 7)
    ImageDraw.Draw(face).line([(6, 5), (9, 5)], fill=BUCKLE)
    for y in (8, 11, 14, 17):
        webbing(face, 2, 13, y)
    block(face, (0, 20, 15, 22), DARK, 8)
    return face


def side():
    face = Image.new("RGBA", (8, 24), CLEAR)
    # Fascia sui fianchi; sopra resta il foro del braccio.
    block(face, (0, 12, 7, 22), BASE, 9)
    for y in (14, 17):
        webbing(face, 0, 7, y)
    block(face, (0, 20, 7, 22), DARK, 11)
    return face


def top():
    face = Image.new("RGBA", (16, 8), CLEAR)
    for left in (1, 11):
        block(face, (left, 0, left + 3, 7), DARK, 40 + left)
    return face


def worn():
    texture = Image.new("RGBA", (128, 64), CLEAR)
    texture.paste(top(), (40, 32))
    texture.paste(side(), (32, 40))
    texture.paste(front(), (40, 40))
    texture.paste(side().transpose(Image.FLIP_LEFT_RIGHT), (56, 40))
    texture.paste(back(), (64, 40))
    return texture


def icon():
    image = Image.new("RGBA", (32, 32), CLEAR)
    for left in (7, 20):
        block(image, (left, 2, left + 4, 10), DARK, 50 + left)
        image.putpixel((left + 2, 6), BUCKLE)
    block(image, (5, 8, 26, 27), BASE, 51)
    block(image, (2, 19, 5, 27), DARK, 52)
    block(image, (26, 19, 29, 27), DARK, 53)
    block(image, (10, 10, 21, 13), DARK, 54)
    ImageDraw.Draw(image).line([(12, 12), (19, 12)], fill=EDGE)
    webbing(image, 7, 24, 15)
    for index, left in enumerate((6, 13, 20)):
        block(image, (left, 18, left + 5, 27), BASE, 55 + index)
        block(image, (left, 18, left + 5, 20), DARK, 60 + index)
        image.putpixel((left + 2, 22), BUCKLE)
        image.putpixel((left + 3, 22), BUCKLE)
    block(image, (3, 27, 28, 29), DARK, 63)
    return outlined(image)


def outlined(image):
    """Un contorno chiaro, per staccare l'icona scura dai riquadri scuri dell'inventario."""
    result = image.copy()
    width, height = image.size
    for y in range(height):
        for x in range(width):
            if image.getpixel((x, y))[3] == 0 and any(
                    0 <= x + dx < width and 0 <= y + dy < height
                    and image.getpixel((x + dx, y + dy))[3] > 0
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                result.putpixel((x, y), EDGE)
    return result


def build(assets, save, write_json):
    save(worn(), assets / "textures" / "entity" / "equipment" / "humanoid" / "giubbotto.png")
    save(icon(), assets / "textures" / "item" / "giubbotto.png")
    write_json(assets / "equipment" / "giubbotto.json",
               {"layers": {"humanoid": [{"texture": "scirocca:giubbotto"}]}})
    write_json(assets / "models" / "item" / "giubbotto.json",
               {"parent": "minecraft:item/generated",
                "textures": {"layer0": "scirocca:item/giubbotto"}})
    write_json(assets / "items" / "giubbotto.json",
               {"model": {"type": "minecraft:model", "model": "scirocca:item/giubbotto"}})
