"""CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.

Small helpers for writing a Vassal buildFile.xml and packing a .vmod.

The module is generated, never edited by hand in the Vassal editor: change src/build.py and rebuild.
(You can still open the built .vmod in the editor to explore, then copy what you learn back here.)
"""
import os
import re
import time
import xml.etree.ElementTree as ET
import zipfile

import seq  # noqa: E402  (src/ is on the path, as for build.py)
from xml.sax.saxutils import escape, quoteattr

P = 'VASSAL.build.module.'
MAPP = P + 'map.'
BP = MAPP + 'boardPicker.'


def attrs(**kw):
    # Vassal attribute names are case-sensitive; Python names can't hold '.', so use attrs(**{'a.b': 1}) if needed
    return ' '.join(f'{k}={quoteattr(str(v))}' for k, v in kw.items())


class XML:
    """Collects lines of buildFile.xml. open()/close() nest, leaf() is a self-closing element."""

    def __init__(self):
        self.lines = ['<?xml version="1.0" encoding="UTF-8" standalone="no"?>']
        self.stack = []
        self.gpids = set()   # every PieceSlot's gpid: each unique (Vassal's Refresh Counters and gpid matching need it)

    def slot_gpid(self, wanted=None):
        """A PieceSlot's gpid: the one wanted (its piece's, from seq.add_piece) unless it is 0, missing or taken
        already, else the next free number. Every slot in the module gets its own."""
        g = str(wanted or '').strip()
        if not g.isdigit() or int(g) == 0 or int(g) in self.gpids:
            g = str(max(self.gpids, default=0) + 1)
        self.gpids.add(int(g))
        return g

    def open(self, cls, **kw):
        self.lines.append(f'<{cls} {attrs(**kw)}>' if kw else f'<{cls}>')
        self.stack.append(cls)

    def close(self, cls=None):
        top = self.stack.pop()
        assert cls is None or cls == top, f'closing {cls} but {top} is open'
        self.lines.append(f'</{top}>')

    def leaf(self, cls, text=None, **kw):
        a = (' ' + attrs(**kw)) if kw else ''
        self.lines.append(f'<{cls}{a}>{escape(text)}</{cls}>' if text is not None else f'<{cls}{a}/>')

    def text(self):
        assert not self.stack, f'unclosed: {self.stack}'
        # the module's nextPieceSlotId stays above every slot's gpid, so slots added later in the editor get new ones
        if self.gpids:
            nxt = max(self.gpids) + 1
            for i, ln in enumerate(self.lines[:3]):
                m = re.search(r'nextPieceSlotId="(\d+)"', ln)
                if m and int(m.group(1)) < nxt:
                    self.lines[i] = ln.replace(m.group(0), f'nextPieceSlotId="{nxt}"')
        return '\n'.join(self.lines) + '\n'


# ---------------------------------------------------------------- common components

def global_options(x, **over):
    o = dict(autoReport='Always', centerOnMove='Use Preferences Setting', chatterHTMLSupport='Never',
             hotKeysOnClosedWindows='Never', inventoryVisibleToAll='Never', nonOwnerUnmaskable='Use Preferences Setting',
             playerIdFormat='$PlayerName$', promptString='Opponents can unmask pieces', sendToLocationMoveTrails='Never',
             storeLeadingZeroIntegersAsStrings='false')
    o.update(over)
    x.leaf(P + 'GlobalOptions', **o)


def roster(x, sides, icon=''):
    x.open(P + 'PlayerRoster', buttonKeyStroke='', buttonIcon=icon, buttonText='Retire',
           buttonToolTip='Switch sides, become observer, or release faction')
    for s in sides:
        x.leaf('entry', s)
    x.close()


def dice(x, name, n=1, sides=6, hotkey='', icon='', text='', tooltip=''):
    x.leaf(P + 'DiceButton', addToTotal=0, canDisable='false', disabledIcon='', hotkey=hotkey, icon=icon, keepCount=1,
           keepDice='false', keepOption='>', lockAdd='false', lockDice='false', lockPlus='false', lockSides='false',
           nDice=n, nSides=sides, name=name, plus=0, prompt='false', propertyGate='',
           reportFormat='** $name$ ($PlayerSide$): $result$ *** <$PlayerName$>', reportTotal='false',
           sortDice='false', text=text, tooltip=tooltip or name)


