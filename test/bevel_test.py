#!/usr/bin/env python3
"""Tests for src/bevel.py (bevelled counters). Prints ALL OK. Usage: bevel_test.py <src dir>"""
import hashlib
import os
import sys
import tempfile

sys.path.insert(0, sys.argv[1] if len(sys.argv) > 1 else 'src')
from PIL import Image, ImageDraw  # noqa: E402
import bevel  # noqa: E402

bad = []


def expect(what, ok):
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok:
        bad.append(what)


def lum(p):
    return p[0] * 0.3 + p[1] * 0.59 + p[2] * 0.11


# a round counter on a clear ground
disc = Image.new('RGBA', (120, 120), (0, 0, 0, 0))
ImageDraw.Draw(disc).ellipse((4, 4, 116, 116), fill=(60, 120, 220, 255))
b = bevel.bevel(disc)
base = lum(disc.getpixel((60, 60)))
expect('same size', b.size == disc.size)
expect('transparency unchanged', b.getchannel('A').tobytes() == disc.getchannel('A').tobytes())
expect('the middle is untouched', b.getpixel((60, 60)) == disc.getpixel((60, 60)))
expect('the top-left edge is lighter', lum(b.getpixel((22, 22))) > base + 20)
expect('the bottom-right edge is darker', lum(b.getpixel((97, 97))) < base - 20)
expect('the top-right edge is about as it was', abs(lum(b.getpixel((97, 22))) - base) < 25)
expect('outside the counter is untouched', b.getpixel((1, 1))[3] == 0)

# a rectangular counter with no transparency: the edges of the picture are its outline
rect = Image.new('RGB', (100, 60), (200, 190, 160))
r = bevel.bevel(rect)
expect('a picture with no transparency is bevelled at its edges',
       lum(r.getpixel((1, 30))) > lum(rect.getpixel((1, 30))) + 10
       and lum(r.getpixel((98, 30))) < lum(rect.getpixel((98, 30))) - 10)

# files: the source stays as it was; JPEG is never written back
with tempfile.TemporaryDirectory() as d:
    src, dst = os.path.join(d, 'c.png'), os.path.join(d, 'out', 'c.png')
    disc.save(src)
    before = hashlib.sha256(open(src, 'rb').read()).hexdigest()
    os.makedirs(os.path.dirname(dst))
    bevel.bevel_file(src, dst)
    expect('the source picture is unchanged', hashlib.sha256(open(src, 'rb').read()).hexdigest() == before)
    expect('the copy is a full-size PNG', Image.open(dst).format == 'PNG' and Image.open(dst).size == disc.size)
    jpg = os.path.join(d, 'c.jpg')
    rect.save(jpg, quality=95)
    try:
        bevel.bevel_file(jpg)
        expect('a JPEG is refused in place', False)
    except ValueError:
        expect('a JPEG is refused in place', True)
    done = bevel.bevel_images(os.path.join(d, 'out'), lambda n: n.endswith('.png'))
    expect('bevel_images picks by a test of the name', done == ['c.png'])

print('ALL OK' if not bad else f'{len(bad)} FAILED')
