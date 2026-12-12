#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
"""Read the community Here I Stand module (v3.5.0, Vassal Library) and write this module's source data.

Usage: tools/import_community.py <Here_I_Stand_500th_3.5.0.vmod> [--images] [--cards]
Writes src/data/board.json (the main map's zones, regions and grids, as placed on the map picture) and
compares the community module's land-space points with src/data/spaces.json, the curated list of the 134 spaces
(home power and type read from the map: rule 2; the community module lacks Cagliari and some homes). With --images, copies the pictures into assets/ (GMT art, under the standard GMT Vassal
approval: docs/copyright.md). Run once per new community release; the output is committed and checked by tests.
"""
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BP = 'VASSAL.build.module.map.boardPicker.'
HOME = {'Ott': 'Ottoman', 'Haps': 'Hapsburg', 'Eng': 'England', 'Fra': 'France', 'Pap': 'Papacy',
        'Prot': 'Protestant', 'Ind': 'Independent', 'Electorate': 'Protestant'}
KEY = {'Ottoman Key': 'Ottoman', 'Hapsburg Key': 'Hapsburg', 'English Key': 'England', 'French Key': 'France',
       'Papal Key': 'Papacy', 'Independent Key': 'Independent'}
LAND_ZONES = ('', 'EnglandHome', 'OttomanHome', 'ProtGermany', 'Africa')


def main(vmod, images):
    z = zipfile.ZipFile(vmod)
    root = ET.fromstring(z.read('buildFile.xml'))
    m = next(e for e in root.iter('VASSAL.build.module.Map') if e.get('mapName') == 'Map')
    b = next(m.iter(BP + 'Board'))
    zg = b.find(BP + 'board.ZonedGrid')
    zones, land = [], []
    for ch in zg:
        tag = ch.tag.split('.')[-1]
        if tag == 'RegionGrid':          # the background grid: most land spaces
            land += [(r.get('name'), int(r.get('originx')), int(r.get('originy'))) for r in ch]
            continue
        if tag != 'Zone':
            continue
        zone = {'name': ch.get('name'), 'path': ch.get('path'), 'regions': [], 'grid': None}
        for g in ch:
            gt = g.tag.split('.')[-1]
            if gt == 'RegionGrid':
                zone['regions'] = [[r.get('name'), int(r.get('originx')), int(r.get('originy'))] for r in g]
            elif gt == 'SquareGrid':
                zone['grid'] = ['square', float(g.get('dx')), float(g.get('dy')), float(g.get('x0')), float(g.get('y0'))]
        if ch.get('name') in LAND_ZONES:
            land += [tuple(r) for r in zone['regions']]
        zones.append(zone)
    # map-space pieces: the home power and key of each space
    info = {}
    for st in root.iter('VASSAL.build.module.map.SetupStack'):
        if st.get('owningBoard') != 'Map':
            continue
        for ps in st:
            txt = ps.text or ''
            entry = ps.get('entryName', '')
            p = re.search(r'prototype;(\w+)', txt)
            d = info.setdefault(st.get('name'), {})
            if entry in KEY:
                d['key'] = True
                d['home'] = KEY[entry]
            elif p and p.group(1) in HOME:
                d['home'] = HOME[p.group(1)]
                if p.group(1) == 'Electorate':
                    d['electorate'] = True
    spaces = []
    for n, x, y in land:
        d = info.get(n, {})
        spaces.append({'name': n, 'x': x, 'y': y, 'home': d.get('home', ''), 'key': d.get('key', False),
                       'electorate': d.get('electorate', False)})
    out = os.path.join(ROOT, 'src', 'data')
    os.makedirs(out, exist_ok=True)
    json.dump({'image': b.get('image'), 'zones': zones}, open(os.path.join(out, 'board.json'), 'w', encoding='utf-8'),
              indent=1, ensure_ascii=False)
    others(root, out)
    ours = {s['name']: s for s in json.load(open(os.path.join(out, 'spaces.json'), encoding='utf-8'))}
    for s in spaces:
        o = ours.get(s['name'])
        if not o or (o['x'], o['y']) != (s['x'], s['y']):
            print('differs from spaces.json:', s['name'], s['x'], s['y'])
    print(f'{len(spaces)} community land spaces, {len(zones)} zones; spaces.json has {len(ours)}')
    if images:
        dest = os.path.join(ROOT, 'assets')
        n = 0
        for nm in z.namelist():
            if nm.startswith('images/') and not nm.endswith('/'):
                with open(os.path.join(dest, nm[len('images/'):]), 'wb') as f:
                    f.write(z.read(nm))
                n += 1
        print(f'{n} pictures copied to assets/')



