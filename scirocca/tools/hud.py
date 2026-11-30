"""HUD in alto a destra: lettere, riquadri, icone colorate, shader di ancoraggio.

Usato da tools/pack.py. Codici, larghezze e colori devono coincidere con HudCanvas.java.
"""
from PIL import Image

LETTERS = {
    "A": ".###.|#...#|#...#|#####|#...#|#...#|#...#", "B": "####.|#...#|#...#|####.|#...#|#...#|####.",
    "C": ".###.|#...#|#....|#....|#....|#...#|.###.", "D": "####.|#...#|#...#|#...#|#...#|#...#|####.",
    "E": "#####|#....|#....|####.|#....|#....|#####", "F": "#####|#....|#....|####.|#....|#....|#....",
    "G": ".###.|#...#|#....|#.###|#...#|#...#|.###.", "H": "#...#|#...#|#...#|#####|#...#|#...#|#...#",
    "I": "###|.#.|.#.|.#.|.#.|.#.|###", "J": "....#|....#|....#|....#|#...#|#...#|.###.",
    "K": "#...#|#..#.|#.#..|##...|#.#..|#..#.|#...#", "L": "#....|#....|#....|#....|#....|#....|#####",
    "M": "#...#|##.##|#.#.#|#...#|#...#|#...#|#...#", "N": "#...#|##..#|#.#.#|#..##|#...#|#...#|#...#",
    "O": ".###.|#...#|#...#|#...#|#...#|#...#|.###.", "P": "####.|#...#|#...#|####.|#....|#....|#....",
    "Q": ".###.|#...#|#...#|#...#|#.#.#|#..#.|.##.#", "R": "####.|#...#|#...#|####.|#.#..|#..#.|#...#",
    "S": ".####|#....|#....|.###.|....#|....#|####.", "T": "#####|..#..|..#..|..#..|..#..|..#..|..#..",
    "U": "#...#|#...#|#...#|#...#|#...#|#...#|.###.", "V": "#...#|#...#|#...#|#...#|#...#|.#.#.|..#..",
    "W": "#...#|#...#|#...#|#...#|#.#.#|##.##|#...#", "X": "#...#|#...#|.#.#.|..#..|.#.#.|#...#|#...#",
    "Y": "#...#|#...#|.#.#.|..#..|..#..|..#..|..#..", "Z": "#####|....#|...#.|..#..|.#...|#....|#####",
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
    ("gang", (214, 55, 72), ".#####.|#######|#..#..#|#..#..#|###.###|.#####.|.#.#.#."),
    ("online", (139, 87, 214), "..###..|..###..|..###..|...#...|.#####.|#######|#######"),
    ("ora", (24, 163, 176), ".#####.|###.###|###.###|###...#|#######|#######|.#####."),
]

# Colori delle scritte: indice = componente blu del colore riservato (254, 253, indice).
TINTS = [("WHITE", "FFFFFF"), ("GRAY", "A9B2C4"), ("GREEN", "62DE86"), ("ROSSO", "FF5C5F"),
         ("ARANCIO", "FF9A45"), ("GIALLO", "FFD23F"), ("VERDE", "3ECF6B"), ("AZZURRO", "3FC1FF"),
         ("VIOLA", "C084FC"), ("BIANCO", "E9ECEF"), ("NERO", "8C93A3")]

ROWS = 5
ROW_STEP = 18
TOP = 4
PILL_HEIGHT = 15
PILL = (10, 12, 20, 168)
FILL_COUNT = 8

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

    // Il colore riservato (254, 253, n) nell'interfaccia sposta il testo dal centro
    // dello schermo al bordo destro e lo colora con la tinta n.
    ivec3 code = ivec3(round(Color.rgb * 255.0));
    if (code.r == 254 && code.g == 253 && code.b < %d && ProjMat[2][3] == 0.0) {
        float width = 2.0 / ProjMat[0][0];
        float centre = floor(ceil(width - 0.001) / 2.0);
        gl_Position.x += (width - centre) * ProjMat[0][0];
        color.rgb = SCIROCCA_TINTS[code.b];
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
    vanilla = root / "assets" / "minecraft"
    # La barra gialla porta la HUD: il suo disegno diventa trasparente.
    for part in ("background", "progress"):
        save(Image.new("RGBA", (182, 5), (0, 0, 0, 0)),
             vanilla / "textures" / "gui" / "sprites" / "boss_bar" / f"yellow_{part}.png")
    target = vanilla / "shaders" / "core" / "rendertype_text.vsh"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(shader(), encoding="utf-8")