def turn_tracker(x, phases, icon=''):
    x.open(P + 'turn.TurnTracker', buttonText='Turn', hotkey='', icon=icon, length=-1, lengthStyle='Maximum',
           nexthotkey='84,585', prevhotkey='84,195', reportFormat='* <$PlayerName$> Turn $turn$: $level2$',
           turnButtonHeight=22, turnFormat='Turn $level1$ - $level2$', tooltip='Turn and phase')
    x.open(P + 'turn.CounterTurnLevel', description='Turn', incr=1, loop='false', loopLimit=-1, property='Turn',
           start=1, turnFormat='$value$')
    x.leaf(P + 'turn.ListTurnLevel', configFirst='false', configList='false', description='Phase',
           list=','.join(phases), property='Phase', turnFormat='$value$')
    x.close()
    x.close()


def documentation(x, about_image=None, title='About', help_title='How to use this module', pdfs=()):
    x.open(P + 'Documentation')
    if about_image:
        x.leaf(P + 'documentation.AboutScreen', fileName=about_image, title=title)
    # the pages go in a zip named help/<title, spaces as _>: pack() makes it from the loose files in help/
    x.leaf(P + 'documentation.BrowserHelpFile', contents='help', startingPage='index.html', title=help_title)
    for pdf, ptitle in pdfs:
        x.leaf(P + 'documentation.BrowserPDFFile', pdfFile=pdf, title=ptitle)
    x.close()


def notes(x, icon=''):
    x.leaf(P + 'NotesWindow', buttonText='Notes', hotkey='', icon=icon, tooltip='Notes')


def global_properties(x, props):
    """props: [(name, initial, description)]"""
    x.open(P + 'properties.GlobalProperties')
    for name, init, desc in props:
        x.leaf(P + 'properties.GlobalProperty', description=desc, initialValue=init, isNumeric='false',
               max='', min='', name=name, wrap='false')
    x.close()


# ---------------------------------------------------------------- maps

def open_map(x, name, button='', icon='', launch='false'):
    x.open(P + 'Map', allowMultiple='false', backgroundcolor='255,255,255', buttonName=button, changeFormat='$message$',
           color='255,0,0', createFormat='$pieceName$ created in $location$ *', edgeHeight=0, edgeWidth=0, hideKey='',
           hotkey='', icon=icon, launch=launch, mapName=name, markMoved='Never', markUnmovedHotkey='',
           markUnmovedIcon='', markUnmovedReport='', markUnmovedText='', markUnmovedTooltip='',
           moveKey='123,195', moveToFormat='$pieceName$ moves $previousLocation$ -> $location$ *',
           # Vassal reports every move on the same map with moveWithinFormat, so it must name both places;
           # onlyReportChangedLocation leaves out a shuffle within one place
           moveWithinFormat='$pieceName$ moves from $previousLocation$ to $location$ *',
           onlyReportChangedLocation='true', showKey='', thickness=3)


def map_furniture(x, zoom_levels='0.25,0.35,0.5,0.7,1.0,1.4', zoom_start=4, camera_icon='', zoom_icons=('', '', ''),
                  detail_filter=''):
    """The standard map sub-components: stacking, mouse handling, zoom, mouse-over viewer, last-moved highlight."""
    x.leaf(MAPP + 'StackMetrics', bottom=40, color='', disabled='false', downDistance=-6, exSepX=10, exSepY=16,
           unexSepX=6, unexSepY=8, top=38)
    for cls in ('ForwardToKeyBuffer', 'Scroller', 'ForwardToChatter', 'MenuDisplayer', 'MapCenterer',
                'StackExpander', 'PieceMover', 'KeyBufferer', 'SelectionHighlighters'):
        x.leaf(MAPP + cls)
    x.leaf(MAPP + 'HighlightLastMoved', color='255,200,0', enabled='true', thickness=3)
    x.leaf(MAPP + 'ImageSaver', buttonText='' if camera_icon else 'Save image', canHide='false', hotkey='',
           icon=camera_icon, tooltip='Save the map as an image')
    zi, zo, zp = zoom_icons
    x.leaf(MAPP + 'Zoomer', inButtonText='' if zi else '+', inIconName=zi, inTooltip='Zoom in',
           outButtonText='' if zo else '-', outIconName=zo, outTooltip='Zoom out',
           pickButtonText='' if zp else 'Zoom', pickIconName=zp, pickTooltip='Select Zoom',
           zoomInKey='61,130', zoomLevels=zoom_levels, zoomOutKey='45,130', zoomPickKey='61,195', zoomStart=zoom_start)
    x.leaf(MAPP + 'CounterDetailViewer', borderWidth=0, centerAll='false', centerText='false',
           combineCounterSummary='false', counterReportFormat='', delay=500, description='Mouse-over zoom',
           display='from top-most layer only', emptyHexReportForma='', enableHTML='true', extraTextPadding=0,
           fgColor='0,0,0', fontSize=11, graphicsZoom=1.0, hotkey='', layerList='', minDisplayPieces=1,
           propertyFilter=detail_filter, showDeck='false', showMoveSelected='false', showNoStack='false',
           showNonMovable='false', showOverlap='false', showgraph='true', showtext='false', showtextsingle='false',
           stretchWidthSummary='false', summaryReportFormat='', unrotatePieces='false', version=4,
           verticalOffset=0, verticalTopText=5, zoomlevel=1.5)