def zones_of(board):
    zg = board.find(BP + 'board.ZonedGrid')
    out = []
    for ch in (zg if zg is not None else []):
        if ch.tag.split('.')[-1] != 'Zone':
            continue
        zone = {'name': ch.get('name'), 'path': ch.get('path'), 'regions': [], 'grid': None}
        for g in ch:
            if g.tag.split('.')[-1] == 'RegionGrid':
                zone['regions'] = [[r.get('name'), int(r.get('originx')), int(r.get('originy'))] for r in g]
        out.append(zone)
    return out


POWERS_KEYS = {'Ottoman Keys': 'Ottoman', 'Hapsburg Keys': 'Hapsburg', 'English Keys': 'England',
               'French Keys': 'France', 'Papal Keys': 'Papacy'}


def others(root, out):
    """The power cards sheet and the Religious Struggle card: their zones, and the key boxes of each power card
    (where its square control markers sit; unrest covers an empty one)."""
    res = {}
    for m in root.iter('VASSAL.build.module.Map'):
        for b in m.iter(BP + 'Board'):
            if b.get('name') in ('Power Cards', 'Religious Display'):
                res[b.get('name')] = {'image': b.get('image'), 'zones': zones_of(b)}
    boxes = {}
    for st in root.iter('VASSAL.build.module.map.SetupStack'):
        if st.get('owningBoard') != 'Power Cards':
            continue
        pt = (int(st.get('x')), int(st.get('y')))
        if st.get('name') in POWERS_KEYS:
            boxes.setdefault(POWERS_KEYS[st.get('name')], set()).add(pt)
        elif st.get('name') == 'Unrest':
            for zn, power in (('Ottoman', 'Ottoman'), ('Hapsburg', 'Hapsburg'), ('English', 'England'),
                              ('French', 'France'), ('Papacy', 'Papacy')):
                z = next(z for z in res['Power Cards']['zones'] if z['name'] == zn + ' Keys')
                if _inside(pt, z['path']):
                    boxes.setdefault(power, set()).add(pt)
    def merged(pts):   # the community stacks sit a few pixels apart on the same box: one point per box
        out = []
        for p in sorted(pts):
            if not any(abs(p[0] - q[0]) <= 10 and abs(p[1] - q[1]) <= 10 for q in out):
                out.append(p)
        return sorted(out, key=lambda p: (p[1] // 20, p[0]))
    res['key_boxes'] = {k: merged(v) for k, v in boxes.items()}
    json.dump(res, open(os.path.join(out, 'displays.json'), 'w', encoding='utf-8'), indent=1, ensure_ascii=False)
    print('key boxes:', {k: len(v) for k, v in res['key_boxes'].items()})


def _inside(pt, path):
    poly = [tuple(map(int, q.split(','))) for q in path.split(';')]
    x, y = pt
    c = False
    for i in range(len(poly)):
        (x1, y1), (x2, y2) = poly[i], poly[i - 1]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            c = not c
    return c


TYPES = (('Home Card', 'Home'), ('COMBAT', 'Combat'), ('RESPONSE', 'Response'), ('MANDATORY', 'Mandatory'))


def card_info(svg, fname):
    """Number, title, CP, type, turn of entry and text, read from the text drawn on a card picture."""
    t = [x.strip() for x in re.findall(r'>([^<>]{1,300})<', svg) if x.strip() and 'svg' not in x]
    num = int(re.match(r'HIS-(\d+)', fname).group(1))
    cp = next((x for x in t if re.fullmatch(r'[1-6D]', x)), '')
    title = next((x for x in t if not re.fullmatch(r'[1-6D]|\d+', x)), '')
    kind = next((k for w, k in TYPES if any(w == x or x.endswith(w) for x in t)), 'Diplomatic' if num > 200 else 'Event')
    entry = next((x for x in t if re.fullmatch(r'Turn \d|Variable|\(?1517\)?|First turn after.*', x)), '')
    body = [x for x in t if x not in (cp, title, str(num), entry) and not any(w == x for w, _ in TYPES)]
    return {'number': num, 'title': title, 'cp': cp, 'type': kind, 'entry': entry,
            'two_player': fname.endswith('-2P.svg'), 'image': fname, 'text': ' '.join(body)}


def cards(vmod):
    z = zipfile.ZipFile(vmod)
    out = [card_info(z.read(n).decode('utf-8'), n[len('images/'):]) for n in sorted(z.namelist())
           if re.match(r'images/HIS-\d+(-2P)?\.svg$', n)]
    p = os.path.join(ROOT, 'src', 'data', 'cards.json')
    json.dump(out, open(p, 'w', encoding='utf-8'), indent=1, ensure_ascii=False)
    print(f'{len(out)} card pictures read into {p}')
    return out


if __name__ == '__main__':
    main(sys.argv[1], '--images' in sys.argv)
    if '--cards' in sys.argv:
        cards(sys.argv[1])
