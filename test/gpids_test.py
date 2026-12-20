"""Each PieceSlot gets its own gpid and nextPieceSlotId stays above them (vmod.setup_stack, vmod.gpid_problems).
Run by build.sh: python3 test/gpids_test.py src. Prints ALL OK or the failures."""
import os
import re
import sys
import tempfile

sys.path.insert(0, sys.argv[1] if len(sys.argv) > 1 else 'src')
import seq  # noqa: E402
import vmod as V  # noqa: E402

fails = 0


def expect(what, got, want):
    global fails
    ok = got == want
    fails += 0 if ok else 1
    print(('ok   ' if ok else 'FAIL ') + f'{what}: {got}' + ('' if ok else f'   (want {want})'))


x = V.XML()
x.open('VASSAL.launch.BasicModule', name='T', nextPieceSlotId=1)
a = seq.add_piece([], 'A', '', '5')
b = seq.add_piece([], 'B', '', '0')
V.setup_stack(x, 'Board', 's', 1, 1, [('A', a, 10, 10), ('A again', a, 10, 10), ('B', b, 10, 10)])
x.close()
t = x.text()
expect('a slot keeps its piece\'s gpid; a repeat or 0 gets the next free one', re.findall(r'gpid="(\d+)"', t), ['5', '6', '7'])
expect('nextPieceSlotId above them all', re.findall(r'nextPieceSlotId="(\d+)"', t), ['8'])
f = os.path.join(tempfile.mkdtemp(), 'buildFile.xml')
open(f, 'w').write(t)
expect('no problems', V.gpid_problems(f), [])
open(f, 'w').write(t.replace('gpid="6"', 'gpid="5"').replace('gpid="7"', 'gpid="0"'))
expect('clashes and 0 found', len(V.gpid_problems(f)), 2)
print('ALL OK' if fails == 0 else f'{fails} FAILED')
sys.exit(1 if fails else 0)