def board(x, name, image, zones):
    """zones: [(zone name, path 'x,y;x,y;...', [(region name, x, y)], grid)] where grid is None (regions only)
    or ("square", dx, dy, x0, y0) for a square grid over the zone, (x0, y0) being the centre of its first cell."""
    x.open(MAPP + 'BoardPicker', addColumnText='Add column', addRowText='Add row', boardPrompt='Select board',
           slotHeight=125, slotScale=0.2, slotWidth=350, title='Choose Boards')
    x.open(BP + 'Board', image=image, name=name, reversible='false', color='', width=0, height=0)
    x.open(BP + 'board.ZonedGrid')
    for zname, path, regions, grid in zones:
        x.open(BP + 'board.mapgrid.Zone', highlightProperty='', locationFormat='$gridLocation$', name=zname,
               path=path, useHighlight='false', useParentGrid='false')
        if grid and grid[0] == 'square':
            _, dx, dy, x0, y0 = grid
            x.open(BP + 'board.SquareGrid', color='0,0,0', cornersLegal='false', dotsVisible='false', dx=dx, dy=dy,
                   edgesLegal='false', range='Metric', snapTo='true', visible='false', x0=x0, y0=y0)
            x.leaf(BP + 'board.mapgrid.SquareGridNumbering', color='0,0,0', first='H', fontSize=9, hDescend='false',
                   hDrawOff=0, hLeading=1, hOff=0, hType='A', locationFormat='$gridLocation$', rotateText=0,
                   sep='', stagger='false', vDescend='false', vDrawOff=0, vLeading=0, vOff=1, vType='N',
                   visible='false')
            x.close()
        elif regions:
            x.open(BP + 'board.RegionGrid', fontsize=9, snapto='true', visible='false')
            for n, rx, ry in regions:
                x.leaf(BP + 'board.Region', name=n, originx=rx, originy=ry)
            x.close()
        x.close()
    x.close()
    x.close()
    x.close()


def setup_stack(x, board_name, name, px, py, slots):
    """slots: [(entry name, piece text from seq.add_piece, width, height)]"""
    x.open(MAPP + 'SetupStack', location='', name=name, owningBoard=board_name, useGridLocation='false', x=px, y=py)
    for entry, pdef, w, h in slots:
        # each slot its own gpid, its piece's where it has one (seq.add_piece; never 0 for all: Liberté, 2026-12-20)
        x.leaf('VASSAL.build.widget.PieceSlot', pdef, entryName=entry, gpid=x.slot_gpid(seq.GPIDS.get(pdef)), height=h, width=w)
    x.close()


def rect(x0, y0, x1, y1):
    return f'{x0},{y0};{x1},{y0};{x1},{y1};{x0},{y1}'


# ---------------------------------------------------------------- packing

def moduledata(name, version, description, vassal_version):
    return (f'<?xml version="1.0" encoding="UTF-8" standalone="no"?>\n<data version="1">\n'
            f'  <version>{escape(version)}</version>\n  <extra1/>\n  <extra2/>\n'
            f'  <VassalVersion>{vassal_version}</VassalVersion>\n  <dateSaved>{int(time.time() * 1000)}</dateSaved>\n'
            f'  <description>{escape(description)}</description>\n  <name>{escape(name)}</name>\n</data>\n')


def help_archive_name(title):
    """Where Vassal's Browser Help File looks for its pages: a zip in the module at help/<title, spaces as _>."""
    return 'help/' + title.replace(' ', '_')


