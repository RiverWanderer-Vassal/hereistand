#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Here I Stand game code, not LGPL.
"""Generate the Here I Stand module: art, buildFile.xml, moduledata, help, scenario set-ups, custom code, .vmod.

Usage: build.py <out dir>. This file is the module (game file): edit it and rebuild, never hand-edit buildFile.xml.
Data: src/data/spaces.json (the 134 spaces), board.json (the map's zones and display boxes), displays.json (power
cards and Religious Struggle card), cards.json (every card), scenarios.json (the Scenario Book's set-ups),
src/catalog.py (every piece).
"""
import json
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import art  # noqa: E402
import catalog as K  # noqa: E402
import layout as L  # noqa: E402
import pool as FP  # noqa: E402
import vmod as V  # noqa: E402
from seq import add_piece, enc, ks, layer, marker, report  # noqa: E402
import seq as S  # noqa: E402

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'out')
CFG = json.load(open(os.path.join(ROOT, 'module.json'), encoding='utf-8'))
NAME, VERSION, PKG = CFG['name'], CFG['version'], CFG['package']
# the name players see in Vassal (Mark, 2026-12-14: "call the module Here I Stand (Training)"); the file keeps its one
# name, HereIStand.vmod, from module.json's name
SHOWN_NAME = 'Here I Stand (Training)'
WORK = os.path.join(OUT, 'work')
IMG = os.path.join(WORK, 'images')
shutil.rmtree(WORK, ignore_errors=True)
os.makedirs(IMG)
DATA = os.path.join(HERE, 'data')
# The publisher's material (GMT art, rule books, card text) is never in this repo: build.sh fetches it from the
# private repo RiverWanderer-Vassal/art-gmt (here-i-stand/art) and sets ART_DIR. Without it (GitHub builds),
# stand-ins: plain pictures of the same size, one-page rule books, no card text.
ART_DIR = os.environ.get('ART_DIR') or None
if ART_DIR and not os.path.isdir(ART_DIR):
    ART_DIR = None


def load(n):
    return json.load(open(os.path.join(DATA, n), encoding='utf-8'))


SPACES = load('spaces.json')
BOARD = load('board.json')
DISPLAYS = load('displays.json')
CARDS = load('cards.json')
# the cards' printed text (shown on hover over a card's choices): publisher text, kept with the art
_text = os.path.join(ART_DIR, 'cards-text.json') if ART_DIR else None
if _text and os.path.isfile(_text):
    _t = json.load(open(_text, encoding='utf-8'))
    for _c in CARDS:
        _c['text'] = _t.get(_c['image'], '')   # keyed by the card's picture: two-player cards share a number
SCEN = load('scenarios.json')
SPACE = {s['name']: s for s in SPACES}
CONN = load('connections.json')


def check_map_data():
    """The map as data must agree with itself and the rules (2.1, 2.5): fail the build if not."""
    seas = set(L.SEA_POINTS)
    assert len(seas) == 14, 'rule 2.5: 14 sea zones'
    land = CONN['connections'] + CONN['passes']
    assert all(a in SPACE and b in SPACE and a != b for a, b in land), 'a connection names an unknown space'
    assert len({tuple(sorted(p)) for p in land}) == len(land), 'a connection listed twice'
    linked = {n for p in land for n in p}
    for s in SPACES:   # every space is reached by land or by sea (islands: Palma, Cagliari, Malta, Candia...)
        assert s['name'] in linked or s['name'] in CONN['ports'], f"{s['name']} is cut off"
    for sp, ss in CONN['ports'].items():
        assert sp in SPACE and set(ss) <= seas, f'port {sp}: {ss}'
    for a, b in CONN['sea_adjacency']:
        assert a in seas and b in seas
    for sea in seas:
        assert any(sea in p for p in CONN['sea_adjacency']), f'{sea} has no neighbour'


check_map_data()
MAIN, POWER_CARDS, RELIGION, TABLE = 'Europe', 'Power Cards', 'Religious Struggle', 'Cards'
KEY_FLIP, KEY_DEL = 70, 68          # Ctrl+F flip, Ctrl+D remove
MAJORS = K.MAJORS

_missing = art.main(IMG, ART_DIR)
print(f'art: {len(_missing)} stand-ins' + (' (no ART_DIR: GitHub build)' if not ART_DIR else f': {", ".join(_missing[:5])}'))
FP.image(os.path.join(IMG, 'forcepool.png'))

# Cardboard counters get a bevel, lit from the top left, as core bevel.py gives PNG counters (core-rules "Art and
# files"). HIS counters are SVG, so the bevel is an SVG filter inside each file: no rasterising, no loss of quality.
# Cards, hands, buttons and the map stay flat.
import svgbevel  # noqa: E402
COUNTER_PICS = sorted({f for p in K.pieces() for f in p['pics'] if not f.startswith('HIS-')})
print(f'bevel: {len(svgbevel.bevel_images(IMG, COUNTER_PICS))} counters')


def die_faces():
    """images/dieR1..6.png and dieB1..6.png for the log (Setup.dice): the game's red and blue dice, white pips well in from
    the edge (Mark, 2026-12-13), 22 px; drawn large here, then scaled down smooth."""
    from PIL import Image, ImageDraw
    size, k = 22, 4
    pips = {1: [(1, 1)], 2: [(0, 0), (2, 2)], 3: [(0, 0), (1, 1), (2, 2)], 4: [(0, 0), (2, 0), (0, 2), (2, 2)],
            5: [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)], 6: [(0, 0), (2, 0), (0, 1), (2, 1), (0, 2), (2, 2)]}
    for tag, face, edge in (('R', (196, 30, 36, 255), (110, 10, 14, 255)), ('B', (28, 72, 170, 255), (12, 34, 92, 255))):
        for n, ps in pips.items():
            im = Image.new('RGBA', (size * k, size * k), (0, 0, 0, 0))
            d = ImageDraw.Draw(im)
            d.rounded_rectangle((k, k, size * k - k - 1, size * k - k - 1), radius=5 * k, fill=face, outline=edge, width=k)
            for cx, cy in ps:   # pips at 30, 50 and 70% of the die: clear of the rounded edge
                x, y = (6.6 + cx * 4.4) * k, (6.6 + cy * 4.4) * k
                r = 1.75 * k
                d.ellipse((x - r, y - r, x + r, y + r), fill=(255, 255, 255, 255))
            im.resize((size, size), Image.LANCZOS).save(os.path.join(IMG, f'die{tag}{n}.png'))

die_faces()

# ------------------------------------------------------------------ pieces

_gpid = [0]


def gpid():
    _gpid[0] += 1
    return str(_gpid[0])


def delete_trait():
    return ('delete;' + enc(['Remove', ks(KEY_DEL), ''], ';'), '')


def card_mask():
    """Cards are hidden from everyone but their holder (Vassal's deck masks a drawn card for its drawer)."""
    t = [ks(KEY_FLIP), 'cardback.svg', 'Reveal or hide', 'G', 'Card', 'player:', 'Peek', '', 'false', '', '']
    return ('obs;' + enc(t, ';'), enc(['null', ''], ';'))


def diplo_mask():
    t = [ks(KEY_FLIP), 'diplomacyback.svg', 'Reveal or hide', 'G', 'Card', 'player:', 'Peek', '', 'false', '', '']
    return ('obs;' + enc(t, ';'), enc(['null', ''], ';'))


PIECES = {}     # name -> (piece text, w, h, group)
for p in K.pieces():
    traits = [report([KEY_DEL], '$PlayerSide$ removes $oldPieceName$ from the game', 'Report removal')]
    if len(p['pics']) > 1:
        traits.insert(0, report([KEY_FLIP], '$PlayerSide$ flips $oldPieceName$ to $newPieceName$', 'Report flip'))
    traits.append(delete_trait())
    if len(p['pics']) > 1:
        # a side's name is added to the piece's name ("Hapsburg control (Protestant)"): Vassal's '+' prefix
        levels = ['' if not lv else '+' + lv if lv.startswith(' ') else f'+ ({lv})' for lv in p['levels']]
        traits.append(layer('Side', p['pics'], levels, flip_cmd='Flip', flip_key=KEY_FLIP))
    props = {'Kind': p['kind'], 'Power': p['power'], 'Group': p['group']}
    if p['kind'] == 'control':
        # fixed in place, below the units: the rules place, flip and remove them (Mark, 2026-12-11)
        props['Layer'] = 'Control'
        traits.append(('immob;' + enc(['', 'V', 'R', 'Control marker: placed and changed by the rules'], ';'), ''))
    elif p['name'] in ('Fortress', 'Unrest', 'Jesuit University', 'Pirate Haven', 'Piracy'):
        # space markers likewise: never dragged off with a stack (Fable review U4: a Fortress went to sea with squadrons)
        props['Layer'] = 'Control'
        traits.append(('immob;' + enc(['', 'V', 'R', p['name'] + ' marker: placed and removed by the rules'], ';'), ''))
    traits.append(marker(props))
    image = '' if len(p['pics']) > 1 else p['pics'][0]
    w = 190 if p['kind'] == 'naval' else 105
    PIECES[p['name']] = (add_piece(traits, p['name'], image, gpid()), w, 115, p['group'])


