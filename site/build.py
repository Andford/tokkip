#!/usr/bin/env python3
"""Builds tokkip.loperstack.com: src/*.html → public/*.html.

In the templates, {{shapes}} becomes the clip paths of Tokkip's Material
shapes (cookie, clover, sun, flower) and {{i:name}} a Material Symbols icon
(rounded, weight 500, from node_modules/@material-symbols/svg-500, as in the
apps). The rest of public/ is copied as it is. Fonts and the older images live
only on the hosting (public/ uploads over them, never deletes them).

    python3 site/build.py   (needs: npm i @material-symbols/svg-500 somewhere above)
"""
import math, pathlib, re, sys

HERE = pathlib.Path(__file__).parent
ICONS = None
for base in [HERE, *HERE.parents, pathlib.Path('/home/claude/tokkiphealth')]:
    p = base / 'node_modules/@material-symbols/svg-500/rounded'
    if p.is_dir():
        ICONS = p
        break
if not ICONS:
    sys.exit('Falta @material-symbols/svg-500 (npm i @material-symbols/svg-500)')


def shape(lobes, depth, steps=120, rot=0.0, power=1.0):
    """A closed wavy circle in a 0..1 box, like Material 3 Expressive's shapes."""
    pts = []
    for i in range(steps):
        t = 2 * math.pi * i / steps
        w = (math.cos(lobes * (t + rot)) + 1) / 2
        r = 0.5 * (1 - depth + depth * w ** power)
        pts.append((0.5 + r * math.cos(t), 0.5 + r * math.sin(t)))
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
    sx = 1 / (max(xs) - min(xs)); sy = 1 / (max(ys) - min(ys))
    pts = [((x - min(xs)) * sx, (y - min(ys)) * sy) for x, y in pts]
    return 'M' + 'L'.join(f'{x:.4f} {y:.4f}' for x, y in pts) + 'Z'


SHAPES = {
    'galleta': shape(9, 0.10),
    'trebol': shape(4, 0.22, power=0.6, rot=math.pi / 4),
    'sol': shape(12, 0.08, power=2),
    'flor': shape(8, 0.12, power=0.8),
}
DEFS = ('<svg width="0" height="0" style="position:absolute" aria-hidden="true"><defs>' +
        ''.join(f'<clipPath id="forma-{k}" clipPathUnits="objectBoundingBox"><path d="{v}"/></clipPath>' for k, v in SHAPES.items()) +
        '</defs></svg>')


def icon(m):
    name = m.group(1)
    f = ICONS / f'{name}.svg'
    if not f.exists():
        sys.exit(f'No existe el ícono {name}')
    d = re.search(r' d="([^"]+)"', f.read_text()).group(1)
    return f'<svg viewBox="0 -960 960 960" aria-hidden="true"><path d="{d}"/></svg>'


for src in sorted((HERE / 'src').glob('*.html')):
    html = src.read_text(encoding='utf-8').replace('{{shapes}}', DEFS)
    html = re.sub(r'\{\{i:([a-z0-9_-]+)\}\}', icon, html)
    (HERE / 'public' / src.name).write_text(html, encoding='utf-8')
    print('→', src.name, len(html.encode()), 'bytes')
