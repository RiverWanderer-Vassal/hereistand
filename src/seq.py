"""CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.

Python mirror of Vassal's SequenceEncoder and piece-definition encoding.

Each trait helper returns (type, state). add_piece() wraps a list of traits (outermost first) around a
Basic Piece and returns the text that goes inside a PieceSlot. These encodings were checked against
Vassal 3.8.0 (W1815 module, Nov 2026); for any other trait, make one in the editor, save, and copy its
type/state from buildFile.xml.
"""


def enc(tokens, delim):
    out = []
    for t in tokens:
        t = '' if t is None else str(t)
        if t == '':
            out.append('')
            continue
        esc = t.replace(delim, '\\' + delim)
        if t[0] == '\\' or (t[0] == "'" and t[-1] == "'"):
            esc = "'" + esc + "'"
        out.append(esc)
    return delim.join(out)


def b(v):
    return 'true' if v else 'false'


def ks(code=None, mods=130):
    """NamedKeyStroke encoding: 'keycode,modifiers' (130 = Ctrl)."""
    if code is None:
        return ''
    return f'{code},{mods}'


# ---- traits: each returns (type, state) ----

def basic(name, image=''):
    return ('piece;' + enc(['', '', image, name], ';'), None)  # state built later


def marker(props):
    keys = list(props.keys())
    return ('mark;' + enc(keys, ','), enc([props[k] for k in keys], ','))


def layer(name, images, levels, flip_cmd='', flip_key=None, scale=1.0,
          always=True, start=1, loop=True, follow=None):
    """emb2 Layer. 'always' -> always active, cycling with flip_key."""
    t = [flip_cmd if not always else '', 130, '',   # activateCommand, mods, key
         flip_cmd if always else '', 130, '',       # up
         '', 130, '',                               # down
         '', '', '1',                               # reset cmd, key, level
         b(False), 0, 0,
         enc(images, ','), enc(levels, ','),
         b(loop), name,
         '', '',                                    # random
         b(bool(follow)), follow or '', 1,          # follow property
         1, b(always),
         '',                                        # activate keystroke
         ks(flip_key) if always else '',            # increase
         '',                                        # decrease
         name, scale, '', 'true']
    return ('emb2;' + enc(t, ';'), str(start))


def sendto(cmd, key, mapname, region_expr, desc=''):
    t = [cmd, ks(*key) if isinstance(key, tuple) else ks(key), mapname, '', '0', '0', '', '', '0', '0', '1', '1',
         desc or cmd, 'R', '', region_expr, '', '']
    return ('sendto;' + enc(t, ';'), '')


def piece_type(traits, basic_type):
    """traits: outermost first list of (type,state); basic innermost."""
    t = basic_type
    for tr in reversed(traits):
        t = enc([tr[0], t], '\t')
    return t


def piece_state(traits, basic_state):
    s = basic_state
    for tr in reversed(traits):
        s = enc([tr[1] or '', s], '\t')
    return s


# The gpid each piece text was made with (add_piece), so a PieceSlot can carry the same one (vmod.setup_stack).
GPIDS = {}


def add_piece(traits, name, image='', gpid='0'):
    btype = 'piece;' + enc(['', '', image, name], ';')
    bstate = enc(['null', '0', '0', gpid, '0'], ';')
    text = '+/' + enc(['null', piece_type(traits, btype), piece_state(traits, bstate)], '/')
    GPIDS[text] = str(gpid)
    return text


def report(keys, fmt, desc='Report'):
    """Report Action: when any of keys fires, writes fmt to the chat log (and so to the .vlog).
    keys: list of key codes (Ctrl) or (code, mods) tuples. fmt may use $oldPieceName$, $newPieceName$,
    $PlayerSide$, $CurrentZone$...: name places descriptively, never by grid coordinate ($location$).
    Put it outermost (first in the trait list) so it reports after the other traits have acted."""
    k = enc([ks(*c) if isinstance(c, tuple) else ks(c) for c in keys], ',')
    return ('report;' + enc([k, fmt, '', '', desc, 'false'], ';'), '')


def calc_prop(name, expr, desc=''):
    return ('calcProp;' + enc([name, expr, desc or name], ';'), '')


def nonrect(points, scale=1.0):
    """Non-Rectangular trait: the piece's outline (selection, clicks) as a polygon around its centre."""
    spec = []
    for i, (x, y) in enumerate(points):
        spec += ['m' if i == 0 else 'l', str(int(round(x))), str(int(round(y)))]
    spec.append('c')
    return ('nonRect2;' + enc([scale, ','.join(spec)], ';'), '')


def rotator(name, direct_key, expr, angle=0):
    """Free-rotation Can Rotate trait; direct_key turns the piece to the angle given by expr (degrees)."""
    t = ['1', '', '', '', '', name, '', ks(*direct_key), '', expr, 'false']
    return ('rotate;' + enc(t, ';'), str(float(angle % 360)))


def trigger(name, key, actions, cmd=''):
    """Trigger Action: key (shown as cmd if given) fires each action key in turn."""
    t = [name, cmd, ks(*key), '', '', enc([ks(*a) for a in actions], ','),
         'false', '', '', 'counted', '', '', '1', 'false', '', '1', '1']
    return ('macro;' + enc(t, ';'), '')


def rounded_rect(x0, y0, x1, y1, r=3):
    """A rectangle with chamfered corners, close to a rounded rectangle."""
    return [(x0 + r, y0), (x1 - r, y0), (x1, y0 + r), (x1, y1 - r), (x1 - r, y1), (x0 + r, y1), (x0, y1 - r), (x0, y0 + r)]


def first_free(regions, map_name):
    """BeanShell expression for a Send To Location region: the first region in the list with no pieces in it,
    else the last one (fills slots in order, as a casualty track or holding box does)."""
    e = f'"{regions[-1]}"'
    for n in reversed(regions[:-1]):
        e = f'(CountLocation("{n}","{map_name}","PieceName")==0 ? "{n}" : {e})'
    return '{' + e + '}'
