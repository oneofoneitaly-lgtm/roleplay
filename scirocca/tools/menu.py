"""Grafica dei menu del Contatto, font piccolo, icone della HUD e skin del contatto.

Usato da tools/pack.py. Le posizioni dei riquadri devono coincidere con GangLayout.java.
"""
from PIL import Image, ImageDraw

# ---------------------------------------------------------------- font piccolo (alto 5)

SMALL = {
    "A": ".##.|#..#|####|#..#|#..#", "B": "###.|#..#|###.|#..#|###.", "C": ".###|#...|#...|#...|.###",
    "D": "###.|#..#|#..#|#..#|###.", "E": "####|#...|###.|#...|####", "F": "####|#...|###.|#...|#...",
    "G": ".###|#...|#.##|#..#|.###", "H": "#..#|#..#|####|#..#|#..#", "I": "###|.#.|.#.|.#.|###",
    "J": "..##|...#|...#|#..#|.##.", "K": "#..#|#.#.|##..|#.#.|#..#", "L": "#...|#...|#...|#...|####",
    "M": "#...#|##.##|#.#.#|#...#|#...#", "N": "#...#|##..#|#.#.#|#..##|#...#",
    "O": ".##.|#..#|#..#|#..#|.##.", "P": "###.|#..#|###.|#...|#...", "Q": ".##.|#..#|#..#|#.#.|.#.#",
    "R": "###.|#..#|###.|#.#.|#..#", "S": ".###|#...|.##.|...#|###.", "T": "###|.#.|.#.|.#.|.#.",
    "U": "#..#|#..#|#..#|#..#|.##.", "V": "#...#|#...#|#...#|.#.#.|..#..",
    "W": "#...#|#...#|#.#.#|##.##|#...#", "X": "#..#|#..#|.##.|#..#|#..#",
    "Y": "#...#|.#.#.|..#..|..#..|..#..", "Z": "####|..#.|.#..|#...|####",
    "0": ".##.|#..#|#..#|#..#|.##.", "1": ".#.|##.|.#.|.#.|###", "2": "###.|...#|.##.|#...|####",
    "3": "###.|...#|.##.|...#|###.", "4": "#..#|#..#|####|...#|...#", "5": "####|#...|###.|...#|###.",
    "6": ".##.|#...|###.|#..#|.##.", "7": "####|...#|..#.|.#..|.#..", "8": ".##.|#..#|.##.|#..#|.##.",
    "9": ".##.|#..#|.###|...#|.##.", "+": "...|.#.|###|.#.|...", "-": "...|...|###|...|...",
    "/": "..#|..#|.#.|#..|#..", ":": ".|#|.|#|.", ".": ".|.|.|.|#", ",": "..|..|..|.#|#.",
    "'": "#|#|.|.|.", "!": "#|#|#|.|#", "?": "###.|...#|.##.|....|.#..", "#": ".#.#.|#####|.#.#.|#####|.#.#.",
    "€": ".###|###.|#...|###.|.###", "_": "....|....|....|....|####", "|": "#|#|#|#|#",
}
SMALL_CELL = 5
SMALL_COLUMNS = 8


def small_rows(letter):
    return SMALL[letter].split("|")


def small_width(text, scale=1):
    return (sum(3 if c == " " else len(small_rows(c)[0]) + 1 for c in text) - 1) * scale


def small_text(draw, x, y, text, color, scale=1):
    for letter in text:
        if letter == " ":
            x += 3 * scale
            continue
        rows = small_rows(letter)
        for row, bits in enumerate(rows):
            for column, bit in enumerate(bits):
                if bit == "#":
                    left, top = x + column * scale, y + row * scale
                    draw.rectangle([left, top, left + scale - 1, top + scale - 1], fill=color)
        x += (len(rows[0]) + 1) * scale


