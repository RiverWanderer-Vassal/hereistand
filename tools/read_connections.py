#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
"""Reads the land connections (solid brown lines) and passes (dotted lines) between spaces from the map picture
(rule 2.1). One-off analysis: writes src/data/connections.json, which is then checked by eye on crops of the map.
Usage: read_connections.py [--debug dir]"""
import json
import os
import sys

import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
S = json.load(open(os.path.join(ROOT, 'src/data/spaces.json'), encoding='utf-8'))
im = np.asarray(Image.open(os.path.join(ROOT, 'assets/HereIStandMap.jpg')).convert('RGB')).astype(int)
R, G, B = im[..., 0], im[..., 1], im[..., 2]
H, W = R.shape
RAD = {'unfortified': 60, 'key': 82, 'capital': 88, 'electorate': 74, 'fortress': 80}

# solid connections: the brown of the lines
line = (R > 60) & (R < 140) & (G > 35) & (G < 95) & (B > 10) & (B < 60) & (R - B > 35)
yy, xx = np.mgrid[0:H, 0:W]
blocked = np.zeros((H, W), bool)
for s in S:
    # the brown rims of Protestant home spaces are the lines' colour: mask them; other markers' fills are not
    r = (RAD[s['type']] + 4) if s['home'] == 'Protestant' else 12
    x0, x1, y0, y1 = max(0, s['x'] - r), min(W, s['x'] + r), max(0, s['y'] - r), min(H, s['y'] + r)
    sub = (xx[y0:y1, x0:x1] - s['x']) ** 2 + (yy[y0:y1, x0:x1] - s['y']) ** 2 <= r * r
    blocked[y0:y1, x0:x1] |= sub
mask = ndimage.binary_closing(line & ~blocked, iterations=2) & ~blocked
SP = {q['name']: q for q in S}
pairs = {}
for i, a in enumerate(S):
    for b in S[i + 1:]:
        d = ((a['x'] - b['x']) ** 2 + (a['y'] - b['y']) ** 2) ** 0.5
        if d > 700:
            continue
        # the corridor: an ellipse with the two spaces as foci, wide enough for a curved line
        m = int(d * 0.45) + 40
        x0, x1 = max(0, min(a['x'], b['x']) - m), min(W, max(a['x'], b['x']) + m)
        y0, y1 = max(0, min(a['y'], b['y']) - m), min(H, max(a['y'], b['y']) + m)
        X, Y = xx[y0:y1, x0:x1], yy[y0:y1, x0:x1]
        da = np.hypot(X - a['x'], Y - a['y'])
        db = np.hypot(X - b['x'], Y - b['y'])
        sub = mask[y0:y1, x0:x1] & (da + db <= d * 1.3 + 40)
        for c in S:   # no route through a third space
            if c is a or c is b or abs(c['x'] - (x0 + x1) / 2) > (x1 - x0) / 2 + 100 or abs(c['y'] - (y0 + y1) / 2) > (y1 - y0) / 2 + 100:
                continue
            sub &= np.hypot(X - c['x'], Y - c['y']) > RAD[c['type']] + 8
        lab, n = ndimage.label(sub, structure=np.ones((3, 3)))
        ra, rb = RAD[a['type']] + 12, RAD[b['type']] + 12
        la = set(lab[(da <= ra) & sub].ravel()) - {0}
        lb = set(lab[(db <= rb) & sub].ravel()) - {0}
        common = la & lb
        if common:
            size = max(int((lab == c).sum()) for c in common)
            if size >= 40:
                pairs[(a['name'], b['name']) if a['name'] < b['name'] else (b['name'], a['name'])] = size

# passes: dotted dark lines; test the straight segment between nearby spaces for a regular row of dark dots
dark = (R + G + B) < 260
out_pass = []
for i, a in enumerate(S):
    for b in S[i + 1:]:
        d = ((a['x'] - b['x']) ** 2 + (a['y'] - b['y']) ** 2) ** 0.5
        if d > 520 or tuple(sorted((a['name'], b['name']))) in pairs:
            continue
        ra, rb = RAD[a['type']] + 6, RAD[b['type']] + 6
        n = int(d)
        samples = []
        for k in range(n):
            t = k / n
            if t * d < ra or (1 - t) * d < rb:
                continue
            x, y = int(a['x'] + t * (b['x'] - a['x'])), int(a['y'] + t * (b['y'] - a['y']))
            samples.append(bool(dark[max(0, y - 2):y + 3, max(0, x - 2):x + 3].any()))
        if len(samples) < 20:
            continue
        hits = sum(samples)
        runs = sum(1 for k in range(1, len(samples)) if samples[k] and not samples[k - 1])
        frac = hits / len(samples)
        if 0.3 < frac < 0.85 and runs >= max(3, len(samples) / 30):
            out_pass.append((a['name'], b['name'], round(frac, 2), runs, len(samples)))
if len(sys.argv) > 2 and sys.argv[1] == '--debug':
    from PIL import ImageDraw
    out = Image.open(os.path.join(ROOT, 'assets/HereIStandMap.jpg')).convert('RGB')
    dr = ImageDraw.Draw(out)
    for a, b in pairs:
        dr.line((SP[a]['x'], SP[a]['y'], SP[b]['x'], SP[b]['y']), fill=(0, 230, 0), width=5)
    for a, b, *_ in out_pass:
        dr.line((SP[a]['x'], SP[a]['y'], SP[b]['x'], SP[b]['y']), fill=(255, 0, 255), width=5)
    out.save(os.path.join(sys.argv[2], 'overlay.jpg'), quality=90)
json.dump({'connections': sorted([list(p) for p in pairs]), 'pass_candidates': out_pass},
          open('/tmp/his/conn/raw.json', 'w'), indent=1)
print(len(pairs), 'connections;', len(out_pass), 'pass candidates')
