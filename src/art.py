#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
"""The module's pictures (game file).

The game's art (map, counters, cards, power cards, displays: GMT's, under the standard GMT Vassal approval,
docs/copyright.md) lives in the private repo RiverWanderer-Vassal/art-gmt (here-i-stand/art), never in this repo.
build.sh fetches it (tools/get-art.sh) and points ART_DIR at it; each file is copied unchanged. Without it (GitHub
builds) a plain stand-in of the same size is drawn for each picture in src/data/art-sizes.tsv. This file also draws
what the game has no picture for: the card table and the toolbar icons.
"""
import os
import shutil
import sys

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(__file__))
import layout as L  # noqa: E402


def font(size, bold=True):
    for f in (('DejaVuSans-Bold.ttf' if bold else 'DejaVuSans.ttf'),
              '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',
              '/System/Library/Fonts/Supplemental/Arial Bold.ttf', 'arialbd.ttf'):
        try:
            return ImageFont.truetype(f, size)
        except OSError:
            pass
    return ImageFont.load_default()


def wrap(d, text, f, width):
    """Lines of text no wider than width (never cut: rule "wrap, never truncate")."""
    words, lines, cur = text.split(), [], ''
    for w in words:
        t = (cur + ' ' + w).strip()
        if d.textlength(t, font=f) <= width or not cur:
            cur = t
        else:
            lines.append(cur)
            cur = w
    return lines + ([cur] if cur else [])


