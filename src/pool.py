# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
"""The Force Pool: every land and naval counter not in play, one fanned row per power and counter kind.

The counts are the counter mix (rule 5: "The pieces provided are an absolute limit"), from Mark's component
inventory of the 500th Anniversary edition (second printing). A land counter has a regular on one side and a
mercenary (Ottoman: cavalry) on the other (5.2); a minor power's or independent counter shows one strength on each
side ("1/2", "2/4"); an Ottoman squadron has a corsair on its back. The rules code (java/src/hereistand/Pool.java)
reads data/pool.txt and keeps each row at the number of counters not in play.
"""
from PIL import Image, ImageDraw

import art

STEP = 26            # the fan: each counter 26 px right of the one before, so they can be counted
LAND = {'Ottoman': (11, 7, 4, 1), 'Hapsburg': (12, 7, 4, 1), 'England': (9, 5, 2, 1), 'France': (10, 5, 3, 1),
        'Papacy': (7, 4, 2, 0), 'Protestant': (8, 5, 2, 0)}
NAVAL = {'Ottoman': 9, 'Hapsburg': 6, 'England': 5, 'France': 5, 'Papacy': 2, 'Genoa': 1, 'Scotland': 1, 'Venice': 4}
FLIP = {'Ottoman': 'cavalry'}   # the other side of a land counter; mercenary for the rest
MINOR = {'Hungary': ((1, 2, 3), (2, 4, 1)), 'Genoa': ((1, 2, 2),), 'Scotland': ((1, 2, 3),), 'Venice': ((1, 2, 4),),
         'Independent': ((1, 1, 4), (1, 2, 10))}
NAMES = {'Scotland': 'Scotland', 'Independent': 'Independents'}
TOP, ROW, LEFT, GAP = 20, 175, 280, 40


def cells():
    """[(power, kind, label, x, y, count, face, other face)]: x, y the centre of the first counter."""
    out = []
    rows = list(LAND) + list(MINOR)
    for r, pw in enumerate(rows):
        y = TOP + r * ROW + 50 + 50
        x = LEFT
        items = []
        if pw in LAND:
            other = FLIP.get(pw, 'mercenary')
            for d, n in zip((1, 2, 4, 6), LAND[pw]):
                if n:
                    items.append((f'd{d}', f'{d} (of {n})', n, f'{pw} regular ({d})', f'{pw} {other} ({d})', 100))
        else:
            for a, b, n in MINOR[pw]:
                lab = f'{a} (of {n})' if a == b else f'{a}/{b} (of {n})'
                items.append((f'k{a}{b}', lab, n, f'{pw} regular ({a})', '' if a == b else f'{pw} regular ({b})', 100))
        if pw in NAVAL:
            n = NAVAL[pw]
            items.append(('naval', f'Squadrons (of {n})' + (', corsairs on the back' if pw == 'Ottoman' else ''), n,
                          f'{pw} squadron', 'Ottoman corsair' if pw == 'Ottoman' else '', 190))
        for kind, lab, n, face, other, w in items:
            out.append((pw, kind, lab, x + w // 2, y, n, face, other))
            x += w + (n - 1) * STEP + GAP
    return out


def width():
    w = 0
    for pw, kind, lab, x, y, n, face, other in cells():
        w = max(w, x + (190 if kind == 'naval' else 100) // 2 + (n - 1) * STEP + 30)
    return w


def height():
    return TOP + (len(LAND) + len(MINOR)) * ROW + 20


def image(path):
    W, H = width(), height()
    im = Image.new('RGB', (W, H), (58, 70, 62))
    d = ImageDraw.Draw(im)
    big, small = art.font(28), art.font(20)
    rows = list(LAND) + list(MINOR)
    for r, pw in enumerate(rows):
        y0 = TOP + r * ROW
        d.rounded_rectangle([10, y0 + 5, W - 10, y0 + ROW - 5], radius=14, fill=(72, 86, 76), outline=(150, 160, 140), width=2)
        for i, ln in enumerate(art.wrap(d, NAMES.get(pw, pw), big, LEFT - 40)):
            d.text((28, y0 + 60 + i * 36), ln, font=big, fill=(246, 239, 220))
    for pw, kind, lab, x, y, n, face, other in cells():
        w = 190 if kind == 'naval' else 100
        x0, x1 = x - w // 2 - 8, x + w // 2 + (n - 1) * STEP + 8
        d.rounded_rectangle([x0, y - 58, x1, y + 58], radius=8, outline=(205, 195, 150), width=2)
        tl = art.wrap(d, lab, small, max(x1 - x0, 120))
        for i, ln in enumerate(tl):
            d.text((x0, y - 62 - 24 * (len(tl) - i)), ln, font=small, fill=(246, 239, 220))
    im.save(path)


def data():
    """Lines for data/pool.txt: C|power|kind|x|y|count|face|other."""
    return [f'C|{pw}|{kind}|{x}|{y}|{n}|{face}|{other}' for pw, kind, lab, x, y, n, face, other in cells()]
