#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0
"""Bevelled counters for vector (SVG) counter art: core's bevel (src/bevel.py) drawn as an SVG filter.

Mark, 2026-12-21: "bevelled counters will look better in games with cardboard counters. Apply this to HIS also".
Core's bevel.py works on PNG pictures; Here I Stand's counters are SVG (paths and text with small pictures inside),
so turning them into PNGs would lose their sharpness. Here the same bevel is added to each SVG as a filter: the
counter's own outline (its transparency), lit from the top left, lighter on the edges facing the light and darker on
those away from it; the inside and the outside are left as they were. Only the build's copies are changed.

    import svgbevel
    svgbevel.bevel_images(IMG, names)          # names: a list, or a test of a file name
"""
import os
import re
import sys

STRENGTH = 0.55           # as core bevel.STRENGTH
WIDTH_SHARE = 0.06        # as core bevel.WIDTH_SHARE: the edge band, a share of the counter's shorter side
FILTER_ID = 'cardboardBevel'
SCALE = 0.25              # the edge's height, per px of width
GAIN = 1.3                # tuned by eye against core bevel.py on the same counters
SHADE = 0.6               # the shade side is steeper under a raised light: kept as dark as core's

_ROOT = re.compile(r'<svg\b[^>]*>', re.S)


def _size(tag):
    """The counter's size in its own user units: the viewBox, else width and height."""
    vb = re.search(r'\bviewBox\s*=\s*"([^"]+)"', tag)
    if vb:
        p = [float(v) for v in re.split(r'[\s,]+', vb.group(1).strip())]
        if len(p) == 4:
            return p[2], p[3]
    w = re.search(r'\bwidth\s*=\s*"([\d.]+)', tag)
    h = re.search(r'\bheight\s*=\s*"([\d.]+)', tag)
    return (float(w.group(1)) if w else 100.0), (float(h.group(1)) if h else 100.0)


def bevel_filter(width, strength=STRENGTH):
    """The filter: the blurred outline lit from the top left (azimuth 225), its rise above the flat inside drawn
    white and its fall drawn black, both kept inside the counter's own outline."""
    sd = max(0.5, width / 2.0)
    flat = 0.866                      # light on a flat surface at elevation 60: sin(60)
    k = GAIN * strength / (1 - flat)  # how fast the edge reaches full white or black
    return (
        f'<filter id="{FILTER_ID}" x="0" y="0" width="1" height="1" color-interpolation-filters="sRGB">'
        # the counter's outline: its solid part, not a soft drop shadow drawn round it (core bevel: alpha >= 128)
        f'<feComponentTransfer in="SourceAlpha" result="m"><feFuncA type="discrete" tableValues="0 1"/></feComponentTransfer>'
        # flat inside, falling to nothing over the edge band within the outline (core bevel: erode half, then blur)
        f'<feMorphology in="m" operator="erode" radius="{sd:.2f}" result="e"/>'
        f'<feGaussianBlur in="e" stdDeviation="{sd:.2f}" result="h"/>'
        f'<feDiffuseLighting in="h" surfaceScale="{width * SCALE:.2f}" diffuseConstant="1" lighting-color="#ffffff" result="l">'
        f'<feDistantLight azimuth="225" elevation="60"/></feDiffuseLighting>'
        f'<feColorMatrix in="l" type="matrix" values="0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  {k:.3f} 0 0 0 {-k * flat:.3f}" result="lit"/>'
        f'<feColorMatrix in="l" type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  {-k * SHADE:.3f} 0 0 0 {k * SHADE * flat:.3f}" result="shade"/>'
        f'<feComposite in="lit" in2="m" operator="in" result="lit2"/>'
        f'<feComposite in="shade" in2="m" operator="in" result="shade2"/>'
        f'<feMerge><feMergeNode in="SourceGraphic"/><feMergeNode in="lit2"/><feMergeNode in="shade2"/></feMerge>'
        f'</filter>')


def bevel_svg(text, width=None, strength=STRENGTH):
    """The SVG text with the bevel added round everything it draws (unchanged if it has one already)."""
    if FILTER_ID in text:
        return text
    m = _ROOT.search(text)
    end = text.rfind('</svg>')
    if not m or end < m.end():
        raise ValueError('not an SVG document')
    w, h = _size(m.group(0))
    if width is None:
        width = max(1.0, min(w, h) * WIDTH_SHARE)
    head = m.group(0) + f'<defs>{bevel_filter(width, strength)}</defs><g filter="url(#{FILTER_ID})">'
    return text[:m.start()] + head + text[m.end():end] + '</g>' + text[end:]


def bevel_file(path, width=None, strength=STRENGTH):
    with open(path, encoding='utf-8') as f:
        text = f.read()
    out = bevel_svg(text, width, strength)
    if out != text:
        with open(path, 'w', encoding='utf-8') as f:
            f.write(out)
    return path


def bevel_images(folder, names, width=None, strength=STRENGTH):
    """Bevel, in place, the SVG pictures in folder (the build's images) named in names, a list or a test of a name.
    Returns the names done."""
    if callable(names):
        names = sorted(n for n in os.listdir(folder) if names(n))
    done = []
    for n in names:
        p = os.path.join(folder, n)
        if n.lower().endswith('.svg') and os.path.exists(p):
            bevel_file(p, width, strength)
            done.append(n)
    return done


if __name__ == '__main__':
    for a in sys.argv[1:]:
        print(bevel_file(a))