def small_font(save, write_json, assets):
    """font/small.json: maiuscole (le minuscole usano gli stessi disegni) e riserva vanilla."""
    letters = list(SMALL)
    lines = (len(letters) + SMALL_COLUMNS - 1) // SMALL_COLUMNS
    sheet = Image.new("RGBA", (SMALL_COLUMNS * SMALL_CELL, lines * SMALL_CELL), (0, 0, 0, 0))
    draw = ImageDraw.Draw(sheet)
    for index, letter in enumerate(letters):
        small_text(draw, index % SMALL_COLUMNS * SMALL_CELL, index // SMALL_COLUMNS * SMALL_CELL,
                   letter, (255, 255, 255, 255))
    save(sheet, assets / "textures" / "font" / "small.png")

    def grid(mapping):
        padded = mapping + ["\u0000"] * (lines * SMALL_COLUMNS - len(mapping))
        return ["".join(padded[i:i + SMALL_COLUMNS]) for i in range(0, len(padded), SMALL_COLUMNS)]

    base = {"type": "bitmap", "file": "scirocca:font/small.png", "ascent": 5, "height": SMALL_CELL}
    lower = [c.lower() if c.isalpha() else "\u0000" for c in letters]
    write_json(assets / "font" / "small.json", {"providers": [
        {"type": "space", "advances": {" ": 3}},
        {**base, "chars": grid(letters)},
        {**base, "chars": grid(lower)},
        {"type": "reference", "id": "minecraft:default"},
    ]})


# ---------------------------------------------------------------- icone della HUD (9x9)

HUD_ART = {
    "hud_lavoro": ("...###...", "...#.#...", "#########", "#########", "####.####",
                   "....#....", "#########", "#########", "........."),
    "hud_gang": ("..#####..", ".#######.", "#########", "#..###..#", "#..###..#",
                 "####.####", ".#######.", "..#.#.#..", "........."),
    "hud_banca": ("....#....", "..#####..", "#########", ".#..#..#.", ".#..#..#.",
                  ".#..#..#.", "#########", "#########", "........."),
    "hud_online": ("..##.....", ".####.##.", ".####.##.", "..##.....", ".....###.",
                   "####.####", "######.##", "######...", "........."),
    "hud_ora": ("..#####..", ".###.###.", "####.####", "####.####", "####...##",
                "#########", ".#######.", "..#####..", "........."),
}
HUD_ORDER = ["hud_lavoro", "hud_gang", "hud_banca", "hud_online", "hud_ora"]


def hud_icon(name):
    image = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    for y, row in enumerate(HUD_ART[name]):
        for x, pixel in enumerate(row):
            if pixel == "#":
                shade = 235 - y * 8
                image.putpixel((x, y), (shade, shade + 3, shade + 12, 255))
    return image


# ---------------------------------------------------------------- sfondi dei menu

WIDTH, HEIGHT = 176, 222
NIGHT = (17, 20, 36, 246)
HEADER = (30, 35, 64, 255)
BODY = (22, 27, 48, 246)
BOTTOM = (14, 17, 31, 246)
SLOT = (31, 37, 64, 255)
SLOT_EDGE = (52, 60, 99, 255)
EDGE = (68, 78, 122, 255)
WHITE = (255, 255, 255, 255)
CORAL = (255, 107, 74)
AMBER = (255, 181, 71)
TEAL = (46, 230, 197)
RED = (255, 59, 92)
BLUE = (77, 141, 255)
SAND = (242, 227, 198)
PURPLE = (197, 140, 255)
GRAY = (150, 158, 184)

