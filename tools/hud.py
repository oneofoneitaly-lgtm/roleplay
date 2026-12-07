"""HUD in alto a destra: lettere, riquadri, icone colorate, shader di ancoraggio.

Usato da tools/pack.py. Codici, larghezze e colori devono coincidere con HudCanvas.java.
"""
from PIL import Image

# Le lettere sono in maiuscoletto (alte 5, appoggiate in basso); le cifre sono alte 7.
SMALL_CAPS = {
    "A": ".###.|#...#|#####|#...#|#...#", "B": "####.|#...#|####.|#...#|####.", "C": ".####|#....|#....|#....|.####",
    "D": "####.|#...#|#...#|#...#|####.", "E": "#####|#....|####.|#....|#####", "F": "#####|#....|####.|#....|#....",
    "G": ".####|#....|#..##|#...#|.###.", "H": "#...#|#...#|#####|#...#|#...#", "I": "###|.#.|.#.|.#.|###",
    "J": "....#|....#|....#|#...#|.###.", "K": "#...#|#..#.|###..|#..#.|#...#", "L": "#....|#....|#....|#....|#####",
    "M": "#...#|##.##|#.#.#|#...#|#...#", "N": "#...#|##..#|#.#.#|#..##|#...#", "O": ".###.|#...#|#...#|#...#|.###.",
    "P": "####.|#...#|####.|#....|#....", "Q": ".###.|#...#|#...#|.####|....#", "R": "####.|#...#|####.|#..#.|#...#",
    "S": ".####|#....|.###.|....#|####.", "T": "#####|..#..|..#..|..#..|..#..", "U": "#...#|#...#|#...#|#...#|.###.",
    "V": "#...#|#...#|#...#|.#.#.|..#..", "W": "#...#|#...#|#.#.#|##.##|#...#", "X": "#...#|.#.#.|..#..|.#.#.|#...#",
    "Y": "#...#|.#.#.|..#..|..#..|..#..", "Z": "#####|...#.|..#..|.#...|#####",
}
LETTERS = {
    **{name: "|".join(["." * len(art.split("|")[0])] * 2 + [art]) for name, art in SMALL_CAPS.items()},
    "0": ".###.|#...#|#..##|#.#.#|##..#|#...#|.###.", "1": "..#..|.##..|..#..|..#..|..#..|..#..|#####",
    "2": ".###.|#...#|....#|..##.|.#...|#....|#####", "3": ".###.|#...#|....#|..##.|....#|#...#|.###.",
    "4": "...##|..#.#|.#..#|#...#|#####|....#|....#", "5": "#####|#....|####.|....#|....#|#...#|.###.",
    "6": "..##.|.#...|#....|####.|#...#|#...#|.###.", "7": "#####|....#|...#.|..#..|..#..|..#..|..#..",
    "8": ".###.|#...#|#...#|.###.|#...#|#...#|.###.", "9": ".###.|#...#|#...#|.####|....#|...#.|.##..",
    ".": ".|.|.|.|.|.|#", ",": "..|..|..|..|..|.#|#.", ":": ".|.|#|.|.|#|.",
    "!": "#|#|#|#|#|.|#", "'": "#|#|.|.|.|.|.", "-": "...|...|...|###|...|...|...",
    "+": ".....|..#..|..#..|#####|..#..|..#..|.....", "/": "....#|...#.|...#.|..#..|.#...|.#...|#....",
    "(": ".#|#.|#.|#.|#.|#.|.#", ")": "#.|.#|.#|.#|.#|.#|#.",
    "?": ".###.|#...#|....#|...#.|..#..|.....|..#..", "_": ".....|.....|.....|.....|.....|.....|#####",
    "&": ".##..|#..#.|#.#..|.#...|#.#.#|#..#.|.##.#", "#": ".#.#.|.#.#.|#####|.#.#.|#####|.#.#.|.#.#.",
    "€": "..###|.#...|####.|.#...|####.|.#...|..###",
}
COLUMNS = 8

