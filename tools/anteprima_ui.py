"""Anteprime (disegni, non screenshot) della HUD, della tab e dell'incudine dell'identita'.

Uso: python3 tools/anteprima_ui.py <cartella-uscita>
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).parent))
import hud  # noqa: E402

S = 4  # pixel dello schermo per pixel di gioco
ADV = {"I": 4, ".": 2, ",": 3, ":": 2, "!": 2, "'": 2, "-": 4, "(": 3, ")": 3, " ": 4}
TINT = dict(hud.TINTS)


def font(size, bold=False):
    name = "DejaVuSansMono-Bold.ttf" if bold else "DejaVuSansMono.ttf"
    for base in ("/usr/share/fonts/truetype/dejavu/", "/usr/share/fonts/dejavu/"):
        if Path(base + name).exists():
            return ImageFont.truetype(base + name, size)
    return ImageFont.load_default()


def world(width, height):
    img = Image.new("RGBA", (width, height))
    d = ImageDraw.Draw(img)
    for y in range(height):
        t = y / height
        d.line([(0, y), (width, y)], fill=(int(120 + 60 * t), int(170 + 40 * t), int(220 - 40 * t), 255))
    d.rectangle([0, int(height * 0.62), width, height], fill=(86, 128, 58, 255))
    for x in range(0, width, 64):
        d.rectangle([x, int(height * 0.62), x + 31, int(height * 0.62) + 6], fill=(98, 146, 66, 255))
    d.rectangle([int(width * 0.25), int(height * 0.38), int(width * 0.45), int(height * 0.62)],
                fill=(120, 120, 126, 255))
    return img


def text_width(text):
    return sum(ADV.get(c, 6) for c in text) - 1


def draw_text(img, x, y, text, color):
    for ch in text:
        art = hud.LETTERS.get(ch)
        if art:
            for yy, row in enumerate(art.split("|")):
                for xx, bit in enumerate(row):
                    if bit == "#":
                        img.paste(color + (255,), ((x + xx) * S, (y + yy) * S, (x + xx + 1) * S, (y + yy + 1) * S))
        x += ADV.get(ch, 6)


def pill(img, x, y, w, icon_index, texts):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.rounded_rectangle([x * S, y * S, (x + w) * S, (y + hud.PILL_HEIGHT) * S], radius=2 * S, fill=hud.PILL)
    img.alpha_composite(layer)
    tiles, _ = hud.tile_sheet()
    tile = tiles.crop((0, icon_index * 11, 11, icon_index * 11 + 11)).resize((11 * S, 11 * S), Image.NEAREST)
    img.alpha_composite(tile, ((x + 3) * S, (y + 2) * S))
    cx = x + 3 + 11 + 5
    for value, tint in texts:
        draw_text(img, cx, y + 4, value, tuple(int(tint[i:i + 2], 16) for i in (0, 2, 4)))
        cx += sum(ADV.get(c, 6) for c in value)


def hud_preview(path):
    w, h = 320 * S, 180 * S
    img = world(w, h)
    rows = [(0, [("42 €", TINT["WHITE"])]), (1, [("FABBRO", TINT["WHITE"])]),
            (3, [("NESSUN CLAN", TINT["GRAY"])])]
    width = max(sum(ADV.get(c, 6) for c, in [(ch,) for ch in "".join(v for v, _ in r)]) for _, r in rows) + 19 + 6
    for index, (icon, texts) in enumerate(rows):
        pill(img, 320 - 4 - width, 4 + index * 18, width, icon, texts)
    clock = [("VEN 4 DIC  ", TINT["GRAY"]), ("15:00", TINT["WHITE"])]
    cw = sum(ADV.get(c, 6) for c in "VEN 4 DIC  15:00") + 19 + 6
    pill(img, (320 - cw) // 2, 4, cw, 5, clock)
    d = ImageDraw.Draw(img)
    for i in range(9):
        d.rectangle([(160 - 90 + i * 20) * S, 158 * S, (160 - 90 + i * 20 + 19) * S, 177 * S],
                    fill=(40, 40, 46, 200), outline=(150, 150, 160, 255), width=S // 2)
    img.convert("RGB").save(path)


def tab_preview(path):
    w, h = 760, 520
    img = world(w, h)
    d = ImageDraw.Draw(img)
    box = [140, 20, 620, 500]
    d.rectangle(box, fill=(0, 0, 0, 150))
    f, fb = font(17), font(19, True)
    y = 34
    d.text((380, y), "SCIROCCA", font=fb, fill=(255, 170, 70, 255), anchor="ma")
    y += 26
    d.text((380, y), "La città che non si raffredda mai", font=f, fill=(170, 175, 190, 255), anchor="ma")
    y += 26 * 2  # riga vuota sotto la testata
    for name, color in (("Re Adryhh_", (255, 182, 46)), ("Mario Rossi", (255, 255, 255)),
                        ("Giulia Verdi", (255, 255, 255)), ("Luca Bianchi", (255, 255, 255))):
        d.rectangle([230, y - 3, 530, y + 20], fill=(255, 255, 255, 40))
        d.text((380, y), name, font=f, fill=color + (255,), anchor="ma")
        y += 27
    y += 26  # riga vuota sopra il piè di pagina
    d.text((380, y), "Cittadini 4 · Ping 23 ms", font=f, fill=(170, 175, 190, 255), anchor="ma")
    img.convert("RGB").save(path)


def anvil_panel(title, typed, error=None):
    scale = 3
    panel = Image.new("RGBA", (176 * scale, 76 * scale), (198, 198, 198, 255))
    d = ImageDraw.Draw(panel)
    d.rectangle([0, 0, 176 * scale - 1, 76 * scale - 1], outline=(40, 40, 40, 255), width=scale)
    d.rectangle([scale, scale, 176 * scale - 2, 2 * scale], fill=(255, 255, 255, 255))
    d.text((8 * scale, 6 * scale), title, font=font(13), fill=(60, 60, 60, 255))

    def slot(x, y):
        d.rectangle([x * scale, y * scale, (x + 18) * scale, (y + 18) * scale], fill=(139, 139, 139, 255),
                    outline=(55, 55, 55, 255), width=scale // 2)

    slot(27, 46 - 17)
    slot(76, 46 - 17)
    slot(134, 46 - 17)
    # carta (slot 1)
    d.rectangle([32 * scale, 33 * scale, 40 * scale, 43 * scale], fill=(240, 240, 235, 255), outline=(90, 90, 90, 255))
    # campo di testo
    d.rectangle([60 * scale, 18 * scale, 160 * scale, 27 * scale], fill=(0, 0, 0, 255), outline=(255, 255, 255, 255))
    d.text((63 * scale, 18.2 * scale), typed + "_", font=font(11), fill=(255, 255, 255, 255))
    # pulsante verde (slot risultato)
    d.rectangle([135 * scale, 30 * scale, 151 * scale, 46 * scale], fill=(90, 220, 90, 255), outline=(40, 140, 40, 255),
                width=scale // 2)
    d.text((143 * scale, 56 * scale), "Fatto", font=font(11, True), fill=(30, 120, 30, 255), anchor="ma")
    d.text((12 * scale, 56 * scale), error or "", font=font(10), fill=(190, 30, 30, 255))
    return panel


def identity_preview(path):
    panels = [anvil_panel("Identità · Scrivi il nome", "Mario"),
              anvil_panel("Identità · Scrivi il cognome", "Rossi"),
              anvil_panel("Identità · Scrivi l'età", "24"),
              anvil_panel("Identità · Sesso: M o F", "M")]
    pw, ph = panels[0].size
    sheet = Image.new("RGB", (pw * 2 + 30, ph * 2 + 30), (30, 32, 40))
    for i, panel in enumerate(panels):
        sheet.paste(panel.convert("RGB"), (10 + (i % 2) * (pw + 10), 10 + (i // 2) * (ph + 10)))
    sheet.save(path)


if __name__ == "__main__":
    out = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    out.mkdir(parents=True, exist_ok=True)
    hud_preview(out / "anteprima-hud.png")
    tab_preview(out / "anteprima-tab.png")
    identity_preview(out / "anteprima-identita.png")