# Pittogrammi 9x9 dei riquadri.
ICONS = {
    "membri": ("..##.....", ".####.##.", ".####.##.", "..##.....", ".....###.",
               "####.####", "######.##", "######...", "........."),
    "assumi": ("..###....", ".#####...", ".#####...", "..###..#.", ".....#####",
               ".#####.#.", "#######..", "#######..", "........."),
    "cassa": ("..#####..", ".#.....#.", "#########", "#########", "###...###",
              "###.#.###", "###...###", "#########", "........."),
    "armeria": (".........", "#########", "#########", "..######.", "..###....",
                ".##.#....", ".##......", "##.......", "........."),
    "kit": ("..#####..", ".#######.", "#########", "....#....", "####.####",
            "####.####", "#########", "#########", "........."),
    "classifica": ("...###...", "...###...", "...###...", "###.#....", "###.#.###",
                   "###.#.###", "#########", "#########", "........."),
    "esci": ("#####....", "#........", "#.....#..", "#.....##.", "#..######",
             "#.....##.", "#.....#..", "#####....", "........."),
    "sciogli": ("#.......#", "##.....##", ".##...##.", "..##.##..", "...###...",
                "..##.##..", ".##...##.", "##.....##", "#.......#"),
    "fonda": ("....#....", "....#....", "...###...", "#########", ".#######.",
              "..#####..", ".###.###.", ".#.....#.", "........."),
    "si": (".........", "........#", ".......##", "......##.", "#....##..",
           "##..##...", ".####....", "..##.....", "........."),
    "no": ("##.....##", "###...###", ".###.###.", "..#####..", "...###...",
           "..#####..", ".###.###.", "###...###", "##.....##"),
    "su": ("....#....", "...###...", "..#####..", ".#######.", "#########",
           "...###...", "...###...", "...###...", "........."),
    "giu": ("...###...", "...###...", "...###...", "#########", ".#######.",
            "..#####..", "...###...", "....#....", "........."),
    "corona": (".........", "#...#...#", "##..#..##", "###.#.###", "#########",
               "#########", ".........", "#########", "........."),
    "indietro": ("...#.....", "..##.....", ".###.....", "########.", "#########",
                 "########.", ".###.....", "..##.....", "...#....."),
}

# (colonna, riga, larghezza, altezza, icona, scritta, colore) — come GangLayout.java
BACK = (0, 5, 3, 1, "indietro", "INDIETRO", GRAY)
MAIN = [
    (0, 1, 3, 2, "membri", "MEMBRI", BLUE), (3, 1, 3, 2, "assumi", "ASSUMI", TEAL),
    (6, 1, 3, 2, "cassa", "CASSA", AMBER), (0, 3, 3, 2, "armeria", "ARMERIA", RED),
    (3, 3, 3, 2, "kit", "KIT START", CORAL), (6, 3, 3, 2, "classifica", "CLASSIFICA", PURPLE),
]
VISITOR = [
    (2, 1, 5, 2, "fonda", "FONDA LA TUA GANG", CORAL),
    (3, 4, 3, 2, "classifica", "CLASSIFICA", PURPLE),
]
MENUS = {
    # nome: (riquadri, caselle evidenziate, righe di caselle per gli elenchi)
    "principale": (MAIN + [(3, 5, 3, 1, "esci", "LASCIA", GRAY)], [4], []),
    "principale_capo": (MAIN + [(3, 5, 3, 1, "sciogli", "SCIOGLI", RED)], [4], []),
    "fonda": (VISITOR, [31], []),
    "fonda_invito": (VISITOR + [(0, 4, 3, 2, "si", "ACCETTA", TEAL),
                                (6, 4, 3, 2, "no", "RIFIUTA", RED)], [31], []),
    "elenco": ([BACK], [48, 50], [1, 2, 3, 4]),
    "membro": ([(0, 2, 3, 2, "su", "PROMUOVI", TEAL), (3, 2, 3, 2, "giu", "DEGRADA", AMBER),
                (6, 2, 3, 2, "no", "LICENZIA", RED),
                (2, 4, 5, 1, "corona", "CEDI IL COMANDO", AMBER), BACK], [13], []),
    "cassa": ([(0, 1, 2, 2, "su", "+100", TEAL), (2, 1, 2, 2, "su", "+500", TEAL),
               (5, 1, 2, 2, "su", "+1000", TEAL), (7, 1, 2, 2, "su", "ALTRO", TEAL),
               (0, 3, 2, 2, "giu", "-100", RED), (2, 3, 2, 2, "giu", "-500", RED),
               (5, 3, 2, 2, "giu", "-1000", RED), (7, 3, 2, 2, "giu", "ALTRO", RED), BACK],
              [4, 49], []),
    "conferma": ([(0, 3, 4, 2, "si", "CONFERMA", TEAL), (5, 3, 4, 2, "no", "ANNULLA", RED)],
                 [13], []),
    "kit": ([(2, 3, 5, 2, "kit", "RITIRA IL PACCHETTO", TEAL), BACK], [], [1]),
}
MENU_ORDER = list(MENUS)


