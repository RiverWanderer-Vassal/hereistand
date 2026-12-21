#!/usr/bin/env python3
"""Bevelled counters: the raised edge of a die-cut cardboard counter, drawn at build time.

A core file (core-files.txt). Mark, 2026-12-21: "bevelled counters will look better in games with cardboard
counters". The bevel follows each counter's own outline from its transparency (round, hexagonal, rectangular or
any other shape): lighter on the edges that face the light (top left), darker on those away from it. Inside the
edge band and outside the counter, every pixel is left as it was, and so is the transparency.

It works on the build's copies (out/work/images), never on the source art, at full resolution, and writes PNG
(lossless). A JPEG cannot be written back without losing quality: give a .png output name for it.

From a module's src/build.py, after the art is in IMG:
    import bevel
    bevel.bevel_images(IMG, ['fr-inf-1.png', ...])            # or a test: lambda name: name.startswith('cnt-')
Command line:
    python3 src/bevel.py [--width PX] [--strength 0..1] FILE...        (in place: only on build copies)
    python3 src/bevel.py [--width PX] [--strength 0..1] -o DIR FILE...
"""
import argparse
import os
import sys

from PIL import Image, ImageChops, ImageFilter

LIGHT = (-1, -1)          # light from the top left, as most counter art and Vassal's own pieces are lit
STRENGTH = 0.55           # 0: no bevel; 1: edges go fully white or black at their steepest
WIDTH_SHARE = 0.06        # the edge band, as a share of the counter's shorter side, when no width is given


def _mask(alpha):
    return alpha.point(lambda a: 255 if a >= 128 else 0)


def _erode(mask, px):
    for _ in range(px):
        mask = mask.filter(ImageFilter.MinFilter(3))
    return mask


def bevel(im, width=None, strength=STRENGTH):
    """Return a bevelled copy of im (any mode; the result is RGBA, the same size)."""
    src = im.convert('RGBA')
    w, h = src.size
    box = _mask(src.getchannel('A')).getbbox()
    if box is None:
        return src.copy()
    if width is None:
        width = max(2, round(min(box[2] - box[0], box[3] - box[1]) * WIDTH_SHARE))
    width = max(1, int(width))
    pad = width + 4
    big = Image.new('RGBA', (w + 2 * pad, h + 2 * pad), (0, 0, 0, 0))
    big.paste(src, (pad, pad))
    mask = _mask(big.getchannel('A'))

    # height: flat inside, falling to nothing over the edge band, all within the counter's own outline
    half = max(1, width // 2)
    height = _erode(mask, half).filter(ImageFilter.GaussianBlur(half))
    height = ImageChops.multiply(height, mask)

    # slope towards the light: height a step towards the light minus height a step away
    s = max(1, width // 3)
    lx, ly = LIGHT
    toward = ImageChops.offset(height, -lx * s, -ly * s)
    away = ImageChops.offset(height, lx * s, ly * s)
    lit = ImageChops.subtract(away, toward)       # rises towards the light: the edge faces it
    shade = ImageChops.subtract(toward, away)     # falls towards the light: the edge faces away
    # the steepest slope over 2s px of a ramp ~width wide is about 255 * 2s / width
    gain = width / (2.0 * s) * strength
    lit = ImageChops.multiply(lit.point(lambda v: min(255, int(v * gain))), mask)
    shade = ImageChops.multiply(shade.point(lambda v: min(255, int(v * gain))), mask)

    rgb = big.convert('RGB')
    rgb = Image.composite(Image.new('RGB', rgb.size, (255, 255, 255)), rgb, lit)
    rgb = Image.composite(Image.new('RGB', rgb.size, (0, 0, 0)), rgb, shade)
    out = rgb.convert('RGBA')
    out.putalpha(big.getchannel('A'))
    return out.crop((pad, pad, pad + w, pad + h))


def bevel_file(src, dst=None, width=None, strength=STRENGTH):
    """Bevel the picture src into dst (default: in place). dst is written as PNG."""
    dst = dst or src
    if os.path.splitext(dst)[1].lower() != '.png':
        raise ValueError(f'{dst}: bevelled counters are written as PNG (lossless); give a .png name')
    with Image.open(src) as im:
        info = {k: im.info[k] for k in ('dpi',) if k in im.info}
        out = bevel(im, width, strength)
    out.save(dst, 'PNG', **info)
    return dst


def bevel_images(folder, names, width=None, strength=STRENGTH):
    """Bevel, in place, the pictures in folder (the build's images) named in names, a list or a test of a name.
    Returns the names done."""
    if callable(names):
        names = sorted(n for n in os.listdir(folder) if names(n))
    done = []
    for n in names:
        bevel_file(os.path.join(folder, n), None, width, strength)
        done.append(n)
    return done


def main(argv):
    ap = argparse.ArgumentParser(description='Bevel counter pictures (build copies only).')
    ap.add_argument('--width', type=int, default=None, help='edge band in px (default: 6%% of the shorter side)')
    ap.add_argument('--strength', type=float, default=STRENGTH)
    ap.add_argument('-o', '--out', help='write to this folder instead of in place')
    ap.add_argument('files', nargs='+')
    a = ap.parse_args(argv)
    for f in a.files:
        dst = None
        if a.out:
            os.makedirs(a.out, exist_ok=True)
            dst = os.path.join(a.out, os.path.splitext(os.path.basename(f))[0] + '.png')
        print(bevel_file(f, dst, a.width, a.strength))


if __name__ == '__main__':
    main(sys.argv[1:])