def help_zips(work):
    """Vassal's Browser Help File unpacks a zip named help/<title, spaces as _> and opens its starting page; loose
    help/index.html files give a Help menu item that does nothing. For each Browser Help File in buildFile.xml
    whose zip is missing, zip the loose files under work/help into it, subfolders kept with their own entries."""
    names = {help_archive_name(e.get('title', '')) for e in ET.parse(os.path.join(work, 'buildFile.xml')).iter()
             if e.tag == P + 'documentation.BrowserHelpFile'}
    hdir = os.path.join(work, 'help')
    loose = []
    for root, _, files in os.walk(hdir):
        for f in sorted(files):
            rel = os.path.relpath(os.path.join(root, f), work).replace(os.sep, '/')
            if rel not in names:
                loose.append(rel)
    for name in sorted(names):
        dest = os.path.join(work, *name.split('/'))
        if os.path.exists(dest):
            continue   # the module made its own
        if not loose:
            raise SystemExit(f'Browser Help File needs {name}, but there are no help pages in {hdir}')
        with zipfile.ZipFile(dest, 'w', zipfile.ZIP_DEFLATED) as z:
            done = set()
            for rel in loose:
                inner = rel[len('help/'):]
                # each folder's own entry before its files: Vassal 3.8.0 unpacks a file in a folder only when the
                # zip has the folder entry first (3.8.4 makes the folder itself)
                parts = inner.split('/')[:-1]
                for i in range(1, len(parts) + 1):
                    d = '/'.join(parts[:i]) + '/'
                    if d not in done:
                        z.writestr(d, '')
                        done.add(d)
                z.write(os.path.join(work, *rel.split('/')), inner)


def custom_code(out, work, pkg):
    """Copy the compiled custom code into the work folder: the game's package and core's shared vmcore package
    (logs and reports, docs/core-rules.md "Reporting"). Returns True if the game has custom code."""
    import shutil
    src = os.path.join(out, 'modcode')
    if not os.path.isdir(os.path.join(src, pkg)):
        return False
    for p in (pkg, 'vmcore', 'vbase'):
        if os.path.isdir(os.path.join(src, p)) and not os.path.isdir(os.path.join(work, p)):
            shutil.copytree(os.path.join(src, p), os.path.join(work, p))
    return True


def gpid_problems(build_file):
    """What is wrong with the PieceSlots' gpids in a buildFile.xml: each must be a number above 0, no two the same,
    and the module's nextPieceSlotId above them all (Vassal's Refresh Counters and gpid matching depend on it)."""
    root = ET.parse(build_file).getroot()
    seen, bad = {}, []
    for e in root.iter():
        if not e.tag.endswith('PieceSlot'):
            continue
        g, name = e.get('gpid', ''), e.get('entryName', '?')
        if not g.isdigit() or int(g) == 0:
            bad.append(f'PieceSlot "{name}" has gpid {g or "(none)"}')
        elif g in seen:
            bad.append(f'PieceSlots "{seen[g]}" and "{name}" share gpid {g}')
        else:
            seen[g] = name
    nxt = root.get('nextPieceSlotId', '')
    top = max((int(g) for g in seen), default=0)
    if seen and (not nxt.isdigit() or int(nxt) <= top):
        bad.append(f'nextPieceSlotId {nxt or "(none)"} is not above the highest gpid {top}')
    return bad


def pack(work, vmod):
    """Zip the work folder into the .vmod (buildFile.xml and moduledata first, as the editor writes them).
    Makes the Browser Help File zips first (see help_zips). Refuses a buildFile whose PieceSlots' gpids clash."""
    bad = gpid_problems(os.path.join(work, 'buildFile.xml'))
    if bad:
        raise SystemExit('gpids: ' + '; '.join(bad[:10]) + (f' (and {len(bad) - 10} more)' if len(bad) > 10 else ''))
    help_zips(work)
    os.makedirs(os.path.dirname(vmod) or '.', exist_ok=True)
    first = ['buildFile.xml', 'moduledata']
    with zipfile.ZipFile(vmod, 'w', zipfile.ZIP_DEFLATED) as z:
        for f in first:
            z.write(os.path.join(work, f), f)
        for root, _, files in os.walk(work):
            for f in sorted(files):
                p = os.path.join(root, f)
                rel = os.path.relpath(p, work).replace(os.sep, '/')
                if rel not in first:
                    z.write(p, rel)
