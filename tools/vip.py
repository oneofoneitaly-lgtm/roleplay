#!/usr/bin/env python3
"""Ritaglia le 8 icone VIP da tools/arte/vip.png e le salva come glifi 16x16 (textures/font/vip_<nome>.png).
Serve numpy + scipy + Pillow. Lanciare prima di pack.py se si cambia l'immagine."""
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage as ndi

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resource-pack" / "assets" / "scirocca" / "textures" / "font"
NAMES = ["bronzo", "argento", "oro", "platino", "ametista", "zaffiro", "smeraldo", "rubino"]


def main():
    image = Image.open(ROOT / "tools" / "arte" / "vip.png").convert("RGBA")
    a = np.array(image).astype(int)

    def far(color, t=22):
        return abs(a[..., :3] - np.array(color)).sum(axis=2) > t

    mask = far((150, 162, 179)) & far((84, 94, 114)) & far((70, 68, 89))
    mask[:560] = False
    mask[:, :270] = False
    mask[:, -270:] = False
    mask[-110:] = False
    mask = ndi.binary_closing(mask, iterations=3)
    labels, _ = ndi.label(mask)
    found = []
    for index, box in enumerate(ndi.find_objects(labels), 1):
        if (labels[box] == index).sum() > 60000:
            found.append((box[0].start // 400, box[1].start, index, box))
    found.sort()
    assert len(found) == 8, len(found)
    OUT.mkdir(parents=True, exist_ok=True)
    for name, (_, _, index, box) in zip(NAMES, found):
        crop = image.crop((box[1].start, box[0].start, box[1].stop, box[0].stop))
        alpha = Image.fromarray(((labels[box] == index) * 255).astype("uint8"))
        crop.putalpha(alpha)
        side = max(crop.size)
        square = Image.new("RGBA", (side, side), (0, 0, 0, 0))
        square.paste(crop, ((side - crop.width) // 2, (side - crop.height) // 2))
        # media dei pixel su una griglia 16x16 (il colore pesa per l'opacita')
        arr = np.array(square).astype(float)
        cell = side / 16.0
        out = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y in range(16):
            for x in range(16):
                block = arr[int(y * cell):int((y + 1) * cell), int(x * cell):int((x + 1) * cell)]
                w = block[..., 3]
                if w.sum() < 0.35 * w.size * 255:
                    continue
                rgb = (block[..., :3] * w[..., None]).sum(axis=(0, 1)) / w.sum()
                out.putpixel((x, y), tuple(int(v) for v in rgb) + (255,))
        out.save(OUT / f"vip_{name}.png")
    print("icone VIP create")


if __name__ == "__main__":
    main()
