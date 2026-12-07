"""Anteprime della HUD a destra: righe di stato e pannello del tutorial con freccia."""
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).parent))
import hud
import anteprima_ui as ui

S, TINT = ui.S, ui.TINT
ICON = {n: i for i, (n, _, _) in enumerate(hud.ICONS)}
W, H = 480, 270


def base():
    img = ui.world(W * S, H * S)
    pills = [(5, [("LUN 7 DIC  ", TINT["GRAY"]), ("15:26", TINT["WHITE"])]), (0, [("5.160 €", TINT["WHITE"])]),
             (1, [("COLTIVATORE", TINT["WHITE"])])]
    widths = [sum(ui.ADV.get(c, 6) for c in "".join(v for v, _ in t)) + 19 + 6 for _, t in pills]
    left = (W - (sum(widths) + 3 * (len(pills) - 1))) // 2
    for (icon, texts), width in zip(pills, widths):
        ui.pill(img, left, 4, width, icon, texts)
        left += width + 3
    d = ImageDraw.Draw(img)
    for i in range(9):
        x = W // 2 - 91 + i * 20
        d.rectangle([x * S, (H - 22) * S, (x + 19) * S, (H - 3) * S], fill=(74, 52, 34, 235), outline=(34, 20, 12, 255), width=S // 2)
        d.rectangle([(x + 2) * S, (H - 20) * S, (x + 17) * S, (H - 5) * S], fill=(48, 34, 24, 235))
    for i in range(20):
        ui.sprite(img, "vita", "full" if i < 17 else "empty", W // 2 - 90 + i * 9, H - 31)
    for i in range(10):
        ui.sprite(img, "armatura", "full" if i < 6 else ("half" if i == 6 else "empty"), W // 2 - 72 + i * 7, H - 40)
        ui.sprite(img, "cibo", "full" if i < 8 else ("half" if i == 8 else "empty"), W // 2 - 72 + 74 + i * 7, H - 40)
    texts = [("BORGO DEL MERCATO", TINT["WHITE"])]
    width = sum(ui.ADV.get(c, 6) for c in "BORGO DEL MERCATO") + 19 + 6
    ui.pill(img, (W - width) // 2, H - 59, width, 6, texts)
    return img


def row(img, line, icon, text, tint, minimum=96):
    w = max(minimum, ui.text_width(text)) + 19 + 6
    ui.pill(img, W - 4 - w, 4 + line * 18, w, ICON[icon], [(text, TINT[tint])])


def stato(path):
    img = base()
    ui.pill(img, W - 4 - (ui.text_width("CAPO LUPI NERI") + 25), 22, ui.text_width("CAPO LUPI NERI") + 25, 3,
            [("CAPO ", TINT["GRAY"]), ("LUPI NERI", TINT["ROSSO"])])
    row(img, 2, "prigione", "IN PRIGIONE 4 MIN", "ROSSO")
    row(img, 3, "moneta", "MONETE 14", "GIALLO")
    row(img, 4, "obiettivo", "RACCOLTI 12/30", "VERDE")
    row(img, 5, "casa", "CASA 5 GIORNI", "ARANCIO")
    row(img, 6, "cavalcatura", "DESTRIERO 12 MIN", "AZZURRO")
    img.convert("RGB").save(path)


def tutorial(path):
    img = base()
    row(img, 2, "guida", "TUTORIAL 2/4", "GIALLO", 124)
    w = 124 + 11 + 6
    for line, text, tint in ((3, "COLTIVA IL CAMPO", "WHITE"), (4, "MONETE 3/10", "GRAY")):
        ui.plain_pill(img, W - 4 - w, 4 + line * 18, w, [(text, TINT[tint])])
    row(img, 5, "moneta", "MONETE 3", "GIALLO")
    row(img, 6, "obiettivo", "RACCOLTI 12/30", "VERDE")
    t = "42 M"
    w2 = ui.text_width(t) + 25
    ui.pill(img, (W - w2) // 2, 22, w2, ICON["freccia-avanti-destra"], [(t, TINT["WHITE"])])
    img.convert("RGB").save(path)


if __name__ == "__main__":
    out = Path(__file__).parent.parent / "anteprime"
    stato(out / "anteprima-hud-stato.png")
    tutorial(out / "anteprima-hud-tutorial.png")