def card_title(c):
    return f"{c['number']} {c['title']}" + (' (Two-Player)' if c['two_player'] else '')


def card_piece(c):
    title = card_title(c)
    traits = [card_mask() if c['type'] != 'Diplomacy' else diplo_mask(),
              marker({'Kind': 'card', 'Number': c['number'], 'CardType': c['type'], 'CP': c['cp'] or '',
                      'Entry': c['entry'], 'TwoPlayer': 'true' if c['two_player'] else 'false'})]
    return title, add_piece(traits, title, c['image'], gpid())


# ------------------------------------------------------------------ the main map's zones
SEA_ZONES = list(L.SEA_POINTS)
LAND_ZONES = ('EnglandHome', 'OttomanHome', 'ProtGermany', 'Africa')
LABEL = {'VP Track': lambda r: f'Victory Track {r}', 'Galleons': lambda r: f'Galleons: {r}',
         'Colonies': lambda r: f'Colonies: {r}', 'Electorate Display': lambda r: f'Electorate Display: {r[4:]}'}


def main_zones():
    zones = []
    for z in BOARD['zones']:
        if z['name'] in LAND_ZONES:
            continue
        name = {'MajorPowerDiplomacy': 'Diplomatic Status Display', 'Diplomatic Status': 'Diplomatic Status: minor powers',
                'NewWorld': 'New World'}.get(z['name'], z['name'])
        if z['name'] == 'Turn Track':
            zones.append((name, L.TURN_TRACK, [list(t) for t in L.TURN_BOXES], None))
            continue
        if z['name'] == 'New World Conquests':
            zones.append((name, z['path'], [[f'New World Conquests {i + 1}', 300, 1129 + 112 * i] for i in range(7)], None))
            continue
        if z['name'] in SEA_ZONES:
            continue    # a sea zone is a named point of the whole-map grid below (layout.SEA_POINTS)
        regs = [[LABEL.get(z['name'], lambda r: r)(r), x, y] for r, x, y in z['regions']]
        if not regs and not z['grid']:   # a box with no places in it: one place, the box itself
            pts = [tuple(map(int, q.split(','))) for q in z['path'].split(';')]
            regs = [[name, sum(a for a, _ in pts) // len(pts), sum(b for _, b in pts) // len(pts)]]
        # two colony boxes per power on the map: number them so each place has its own name
        seen = {}
        for r in regs:
            seen[r[0]] = seen.get(r[0], 0) + 1
            if z['name'] == 'Colonies':
                r[0] = f'{r[0]} {seen[r[0]]}'
        zones.append((name, z['path'], regs, None))
    # every land space, last, over the whole map (Vassal takes the first zone holding a point)
    zones.append(('Europe', V.rect(0, 0, 5100, 3300), [[s['name'], s['x'], s['y']] for s in SPACES]
                  + [[n, x, y] for n, (x, y) in L.SEA_POINTS.items()], None))
    return zones


ZONES = main_zones()
REGION = {}     # (map, region name) -> point
for _, _, regs, _ in ZONES:
    for n, x, y in regs:
        REGION[(MAIN, n)] = (x, y)
for z in DISPLAYS['Power Cards']['zones']:
    for n, x, y in z['regions']:
        REGION[(POWER_CARDS, f"{z['name']}: {n}")] = (x, y)
for z in DISPLAYS['Religious Display']['zones']:
    for n, x, y in z['regions']:
        REGION[(RELIGION, n if not n.isdigit() else f'Protestant Spaces {n}')] = (x, y)


# ------------------------------------------------------------------ scenario set-ups (src/data/scenarios.json)

def split(n, denoms):
    """n units as counters, largest first (5.2: players may make change between denominations)."""
    out = []
    for d in sorted(denoms, reverse=True):
        while n >= d:
            out.append(d)
            n -= d
    return out


def items(power, item):
    """Piece names for one item of a set-up line ('3 regulars', 'SCM', 'Suleiman')."""
    import re
    m = re.fullmatch(r'(\d+) (regulars?|mercs?|cavalry|squadrons?|corsairs?)', item)
    if m:
        n, kind = int(m.group(1)), m.group(2)
        if kind.startswith('regular'):
            return [f'{power} regular ({d})' for d in split(n, K.REGULARS[power])]
        if kind.startswith('merc'):
            return [f'{power} mercenary ({d})' for d in split(n, K.MERCS[power])]
        if kind == 'cavalry':
            return [f'{power} cavalry ({d})' for d in split(n, K.CAVALRY[power])]
        if kind.startswith('squadron'):
            return [f'{power} squadron'] * n
        return ['Ottoman corsair'] * n
    if item == 'SCM':
        return [f'{power} key control']
    if item in ('HCM', 'hcm', '1 HCM'):
        return [f'{power} control' + (' |flip' if item == 'hcm' else '')]
    if item == 'Luther':
        return ['Luther (reformer)']
    if item == 'Knights of St. John':
        return ['Knights of St. John']
    if item in PIECES:
        return [item]
    raise SystemExit(f'scenario item not understood: {power} {item}')


PAIR_NAME = {'Ottoman': 'Ottomans', 'Hapsburg': 'Hapsburgs', 'England': 'England', 'France': 'France',
             'Papacy': 'Papacy', 'Protestant': 'Protestants', 'Genoa': 'Genoa', 'Hungary': 'Hungary',
             'Scotland': 'Scotland', 'Venice': 'Venice'}


def pair_region(a, b):
    order = K.MAJORS + K.MINORS
    a, b = sorted((a, b), key=order.index)
    for first in (PAIR_NAME[a],):
        for second in (PAIR_NAME[b], 'the ' + PAIR_NAME[b]):
            if (MAIN, f'{first} and {second}') in REGION:
                return f'{first} and {second}'
    raise SystemExit(f'no Diplomatic Status box for {a} and {b}')


# The original (2010) deck: cards 111-116 are not in it, and three cards differ in CP, type or turn of entry (2010 card
# manifest, rozzwell.com/his2010manifest). Java's Cards.ORIGINAL holds the same three for play.
ORIGINAL_CARDS = {40: {'cp': 2}, 47: {'entry': '4'}, 97: {'type': 'Event', 'entry': '1'}}


def original_scenario(d):
    """A scenario with its original (2010) Scenario Book changes (the scenario's 'original' block) applied."""
    import copy
    d = copy.deepcopy(d)
    o = d.pop('original', {})
    for pw, spaces in o.get('units', {}).items():
        for sp, items in spaces.items():
            if items is None:
                d['units'].get(pw, {}).pop(sp, None)
            else:
                d['units'].setdefault(pw, {})[sp] = items
    for k in ('vp', 'scm_on_card'):
        d[k].update(o.get(k, {}))
    if 'notes' in o:
        d['notes'] = o['notes']
    if 'cards_removed' in o:
        d['cards_removed'] = o['cards_removed']
    if 'new_world' in o:
        d['new_world'] = o['new_world']
    return d


def scenario_lines(key, original=False):
    sc = SCEN[key]
    base = SCEN[sc['same_as']] if 'same_as' in sc else sc
    if original:
        base = original_scenario(base)
        sc = base if 'same_as' not in sc else dict(sc, **({'notes': sc['original']['notes']} if 'notes' in sc.get('original', {}) else {}))
    units = {pw: {sp: list(v) for sp, v in d.items()} for pw, d in base['units'].items()}
    two = key == 'TwoPlayer'
    if two:   # Scenario Book p. 40, Two-Player Variant set-up
        for pw, d in units.items():
            for sp, its in d.items():
                lang = SPACE[sp]['language']
                land = [i for i in its if any(w in i for w in ('regular', 'merc', 'cavalry'))]
                if lang not in ('German', 'Italian') and land:
                    its[:] = [i for i in its if i not in land] + ['1 regular']
                if sp not in ('Marseille', 'Genoa', 'Naples', 'Venice', 'Rome'):
                    its[:] = [i for i in its if 'squadron' not in i and 'corsair' not in i]
                its[:] = [i for i in its if i == 'Andrea Doria' or i not in dict((l[0], 1) for l in K.LEADERS)]
        units['Hungary'] = {'Prague': units['Hungary'].get('Prague', [])}
        units['Hapsburg'].update({'Prague': ['SCM'], 'Brunn': ['HCM'], 'Breslau': ['HCM']})
        units['Ottoman'].update({'Buda': ['1 regular', 'SCM'], 'Belgrade': ['1 regular', 'SCM']})
        for s in SPACES:
            if s['home'] == 'Hungary' and s['name'] not in ('Prague', 'Brunn', 'Breslau', 'Buda', 'Belgrade'):
                units['Ottoman'][s['name']] = ['HCM']
    lines = [f"L|Setting up the {sc['title']} ({'original Scenario Book' if original else 'Scenario Book'}), turns {sc['turns'][0]} to {sc['turns'][1]}."]

    def put(mapname, point, piece):
        flip = piece.endswith(' |flip')
        piece = piece.replace(' |flip', '')
        if piece not in PIECES:
            raise SystemExit(f'no piece {piece}')
        lines.append(f'P|{mapname}|{point[0]}|{point[1]}|{piece}|{1 if flip else 0}')

    for pw, d in units.items():
        for sp, its in d.items():
            if sp not in SPACE:
                raise SystemExit(f'{key}: no space {sp}')
            for it in its:
                for pc in items(pw, it):
                    put(MAIN, (SPACE[sp]['x'], SPACE[sp]['y']), pc)
    if base.get('protestant_home_pcm'):   # 1532: the Protestant home spaces without an HCM are Protestant (Scenario Book)
        held = {sp for d in units.values() for sp, its in d.items() if any('HCM' in i.upper() for i in its)}
        for s in SPACES:
            if s['home'] == 'Protestant' and s['name'] not in held:
                put(MAIN, (s['x'], s['y']), 'Protestant control |flip')
    if base.get('hapsburg_protestant_home_hcm'):
        for s in SPACES:
            if s['home'] == 'Protestant':
                put(MAIN, (s['x'], s['y']), 'Hapsburg control')
    for el, n in base.get('electorates', {}).items():
        for pc in items('Protestant', f'{n} regular{"s" if n > 1 else ""}'):
            put(MAIN, REGION[(MAIN, f'Electorate Display: {el}')], pc)
    for pw, n in base['scm_on_card'].items():
        boxes = DISPLAYS['key_boxes'][pw]
        for pt in boxes[len(boxes) - n:]:     # the markers cover the boxes from the right (Auto Win) end
            put(POWER_CARDS, pt, f'{pw} key control')
    for pw, vp in base['vp'].items():
        put(MAIN, REGION[(MAIN, f'Victory Track {vp % 30}')], f'{pw} VP')
    put(MAIN, REGION[(MAIN, f"Turn {sc['turns'][0]}")], 'Turn marker')
    for a, b in base['war']:
        if two and 'Hungary' in (a, b):
            continue
        put(MAIN, REGION[(MAIN, pair_region(a, b))], 'At War')
    for a, b in base.get('allied', []) + ([['Hapsburg', 'Hungary']] if two else []):
        put(MAIN, REGION[(MAIN, pair_region(a, b))], 'Allied')
    for lang, names in base['debaters'].items():
        box = {'Papacy': 'Catholic Uncommitted', 'German': 'Lutheran Uncommitted', 'English': 'Anglican Uncommitted',
               'French': 'Calvinist Uncommitted'}[lang]
        for n in names:
            put(RELIGION, REGION[(RELIGION, box)], f'{n} (debater)')
    put(RELIGION, REGION[(RELIGION, f"Protestant Spaces {base['protestant_spaces']}")], 'Protestant Spaces')
    put(RELIGION, REGION[(RELIGION, 'Protestant Spaces 0')], 'English Home Spaces')
    # translation tracks and St Peter's (18; Scenario Book: 1532 starts with New Testaments under way and 1 VP)
    tracks = base.get('tracks', {})
    for lang in ('German', 'English', 'French'):
        put(POWER_CARDS, REGION[(POWER_CARDS, f"New Testament: {tracks.get('NT ' + lang, 0)}")], f'{lang} New Testament')
        put(POWER_CARDS, REGION[(POWER_CARDS, f"Bibles: {tracks.get('Bible ' + lang, 0)}")], f'{lang} Bible')
    put(POWER_CARDS, REGION[(POWER_CARDS, f"Papacy St Peter's: {tracks.get('StPetersCP', 0)} SPCP")], "St. Peter's CP")
    put(POWER_CARDS, REGION[(POWER_CARDS, f"Papacy St Peter's: {tracks.get('StPetersVP', 0)} SPVP")], "St. Peter's VP")
    # Henry VIII's marriages (21.3; Scenario Book: 1517 Catherine of Aragon, 1532 Ask for Divorce)
    if not two:
        at = 'asks for a divorce' if any('Ask for Divorce' in n for n in base.get('notes', []) + sc.get('notes', []) + sc.get('changes', [])) \
            else 'married to Catherine of Aragon'
        put(POWER_CARDS, REGION[(POWER_CARDS, f"Henry's Marital Status: {at}")], "Henry's Marital Status")
    if not two:   # Chateaux VP (21.4) on the French power card
        put(POWER_CARDS, REGION[(POWER_CARDS, f"French Chateaux: {tracks.get('ChateauxVP', 0)}C")], 'Chateaux VP')
    if not two:   # Piracy VP (16.4) on the Ottoman power card
        put(POWER_CARDS, REGION[(POWER_CARDS, f"Ottoman Piracy: {tracks.get('PiracyVP', 0)}P")], 'Piracy VP')
    # War Winner markers already won before the scenario (Scenario Book, 1532: Ottoman 2, Hapsburg 1)
    for pw, n in base.get('war_winners', {}).items():
        box = {'Ottoman': 'Ottoman', 'Hapsburg': 'Hapsburg', 'England': 'English', 'France': 'French', 'Papacy': 'Papacy',
               'Protestant': 'Protestant'}[pw]
        for _ in range(n):
            put(POWER_CARDS, REGION[(POWER_CARDS, f'{box} Bonus VP: {pw}')], 'War Winner 1 VP')
    # the New World display (Scenario Book set-up; 20): VP markers, counters on discoveries, colonies, voyages under way
    if not two:
        nw = base.get('new_world', {})
        nwp = nw.get('props', {})
        claims = dict(e.split('=', 1) for e in nwp.get('NWClaims', '').split(';') if e)
        marker = {'St Lawrence River': 'St. Lawrence River 1 VP', 'Great Lakes': 'Great Lakes 1 VP',
                  'Mississippi River': 'Mississippi River 1 VP', 'Amazon River': 'Amazon River 2 VP',
                  'Pacific Strait': 'Pacific Strait 1 VP', 'Circumnavigation': 'Circumnavigation 3 VP', 'Maya': 'Maya 1 VP',
                  'Aztec': 'Aztecs 2 VP', 'Inca': 'Inca 2 VP'}
        adj = {'England': 'English', 'France': 'French', 'Hapsburg': 'Hapsburg'}
        for place, m in marker.items():
            if place in claims:
                pw, who, _ = claims[place].split(':')
                put(POWER_CARDS, REGION[(POWER_CARDS, f'{adj[pw]} Bonus VP: {pw}')], m)
                if who:
                    put(MAIN, REGION[(MAIN, place)], who)
            else:
                put(MAIN, REGION[(MAIN, place)], m)
        n = {}
        for e in [e for e in nwp.get('NWColonies', '').split(';') if e]:
            pw, col = e.split(':')
            n[pw] = n.get(pw, 0) + 1
            put(MAIN, REGION[(MAIN, f'Colonies: {pw} {n[pw]}')], col)
        charted = nwp.get('NWCharted', '').split(',')
        for e in [e for e in nwp.get('NWUnderway', '').split(';') if e]:
            pw, kind = e.split(':')[:2]
            m = f"{adj[pw]} {'Exploration' if kind == 'explore' else 'Conquest'} Underway"
            put(MAIN, REGION[(MAIN, 'Crossing Atlantic')], m + (' |flip' if kind == 'explore' and pw in charted else ''))
        for k, v in nwp.items():
            lines.append(f'V|{k}|{v}')
    # cards (6.2): home cards to their powers; the deck for the scenario; the rest wait or leave the game
    home = {1: 'Ottoman', 2: 'Hapsburg', 3: 'England', 4: 'France', 5: 'Papacy', 6: 'Papacy', 7: 'Protestant'}
    out_ranges = base.get('cards_out', [])
    removed = set(sc.get('cards_removed', base.get('cards_removed', [])))
    if key in ('1532', 'Tournament'):
        removed.add(10)   # Scenario Book, 1532: "Current Ruler: Clement VII (place card #10 over the picture of Leo X)"
    first = sc['turns'][0]
    for c in CARDS:
        n = c['number']
        if original:
            if 110 < n < 200:   # not in the 2010 deck
                lines.append(f"C|{card_title(c)}|Removed From Game")
                continue
            c = dict(c, **ORIGINAL_CARDS.get(n, {}))
        if n == 8 and first == 1 and not c['two_player']:   # 18.1: the Protestant plays it in the first phase of Turn 1
            lines.append(f"C|{card_title(c)}|Protestant hand")
            continue
        if n > 200:
            if two:
                lines.append(f"C|{card_title(c)}|{'Diplomatic Deck' if c['entry'] == '1' else 'Diplomatic Cards Not Yet In Play'}")
            continue
        if two:
            has2p = any(o['number'] == n and o['two_player'] for o in CARDS)
            if has2p and not c['two_player']:
                lines.append(f"C|{card_title(c)}|Removed From Game")
                continue
            if n in removed:
                lines.append(f"C|{card_title(c)}|Removed From Game")
                continue
            if n in home and home[n] in ('Papacy', 'Protestant'):
                lines.append(f"C|{card_title(c)}|{home[n]} hand")
                continue
            if n in home:
                lines.append(f"C|{card_title(c)}|Removed From Game")
                continue
        elif c['two_player']:
            continue
        elif n in removed:
            lines.append(f"C|{card_title(c)}|Removed From Game")
            continue
        elif n in home:
            lines.append(f"C|{card_title(c)}|{home[n]} hand")
            continue
        later = any(a <= n <= b for a, b in out_ranges) if out_ranges else not (c['entry'].isdigit() and int(c['entry']) <= max(3, first - 1))
        lines.append(f"C|{card_title(c)}|{'Cards Not Yet In Play' if later else 'Main Deck'}")
    for note in (base.get('notes', []) if base is not sc else []) + sc.get('notes', []) + sc.get('changes', []):
        lines.append(f'L|Set-up note: {note}.' if not note.endswith('.') else f'L|Set-up note: {note}')
    lines.append(f"V|Scenario|{sc['title']}")
    lines.append(f"V|ScenarioKey|{key}")
    if base.get('league_formed'):   # 1532: the Schmalkaldic League has formed before the scenario (21.6)
        lines.append('V|Schmalkaldic|true')
    lines.append(f"V|Turn|{first}")
    lines.append(f"V|LastTurn|{sc['turns'][1]}")
    lines.append('V|Phase|Start')
    lines.append('V|Impulse|')
    lines.append('V|Passes|0')
    for prop, v in tracks.items():
        lines.append(f'V|{prop}|{v}')
    rulers = {'Ottoman': 'Suleiman', 'Hapsburg': 'Charles V', 'England': 'Henry VIII', 'France': 'Francis I',
              'Papacy': 'Clement VII' if key in ('1532', 'Tournament') else 'Leo X', 'Protestant': 'Luther'}
    for pw, r in rulers.items():   # 1532: Clement VII rules (Scenario Book, 1532 set-up)
        lines.append(f'V|Ruler {pw}|{r}')
    # Mandatory Events out of the deck at the start have happened: no Winter due date brings them back (19.8)
    occurred = sorted({c['number'] for c in CARDS if c['type'] == 'Mandatory' and c['number'] in removed and c['number'] < 200
                       and not (two and c['two_player'] is False and any(o['number'] == c['number'] and o['two_player'] for o in CARDS))})
    if occurred:
        lines.append('V|Occurred|' + ','.join(str(n) for n in occurred))
    return lines


SCENARIOS = [(k, SCEN[k]['title']) for k in ('1517', '1532', 'Tournament', 'TwoPlayer')]
os.makedirs(os.path.join(WORK, 'scenarios'))
for k, _ in SCENARIOS:
    with open(os.path.join(WORK, 'scenarios', f'{k}.txt'), 'w', encoding='utf-8') as f:
        f.write('\n'.join(scenario_lines(k)) + '\n')
    with open(os.path.join(WORK, 'scenarios', f'{k}-Original.txt'), 'w', encoding='utf-8') as f:   # original (2010) edition
        f.write('\n'.join(scenario_lines(k, True)) + '\n')

# ------------------------------------------------------------------ buildFile
custom = os.path.isdir(os.path.join(OUT, 'modcode', PKG))
x = V.XML()
# GMT Fan Creation Policy notice (Mark, 2026-12-12, three lines): Vassal's About box (Additional module info 1 and 2;
# the box takes <br>), module/LICENSE.txt, README.md and LICENSE carry the same words.
GMT_NOTICE = ("Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).",
              'All original game content for Here I Stand is copyright and TM GMT Games, LLC, and may be used only under that policy.',
              'An unofficial community project; not an official GMT Games release.')
x.open('VASSAL.launch.BasicModule', ModuleOther1=GMT_NOTICE[0], ModuleOther2=GMT_NOTICE[1] + '<br>' + GMT_NOTICE[2], VassalVersion=CFG['vassalVersion'],
       description=CFG['description'], name=SHOWN_NAME, nextPieceSlotId=100000, version=VERSION)
x.leaf('VASSAL.build.module.BasicCommandEncoder')
# Rules: no GMT rule books in the module (Mark, 2026-12-12, GMT Fan Creation Policy); Help links to GMT's own
# published copies instead (help/rules.html).
# the player aids are in the module, in the Help menu as before (Mark, 2026-12-14: "they should be restored in the
# same format as before"); the rule books stay linked, not bundled
PLAYER_AIDS = [('HIS-PAC-1_2017.pdf', 'Player aid 1'),
               ('HIS-PAC-2_SOP-2017.pdf', 'Player aid 2: Sequence of Play'),
               ('HIS-PAC-3_Debater_Card_2017.pdf', 'Player aid 3: Debaters')]
V.documentation(x, about_image=L.ABOUT_IMAGE, title=f'About {SHOWN_NAME}', pdfs=PLAYER_AIDS)
x.open('VASSAL.build.module.Documentation')
x.leaf('VASSAL.build.module.documentation.BrowserHelpFile', contents='help', startingPage='rules.html',
       title='Rules (GMT Games website)')
x.close()
# the roster as V.roster makes it, with this game's class: sides a bot plays aren't offered (HisRoster)
x.open('hereistand.HisRoster', buttonKeyStroke='', buttonIcon='', buttonText='Retire',
       buttonToolTip='Switch sides, become observer, or release faction')
for _s in CFG['sides']:
    x.leaf('entry', _s)
x.close()
V.global_options(x, centerOnMove='Never', chatterHTMLSupport='Always')   # die faces and bold red results in the log (Setup.dice)
x.leaf('VASSAL.build.module.Chatter')
x.leaf('VASSAL.build.module.KeyNamer')
x.leaf(V.P + 'DiceButton', addToTotal=0, canDisable='false', disabledIcon='', hotkey='68,520', icon='icon_d6.png',
       keepCount=1, keepDice='false', keepOption='>', lockAdd='false', lockDice='false', lockPlus='false',
       lockSides='true', nDice=1, nSides=6, name='Roll dice', plus=0, prompt='true', propertyGate='',
       reportFormat='** $PlayerSide$ rolls $nDice$ dice: $result$ *** <$PlayerName$>', reportTotal='false',
       sortDice='true', text='', tooltip='Roll dice: asks how many (Alt+D)')
x.leaf(V.P + 'PrototypesContainer')
V.global_properties(x, [('Scenario', '', 'The scenario set up for this game (Scenario Book)'),
                        ('ScenarioKey', '', 'The scenario, as a key: 1517, 1532, Tournament or TwoPlayer'),
                        ('Turn', '', 'The turn (7)'), ('LastTurn', '', 'The scenario\'s last turn'),
                        ('Phase', '', 'The phase of the turn (7)'), ('Impulse', '', 'The power taking its impulse (11)'),
                        ('Passes', '0', 'How many powers have passed in consecutive impulses (11)'),
                        ('Mode', 'Enforced', 'Enforced: the rules are checked; Free: anything goes, still logged'),
                        ('Attempts', '', 'Reformation or Counter Reformation attempts to make: kind|zones|count|flags (18)'),
                        ('Targeted', '', 'Spaces already targeted by attempts this impulse (18.3)'),
                        ('ThesesPlayed', '', 'true once Luther\'s 95 Theses has been played (18.1)'),
                        ('PrintingPress', '', 'true while Printing Press gives +1 die this turn (18.3)'),
                        ('Renegade', '', 'The power the Renegade leader serves this turn (card 70)'),
                        ('EventStep', '', 'A main-deck event waiting for a choice: kind|who|count|extra'),
                        ('Occurred', '', 'Mandatory Events that have happened, by card number (19.8)'),
                        ('EnglishRulerTurn', '0', 'The turn the English ruler last changed (Two-Player 21.3)'),
                        ('Augsburg', '', 'true while Augsburg Confession is in effect this turn (card 39)'),
                        ('Fuggers', '', 'Powers that draw 1 card less next turn (card 79)'),
                        ('ForeignWars', '', 'Foreign War cards in play, by number (21.7)'),
                        ('PirateHavens', '', 'Oran or Tripoli made Ottoman pirate havens (card 89; 21.1)'),
                        ('Fortresses', '', 'Spaces made fortified by a Fortress marker (cards 86, 89, 104)'),
                        ('LeadersOut', '', 'Army leaders out of play until the next Card Draw Phase (card 103)'),
                        ('Julia', '', 'true while Julia Gonzaga waits for a piracy hit in the Tyrrhenian Sea this turn (card 84)'),
                        ('Maurice', '', 'The side Maurice of Saxony is on when off the map (card 60)'),
                        ('Treachery', '', 'The space of a Treachery! assault under way (card 105)'),
                        ('Deployed', '', 'Powers that have spring deployed or declined this turn (10)'),
                        ('WinterDone', '', 'Powers whose land units have gone home this Winter, or all (19.3)'),
                        ('WinterLeft', '', 'Spaces left without units this Winter, whose army leaders then go home (19.3)'),
                        ('VPShown', '', "Each power's VP as last shown on the Victory Track: power=vp,... (23.2)"),
                        ('WinterNavalFrom', '', 'Naval units with a choice of equally near ports this Winter: id=place before Winter (19.3)'),
                        ('SpringPrep', '', 'The power that played Spring Preparations this turn (card 102)'),
                        ('DSeg', '', 'The Diplomacy Phase segment under way (9.1 to 9.6; six powers)'),
                        ('DTurn', '', 'The power whose turn it is in the Diplomacy segment (9)'),
                        ('DOWs', '', 'Declarations of war this phase, declarer>target[>intervener] (9.6)'),
                        ('DOWPaid', '', 'Powers that have paid for their declarations of war (9.6)'),
                        ('Intervene', '', 'A natural ally deciding whether to intervene: minor|declarer (9.6)'),
                        ('DealDraft', '', 'The deal being put together: partner~item,item (9.1)'),
                        ('Deals', '', 'Deals announced and waiting for confirmation: proposer~partner~items;... (9.1)'),
                        ('Edition', '500th', 'Which edition the game follows: 500th (500th Anniversary) or Original (2010)'),
                        ('Grudges', '', 'Wrongs the bots remember, victim>offender, one per declaration of war or broken word (bots)'),
                        ('Floated', '', 'Offers the bots floated before the Negotiation Segment, speaker>listener>offer:ITEM or accept:ITEM (9.1; bots)'),
                        ('Promises', '', 'Non-binding promises of peace said this turn, speaker>listener (9.1; bots)'),
                        ('TalkOpen', '', 'true while players talk with Claude bots in the Negotiation Segment; the bots wait (9.1; Talks)'),
                        ('Agreed', '', 'Deals agreed in talks with a Claude bot, bot~person~proposer~items;... (9.1; Talks)'),
                        ('TalkMemory', '', 'What each Claude bot remembers of its talks: offers, promises, kept or broken (Talks)'),
                        ('ClaudeSpend', '', 'Dollars this game has spent on Claude diplomacy (Talks)'),
                        ('Gifts', '', 'One-way exchanges made this turn: cards:a>b, mercs:a>b (9.1)'),
                        ('DivorceGranted', '', 'true when the Papacy granted Henry VIII a divorce this turn (9.1, 9.2)'),
                        ('Ceded', '', 'Home spaces ceded this Diplomacy Phase, giver>taker (9.3)'),
                        ('Sue', '', 'A peace being made in the Peace Segment: stage|loser|winner|units to remove (9.3)'),
                        ('PeaceMade', '', 'Pairs that made peace this Diplomacy Phase, a>b (9.6)'),
                        ('AlliedNow', '', 'Pairs that allied this Diplomacy Phase, a>b (9.6)'),
                        ('HapsburgEnglandDOW', '', 'true once the Hapsburgs have declared war on England after Anne Boleyn (9.6, 21.3)'),
                        ('PregResults', '', 'Results so far on the Henry\'s Wives Pregnancy Chart (21.3)'),
                        ('Flirt', '', 'true while result 3 waits for England\'s first pass this turn (21.3)'),
                        ('BoleynTurn', '', 'The turn Henry VIII married Anne Boleyn (21.3)'),
                        ('EdwardTurn', '', 'The turn Edward was born (21.3)'),
                        ('AnneBoleyn', '', 'true once Henry VIII has married Anne Boleyn (21.3)'),
                        ('OffMap', '', 'Reformers and debaters off the map this turn (card 45; 21.5)'),
                        ('Arrived', '', 'Reformers, debaters and leaders that have entered play (8.2)'),
                        ('ZwingliGone', '', 'true once Zwingli Dons Armor removed Zwingli from the game (card 43; 8.2)'),
                        ('CromwellTurn', '', 'The turn Thomas Cromwell made English treatises cost 2 CP (card 115)'),
                        ('BuildOnly', '', 'true while the CP may only build units (Foreign Recruits, card 76)'),
                        ('OnlyCard', '', 'The card the impulse must play (Here I Stand, card 7)'),
                        ('PlayedThisTurn', '', 'Cards played as Event, Response or Combat this turn, power:number (6.2)'),
                        ('EventVP Papacy', '0', 'VP from events (Copernicus, Michael Servetus)'),
                        ('EventVP Protestant', '0', 'VP from events (Copernicus, Michael Servetus)'),
                        ('Schmalkaldic', '', 'true once the Schmalkaldic League has formed (21.6)'),
                        ('ProtestantSpaces', '0', 'Spaces under Protestant religious influence (2.3)'),
                        ('WormsDone', '', 'true once the Diet of Worms has been resolved (18.1)'),
                        ('Played', '', 'The card the active power played this impulse (11)'),
                        ('CP', '0', 'CP left to spend this impulse (11)'),
                        ('StPetersCP', '0', "CP on the St Peter's track (18)"), ('StPetersVP', '0', "VP from St Peter's (18)"),
                        ('BibleVP', '0', 'VP from completed Full Bibles (18)'),
                        ('SocietyOfJesus', '', 'true once Society of Jesus has been played (18)'),
                        ('DebateVP Papacy', '0', 'VP for Protestant debaters burnt (18.5)'),
                        ('DebateVP Protestant', '0', 'VP for Papal debaters disgraced (18.5)'),
                        ('Bonus', '', 'The debater whose bonus applies to the action under way (18.2)'),
                        ('Land', '', 'A move or battle waiting on a player: stage|mover|from|to|pieces|tried (13, 14)'),
                        ('Besieged', '', 'Units inside fortifications under siege: space:power;... (15)'),
                        ('NewSieges', '', 'Sieges laid this impulse: space:power;... (15.1)'),
                        ('NavalDrag', '', 'A dragged naval move waiting for its Naval Move action to start: from>to>n>power (16.1)'),
                        ('Roxelana', '', 'Set while Suleiman\'s formation has its free assault from Roxelana this impulse (card 42)'),
                        ('LeipzigBan', '', 'A Protestant debater kept out of the second round of this debate (card 6; FAQ: any one round)'),
                        ('ResumeRespond', '', 'A Response window waiting while a card played into it (Landsknechts, Swiss Mercenaries) resolves'),
                        ('Beaten', '', 'Stacks that lost a field battle this impulse: space:power,... (13.1)'),
                        ('Sieges', '', 'Sieges under way: space:besieging power;... (15)'),
                        ('Assaulted', '', 'Spaces assaulted this impulse (15.1)'),
                        ('DiploPlayed', '', 'Who has played a Diplomatic card this turn (Two-Player 9)'),
                       ('Invade', '', 'An invasion force waiting to be placed (Two-Player 9)'),
                       ('Peace', '', 'The Papacy ending a war: stage|power|units owed (Two-Player 9)'),
                       ('Excommunicated', '', 'Rulers excommunicated by Papal Bull (Two-Player 9)'),
                       ('ExcomEver', '', 'Reformers and rulers excommunicated so far: none again on a later turn (21.5)'),
                       ('DiploStep', '', 'A Diplomatic event waiting for a choice: kind|who|count|extra (Two-Player 9)'),
                       ('DiploForced', '', 'The Diplomatic card the Protestant must play this turn (cards 205, 219)'),
                       ('DiploTurnCards', '', 'Diplomatic cards played this turn (card 215)'),
                       ('Naval', '', 'A naval move under way: stage|power|data (16.1)'),
                       ('NavalBeaten', '', 'Naval pieces that lost a naval combat this impulse (16.1)'),
                       ('NavalDow', '', 'Immediate naval battles after a declaration of war in the Action Phase: declarer|target|zones|retreat after a tie|zone (9.6)'),
                       ('PiracyZones', '', 'Sea zones where piracy was initiated this turn (16.4)'),
                       ('ChateauxVP', '0', 'French VP from chateaux (21.4)'),
                       ('PiracyVP', '0', 'The Ottoman Piracy VP (16.4)'),
                       ('NWUnderway', '', 'New World voyages and colonies under way this turn: power:kind[:flag] (20)'),
                       ('NWCharted', '', 'Powers whose Exploration Underway marker shows Charts Available (20.2)'),
                       ('NWOut', '', 'Explorers, conquistadors and conquest markers out of their pools (20.2, 20.3)'),
                       ('NWClaims', '', 'Discoveries and conquests: place=power:counter:state (20.2, 20.3, 20.4)'),
                       ('NWColonies', '', 'Colonies in the colony boxes: power:name (20.1)'),
                       ('NWColoniesGone', '', 'Colony markers out of play for good (card 54)'),
                       ('NWQueue', '', 'Voyages still to resolve this New World Phase (20)'),
                       ('NWChoice', '', 'An explorer with 10 or more waiting for his power: power|explorer|flag (20.2)'),
                       ('Garrison', '', 'A relief battle waiting for the besieged power to say whether its garrison joins: kind|attacker|place|entered (15.2)'),
                       ('GarrisonAsked', '', 'The space whose garrison question was answered for the battle under way (15.2)'),
                       ('GarrisonKeep', '', 'The space whose garrison stays out of the relief battle (15.2)'),
                       ('Janissaries', '', 'A battle waiting for the Ottoman to decide on Janissaries after the rolls: kind|attacker|place|entered|mods|rolls|rolls|extra|extra (card 1)'),
                       ('NWGalleons', '', 'Powers with Galleons (card 48)'), ('NWPlantations', '', 'Powers with Plantations (card 53)'),
                       ('NWRaiders', '', 'Powers with a Raider (card 49)'), ('NWGovernor', '', 'Colonial Governor marker: power|side (card 111)'),
                       ('NWCancelled', '', 'Voyages cancelled by cards 77 and 98: power:kind:turn;...'),
                       ('NWCabot', '', 'Powers that have played Sebastian Cabot (card 99)'),
                       ('Raid', '', 'While France spends the Scots Raid CP: France|CP the impulse power has after (card 97)'),
                       ('NoEnglishDebates', '', 'The turn Thomas More was executed: no English debates (card 112)'),
                       ('DebateWait', '', 'A debate waiting for the Protestant to change its debater: power|zone|round|attacker|defender|x1|xEach (card 7; Bullinger)'),
                       ('Piracy', '', 'Piracy hits waiting for the target to award: target|zone|hits|given (16.4)'),
                       ('PhonyWars', '', 'Phony War markers: declarer:minor:intervener[:fixed] (9.6 step 6)'),
                       ('MinorWar', '', 'After a minor power activation, the powers who may declare war on its ally: minor|major|powers (22.2 step 2)'),
                       ('HungaryDefeated', '', 'true once the Ottoman has defeated Hungary-Bohemia (22.5)'),
                       ('Loans', '', 'Squadrons on loan this turn: pieceId>receiver (9.2)'),
                       ('Transported', '', 'The port a naval transport ended in this impulse (16.3)'),
                       ('Window', '', 'A battle waiting for Combat cards: kind|attacker|place|entered|stage|mods|defender (14, 15.1, 16.2)'),
                       ('Respond', '', 'An announced action or event waiting for Response cards: kind|active|args|answered'),
                       ('Artillery', '', 'An assault waiting for Siege Artillery: attacker|space|hits|hits|player (15.1 step 8)'),
                       ('Rowers', '', 'A naval combat waiting for Professional Rowers after the rolls: att|def|place|context|mods|rolls|rolls|player (card 34; 16.2 step 6)'),
                       ('RowersRoll', '', 'An interception or avoid battle roll waiting for Professional Rowers: kind|power|from|to|total|player (card 34)'),
                       ('FoulWeather', '', 'The power hit by Foul Weather this impulse (card 31)'),
                       ('Gout', '', 'The leader with gout this impulse (card 32)'),
                       ('MovedIds', '', 'Land units moved this impulse (card 31)'),
                       ('SkipImpulse', '', 'Powers skipping their next impulse (card 38)'),
                       ('NoProtestantDebates', '', 'true after The Wartburg until the next turn (card 37)'),
                       ('VPHistory', '', "Each turn's VP totals, for breaking ties (23.3)"),
                       ('Luck', '', 'Each power\'s dice against the average: power:kind:actual:expected x1000 (Luck.java)'),
                       ('LuckReported', '', 'Luck as last reported in the log (Luck.java)'),
                       ('ViennaFrozen', '', 'Units that may not move this turn: piece ids (Siege of Vienna, card 218)'),
                       ('Bots', '', 'The powers the bots play: power,power (Bot.java)'),
                       ('Players', '', 'The number of players: 2 to 6, seated as the Scenario Book sets (Setup.seats)'),
                       ('BotHost', '', 'A random id of the computer that runs the bots (never the Vassal password)'),
                       ('HH', '', 'Hidden hands: the Fair Play game holding the Main Deck (HisHands.java)'),
                       ('HHDeal', '0', 'Hidden hands: the last deal number'),
                       ('HHLeft', '0', 'Hidden hands: cards left in the Main Deck'),
                       ('HHShown', '', 'Hidden hands: hands shown to another power, owner|viewer|slots!... (cards 56, 58)'),
                       ('HHOut', '', 'Hidden hands: cards played or revealed, k:card:salt, given back at the reshuffle (6.2)')]
                    + [(f'HH {pw}', '', f'Hidden hands: the {pw} cards held by the service, k:fingerprint:locked') for pw in MAJORS]
                    + [(f'BonusUsed {pw}', '', f'true once the {pw} has used a debater bonus this impulse (18.2)')
                       for pw in ('Protestant', 'Papacy', 'England')]
                    + [(f'Translated {lang}', '0', f'CP spent translating in the {lang} zone this impulse (18.2)')
                       for lang in ('German', 'English', 'French')]
                    + [(f'{t} {lang}', '0', f'The {lang} {t} translation track (18)')
                       for t in ('NT', 'Bible') for lang in ('German', 'English', 'French')]
                    + [(f'Worms {pw}', '', f'The card the {pw} committed to the Diet of Worms, until revealed (18.1)')
                       for pw in ('Protestant', 'Hapsburg', 'Papacy')]
                    + [(f'Ruler {pw}', '', f'The ruler of the {pw} power (3.3)') for pw in MAJORS])

# ---- main map
V.open_map(x, MAIN)
V.board(x, MAIN, L.MAP_IMAGE, ZONES)
V.map_furniture(x, zoom_levels='0.15,0.2,0.25,0.33,0.4,0.5,0.6,0.75,1.0', zoom_start=6)
x.leaf('VASSAL.build.module.map.LayeredPieceCollection', description='Control markers under the units', layerOrder='Control', property='Layer')
if custom:   # the rules-checked mover on the Europe map (java/src/hereistand/HisMover.java): drags of formations are moves (13.1)
    i = max(k for k, line in enumerate(x.lines) if line == f'<{V.MAPP}PieceMover/>')
    x.lines[i] = f'<{PKG}.HisMover/>'
x.close('VASSAL.build.module.Map')


def side_map(name, image, zones, button, tooltip, launch='true', icon=''):
    # an icon alone when it says enough (Mark, 2026-12-12); the tooltip is set by the code (HandBar.TIPS)
    V.open_map(x, name, button='' if icon else button, icon=icon, launch=launch)
    V.board(x, name, image, [(z['name'], z['path'], [[(f"{z['name']}: {n}" if name == POWER_CARDS else
                                                        (n if not n.isdigit() else f'Protestant Spaces {n}')), rx, ry]
                                                       for n, rx, ry in z['regions']], None) for z in zones])
    V.map_furniture(x, zoom_levels='0.25,0.35,0.5,0.7,1.0', zoom_start=3)
    if name == POWER_CARDS:
        x.leaf('VASSAL.build.module.map.LayeredPieceCollection', description='Control markers under the other markers',
               layerOrder='Control', property='Layer')
    x.close('VASSAL.build.module.Map')


side_map(POWER_CARDS, L.POWER_CARDS_IMAGE, DISPLAYS['Power Cards']['zones'], 'Power cards', 'The six power cards',
         icon='icon_powercards.png')
side_map(RELIGION, L.RELIGION_IMAGE, DISPLAYS['Religious Display']['zones'], 'Religious Struggle',
         'The Religious Struggle card', icon='icon_religion.png')

# ---- the force pool: every land and naval counter not in play, fanned so they can be counted (src/pool.py; 5, 5.2)
FORCE_POOL = 'Force Pool'
V.open_map(x, FORCE_POOL, button='', icon='icon_pool.png', launch='true')
V.board(x, FORCE_POOL, 'forcepool.png', [('Force Pool', V.rect(0, 0, FP.width(), FP.height()),
                                          [[f'{pw} pool: {lab}', cx, cy] for pw, _, lab, cx, cy, _, _, _ in FP.cells()],
                                          None)])
V.map_furniture(x, zoom_levels='0.3,0.4,0.5,0.7,1.0', zoom_start=2)
if custom:   # drops into the pool are checked too (HisMover.poolDrop; 5)
    i = max(k for k, line in enumerate(x.lines) if line == f'<{V.MAPP}PieceMover/>')
    x.lines[i] = f'<{PKG}.HisMover/>'
x.close('VASSAL.build.module.Map')

# ---- the card table: decks and piles
V.open_map(x, TABLE, button='', icon='icon_deck.png', launch='true')
V.board(x, TABLE, L.CARDS_TABLE, [('Card table', V.rect(0, 0, L.CARDS_TABLE_W, L.CARDS_TABLE_H),
                                   [[n, px, py] for n, px, py, _ in L.PILES], None)])
V.map_furniture(x, zoom_levels='0.25,0.35,0.5,0.7,1.0', zoom_start=2)
for pile, px, py, _ in L.PILES:
    main = pile == 'Main Deck'
    diplo = pile.startswith('Diplomatic')
    x.open(V.MAPP + 'DrawPile', allowMultiple='true', allowSelect='true', canSave='false', color='0,0,0',
           countExpressions='', deckOwners='', deckRestrictAccess='false', draw='true', drawFaceUp='false',
           drawMultipleMessage='Draw several cards', drawSpecificMessage='Choose a card', emptyHotkey='',
           expressionCounting='false', faceDown='Always' if (main or pile in ('Diplomatic Deck', 'Cards Not Yet In Play',
                                                                              'Diplomatic Cards Not Yet In Play')) else 'Never',
           faceDownFormat='', faceDownHotkey='', faceDownMessage='Face down', faceFlipHotkey='', faceUpHotkey='',
           faceUpMessage='Face up', faceUpReportFormat='', height=L.CARD_H, hotkeyOnEmpty='false', loadHotkey='',
           loadMessage='', loadReportFormat='', maxStack=10, name=pile, owningBoard=TABLE, reshufflable='false',
           reshuffleCommand='', reshuffleHotkey='', reshuffleMessage='', reshuffleTarget='', restrictExpression='',
           restrictOption='false', reverseCommand='', reverseFormat='', reverseHotkey='', reversible='false',
           saveHotkey='', saveMessage='', saveReportFormat='', selectDisplayProperty='$BasicName$',
           selectSortProperty='Number', shuffle='Always' if pile in ('Main Deck', 'Diplomatic Deck') else 'Never',
           shuffleCommand='Shuffle', shuffleFormat='The $deckName$ is shuffled',
           shuffleHotkey='', width=L.CARD_W, x=px, y=py)
    if pile == 'Cards Not Yet In Play':
        for c in CARDS:
            if c['number'] < 200 and not c['two_player']:
                t, txt = card_piece(c)
                x.leaf('VASSAL.build.widget.CardSlot', txt, entryName=t, gpid=x.slot_gpid(S.GPIDS.get(txt)), height=L.CARD_H, width=L.CARD_W)
    if pile == 'Diplomatic Cards Not Yet In Play':
        for c in CARDS:
            if c['number'] > 200:
                t, txt = card_piece(c)
                x.leaf('VASSAL.build.widget.CardSlot', txt, entryName=t, gpid=x.slot_gpid(S.GPIDS.get(txt)), height=L.CARD_H, width=L.CARD_W)
    if pile == 'Two-Player Versions':
        for c in CARDS:
            if c['two_player']:
                t, txt = card_piece(c)
                x.leaf('VASSAL.build.widget.CardSlot', txt, entryName=t, gpid=x.slot_gpid(S.GPIDS.get(txt)), height=L.CARD_H, width=L.CARD_W)
    x.close()
x.close('VASSAL.build.module.Map')

def hand_detail(x):
    """A card read at full size when the mouse rests on it (Mark, 2026-12-09: a zoom on the cards)."""
    x.leaf(V.MAPP + 'CounterDetailViewer', borderWidth=0, centerAll='false', centerText='false',
           combineCounterSummary='false', counterReportFormat='', delay=400, description='Card zoom',
           display='from top-most layer only', emptyHexReportForma='', enableHTML='true', extraTextPadding=0,
           fgColor='0,0,0', fontSize=11, graphicsZoom=1.0, hotkey='', layerList='', minDisplayPieces=1,
           propertyFilter='', showDeck='false', showMoveSelected='false', showNoStack='false',
           showNonMovable='true', showOverlap='false', showgraph='true', showtext='false', showtextsingle='false',
           stretchWidthSummary='false', summaryReportFormat='', unrotatePieces='false', version=4,
           verticalOffset=0, verticalTopText=5, zoomlevel=1.6)


# ---- each major power's hand: seen only by the player of that power (6.2), or of a side holding it (Scenario Book,
# Games with 3 to 5 players; the same sides as Engine.COMBINED)
COMBINED_SIDES = {'Ottoman and France': ('Ottoman', 'France'), 'Hapsburg and Papacy': ('Hapsburg', 'Papacy'),
                  'England and Protestant': ('England', 'Protestant')}
for pw in MAJORS:
    hand = f'{pw} hand'
    x.open(V.P + 'PlayerHand', allowMultiple='false', backgroundcolor='255,255,255', buttonName='', changeFormat='$message$',
           color='0,0,0', createFormat='', description=f'{pw} cards', edgeHeight=0, edgeWidth=0, hideKey='', hotkey='',
           icon=f'{pw}_hand.svg', launch='true', mapName=hand, markMoved='Never', markUnmovedHotkey='',
           markUnmovedIcon='', markUnmovedReport='', markUnmovedText='', markUnmovedTooltip='', moveKey='',
           moveToFormat='$pieceName$ moves $previousLocation$ -> $location$ *',
           moveWithinFormat='$pieceName$ moves from $previousLocation$ to $location$ *',
           onlyReportChangedLocation='true', showKey='', side=','.join([pw] + [k for k, v in COMBINED_SIDES.items() if pw in v]), thickness=3, tooltip=f'The {pw} hand of cards',
           visible='false')
    x.open(V.MAPP + 'BoardPicker', addColumnText='Add column', addRowText='Add row', boardPrompt='Select board',
           slotHeight=125, slotScale=0.2, slotWidth=350, title='Choose Boards')
    x.open(V.BP + 'Board', color='58,90,64', height=1300, name=hand, reversible='false', width=6450)   # 12 card slots a row (Cards.java), then the power card (PowerCardView)
    x.open(V.BP + 'board.RegionGrid', fontsize=9, snapto='false', visible='false')
    x.leaf(V.BP + 'board.Region', name=hand, originx=250, originy=350)
    x.close()
    x.close()
    x.close()
    x.leaf(V.MAPP + 'HandMetrics', bottom='40,0', disabled='false', down='37,0', exSepX=12, exSepY=0, top='38,0',
           unexSepX=12, unexSepY=0, up='39,0')
    for cls in ('ForwardToKeyBuffer', 'Scroller', 'ForwardToChatter', 'MenuDisplayer', 'MapCenterer', 'PieceMover',
                'KeyBufferer', 'SelectionHighlighters'):
        x.leaf(V.MAPP + cls)
    hand_detail(x)
    x.leaf(V.MAPP + 'Zoomer', inButtonText='+', inIconName='', inTooltip='Zoom in', outButtonText='-', outIconName='',
           outTooltip='Zoom out', pickButtonText='Zoom', pickIconName='', pickTooltip='Select zoom', zoomInKey='',
           zoomLevels='0.4,0.5,0.6,0.75,1.0', zoomOutKey='', zoomPickKey='', zoomStart=3)
    x.close()

# ---- the pieces: one palette, a tab per power and for religion, the New World and markers
x.open(V.P + 'PieceWindow', hidden='false', hotkey='', icon='icon_pieces.png', name='Pieces', scale=0.6, text='',
       tooltip='Every piece of the game')
x.open('VASSAL.build.widget.TabWidget', entryName='Pieces')
# land and naval units come from the Force Pool window, which holds only the counters not in play (5)
IN_POOL = {p['name'] for p in K.pieces() if p['kind'] in ('land', 'naval') and p['name'] != K.KNIGHTS[0]}
groups = []
for name, (_, _, _, g) in PIECES.items():
    if g not in groups:
        groups.append(g)
# each tab a list of kinds of piece (Mark, 2026-12-12: a list format below the tabs for palettes with many pieces), and
# the minor powers and independents together under one "Minors" tab, a list entry each
KIND_LABEL = {'land': 'Land units', 'naval': 'Naval units', 'leader-army': 'Army leaders', 'leader-naval': 'Naval leaders',
              'control': 'Control markers', 'marker': 'Markers', 'wife': "Henry's wives", 'debater': 'Debaters',
              'reformer': 'Reformers', 'explorer': 'Explorers', 'conquistador': 'Conquistadors', 'colony': 'Colonies'}
KIND_OF = {p['name']: p['kind'] for p in K.pieces()}
MINOR_TAB = K.MINORS + ['Independent']


def palette_panel(entry, names):
    x.open('VASSAL.build.widget.PanelWidget', entryName=entry, fixed='false', nColumns=6, vert='false')
    for name in names:
        txt, w, h, _ = PIECES[name]
        x.leaf('VASSAL.build.widget.PieceSlot', txt, entryName=name, gpid=x.slot_gpid(S.GPIDS.get(txt)), height=h, width=w)
    x.close()


def palette_list(tab, parts):
    """A tab holding a list: each (entry, piece names) part one entry; empty parts left out."""
    parts = [(e, n) for e, n in parts if n]
    if not parts:
        return
    x.open('VASSAL.build.widget.ListWidget', entryName=tab, divider=160, height=0, scale=1.0, width=0)
    for e, n in parts:
        palette_panel(e, n)
    x.close()


for g in groups:
    if g in MINOR_TAB:
        continue
    names = [n for n, (_, _, _, gg) in PIECES.items() if gg == g and n not in IN_POOL]
    kinds = []
    for n in names:
        if KIND_OF.get(n) not in kinds:
            kinds.append(KIND_OF.get(n))
    palette_list(g, [(KIND_LABEL.get(k, str(k).title()), [n for n in names if KIND_OF.get(n) == k]) for k in kinds])
palette_list('Minors', [(m, [n for n, (_, _, _, gg) in PIECES.items() if gg == m and n not in IN_POOL]) for m in MINOR_TAB])
x.close()
x.close()

# the unit counters' definitions, out of sight: the rules code and the Force Pool make units from them
x.open(V.P + 'PieceWindow', hidden='true', hotkey='', icon='', name='Unit counters', scale=0.6, text='',
       tooltip='The definitions of the land and naval unit counters (they are taken from the Force Pool)')
x.open('VASSAL.build.widget.PanelWidget', entryName='Units', fixed='false', nColumns=8, vert='false')
for name, (txt, w, h, gg) in PIECES.items():
    if name in IN_POOL:
        x.leaf('VASSAL.build.widget.PieceSlot', txt, entryName=name, gpid=x.slot_gpid(S.GPIDS.get(txt)), height=h, width=w)
x.close()
x.close()

# ---- player aids
x.open(V.P + 'ChartWindow', description='Player aids', hotkey='', icon='icon_charts.png', name='Reference Card', text='',
       tooltip='The reference card: actions and combat (PAC-1)')
x.open('VASSAL.build.widget.TabWidget', entryName='Charts')
# the reference card (PAC-1, 2017) a page a tab at full size (Mark, 2026-12-12); the Victory record is its own window,
# filled in by the rules (VictoryRecord.java)
for f, t in (('reference-p1.jpg', 'Page 1'), ('reference-p2.jpg', 'Page 2')):
    x.leaf('VASSAL.build.widget.Chart', chartName=t, description='', fileName=f, zoomLevels='0.5,0.75,1.0', zoomStart=3)
x.close()
x.close()

V.notes(x, icon='icon_notes.png')
if custom:
    # the legal steps on each piece's own right-click menu (java/src/hereistand/HisMenu.java), on every map
    x.lines = [f'<{PKG}.HisMenu/>' if line == f'<{V.MAPP}MenuDisplayer/>' else line for line in x.lines]
    x.leaf(f'{PKG}.Welcome')         # set-ups, logs and reports: java/src/hereistand/
x.close('VASSAL.launch.BasicModule')

with open(os.path.join(WORK, 'buildFile.xml'), 'w', encoding='utf-8') as f:
    f.write(x.text())
with open(os.path.join(WORK, 'moduledata'), 'w', encoding='utf-8') as f:
    f.write(V.moduledata(SHOWN_NAME, VERSION, CFG['description'], CFG['vassalVersion']))   # the name in Vassal's module list (Mark, 2026-12-16)

# ------------------------------------------------------------------ help, rule books, licence, custom code
shutil.copytree(os.path.join(ROOT, 'help'), os.path.join(WORK, 'help'))
idx = os.path.join(WORK, 'help', 'index.html')
html = open(idx, encoding='utf-8').read().replace('@NAME@', SHOWN_NAME).replace('@VERSION@', VERSION)
open(idx, 'w', encoding='utf-8').write(html)
for pdf, title in PLAYER_AIDS:   # the publisher's PDFs from $ART_DIR/rules, byte for byte; else a one-page stand-in
    src = os.path.join(ART_DIR, 'rules', pdf) if ART_DIR else None
    if src and os.path.isfile(src):
        shutil.copy(src, os.path.join(WORK, pdf))
    else:
        from PIL import Image as _I
        _I.new('RGB', (612, 792), (255, 255, 255)).save(os.path.join(WORK, pdf), 'PDF')
# the map as data, for the rules code: spaces (home, type, language) and connections, passes, ports, sea zones
os.makedirs(os.path.join(WORK, 'data'))
for n in ('spaces.json', 'connections.json', 'powers.json'):
    shutil.copy(os.path.join(DATA, n), os.path.join(WORK, 'data', n))
POWERS = load('powers.json')


def sea_marker_point(name, x, y):
    """Where a sea zone's Piracy marker goes (16.4): beside the zone's ships, not under them, wholly inside the zone's
    outline (board.json); a marker under a stack can't be seen (Mark, 2026-12-16: "has not placed a piracy marker")."""
    import math
    poly = next(([tuple(map(int, q.split(','))) for q in z['path'].split(';') if q] for z in BOARD['zones'] if z['name'] == name), None)

    def inside(px, py):
        c = False
        for i in range(len(poly)):
            (x1, y1), (x2, y2) = poly[i], poly[i - 1]
            if (y1 > py) != (y2 > py):
                if px < (x2 - x1) * (py - y1) / (y2 - y1) + x1:
                    c = not c
        return c
    if poly:
        for d in (130, 160, 200, 250, 110):
            for k in range(16):
                a = math.pi / 2 - k * math.pi / 8
                q = (round(x + d * math.cos(a)), round(y + d * math.sin(a)))
                if all(inside(q[0] + e, q[1] + f) for e in (-50, 50) for f in (-55, 55)):
                    return q
    return x, y + 130


with open(os.path.join(WORK, 'data', 'map.txt'), 'w', encoding='utf-8') as f:
    for sp in SPACES:
        f.write(f"S|{sp['name']}|{sp['x']}|{sp['y']}|{sp['home']}|{sp['type']}|{sp['language'] or ''}\n")
    for a, b in CONN['connections']:
        f.write(f'C|{a}|{b}\n')
    for a, b in CONN['passes']:
        f.write(f'P|{a}|{b}\n')
    for sp, ss in CONN['ports'].items():
        f.write(f"O|{sp}|{','.join(ss)}\n")
    for a, b in CONN['sea_adjacency']:
        f.write(f'A|{a}|{b}\n')
    for n, (sx, sy) in L.SEA_POINTS.items():
        mx, my = sea_marker_point(n, sx, sy)
        f.write(f'Z|{n}|{sx}|{sy}|{mx}|{my}\n')
with open(os.path.join(WORK, 'data', 'pool.txt'), 'w', encoding='utf-8') as f:
    f.write('\n'.join(FP.data()) + '\n')
with open(os.path.join(WORK, 'data', 'powers.txt'), 'w', encoding='utf-8') as f:
    for pw, boxes in POWERS['boxes'].items():
        for i, ((cards, vp), (bx, by)) in enumerate(zip(boxes, DISPLAYS['key_boxes'][pw])):
            f.write(f'B|{pw}|{i}|{cards}|{vp}|{bx}|{by}\n')
    for name, pw, admin, bonus, _ in POWERS['rulers']:
        f.write(f'R|{name}|{pw}|{admin}|{bonus}\n')
    for c in CARDS:
        text = ' '.join(c.get('text', '').replace('|', '/').split())   # shown on hover over the card's choices
        f.write(f"K|{card_title(c)}|{c['number']}|{c['type']}|{c['entry']}|{'2P' if c['two_player'] else ''}|{c['removed']}|{text}\n")
    for d in json.load(open(os.path.join(ROOT, 'src', 'data', 'debaters.json'), encoding='utf-8'))['debaters']:
        f.write(f"D|{d['name']}|{d['zone']}|{d['value']}|{d['bonus']}|{d['turn']}|{'C' if d.get('after_cranmer') else ''}\n")
    for d in json.load(open(os.path.join(ROOT, 'src', 'data', 'leaders.json'), encoding='utf-8'))['leaders']:
        f.write(f"L|{d['name']}|{d['power']}|{d['battle']}|{d['command']}\n")
with open(os.path.join(WORK, 'scenarios', 'index.txt'), 'w', encoding='utf-8') as f:
    f.write('\n'.join(f'{k}|{t}' for k, t in SCENARIOS) + '\n')
for f in ('LICENSE.txt', 'CREDITS.txt', 'CHANGELOG.txt', 'PRIVACY.txt'):
    p = os.path.join(ROOT, 'module', f)
    if os.path.exists(p):
        shutil.copy(p, os.path.join(WORK, f))
# the full licence texts travel with every copy of the module (LICENSE-FAN-MODULE.md, section 1.4)
for f in ('LICENSE-FAN-MODULE.md', 'LICENSE-LGPL-2.1.txt'):
    shutil.copy(os.path.join(ROOT, f), os.path.join(WORK, f))
if custom:
    V.custom_code(OUT, WORK, PKG)

def _stable_image_times():
    """Vassal re-tiles an image when its date in the .vmod is newer than its tiles (TilingHandler.isFresh),
    and every build dates every file now, so each new build re-tiled the whole map and every card. An image
    whose bytes match an earlier art build keeps that build's date (src/data/image-times.json, by SHA-1);
    a new or changed image gets today's. Only art builds update the record (placeholders differ)."""
    import hashlib, time
    rec_path = os.path.join(DATA, 'image-times.json')
    rec = json.load(open(rec_path)) if os.path.exists(rec_path) else {}
    now, seen = int(time.time()) // 2 * 2, {}
    for root, _, files in os.walk(IMG):
        for f in files:
            p = os.path.join(root, f)
            h = hashlib.sha1(open(p, 'rb').read()).hexdigest()
            t = rec.get(h, now)
            seen[h] = t
            os.utime(p, (t, t))
    if ART_DIR and seen != rec:
        with open(rec_path, 'w') as f:
            json.dump(dict(sorted(seen.items())), f, indent=0)
            f.write('\n')


vmod_name = f"{NAME.replace(' ', '')}_v{VERSION}.vmod"
dist = os.path.join(ROOT, 'dist', vmod_name)
_stable_image_times()
V.pack(WORK, dist)
with open(os.path.join(OUT, 'vmod.txt'), 'w') as f:
    f.write(dist)
print(f'wrote {dist}: {len(PIECES)} pieces, {len(CARDS)} cards, {len(SPACES)} spaces, custom code {"in" if custom else "none"}')
