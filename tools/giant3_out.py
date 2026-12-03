"""Writes GateGiantData.java (fine) and GateGiantLiteData.java (lite) from giant3.py (the sword after the reference picture)."""
import sys
sys.path.insert(0, '.')
import giant3
from giant import smooth_normals

def f5(x): return ('%.5f' % x).rstrip('0').rstrip('.') or '0'
def f3(x):
    s = ('%.3f' % x).rstrip('0').rstrip('.')
    return '0' if s in ('', '-0') else s

def emit(cls, lite, outpath, extra):
    G = giant3.build(lite); NM, _ = smooth_normals(G)
    vals = []
    for (verts, rgb, em), ns in zip(G.q, NM):
        for v, n in zip(verts, ns):
            vals += [f5(v[0]), f5(v[1]), f5(v[2]), f3(n[0]), f3(n[1]), f3(n[2])]
    chunks, cur, size = [], [], 0
    for v in vals:
        if size + len(v) + 1 > 60000:
            chunks.append(' '.join(cur)); cur = []; size = 0
        cur.append(v); size += len(v) + 1
    if cur: chunks.append(' '.join(cur))
    rgb = ' '.join('%06X' % c for _, c, _ in G.q)
    em = ' '.join(f3(e) for _, _, e in G.q)
    assert len(rgb) < 65000 and len(em) < 65000, (len(rgb), len(em))
    body = ',\n            '.join('"%s"' % c for c in chunks)
    src = f'''package com.trueoneabove.client;

/**
 * The last sword, the giant ({'lighter version, for far off and for phones' if lite else 'fine version, up close'}), as data written by
 * tools/giant3.py: quads as four corners, each (s, w, k) then its normal (along s, w, k) for smooth shading, s from
 * the tip (0) to the pommel (1), all as fractions of its length; then each quad's colour and how much it glows.
 */
final class {cls} {{
    private {cls}() {{}}

    static final int N = {len(G.q)};
    static final String[] Q = {{
            {body}
    }};
    static final String RGB = "{rgb}";
    static final String E = "{em}";
{extra}}}
'''
    open(outpath, 'w').write(src)
    print(cls, 'quads', len(G.q), 'bytes', len(src))

hw = ' '.join(f5(x) for x in giant3.hw_table())
extra = f'''
    /** Where (as a fraction of the length from the tip) the blade ends, the guard's middle and the pommel's; half the guard's thickness. */
    static final float BLADE_END = {giant3.BLADE_END}f, GUARD_MID = {giant3.GUARD_MID}f, POMMEL_MID = {giant3.POMMEL_MID}f, GUARD_TH = {giant3.GUARD_TH}f;
    /** The blade's half width at 129 even steps along the sword. */
    static final String HW = "{hw}";
'''
emit('GateGiantData', False, sys.argv[1], extra)
emit('GateGiantLiteData', True, sys.argv[2], '')