# Icone: (colore del riquadro, disegno bianco 7x7). L'ordine e' quello di HudCanvas.Icon.
ICONS = [
    ("banca", (46, 174, 96), "...#...|.#####.|#######|.#.#.#.|.#.#.#.|#######|#######"),
    ("lavoro", (201, 132, 54), "..###..|..#.#..|#######|#######|###.###|#######|#######"),
    ("servizio", (47, 112, 224), "#######|###.###|##...##|#.....#|##...##|.#.#.#.|..###.."),
    ("clan", (190, 40, 60), "#######|#.###.#|#.###.#|#.###.#|.#####.|..###..|...#..."),
    ("online", (139, 87, 214), "..###..|..###..|..###..|...#...|.#####.|#######|#######"),
    ("ora", (24, 163, 176), ".#####.|###.###|###.###|###...#|#######|#######|.#####."),
    # puntina da appendere: testa tonda e ago
    ("luogo", (206, 84, 52), "..###..|.#####.|.#####.|..###..|...#...|...#...|...#..."),
    # libro del tutorial
    ("guida", (64, 112, 214), ".#####.|##.#..#|##.#.##|##.#..#|##.#.##|##.#..#|.#####."),
]
# Frecce della guida: 8 direzioni, dalla freccia dritta in avanti in senso orario. L'ordine e' quello di HudCanvas.Icon.
ARROW_UP = ["...#...", "..###..", ".#####.", "#.###.#", "..###..", "..###..", "..###.."]
ARROW_DIAGONAL = ["..#####", "...####", "..#.###", ".###.##", "###..#.", "##.....", "#......"]


def _rotate(art):
    return ["".join(art[6 - x][y] for x in range(7)) for y in range(7)]


_up, _ne = ARROW_UP, ARROW_DIAGONAL
for _name, _art in zip(("avanti", "avanti-destra", "destra", "indietro-destra", "indietro", "indietro-sinistra",
                        "sinistra", "avanti-sinistra"),
                       (_up, _ne, _rotate(_up), _rotate(_ne), _rotate(_rotate(_up)), _rotate(_rotate(_ne)),
                        _rotate(_rotate(_rotate(_up))), _rotate(_rotate(_rotate(_ne))))):
    ICONS.append(("freccia-" + _name, (230, 132, 38), "|".join(_art)))

# Icone dello stato a destra (prigione, casa, cavalcatura, monete, obiettivo): in coda, dopo le frecce.
ICONS += [
    ("prigione", (170, 52, 60), "#######|#.#.#.#|#.#.#.#|#.#.#.#|#.#.#.#|#.#.#.#|#######"),
    ("casa", (176, 110, 60), "...#...|..###..|.#####.|#######|##...##|##.#.##|##.#.##"),
    ("cavalcatura", (122, 86, 52), "#.....#|#.....#|#.....#|#.....#|##...##|.#####.|..###.."),
    ("moneta", (214, 158, 40), "..###..|.#...#.|#..#..#|#.###.#|#..#..#|.#...#.|..###.."),
    ("obiettivo", (52, 160, 90), "#.###..|#.####.|#.#####|#.####.|#.###..|#......|#......"),
]

# Colori delle scritte: indice = componente blu del colore riservato (254, 253, indice).
# (254, 251, indice) = stessa tinta ma al centro dello schermo (l'orologio in alto).
TINTS = [("WHITE", "FFFFFF"), ("GRAY", "A9B2C4"), ("GREEN", "62DE86"), ("ROSSO", "FF5C5F"),
         ("ARANCIO", "FF9A45"), ("GIALLO", "FFD23F"), ("VERDE", "3ECF6B"), ("AZZURRO", "3FC1FF"),
         ("VIOLA", "C084FC"), ("BIANCO", "E9ECEF"), ("NERO", "8C93A3")]

ROWS = 7
ROW_STEP = 18
TOP = 4
PILL_HEIGHT = 15
PILL = (10, 12, 20, 168)
FILL_COUNT = 8

# Barre in basso, in stile medievale: cuori, scudi di ferro e cosce di pollo. La cella e' larga quanto il disegno
# (niente colonne vuote a destra: il gioco le taglia e sbaglierebbe l'avanzamento); il gioco aggiunge 1 pixel di spazio. Stati: pieno, mezzo, vuoto.
# L'ordine dei codici (da U+E300) e' quello di HudBars.java.
OUTLINE = (34, 20, 12, 255)
EMPTY_FILL = (66, 48, 38, 190)
HEART = ("..kk..kk", ".kffkffk", "kfhffffk", "kfffffdk", "kfffffdk", ".kffffdk", "..kfddk.", "...kk...")
SHIELD = ("kkkkkk", "khfffk", "kfffsk", "kfbbsk", ".kfsk.", ".kssk.", "..kk..")
DRUMSTICK = (".kkkk.", "kfhffk", "kffffk", "kfffdk", ".kfdk.", ".kbk..", "kbbk..")
SEGMENTS = [("vita", 8, HEART, {"f": (214, 46, 58), "h": (255, 150, 150), "d": (146, 26, 40)}, ("full", "empty")),
            ("armatura", 6, SHIELD, {"f": (152, 164, 182), "h": (214, 224, 238), "s": (94, 104, 122),
                                      "b": (236, 192, 72)}, ("full", "half", "empty")),
            ("cibo", 6, DRUMSTICK, {"f": (200, 112, 52), "h": (244, 166, 96), "d": (138, 70, 32),
                                    "b": (242, 232, 208)}, ("full", "half", "empty"))]