def shade(color, factor, alpha=255):
    return tuple(min(255, int(c * factor)) for c in color) + (alpha,)


def slot_frame(draw, column, y, edge=SLOT_EDGE):
    x = 7 + column * 18
    draw.rectangle([x, y, x + 17, y + 17], fill=edge)
    draw.rectangle([x + 1, y + 1, x + 16, y + 16], fill=SLOT)


def icon(draw, x, y, name, color, scale):
    for row, bits in enumerate(ICONS[name]):
        for column, bit in enumerate(bits[:9]):
            if bit == "#":
                left, top = x + column * scale, y + row * scale
                draw.rectangle([left, top + 1, left + scale - 1, top + scale], fill=(0, 0, 0, 110))
                draw.rectangle([left, top, left + scale - 1, top + scale - 1], fill=color)


def tile(draw, column, row, width, height, name, label, color):
    x, y = 7 + column * 18 + 1, 17 + row * 18 + 1
    w, h = width * 18 - 2, height * 18 - 2
    draw.rounded_rectangle([x, y, x + w - 1, y + h - 1], radius=3, fill=shade(color, 0.22),
                           outline=shade(color, 0.72))
    # Fascia chiara in alto: da' volume al pulsante.
    draw.line([(x + 3, y + 1), (x + w - 4, y + 1)], fill=shade(color, 0.45))
    draw.line([(x + 3, y + h - 2), (x + w - 4, y + h - 2)], fill=shade(color, 0.12))
    if height >= 2:
        icon(draw, x + (w - 18) // 2, y + 4, name, shade(color, 1.05), 2)
        left = x + (w - small_width(label)) // 2
        small_text(draw, left + 1, y + h - 8, label, (0, 0, 0, 160))
        small_text(draw, left, y + h - 9, label, WHITE)
    else:
        total = 9 + 3 + small_width(label)
        left = x + (w - total) // 2
        icon(draw, left, y + 3, name, shade(color, 1.1), 1)
        small_text(draw, left + 13, y + 7, label, (0, 0, 0, 160))
        small_text(draw, left + 12, y + 6, label, WHITE)


def background(name):
    tiles, highlights, list_rows = MENUS[name]
    image = Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle([0, 0, WIDTH - 1, HEIGHT - 1], radius=7, fill=NIGHT, outline=EDGE)
    # Testata con la striscia calda di Scirocca.
    draw.rounded_rectangle([2, 2, WIDTH - 3, 15], radius=4, fill=HEADER)
    for x in range(4, WIDTH - 4):
        mix = (x - 4) / (WIDTH - 9)
        color = tuple(int(CORAL[i] + (AMBER[i] - CORAL[i]) * mix) for i in range(3)) + (255,)
        draw.point((x, 15), fill=color)
    for i in range(3):
        draw.line([(WIDTH - 20 + i * 5, 4), (WIDTH - 25 + i * 5, 13)],
                  fill=(CORAL if i < 2 else AMBER) + (150,))
    draw.rectangle([3, 17, WIDTH - 4, 125], fill=BODY)
    # Inventario del giocatore.
    draw.rectangle([3, 127, WIDTH - 4, HEIGHT - 4], fill=BOTTOM)
    draw.line([(7, 127), (WIDTH - 8, 127)], fill=EDGE)
    for row in range(3):
        for column in range(9):
            slot_frame(draw, column, 139 + row * 18)
    for column in range(9):
        slot_frame(draw, column, 197)
    for row in list_rows:
        for column in range(9):
            slot_frame(draw, column, 17 + row * 18)
    for slot in highlights:
        slot_frame(draw, slot % 9, 17 + (slot // 9) * 18, edge=AMBER + (255,))
    for entry in tiles:
        tile(draw, *entry)
    return image


def gui_font(save, write_json, assets):
    """font/gui.json: uno sfondo per carattere, da U+E101, e i due spazi negativi."""
    providers = [{"type": "space", "advances": {"": -8, "": -169}}]
    for index, name in enumerate(MENU_ORDER):
        save(background(name), assets / "textures" / "gui" / f"{name}.png")
        providers.append({"type": "bitmap", "file": f"scirocca:gui/{name}.png",
                          "ascent": 13, "height": HEIGHT, "chars": [chr(0xE101 + index)]})
    write_json(assets / "font" / "gui.json", {"providers": providers})


# ---------------------------------------------------------------- skin del contatto

def contact_skin():
    """Skin 64x64: completo scuro, cravatta corallo, occhiali da sole e cappello."""
    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    skin, skin_dark = (199, 146, 108, 255), (168, 118, 86, 255)
    hair, suit, suit_dark = (33, 24, 22, 255), (38, 40, 52, 255), (27, 29, 39, 255)
    lapel, shirt, tie = (55, 58, 74, 255), (233, 235, 240, 255), (255, 107, 74, 255)
    trousers, shoe, gold = (24, 25, 33, 255), (10, 10, 13, 255), (255, 191, 71, 255)
    lens, shine = (8, 10, 16, 255), (120, 190, 220, 255)

    def box(x, y, w, h, color):
        draw.rectangle([x, y, x + w - 1, y + h - 1], fill=color)

    # Testa: cima, fondo, quattro lati.
    box(8, 0, 8, 8, hair)
    box(16, 0, 8, 8, skin_dark)
    for x in (0, 8, 16, 24):
        box(x, 8, 8, 8, skin)
        box(x, 8, 8, 2, hair)
    box(24, 8, 8, 6, hair)
    box(0, 10, 3, 3, hair)
    box(21, 10, 3, 3, hair)
    # Viso.
    box(9, 11, 2, 2, lens)
    box(13, 11, 2, 2, lens)
    box(11, 11, 2, 1, lens)
    box(8, 11, 1, 1, lens)
    box(15, 11, 1, 1, lens)
    box(9, 11, 1, 1, shine)
    box(13, 11, 1, 1, shine)
    box(11, 13, 2, 1, skin_dark)
    box(9, 14, 6, 2, skin_dark)
    box(11, 14, 2, 1, (110, 62, 56, 255))
    # Cappello sul secondo strato.
    box(40, 0, 8, 8, suit_dark)
    for x in (32, 40, 48, 56):
        box(x, 8, 8, 2, suit_dark)
        box(x, 10, 8, 1, tie)

    # Busto.
    box(20, 16, 8, 4, suit)
    box(28, 16, 8, 4, suit_dark)
    for x, w in ((16, 4), (20, 8), (28, 4), (32, 8)):
        box(x, 20, w, 12, suit)
    box(22, 20, 4, 6, shirt)
    box(23, 26, 2, 1, shirt)
    for y in range(20, 27):
        box(21 + min(2, max(0, y - 23)), y, 1, 1, lapel)
        box(26 - min(2, max(0, y - 23)), y, 1, 1, lapel)
    box(23, 20, 2, 7, tie)
    box(23, 21, 2, 1, (200, 70, 50, 255))
    box(24, 28, 1, 1, lapel)
    box(20, 31, 8, 1, shoe)
    box(23, 31, 2, 1, gold)

    # Braccia: destra (40,16) e sinistra (32,48).
    for ax, ay in ((40, 16), (32, 48)):
        box(ax + 4, ay, 4, 4, suit)
        box(ax + 8, ay, 4, 4, skin_dark)
        box(ax, ay + 4, 16, 12, suit)
        box(ax, ay + 12, 16, 1, shirt)
        box(ax, ay + 13, 16, 3, skin)
    box(40 + 4, 16 + 11, 4, 1, gold)

    # Gambe: destra (0,16) e sinistra (16,48).
    for lx, ly in ((0, 16), (16, 48)):
        box(lx + 4, ly, 4, 4, trousers)
        box(lx + 8, ly, 4, 4, shoe)
        box(lx, ly + 4, 16, 12, trousers)
        box(lx, ly + 14, 16, 2, shoe)
        box(lx + 5, ly + 5, 1, 8, suit_dark)
    return image