def cards_table(path):
    im = Image.new('RGB', (L.CARDS_TABLE_W, L.CARDS_TABLE_H), (64, 92, 70))
    d = ImageDraw.Draw(im)
    f = font(26)
    for _, x, y, label in L.PILES:
        w, h = L.CARD_W + 30, L.CARD_H + 30
        d.rounded_rectangle([x - w // 2, y - h // 2, x + w // 2, y + h // 2], radius=18, outline=(230, 214, 160), width=4)
        lines = wrap(d, label, f, w)
        ty = y + h // 2 + 12
        for ln in lines:
            d.text((x - d.textlength(ln, font=f) / 2, ty), ln, font=f, fill=(246, 239, 220))
            ty += 32
    im.save(path)


def icon(path, glyph):
    n = 96
    im = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    ink = (43, 58, 85, 255)
    if glyph == 'die':
        d.rounded_rectangle([10, 10, 86, 86], radius=14, fill=(250, 250, 245, 255), outline=ink, width=7)
        for px, py in ((30, 30), (48, 48), (66, 66)):
            d.ellipse([px - 8, py - 8, px + 8, py + 8], fill=ink)
    elif glyph == 'notes':
        d.rectangle([20, 8, 76, 88], fill=(250, 250, 245, 255), outline=ink, width=6)
        for y in (30, 48, 66):
            d.line([32, y, 64, y], fill=ink, width=6)
    elif glyph == 'turn':
        d.arc([12, 12, 84, 84], 30, 330, fill=ink, width=10)
        d.polygon([(76, 20), (92, 44), (64, 44)], fill=ink)
    elif glyph == 'powercards':   # the six power cards: fanned cards in the faction colours
        for k, col in enumerate(((1, 157, 76), (252, 231, 90), (229, 70, 64), (0, 144, 207), (123, 77, 150), (162, 88, 61))):
            x0 = 8 + k * 11
            d.rounded_rectangle([x0, 18 + (k % 2) * 6, x0 + 34, 82 + (k % 2) * 6], radius=5, fill=col + (255,), outline=ink, width=3)
    elif glyph == 'religion':     # the Religious Struggle: an open book, Protestant brown and Papal purple pages
        d.polygon([(48, 26), (10, 16), (10, 78), (48, 88)], fill=(162, 88, 61, 255), outline=ink)
        d.polygon([(48, 26), (86, 16), (86, 78), (48, 88)], fill=(123, 77, 150, 255), outline=ink)
        d.line([48, 26, 48, 88], fill=ink, width=5)
        d.rectangle([44, 2, 52, 30], fill=ink)
        d.rectangle([36, 9, 60, 16], fill=ink)
    elif glyph == 'pool':         # the Force Pool: a stack of unit counters
        for k in range(4):
            y0 = 62 - k * 14
            d.rounded_rectangle([18 + k * 3, y0, 78 + k * 3, y0 + 26], radius=4, fill=(250, 250, 245, 255), outline=ink, width=5)
        d.text((40, 24), '2', fill=ink)
    elif glyph == 'deck':         # the card table: a deck and a card beside it
        for k in range(3):
            d.rounded_rectangle([12 + k * 4, 14 + k * 4, 52 + k * 4, 74 + k * 4], radius=6, fill=(170, 40, 40, 255), outline=ink, width=4)
        d.rounded_rectangle([54, 24, 90, 84], radius=6, fill=(250, 250, 245, 255), outline=ink, width=4)
    elif glyph == 'pieces':       # the piece palette: a grid of counters
        for gx in range(3):
            for gy in range(3):
                d.rectangle([10 + gx * 27, 10 + gy * 27, 32 + gx * 27, 32 + gy * 27], fill=(250, 250, 245, 255), outline=ink, width=4)
    elif glyph == 'charts':       # the player aids: a table
        d.rectangle([8, 14, 88, 82], fill=(250, 250, 245, 255), outline=ink, width=6)
        for y in (36, 58):
            d.line([8, y, 88, y], fill=ink, width=4)
        for xx in (36, 62):
            d.line([xx, 14, xx, 82], fill=ink, width=4)
    elif glyph == 'vp':           # the Victory record: a laurel wreath around VP
        d.arc([10, 10, 86, 86], 110, 250, fill=(46, 125, 50, 255), width=10)
        d.arc([10, 10, 86, 86], 290, 70, fill=(46, 125, 50, 255), width=10)
        d.rectangle([28, 34, 68, 62], fill=(250, 250, 245, 255), outline=ink, width=4)
        d.line([34, 48, 62, 48], fill=ink, width=4)
    elif glyph == 'luck':         # luck: a die with a four-leaf clover dot pattern
        d.rounded_rectangle([10, 10, 86, 86], radius=14, fill=(46, 125, 50, 255), outline=ink, width=6)
        for px, py in ((34, 34), (62, 34), (34, 62), (62, 62)):
            d.ellipse([px - 10, py - 10, px + 10, py + 10], fill=(250, 250, 245, 255))
    im.resize((24, 24), Image.LANCZOS).save(path)


def sizes():
    """The art the build expects: {file name: (width, height)} (src/data/art-sizes.tsv)."""
    out = {}
    for line in open(os.path.join(os.path.dirname(__file__), 'data', 'art-sizes.tsv'), encoding='utf-8'):
        if line.strip() and not line.startswith('#'):
            n, w, h = line.rstrip('\n').split('\t')
            out[n] = (int(w), int(h))
    return out


def stand_in(path, w, h):
    """A plain picture of the same size as the publisher's, named, for builds without the art."""
    name = os.path.basename(path)
    if name.lower().endswith('.svg'):
        fs = max(6, min(w, h) // 8)
        with open(path, 'w', encoding='utf-8') as f:
            f.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">'
                    f'<rect x="1" y="1" width="{w - 2}" height="{h - 2}" fill="#e8e2d0" stroke="#555" stroke-width="2"/>'
                    f'<text x="{w / 2}" y="{h / 2}" font-family="sans-serif" font-size="{fs}" text-anchor="middle" '
                    f'fill="#333">{os.path.splitext(name)[0]}</text></svg>\n')
        return
    im = Image.new('RGB', (w, h), (232, 226, 208))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, w - 1, h - 1], outline=(85, 85, 85), width=max(1, min(w, h) // 50))
    f = font(max(8, min(w, h) // 10))
    lines = wrap(d, os.path.splitext(name)[0], f, w - 8)
    y = h / 2 - len(lines) * f.size / 2
    for ln in lines:
        d.text((w / 2 - d.textlength(ln, font=f) / 2, y), ln, font=f, fill=(51, 51, 51))
        y += f.size
    im.save(path)


def main(out, art_dir=None):
    """Copy the publisher art from art_dir unchanged; draw a stand-in for any picture it lacks. Returns the
    names drawn as stand-ins."""
    os.makedirs(out, exist_ok=True)
    missing = []
    for f, (w, h) in sizes().items():
        src = os.path.join(art_dir, f) if art_dir else None
        if src and os.path.isfile(src):
            shutil.copy(src, os.path.join(out, f))   # unchanged: no loss of quality
        else:
            stand_in(os.path.join(out, f), w, h)
            missing.append(f)
    cards_table(os.path.join(out, L.CARDS_TABLE))
    for f, g in L.ICONS.items():
        icon(os.path.join(out, f), g)
    return missing


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