GUN = "..............|#############|#############|.###########.|..###...##...|..###....#...|.####........|.###.........|.###........."
# Distanza del bordo superiore di ogni elemento dal fondo dello schermo.
FROM_BOTTOM = {"vita": 31, "armatura": 40, "cibo": 40, "cifre": 42, "arma": 43, "luogo": 55}


def segment_sheet(width, art, colors, states):
    height = len(art)
    sheet = Image.new("RGBA", (width, height * len(states)), (0, 0, 0, 0))
    art_width = len(art[0])
    for index, state in enumerate(states):
        for y, row in enumerate(art):
            for x, code in enumerate(row):
                if code == ".":
                    continue
                if code == "k":
                    pixel = OUTLINE
                else:
                    filled = state == "full" or (state == "half" and x < art_width // 2)
                    pixel = colors[code] + (255,) if filled else EMPTY_FILL
                sheet.putpixel((x, index * height + y), pixel)
    return sheet


def gun_icon():
    rows = GUN.split("|")
    image = Image.new("RGBA", (13, 9), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, bit in enumerate(row[:13]):
            if bit == "#":
                image.putpixel((x, y), (255, 190 - y * 6, 46, 255))
    return image


def stats_ascent(name):
    # Lo shader aggiunge (altezza dello schermo - 100): il bordo superiore sta a 100 - distanza.
    return FROM_BOTTOM[name] - 90


def build_stats(save, write_json, assets, spaces, letter_chars, pill_chars, tile_chars):
    # La riga del luogo (ping e regione): lettere e riquadro in un font a parte, sopra le barre.
    write_json(assets / "font" / "hud_luogo.json", {"providers": [
        {"type": "space", "advances": spaces},
        {"type": "bitmap", "file": "scirocca:hud/lettere.png", "ascent": stats_ascent("luogo"),
         "height": 7, "chars": letter_chars},
        {"type": "bitmap", "file": "scirocca:hud/riquadro.png", "ascent": stats_ascent("luogo") + 4,
         "height": PILL_HEIGHT, "chars": pill_chars},
        {"type": "bitmap", "file": "scirocca:hud/icone.png", "ascent": stats_ascent("luogo") + 2,
         "height": 11, "chars": tile_chars}]})
    providers = [{"type": "space", "advances": spaces},
                 {"type": "bitmap", "file": "scirocca:hud/lettere.png", "ascent": stats_ascent("cifre"),
                  "height": 7, "chars": letter_chars}]
    code = 0xE300
    for name, width, art, colors, states in SEGMENTS:
        save(segment_sheet(width, art, colors, states), assets / "textures" / "hud" / f"barra_{name}.png")
        providers.append({"type": "bitmap", "file": f"scirocca:hud/barra_{name}.png",
                          "ascent": stats_ascent(name), "height": len(art),
                          "chars": [chr(code + i) for i in range(len(states))]})
        code += len(states)
    save(gun_icon(), assets / "textures" / "hud" / "arma.png")
    providers.append({"type": "bitmap", "file": "scirocca:hud/arma.png", "ascent": stats_ascent("arma"),
                      "height": 9, "chars": [chr(code)]})
    write_json(assets / "font" / "hud_stats.json", {"providers": providers})


# Il testo del primo boss bar e' disegnato a y = 3 e un glifo parte da y + 7 - ascent.
def ascent(row, offset):
    return 10 - (TOP + row * ROW_STEP + offset)


def letter_sheet():
    names = list(LETTERS)
    lines = (len(names) + COLUMNS - 1) // COLUMNS
    sheet = Image.new("RGBA", (COLUMNS * 5, lines * 7), (0, 0, 0, 0))
    for index, name in enumerate(names):
        left, top = index % COLUMNS * 5, index // COLUMNS * 7
        for y, row in enumerate(LETTERS[name].split("|")):
            for x, bit in enumerate(row):
                if bit == "#":
                    sheet.putpixel((left + x, top + y), (255, 255, 255, 255))
    padded = names + ["\u0000"] * (lines * COLUMNS - len(names))
    return sheet, ["".join(padded[i:i + COLUMNS]) for i in range(0, len(padded), COLUMNS)]


def pill_sheet():
    """Dall'alto: estremo sinistro, estremo destro, riempimenti larghi 1, 2, 4 ... 128."""
    widest = 1 << (FILL_COUNT - 1)
    sheet = Image.new("RGBA", (widest, (FILL_COUNT + 2) * PILL_HEIGHT), (0, 0, 0, 0))
    for cap, insets in ((0, (2, 1, 0)), (1, (0, 1, 2))):
        for x, inset in enumerate(insets):
            for y in range(inset, PILL_HEIGHT - inset):
                sheet.putpixel((x, cap * PILL_HEIGHT + y), PILL)
    for index in range(FILL_COUNT):
        top = (index + 2) * PILL_HEIGHT
        for y in range(PILL_HEIGHT):
            for x in range(1 << index):
                sheet.putpixel((x, top + y), PILL)
    codes = [0xE200, 0xE201] + [0xE210 + i for i in range(FILL_COUNT)]
    return sheet, [chr(code) for code in codes]


def tile_sheet():
    sheet = Image.new("RGBA", (11, len(ICONS) * 11), (0, 0, 0, 0))
    for index, (_, color, art) in enumerate(ICONS):
        top = index * 11
        for y in range(11):
            shade = 1.12 - y * 0.027
            for x in range(11):
                if x in (0, 10) and y in (0, 10):
                    continue
                sheet.putpixel((x, top + y), tuple(min(255, int(c * shade)) for c in color) + (255,))
        for y, row in enumerate(art.split("|")):
            for x, bit in enumerate(row):
                if bit == "#":
                    sheet.putpixel((x + 2, top + y + 2), (255, 255, 255, 255))
    return sheet, [chr(0xE220 + i) for i in range(len(ICONS))]


def shader():
    tints = ",\n".join("    vec3(%.4f, %.4f, %.4f)" % tuple(int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))
                       for _, h in TINTS)
    return """#version 330

// Shader del testo di Minecraft 1.21.11 con una sola aggiunta: la HUD di Scirocca.

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

const vec3 SCIROCCA_TINTS[%d] = vec3[%d](
%s
);

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vec4 color = Color;

    ivec3 code = ivec3(round(Color.rgb * 255.0));
    if (ProjMat[2][3] == 0.0) {
        vec2 screen = abs(vec2(2.0 / ProjMat[0][0], 2.0 / ProjMat[1][1]));
        // Colori riservati: (254, 253, n) porta il testo al bordo destro, (254, 252, n)
        // in fondo allo schermo, (254, 251, n) lo lascia al centro in alto.
        // In tutti i casi la scritta prende la tinta n.
        if (code.r == 254 && (code.g == 253 || code.g == 252 || code.g == 251) && code.b < %d) {
            if (code.g == 253) {
                float centre = floor(ceil(screen.x - 0.001) / 2.0);
                gl_Position.x += (screen.x - centre) * ProjMat[0][0];
            } else if (code.g == 252) {
                gl_Position.y += (ceil(screen.y - 0.001) - 100.0) * ProjMat[1][1];
            }
            color.rgb = SCIROCCA_TINTS[code.b];
        } else if ((code == ivec3(128, 255, 32) || code == ivec3(0, 0, 0))
                && Position.y > screen.y - 40.0 && Position.y < screen.y - 22.0
                && abs(Position.x - screen.x * 0.5) < 24.0) {
            // Il numero del livello starebbe sopra la barra della vita.
            color.a = 0.0;
        }
    }

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = color * texelFetch(Sampler2, UV2 / 16, 0);
    texCoord0 = UV0;
}
""" % (len(TINTS), len(TINTS), tints, len(TINTS))


def build(save, write_json, root):
    assets = root / "assets" / "scirocca"
    letters, letter_chars = letter_sheet()
    pill, pill_chars = pill_sheet()
    tiles, tile_chars = tile_sheet()
    for name, image in (("lettere", letters), ("riquadro", pill), ("icone", tiles)):
        save(image, assets / "textures" / "hud" / f"{name}.png")
    spaces = {" ": 4}
    for power in range(9):
        spaces[chr(0xF000 + power)] = -(1 << power)
        spaces[chr(0xF010 + power)] = 1 << power

    def bitmap(name, row, offset, height, chars):
        return {"type": "bitmap", "file": f"scirocca:hud/{name}.png",
                "ascent": ascent(row, offset), "height": height, "chars": chars}

    for row in range(ROWS):
        write_json(assets / "font" / f"hud_{row}.json", {"providers": [
            {"type": "space", "advances": spaces},
            bitmap("lettere", row, 4, 7, letter_chars),
            bitmap("riquadro", row, 0, PILL_HEIGHT, pill_chars),
            bitmap("icone", row, 2, 11, tile_chars),
        ]})
    build_stats(save, write_json, assets, spaces, letter_chars, pill_chars, tile_chars)
    vanilla = root / "assets" / "minecraft"
    # La barra gialla porta la HUD: il suo disegno diventa trasparente.
    for part in ("background", "progress"):
        save(Image.new("RGBA", (182, 5), (0, 0, 0, 0)),
             vanilla / "textures" / "gui" / "sprites" / "boss_bar" / f"yellow_{part}.png")
    target = vanilla / "shaders" / "core" / "rendertype_text.vsh"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(shader(), encoding="utf-8")
