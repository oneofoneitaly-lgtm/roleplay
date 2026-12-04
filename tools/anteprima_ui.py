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


def plain_pill(img, x, y, w, texts):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).rounded_rectangle([x * S, y * S, (x + w) * S, (y + hud.PILL_HEIGHT) * S],
                                            radius=2 * S, fill=hud.PILL)
    img.alpha_composite(layer)
    cx = x + 3 + 4
    for value, tint in texts:
        draw_text(img, cx, y + 4, value, tuple(int(tint[i:i + 2], 16) for i in (0, 2, 4)))
        cx += sum(ADV.get(c, 6) for c in value)


def sprite(img, name, state, x, y):
    for segment_name, width, art, colors, states in hud.SEGMENTS:
        if segment_name == name:
            sheet = hud.segment_sheet(width, art, colors, states)
            height = len(art)
            index = states.index(state)
            cell = sheet.crop((0, index * height, width, index * height + height))
            img.alpha_composite(cell.resize((width * S, height * S), Image.NEAREST), (x * S, y * S))


def hud_preview(path, clan=True):
    W, H = 480, 270  # schermo a 1080p con GUI x4
    img = world(W * S, H * S)
    # In alto al centro: data, banca e lavoro affiancati
    pills = [(5, [("VEN 4 DIC  ", TINT["GRAY"]), ("15:58", TINT["WHITE"])]),
             (0, [("5.160 €", TINT["WHITE"])]),
             (1, [("FABBRO", TINT["WHITE"])])]
    widths = [sum(ADV.get(c, 6) for c in "".join(v for v, _ in texts)) + 19 + 6 for _, texts in pills]
    left = (W - (sum(widths) + 3 * (len(pills) - 1))) // 2
    for (icon, texts), width in zip(pills, widths):
        pill(img, left, 4, width, icon, texts)
        left += width + 3
    if clan:
        texts = [("CAPO ", TINT["GRAY"]), ("LUPI NERI", TINT["ROSSO"])]
        width = sum(ADV.get(c, 6) for c in "CAPO LUPI NERI") + 19 + 6
        pill(img, W - 4 - width, 22, width, 3, texts)
    # Hotbar medievale in basso
    d = ImageDraw.Draw(img)
    for i in range(9):
        x = W // 2 - 91 + i * 20
        d.rectangle([x * S, (H - 22) * S, (x + 19) * S, (H - 3) * S], fill=(74, 52, 34, 235), outline=(34, 20, 12, 255), width=S // 2)
        d.rectangle([(x + 2) * S, (H - 20) * S, (x + 17) * S, (H - 5) * S], fill=(48, 34, 24, 235))
    # Barre: cuori, scudi, cosce di pollo
    for i in range(20):
        sprite(img, "vita", "full" if i < 17 else "empty", W // 2 - 90 + i * 9, H - 31)
    for i in range(10):
        sprite(img, "armatura", "full" if i < 6 else ("half" if i == 6 else "empty"), W // 2 - 90 + i * 7, H - 40)
        sprite(img, "cibo", "full" if i < 8 else ("half" if i == 8 else "empty"), W // 2 - 90 + 74 + i * 7, H - 40)
    # Puntina e regione sopra le barre
    texts = [("BORGO DEL MERCATO", TINT["WHITE"])]
    width = sum(ADV.get(c, 6) for c in "BORGO DEL MERCATO") + 19 + 6
    pill(img, (W - width) // 2, H - 55 - 4, width, 6, texts)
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


def tooltip(img, x, y, lines, scale):
    f = font(11 * scale // 3 + 2)
    f_bold = font(11 * scale // 3 + 2, True)
    pad = 5 * scale // 3 + 2
    height = sum(int(f.size * 1.45) for _ in lines) + pad * 2
    width = max(int(f.getlength(t)) for t, _, _ in lines) + pad * 2
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([x, y, x + width, y + height], fill=(16, 0, 16, 240), outline=(80, 0, 160, 255), width=2)
    cy = y + pad
    for text, color, bold in lines:
        d.text((x + pad, cy), text, font=f_bold if bold else f, fill=color)
        cy += int(f.size * 1.45)


def menu_frame(name, scale=3):
    import menu
    bg = menu.background(name)
    scene = world(bg.width * scale + 60, bg.height * scale + 60)
    scene.alpha_composite(bg.resize((bg.width * scale, bg.height * scale), Image.NEAREST), (30, 30))
    return scene, 30, scale


def guida_preview(out_main, out_detail):
    scene, o, k = menu_frame("guida")
    d = ImageDraw.Draw(scene, "RGBA")
    d.text((o + 8 * k, o + 4 * k), "Guida di Scirocca", font=font(14, True), fill=(255, 255, 255, 255))
    tooltip(scene, o + 60 * k, o + 118 * k, [
        ("Primi passi", (255, 255, 255, 255), True),
        ("Il percorso giusto per iniziare: personaggio,", (170, 170, 170, 255), False),
        ("mestiere, monete, banca, casa.", (170, 170, 170, 255), False),
        ("", (0, 0, 0, 0), False),
        ("Clic per leggere", (255, 255, 85, 255), False)], k)
    scene.convert("RGB").save(out_main)

    scene, o, k = menu_frame("guida_dettaglio")
    d = ImageDraw.Draw(scene, "RGBA")
    d.text((o + 8 * k, o + 4 * k), "Primi passi", font=font(14, True), fill=(255, 255, 255, 255))
    steps = [(255, 200, 80), (130, 200, 255), (240, 220, 120), (170, 110, 70), (90, 90, 100),
             (255, 215, 60), (200, 150, 90), (230, 230, 240)]
    fnum = font(12, True)
    positions = [(4, 0)] + [((i % 9), 1 + i // 9) for i in range(len(steps))]
    for i, color in enumerate(steps):
        col, row = (i % 9), 1 + i // 9
        x, y = o + (7 + col * 18 + 1) * k, o + (17 + row * 18 + 1) * k
        d.rounded_rectangle([x + 3, y + 3, x + 16 * k - 3, y + 16 * k - 3], radius=5, fill=color + (255,))
        d.text((x + 16 * k - 4, y + 16 * k - 4), str(i + 1), font=fnum, fill=(255, 255, 255, 255), anchor="rb",
               stroke_width=2, stroke_fill=(0, 0, 0, 255))
    hx, hy = o + (7 + 4 * 18 + 1) * k, o + (17 + 1) * k
    d.rounded_rectangle([hx + 3, hy + 3, hx + 16 * k - 3, hy + 16 * k - 3], radius=5, fill=(255, 235, 140, 255))
    tooltip(scene, o + (7 + 1 * 18) * k, o + (17 + 3 * 18) * k, [
        ("5. Forgia le monete", (255, 255, 255, 255), True),
        ("Porta le monete a un fabbro: tasto destro su", (170, 170, 170, 255), False),
        ("un'incudine con le monete in mano. 9 monete", (170, 170, 170, 255), False),
        ("diventano 1 lingotto forgiato. Il fabbro", (170, 170, 170, 255), False),
        ("trattiene una piccola percentuale.", (170, 170, 170, 255), False)], k)
    scene.convert("RGB").save(out_detail)


def mock_items(scene, o, k, slots, colors):
    d = ImageDraw.Draw(scene, "RGBA")
    f = font(11, True)
    for (slot, label), color in zip(slots, colors):
        col, row = slot % 9, slot // 9
        x, y = o + (7 + col * 18 + 1) * k, o + (17 + row * 18 + 1) * k
        d.rounded_rectangle([x + 3, y + 3, x + 16 * k - 3, y + 16 * k - 3], radius=5, fill=color + (255,))
        if label:
            d.text((x + 8 * k, y + 8 * k), label, font=f, fill=(255, 255, 255, 255), anchor="mm",
                   stroke_width=2, stroke_fill=(0, 0, 0, 255))


def titled(scene, o, k, text, color=(255, 255, 255, 255)):
    ImageDraw.Draw(scene, "RGBA").text((o + 8 * k, o + 4 * k), text, font=font(14, True), fill=color)


def menus_preview(out_clan, out_png):
    # Clan: menu principale, equipaggiamento (kit) e armeria
    panels = []
    scene, o, k = menu_frame("principale")
    titled(scene, o, k, "Clan · Capo")
    panels.append(scene)
    scene, o, k = menu_frame("kit")
    titled(scene, o, k, "Equipaggiamento del capo")
    sw, sh, ar = (200, 200, 210), (150, 110, 70), (170, 175, 190)
    first = [(9 + 1 + i, "") for i in range(3)] + [(9 + 4 + i, "") for i in range(3)]
    mock_items(scene, o, k, first, [sw] * 3 + [sh] * 3)
    second = [(18 + 2 + i, "") for i in range(4)] + [(18 + 6, "16")]
    mock_items(scene, o, k, second, [ar] * 4 + [(190, 90, 60)])
    panels.append(scene)
    scene, o, k = menu_frame("elenco")
    titled(scene, o, k, "Armeria · 1.000,00 €")
    gear = [(10, "")] * 0
    cols = [sw, sh, (140, 100, 60), (230, 230, 230), (180, 180, 190), ar, ar, ar, ar, (230, 190, 60)]
    mock_items(scene, o, k, [(9 + i, "") for i in range(len(cols))], cols)
    panels.append(scene)
    w, h = panels[0].size
    sheet = Image.new("RGB", (w * 3, h), (24, 26, 32))
    for i, p in enumerate(panels):
        sheet.paste(p.convert("RGB"), (i * w, 0))
    sheet.save(out_clan)

    panels = []
    scene, o, k = menu_frame("negozio")
    titled(scene, o, k, "Fabbro delle armi", (255, 215, 90, 255))
    cols = [sw, sw, sh, (140, 100, 60), (230, 230, 230), (170, 175, 190), (170, 175, 190),
            ar, ar, ar, ar, (200, 200, 210), (190, 190, 200), (150, 150, 160)]
    slots = [10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25]
    mock_items(scene, o, k, [(s_, "") for s_ in slots], cols)
    panels.append(scene)
    scene, o, k = menu_frame("banca")
    titled(scene, o, k, "Banchiere", (110, 220, 240, 255))
    mock_items(scene, o, k, [(4, "")], [(240, 230, 190)])
    gold = (240, 190, 40)
    mock_items(scene, o, k, [(19 + i, str(v)) for i, v in enumerate((1, 5, 10, 25, 50, 100))], [gold] * 6)
    mock_items(scene, o, k, [(40, "")], [(255, 215, 70)])
    panels.append(scene)
    w, h = panels[0].size
    sheet = Image.new("RGB", (w * 2, h), (24, 26, 32))
    for i, p in enumerate(panels):
        sheet.paste(p.convert("RGB"), (i * w, 0))
    sheet.save(out_png)


if __name__ == "__main__":
    out = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    out.mkdir(parents=True, exist_ok=True)
    hud_preview(out / "anteprima-hud.png")
    hud_preview(out / "anteprima-hud-senza-clan.png", clan=False)
    tab_preview(out / "anteprima-tab.png")
    identity_preview(out / "anteprima-identita.png")
    guida_preview(out / "anteprima-guida.png", out / "anteprima-guida-pagina.png")
    menus_preview(out / "anteprima-menu-clan.png", out / "anteprima-menu-png.png")
