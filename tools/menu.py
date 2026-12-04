"""Grafica dei menu del Contatto, font piccolo e skin del contatto.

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


# ---------------------------------------------------------------- sfondi dei menu

WIDTH, HEIGHT = 176, 222
# Stile medievale: cornice di ferro, assi di legno, pergamena e stemmi.
IRON = (122, 130, 142, 255)
IRON_DARK = (38, 42, 50, 255)
IRON_LIGHT = (176, 184, 196, 255)
WALNUT = (62, 38, 22, 255)
WALNUT_LINE = (46, 28, 16, 255)
OAK = (126, 88, 52, 255)
OAK_DARK = (98, 66, 38, 255)
OAK_LIGHT = (146, 104, 64, 255)
BOTTOM_WOOD = (84, 57, 34, 255)
SLOT = (44, 29, 19, 255)
SLOT_EDGE = (28, 18, 11, 255)
SLOT_LIGHT = (160, 118, 74, 255)
PARCHMENT = (228, 208, 160, 255)
PARCHMENT_DARK = (196, 170, 118, 255)
INK = (52, 30, 16, 255)
GOLD = (214, 160, 52, 255)
GOLD_DARK = (140, 98, 24, 255)
WHITE = (255, 255, 255, 255)
# Colori araldici dei riquadri.
CORAL = (168, 42, 48)    # cremisi
AMBER = (186, 132, 24)   # oro antico
TEAL = (38, 116, 70)     # verde bosco
RED = (150, 30, 38)      # rosso scuro
BLUE = (44, 84, 156)     # azzurro
SAND = (242, 227, 198)
PURPLE = (108, 62, 134)  # porpora
GRAY = (92, 100, 112)    # acciaio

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
    "start": ("....#....", "....#....", "...###...", "#########", ".#######.",
              "..#####..", ".###.###.", ".#.....#.", "........."),
    "persona": ("..#####..", ".#######.", ".#######.", "..#####..", "...###...",
                ".#######.", "#########", "#########", "........."),
    "mestiere": ("..#####..", ".#######.", "....#....", "....#....", "....#....",
                 "....#....", "....#....", "....#....", "........."),
    "moneta": ("..#####..", ".#######.", "####.####", "###...###", "###...###",
               "####.####", ".#######.", "..#####..", "........."),
    "casa": ("....#....", "...###...", "..#####..", ".#######.", "#########",
             ".##...##.", ".##.#.##.", ".##.#.##.", "........."),
    "legge": ("....#....", "#########", "....#....", "#...#...#", "#...#...#",
              "##..#..##", "....#....", "..#####..", "........."),
    "clan": (".#######.", "#########", "#########", "#########", ".#######.",
             "..#####..", "...###...", "....#....", "........."),
    "libro": (".#######.", "##.....##", "##.###.##", "##.....##", "##.###.##",
              "##.....##", "##.###.##", ".#######.", "........."),
    "spada": ("......###", ".....###.", "....###..", "...###...", "#.###....",
              ".###.....", "..##.....", ".#..#....", "#........"),
    "scudo": (".#######.", "####.####", "####.####", "#########", "####.####",
              ".###.###.", "..##.##..", "...###...", "....#...."),
    "indietro": ("...#.....", "..##.....", ".###.....", "########.", "#########",
                 "########.", ".###.....", "..##.....", "...#....."),
}

# (colonna, riga, larghezza, altezza, icona, scritta, colore) — come GangLayout.java
BACK = (0, 5, 3, 1, "indietro", "INDIETRO", GRAY)
MAIN = [
    (0, 1, 3, 2, "membri", "MEMBRI", BLUE), (3, 1, 3, 2, "assumi", "ASSUMI", TEAL),
    (6, 1, 3, 2, "cassa", "CASSA", AMBER), (0, 3, 3, 2, "spada", "ARMERIA", RED),
    (3, 3, 3, 2, "scudo", "ARMATURE", CORAL), (6, 3, 3, 2, "classifica", "I CLAN", PURPLE),
]
VISITOR = [
    (2, 1, 5, 2, "fonda", "FONDA IL TUO CLAN", CORAL),
    (3, 4, 3, 2, "classifica", "I CLAN", PURPLE),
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
    "kit": ([(2, 3, 5, 2, "scudo", "RITIRA EQUIPAGGIO", TEAL), BACK], [], [1, 2]),
    # La guida del villaggio: nove argomenti (come GuidaModule.java) e le pagine di spiegazione.
    "guida": ([(0, 1, 3, 2, "start", "START", CORAL), (3, 1, 3, 2, "persona", "PERSONA", BLUE),
               (6, 1, 3, 2, "mestiere", "MESTIERI", AMBER), (0, 3, 3, 2, "moneta", "MONETE", AMBER),
               (3, 3, 3, 2, "cassa", "BANCA", TEAL), (6, 3, 3, 2, "casa", "CASE", PURPLE),
               (0, 5, 3, 1, "legge", "LEGGE", RED), (3, 5, 3, 1, "clan", "CLAN", CORAL),
               (6, 5, 3, 1, "libro", "COMANDI", GRAY)], [4], []),
    "guida_dettaglio": ([BACK, (6, 5, 3, 1, "no", "CHIUDI", RED)], [4], [1, 2, 3]),
    # Menu dei PNG (fabbro, oste, ...): quattro file di sette caselle; e il banchiere.
    "negozio": ([], [], [(1, 1, 7), (2, 1, 7), (3, 1, 7), (4, 1, 7)]),
    "banca": ([], [4], [(2, 1, 7), (4, 4, 4)]),
}

# ---------------------------------------------------------------- creazione del personaggio (incudine)

ANVIL_WIDTH, ANVIL_HEIGHT = 176, 166
# Passi della creazione: (nome del file, etichetta del campo, righe di spiegazione).
IDENTITY_STEPS = [
    ("identita_nome", "NOME", ["COME TI CHIAMI?", "SCRIVI IL NOME", "POI PREMI IL VERDE"]),
    ("identita_cognome", "COGNOME", ["E IL COGNOME?", "SCRIVILO QUI", "POI PREMI IL VERDE"]),
    ("identita_eta", "ETA", ["QUANTI ANNI HAI?", "SOLO NUMERI", "POI PREMI IL VERDE"]),
    ("identita_sesso", "SESSO", ["M MASCHIO", "F FEMMINA", "POI PREMI IL VERDE"]),
]
STEP_LABELS = ["NOME", "COGNOME", "ETA", "SESSO"]
# Posizioni dell'incudine vanilla (dal vertice del menu): campo di testo, caselle e inventario.
ANVIL_FIELD = (59, 20, 169, 36)   # resta trasparente: il gioco ci disegna il campo sopra lo sfondo
ANVIL_IN = (26, 46)
ANVIL_OUT = (133, 46)


def anvil_slot(draw, x, y):
    draw.rectangle([x, y, x + 17, y + 17], fill=SLOT_EDGE)
    draw.rectangle([x + 1, y + 1, x + 16, y + 16], fill=SLOT)
    draw.line([(x + 1, y + 17), (x + 17, y + 17)], fill=SLOT_LIGHT)
    draw.line([(x + 17, y + 1), (x + 17, y + 17)], fill=SLOT_LIGHT)


def anvil_background(index):
    """Sfondo di un passo: testata col titolo e i quattro passi, campo di testo, pergamena con la domanda."""
    name, label, lines = IDENTITY_STEPS[index]
    image = Image.new("RGBA", (ANVIL_WIDTH, ANVIL_HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle([0, 0, ANVIL_WIDTH - 1, ANVIL_HEIGHT - 1], radius=5, fill=IRON, outline=IRON_DARK)
    draw.rounded_rectangle([1, 1, ANVIL_WIDTH - 2, ANVIL_HEIGHT - 2], radius=4, outline=IRON_LIGHT)
    # Testata di noce col titolo e i quattro passi (il corrente e' oro, i fatti pieni).
    draw.rounded_rectangle([2, 2, ANVIL_WIDTH - 3, 15], radius=3, fill=WALNUT)
    for x in range(8, ANVIL_WIDTH - 8, 17):
        draw.line([(x, 3), (x, 13)], fill=WALNUT_LINE)
    draw.line([(4, 15), (ANVIL_WIDTH - 5, 15)], fill=GOLD)
    draw.line([(4, 16), (ANVIL_WIDTH - 5, 16)], fill=GOLD_DARK)
    for x in (6, ANVIL_WIDTH - 8):
        rivet(draw, x, 5)
        rivet(draw, x, 10)
    title = "IL TUO PERSONAGGIO"
    small_text(draw, 13, 7, title, (20, 10, 4, 255))
    small_text(draw, 12, 6, title, (238, 214, 150, 255))
    for step in range(4):
        cx = 118 + step * 11
        if step < index:
            draw.ellipse([cx, 5, cx + 6, 11], fill=GOLD, outline=GOLD_DARK)
        elif step == index:
            draw.ellipse([cx - 1, 4, cx + 7, 12], fill=PARCHMENT, outline=GOLD)
            draw.ellipse([cx + 1, 6, cx + 5, 10], fill=CORAL + (255,))
        else:
            draw.ellipse([cx, 5, cx + 6, 11], fill=WALNUT_LINE, outline=IRON_DARK)
    # Corpo di legno: riga del campo e pergamena con la domanda.
    planks(draw, 3, 17, ANVIL_WIDTH - 4, 69, OAK, OAK_DARK, OAK_LIGHT)
    small_text(draw, 9, 29, label, (20, 10, 4, 255))
    small_text(draw, 8, 28, label, (250, 238, 205, 255))
    # Cornice intorno al campo di testo e buco trasparente per il campo vero.
    fx1, fy1, fx2, fy2 = ANVIL_FIELD
    draw.rectangle([fx1 - 2, fy1 - 2, fx2 + 2, fy2 + 2], fill=IRON_DARK)
    draw.rectangle([fx1 - 1, fy1 - 1, fx2 + 1, fy2 + 1], fill=GOLD_DARK)
    draw.rectangle([fx1, fy1, fx2, fy2], fill=(0, 0, 0, 0))
    draw.rounded_rectangle([5, 40, ANVIL_WIDTH - 6, 69], radius=3, fill=PARCHMENT, outline=INK)
    draw.line([(8, 67), (ANVIL_WIDTH - 9, 67)], fill=PARCHMENT_DARK)
    for rx, ry in ((8, 43), (ANVIL_WIDTH - 11, 43)):
        rivet(draw, rx, ry)
    anvil_slot(draw, *ANVIL_IN)
    anvil_slot(draw, *ANVIL_OUT)
    # Testo della domanda tra le due caselle.
    for row, text in enumerate(lines):
        assert small_width(text) <= 84, text
        left = 88 - small_width(text) // 2
        top = 45 + row * 8
        color = INK if row == 0 else (92, 64, 36, 255)
        small_text(draw, left, top, text, color)
    # Zona dell'inventario.
    draw.rectangle([3, 70, ANVIL_WIDTH - 4, ANVIL_HEIGHT - 4], fill=BOTTOM_WOOD)
    draw.line([(3, 70), (ANVIL_WIDTH - 4, 70)], fill=IRON_DARK)
    draw.line([(3, 71), (ANVIL_WIDTH - 4, 71)], fill=IRON)
    for row in range(3):
        for column in range(9):
            slot_frame(draw, column, 83 + row * 18)
    for column in range(9):
        slot_frame(draw, column, 141)
    return image


ANVIL_ORDER = [step[0] for step in IDENTITY_STEPS]
MENU_ORDER = list(MENUS) + ANVIL_ORDER


def shade(color, factor, alpha=255):
    return tuple(min(255, int(c * factor)) for c in color[:3]) + (alpha,)


def slot_frame(draw, column, y, edge=None):
    """Una casella incassata nel legno: bordo scuro, fondo in cuoio, filo di luce in basso a destra."""
    x = 7 + column * 18
    draw.rectangle([x, y, x + 17, y + 17], fill=edge or SLOT_EDGE)
    draw.rectangle([x + 1, y + 1, x + 16, y + 16], fill=SLOT)
    draw.line([(x + 1, y + 17), (x + 17, y + 17)], fill=SLOT_LIGHT)
    draw.line([(x + 17, y + 1), (x + 17, y + 17)], fill=SLOT_LIGHT)


def icon(draw, x, y, name, color, scale):
    for row, bits in enumerate(ICONS[name]):
        for column, bit in enumerate(bits[:9]):
            if bit == "#":
                left, top = x + column * scale, y + row * scale
                draw.rectangle([left, top + 1, left + scale - 1, top + scale], fill=(255, 244, 214, 140))
                draw.rectangle([left, top, left + scale - 1, top + scale - 1], fill=color)


def rivet(draw, x, y):
    draw.point((x, y), fill=IRON_LIGHT)
    draw.point((x + 1, y), fill=IRON)
    draw.point((x, y + 1), fill=IRON)
    draw.point((x + 1, y + 1), fill=IRON_DARK)


def tile(draw, column, row, width, height, name, label, color):
    """Un riquadro grande: pergamena con filo del colore dello stemma, chiodi di ferro agli angoli."""
    x, y = 7 + column * 18 + 1, 17 + row * 18 + 1
    w, h = width * 18 - 2, height * 18 - 2
    draw.rounded_rectangle([x, y, x + w - 1, y + h - 1], radius=3, fill=PARCHMENT, outline=INK)
    draw.rounded_rectangle([x + 1, y + 1, x + w - 2, y + h - 2], radius=2, outline=shade(color, 0.9))
    draw.line([(x + 3, y + h - 3), (x + w - 4, y + h - 3)], fill=PARCHMENT_DARK)
    draw.line([(x + 3, y + 2), (x + w - 4, y + 2)], fill=(248, 236, 200, 255))
    for rx, ry in ((x + 2, y + 2), (x + w - 4, y + 2), (x + 2, y + h - 4), (x + w - 4, y + h - 4)):
        rivet(draw, rx, ry)
    ink = shade(color, 0.78)
    if height >= 2:
        icon(draw, x + (w - 18) // 2, y + 4, name, ink, 2)
        left = x + (w - small_width(label)) // 2
        small_text(draw, left + 1, y + h - 8, label, (250, 238, 205, 200))
        small_text(draw, left, y + h - 9, label, INK)
    else:
        total = 9 + 3 + small_width(label)
        left = x + (w - total) // 2
        icon(draw, left, y + 3, name, ink, 1)
        small_text(draw, left + 13, y + 7, label, (250, 238, 205, 200))
        small_text(draw, left + 12, y + 6, label, INK)


def planks(draw, left, top, right, bottom, base, dark, light, step=18):
    """Assi verticali con venature: stesso disegno ovunque (nessun caso)."""
    draw.rectangle([left, top, right, bottom], fill=base)
    for x in range(left, right + 1, step):
        draw.line([(x, top), (x, bottom)], fill=dark)
    for index, x in enumerate(range(left, right + 1, step)):
        for k in range(top + 3 + (index * 7) % 11, bottom, 13):
            draw.line([(x + 4 + (k % 5), k), (x + 4 + (k % 5), k + 4)], fill=dark)
            draw.point((x + 9 + (k % 3), k + 2), fill=light)


def background(name):
    tiles, highlights, list_rows = MENUS[name]
    image = Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    # Cornice di ferro.
    draw.rounded_rectangle([0, 0, WIDTH - 1, HEIGHT - 1], radius=5, fill=IRON, outline=IRON_DARK)
    draw.rounded_rectangle([1, 1, WIDTH - 2, HEIGHT - 2], radius=4, outline=IRON_LIGHT)
    # Testata: assi di noce con filo d'oro.
    draw.rounded_rectangle([2, 2, WIDTH - 3, 15], radius=3, fill=WALNUT)
    for x in range(8, WIDTH - 8, 17):
        draw.line([(x, 3), (x, 13)], fill=WALNUT_LINE)
    draw.line([(4, 15), (WIDTH - 5, 15)], fill=GOLD)
    draw.line([(4, 16), (WIDTH - 5, 16)], fill=GOLD_DARK)
    for x in (6, WIDTH - 8):
        rivet(draw, x, 5)
        rivet(draw, x, 10)
    # Piccolo stemma a destra della testata.
    draw.polygon([(WIDTH - 22, 4), (WIDTH - 12, 4), (WIDTH - 12, 9), (WIDTH - 17, 14), (WIDTH - 22, 9)],
                 fill=CORAL + (255,), outline=GOLD)
    draw.line([(WIDTH - 17, 5), (WIDTH - 17, 12)], fill=GOLD)
    # Corpo di legno e zona dell'inventario.
    planks(draw, 3, 17, WIDTH - 4, 125, OAK, OAK_DARK, OAK_LIGHT)
    draw.rectangle([3, 126, WIDTH - 4, HEIGHT - 4], fill=BOTTOM_WOOD)
    draw.line([(3, 126), (WIDTH - 4, 126)], fill=IRON_DARK)
    draw.line([(3, 127), (WIDTH - 4, 127)], fill=IRON)
    for row in range(3):
        for column in range(9):
            slot_frame(draw, column, 139 + row * 18)
    for column in range(9):
        slot_frame(draw, column, 197)
    for row in list_rows:
        first, last = (0, 8) if isinstance(row, int) else (row[1], row[2])
        line = row if isinstance(row, int) else row[0]
        for column in range(first, last + 1):
            slot_frame(draw, column, 17 + line * 18)
    for slot in highlights:
        slot_frame(draw, slot % 9, 17 + (slot // 9) * 18, edge=GOLD)
    for entry in tiles:
        tile(draw, *entry)
    return image


def gui_font(save, write_json, assets):
    """font/gui.json: uno sfondo per carattere, da U+E101, e gli spazi negativi (menu normali e incudine)."""
    providers = [{"type": "space", "advances": {"\uf801": -8, "\uf802": -169, "\uf803": -60, "\uf804": -117}}]
    for index, name in enumerate(MENU_ORDER):
        if name in ANVIL_ORDER:
            image, height = anvil_background(ANVIL_ORDER.index(name)), ANVIL_HEIGHT
        else:
            image, height = background(name), HEIGHT
        save(image, assets / "textures" / "gui" / f"{name}.png")
        providers.append({"type": "bitmap", "file": f"scirocca:gui/{name}.png",
                          "ascent": 13, "height": height, "chars": [chr(0xE101 + index)]})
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
