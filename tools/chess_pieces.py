"""The Gate's chess pieces: lathe profiles -> the small pieces (pawn, bishop, queen, king; two detail levels), the giant
rook (fine and lite, smooth normals), the far sprite and its glow in gate.png, and the Java data classes.
Coordinates: s along the piece from its base (0, which leads in flight and stands on the ground) to its top (1);
w and k across it; all as fractions of its length."""
import math, os, sys
import numpy as np
from PIL import Image, ImageFilter

sys.path.insert(0, os.path.dirname(__file__))
from holy_sword import Mesh, raster, shade, hexc  # noqa: E402

ROOT = os.path.join(os.path.dirname(__file__), '..')
JAVA = os.path.join(ROOT, 'src/main/java/com/trueoneabove/client')
PNG = os.path.join(ROOT, 'src/main/resources/assets/trueoneabove/textures/fx/gate.png')
IVORY, IVORY_LO, EMIT = 0xF4F4F4, 0xCDCDD1, 0.12


def arc(sc, rs, rr, a0, a1, n):
    """Points of an ellipse (centre s=sc, radii rs along, rr across) from angle a0 to a1 (0 = bottom, pi = top)."""
    return [(sc - rs * math.cos(a0 + (a1 - a0) * i / n), rr * math.sin(a0 + (a1 - a0) * i / n)) for i in range(n + 1)]


BASE = [(0, 0), (0, 0.17), (0.035, 0.17), (0.05, 0.155), (0.07, 0.155), (0.09, 0.125), (0.12, 0.095)]
PIECES = {
    'pawn': BASE + [(0.30, 0.066), (0.40, 0.058), (0.42, 0.10), (0.45, 0.10), (0.47, 0.062)]
            + arc(0.60, 0.12, 0.115, 0.55, math.pi, 7),
    'bishop': BASE + [(0.40, 0.064), (0.55, 0.056), (0.57, 0.105), (0.60, 0.105), (0.62, 0.058)]
              + arc(0.74, 0.12, 0.10, 0.35, math.pi * 0.62, 5) + [(0.85, 0.035), (0.875, 0.01)]
              + arc(0.91, 0.035, 0.035, 0.6, math.pi, 4),
    'queen': BASE + [(0.40, 0.07), (0.58, 0.058), (0.60, 0.11), (0.63, 0.11), (0.65, 0.065), (0.72, 0.085),
                     (0.80, 0.135), (0.82, 0.135), (0.83, 0.085), (0.86, 0.08)]
             + arc(0.905, 0.05, 0.05, 0.5, math.pi, 5),
    'king': BASE + [(0.40, 0.072), (0.58, 0.06), (0.60, 0.115), (0.63, 0.115), (0.65, 0.068), (0.72, 0.085),
                    (0.81, 0.125), (0.83, 0.125), (0.835, 0.09), (0.86, 0.07), (0.865, 0)],
}
ORDER = ['pawn', 'bishop', 'queen', 'king']


def lathe(m, prof, n, col_fn):
    """Sweeps prof (s non-decreasing, r >= 0) round the axis in n segments. Each quad's reference point sits on the
    axis, a little behind its face, so the game turns its normal outwards."""
    for i in range(len(prof) - 1):
        (s0, r0), (s1, r1) = prof[i], prof[i + 1]
        assert s1 >= s0, (s0, s1)
        if abs(s1 - s0) + abs(r1 - r0) < 1e-9: continue
        ns, nr = -(r1 - r0), (s1 - s0); l = math.hypot(ns, nr); ns /= l
        ref = ((s0 + s1) / 2 - ns * 0.02, 0.0, 0.0)
        for j in range(n):
            a, b = 2 * math.pi * j / n, 2 * math.pi * (j + 1) / n
            m.quad((s0, r0 * math.cos(a), r0 * math.sin(a)), (s0, r0 * math.cos(b), r0 * math.sin(b)),
                   (s1, r1 * math.cos(b), r1 * math.sin(b)), (s1, r1 * math.cos(a), r1 * math.sin(a)),
                   col_fn((s0 + s1) / 2), EMIT, ref)


def low(prof):
    """The lighter profile: every other point, ends kept."""
    return [p for i, p in enumerate(prof) if i % 2 == 0 or i == len(prof) - 1]


def piece(name, full):
    m = Mesh()
    prof = PIECES[name] if full else low(PIECES[name])
    lathe(m, prof, 16 if full else 8, lambda s: IVORY_LO if s < 0.05 else IVORY)
    if name == 'king':  # the cross
        m.box(0.86, 1.0, -0.022, 0.022, 0.022, IVORY, EMIT)
        m.box(0.915, 0.95, -0.065, 0.065, 0.022, IVORY, EMIT)
    return m


# ------------------------------------------------------------------ the giant rook
def bead(sc, r0, rs, rr, n):
    """A rounded ring on the profile: half an ellipse (radii rs along, rr out) bulging out from radius r0 at s=sc."""
    return [(sc - rs * math.cos(math.pi * i / n), r0 + rr * math.sin(math.pi * i / n)) for i in range(n + 1)]


def _body(n=9):
    """The tower: a slow concave taper from the base up to under the collar."""
    return [(0.13 + 0.47 * i / (n - 1), 0.142 + 0.032 * (1 - i / (n - 1)) ** 2) for i in range(n)]


# Staunton style: a plinth with two rounded rings, a cove, a tapering tower, a double collar, a flared corbel, the crown
ROOK = ([(0, 0), (0, 0.232)] + bead(0.03, 0.232, 0.03, 0.022, 8) + [(0.064, 0.214)] + bead(0.082, 0.204, 0.018, 0.013, 6)
        + [(0.105, 0.19), (0.118, 0.178)] + _body()
        + bead(0.624, 0.146, 0.018, 0.017, 6) + bead(0.662, 0.152, 0.016, 0.014, 6)
        + [(0.684, 0.162), (0.70, 0.178), (0.715, 0.196), (0.728, 0.208), (0.74, 0.215), (0.745, 0.215)])
CROWN_FLOOR, NOTCH, R_IN, R_OUT, MERLONS = 0.85, 0.905, 0.162, 0.215, 6
BODY_TOP, COLLAR, CROWN = 0.60, 0.645, 0.92
ROOK_IVORY, ROOK_LO, ROOK_EMIT = 0xF7F7F7, 0xCDCDD1, 0.14


def rook(n):
    q = []  # (4 corners (s,w,k), 4 normals (s,w,k), rgb, emit)

    def add(P, N, rgb=ROOK_IVORY):
        q.append((P, N, rgb, ROOK_EMIT))
    ang = [2 * math.pi * j / n for j in range(n + 1)]
    for i in range(len(ROOK) - 1):
        (s0, r0), (s1, r1) = ROOK[i], ROOK[i + 1]
        assert s1 >= s0, (s0, s1)
        if abs(s1 - s0) + abs(r1 - r0) < 1e-9: continue
        ns, nr = -(r1 - r0), (s1 - s0); l = math.hypot(ns, nr); ns, nr = ns / l, nr / l
        for j in range(n):
            a, b = ang[j], ang[j + 1]
            P = [(s0, r0 * math.cos(a), r0 * math.sin(a)), (s0, r0 * math.cos(b), r0 * math.sin(b)),
                 (s1, r1 * math.cos(b), r1 * math.sin(b)), (s1, r1 * math.cos(a), r1 * math.sin(a))]
            N = [(ns, nr * math.cos(t), nr * math.sin(t)) for t in (a, b, b, a)]
            add(P, N, ROOK_LO if s1 <= 0.035 else ROOK_IVORY)
    # the crown: a wall with six notches, a floor inside it
    per = n // MERLONS
    assert per * MERLONS == n
    h = [NOTCH if (j % per) < max(1, per * 3 // 8) else 1.0 for j in range(n)]
    s_wall = ROOK[-1][0]
    for j in range(n):
        a, b = ang[j], ang[j + 1]
        ca, sa, cb, sb = math.cos(a), math.sin(a), math.cos(b), math.sin(b)
        out = [(0, ca, sa), (0, cb, sb), (0, cb, sb), (0, ca, sa)]
        inn = [(0, -ca, -sa), (0, -cb, -sb), (0, -cb, -sb), (0, -ca, -sa)]
        up = [(1, 0, 0)] * 4
        add([(s_wall, R_OUT * ca, R_OUT * sa), (s_wall, R_OUT * cb, R_OUT * sb), (h[j], R_OUT * cb, R_OUT * sb), (h[j], R_OUT * ca, R_OUT * sa)], out)
        add([(CROWN_FLOOR, R_IN * ca, R_IN * sa), (CROWN_FLOOR, R_IN * cb, R_IN * sb), (h[j], R_IN * cb, R_IN * sb), (h[j], R_IN * ca, R_IN * sa)], inn)
        add([(h[j], R_IN * ca, R_IN * sa), (h[j], R_IN * cb, R_IN * sb), (h[j], R_OUT * cb, R_OUT * sb), (h[j], R_OUT * ca, R_OUT * sa)], up)
        add([(CROWN_FLOOR, 0, 0), (CROWN_FLOOR, 0, 0), (CROWN_FLOOR, R_IN * cb, R_IN * sb), (CROWN_FLOOR, R_IN * ca, R_IN * sa)], up, ROOK_LO)
        hn = h[(j + 1) % n]
        if hn != h[j]:  # the notch's side, facing into the notch
            lo_, hi_ = min(h[j], hn), max(h[j], hn)
            sg = 1 if h[j] < hn else -1  # the low side is j: face backwards (towards decreasing angle)
            nt = (0, sg * math.sin(b), -sg * math.cos(b))
            add([(lo_, R_IN * cb, R_IN * sb), (lo_, R_OUT * cb, R_OUT * sb), (hi_, R_OUT * cb, R_OUT * sb), (hi_, R_IN * cb, R_IN * sb)], [nt] * 4)
    return q


def rook_hw(steps=129):
    out = []
    for i in range(steps):
        s = i / (steps - 1)
        if s >= ROOK[-1][0]: out.append(R_OUT); continue
        for (s0, r0), (s1, r1) in zip(ROOK, ROOK[1:]):
            if s0 <= s <= s1 and s1 > s0:
                out.append(r0 + (r1 - r0) * (s - s0) / (s1 - s0)); break
    return out


# ------------------------------------------------------------------ Java
def f5(x):
    s = ('%.5f' % x).rstrip('0').rstrip('.')
    return '0' if s in ('', '-0', '-') else s
def f3(x):
    s = ('%.3f' % x).rstrip('0').rstrip('.')
    return '0' if s in ('', '-0', '-') else s


def chunks(vals, limit=60000):
    out, cur, size = [], [], 0
    for v in vals:
        if size + len(v) + 1 > limit:
            out.append(' '.join(cur)); cur = []; size = 0
        cur.append(v); size += len(v) + 1
    if cur: out.append(' '.join(cur))
    return out


def jstr(vals):
    """A Java expression for the values joined by spaces (split under the class-file limit for one string)."""
    cs = chunks(vals)
    if len(cs) == 1: return '"%s"' % cs[0]
    return 'String.join(" ",\n            ' + ',\n            '.join('"%s"' % c for c in cs) + ')'


def small_java():
    parts = {}
    for full in (True, False):
        q, r, rgb, em, start = [], [], [], [], []
        for name in ORDER:
            start.append(len(rgb))
            m = piece(name, full)
            for (verts, c, e), ref in zip(m.q, m.ref):
                for v in verts:
                    assert all(math.isfinite(x) for x in v)
                q += [f5(x) for v in verts for x in v]; r += [f5(x) for x in ref]; rgb.append('%06X' % c); em.append(f3(e))
        start.append(len(rgb))
        parts[full] = (q, r, rgb, em, start)
    hw = []
    for i in range(97):
        s = i / 96; best = 0.0
        for name in ORDER:
            for (s0, r0), (s1, r1) in zip(PIECES[name], PIECES[name][1:]):
                if s0 <= s <= s1 and s1 > s0: best = max(best, r0 + (r1 - r0) * (s - s0) / (s1 - s0))
        hw.append(f5(best))
    F, L = parts[True], parts[False]
    src = f'''package com.trueoneabove.client;

/**
 * The Gate's chess pieces as data (written by tools/chess_pieces.py from lathe profiles, which also paints their far
 * sprite): a pawn, a bishop, a queen and a king one after another (where each starts: *_START), as quads of four
 * corners (s, w, k) each, s along the piece from its base (0) to its top (1), w and k across it, all as fractions of its
 * length; for each quad a point inside the piece (to tell outside from inside), its colour and how much it glows. Two
 * levels of detail.
 */
final class GateModelData {{
    private GateModelData() {{}}

    static final int FULL_N = {len(F[2])}, LOW_N = {len(L[2])};
    static final int[] FULL_START = {{{', '.join(map(str, F[4]))}}}, LOW_START = {{{', '.join(map(str, L[4]))}}};
    static final String FULL_Q = {jstr(F[0])};
    static final String FULL_R = {jstr(F[1])};
    static final String FULL_RGB = "{' '.join(F[2])}";
    static final String FULL_E = "{' '.join(F[3])}";
    static final String LOW_Q = {jstr(L[0])};
    static final String LOW_R = {jstr(L[1])};
    static final String LOW_RGB = "{' '.join(L[2])}";
    static final String LOW_E = "{' '.join(L[3])}";
    /** The widest half width (any piece) at 97 steps along s. */
    static final String HW = "{' '.join(hw)}";
}}
'''
    open(os.path.join(JAVA, 'GateModelData.java'), 'w').write(src)
    assert len(F[2]) * 12 == len(F[0]) and len(L[2]) * 3 == len(L[1]) and len(hw) == 97
    print('GateModelData full', len(F[2]), F[4], 'low', len(L[2]), L[4], 'bytes', len(src))


def giant_java(cls, n, lite):
    q = rook(n)
    vals = []
    for P, N, _, _ in q:
        for v, nn in zip(P, N):
            assert all(math.isfinite(x) for x in v + nn)
            vals += [f5(v[0]), f5(v[1]), f5(v[2]), f3(nn[0]), f3(nn[1]), f3(nn[2])]
    body = ',\n            '.join('"%s"' % c for c in chunks(vals))
    extra = ''
    if not lite:
        hw = rook_hw()
        assert len(hw) == 129
        extra = f'''
    /** Where (as a fraction of its height from the base) the body ends, the collar's middle, the crown's; the crown's radius. */
    static final float BLADE_END = {BODY_TOP}f, GUARD_MID = {COLLAR}f, POMMEL_MID = {CROWN}f, GUARD_TH = {R_OUT + 0.005:.3f}f;
    /** The radius at 129 steps along s. */
    static final String HW = "{' '.join(f5(x) for x in hw)}";
'''
    src = f'''package com.trueoneabove.client;

/**
 * The giant rook ({'lighter version, for far off and for phones' if lite else 'fine version, up close'}), as data written by
 * tools/chess_pieces.py: quads as four corners, each (s, w, k) then its normal (along s, w, k) for smooth shading, s from
 * the base (0) to the top of the crown (1), all as fractions of its height; then each quad's colour and how much it glows.
 */
final class {cls} {{
    private {cls}() {{}}

    static final int N = {len(q)};
    static final String[] Q = {{
            {body}
    }};
    static final String RGB = "{' '.join('%06X' % c for _, _, c, _ in q)}";
    static final String E = "{' '.join(f3(e) for _, _, _, e in q)}";
{extra}}}
'''
    open(os.path.join(JAVA, cls + '.java'), 'w').write(src)
    assert len(vals) == len(q) * 24
    print(cls, 'quads', len(q), 'bytes', len(src))
    return q


# ------------------------------------------------------------------ the far sprite (a pawn) and its glow
def sprite():
    SS = 4; W = 256 * SS
    m = piece('pawn', True)

    def view(s, w, k):  # the base at the cell's top-right corner side, the top towards bottom-left, 70% of the diagonal
        t = 0.15 + 0.7 * s
        x = W - t * W + w * W * 0.7; y = t * W + w * W * 0.7
        return (x, y, k * W)
    img = raster(m, W, W, view)
    rgba = Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), 'RGBA').resize((256, 256), Image.LANCZOS)
    a = np.asarray(rgba).copy()
    on = a[..., 3] >= 128
    a[..., 3] = np.where(on, 255, 0)
    a[~on, :3] = 0
    # the glow: the silhouette at 11/16 (the glow quad is 16/11 the sprite's size), blurred
    sil = Image.fromarray(np.where(on, 255, 0).astype(np.uint8)).resize((176, 176), Image.LANCZOS)
    g = Image.new('L', (256, 256)); g.paste(sil, (40, 40))
    g = np.asarray(g.filter(ImageFilter.GaussianBlur(9))).astype(np.float32)
    g = np.clip(g / max(1.0, g.max()) * 255 * 0.9, 0, 255).astype(np.uint8)
    glow = np.zeros((256, 256, 4), np.uint8); glow[..., :3] = 255; glow[..., 3] = g
    tex = np.asarray(Image.open(PNG).convert('RGBA')).copy()
    tex[512:768, 0:256] = a
    tex[512:768, 256:512] = glow
    # black and white: every cell of the sheet (gates, rings, flares) goes neutral, its brightness kept
    tex[..., :3] = tex[..., :3].max(axis=2, keepdims=True)
    Image.fromarray(tex, 'RGBA').save(PNG)
    cover = on.mean()
    assert 0.03 < cover < 0.4, cover
    print('sprite coverage', round(float(cover), 3))
    return a


# ------------------------------------------------------------------ preview
def preview(out):
    W, H = 1500, 700
    panels = []
    for black in (False, True):
        for name in ORDER:
            m = piece(name, True)
            if black: m.q = [(v, 0x1E1E22, 0.0) for v, _, _ in m.q]
            c, s_ = math.cos(0.5), math.sin(0.5)
            img = raster(m, 150, 300, lambda s, w, k: (75 + (w * c + k * s_) * 260, 290 - s * 260, -(k * c - w * s_)))
            panels.append(img)
    canvas = np.zeros((H, W, 4)); canvas[..., :3] = 0.35; canvas[..., 3] = 1
    for i, p in enumerate(panels):
        x0, y0 = (i % 4) * 150, (i // 4) * 320
        al = p[..., 3:4]; canvas[y0:y0 + 300, x0:x0 + 150, :3] = p[..., :3] * al + canvas[y0:y0 + 300, x0:x0 + 150, :3] * (1 - al)
    # the rook, white then black, with its smooth normals shaded per quad (their average)
    for bi, black in enumerate((False, True)):
        q = rook(48)
        m = Mesh()
        for P, N, rgb, e in q:
            m.quad(*P, 0x1E1E22 if black else rgb, 0.0 if black else e, (sum(p[0] for p in P) / 4, 0, 0))
        c, s_ = math.cos(0.4), math.sin(0.4)
        cp, sp = math.cos(0.35), math.sin(0.35)

        def view(s, w, k):
            x = w * c + k * s_; z = -(k * c - w * s_)
            y = s * cp - z * sp; z2 = z * cp + s * sp
            return (225 + x * 420, 640 - y * 560, z2)
        img = raster(m, 450, 680, view, java_rule=False)
        x0 = 600 + bi * 450
        al = img[..., 3:4]; canvas[0:680, x0:x0 + 450, :3] = img[..., :3] * al + canvas[0:680, x0:x0 + 450, :3] * (1 - al)
    Image.fromarray((np.clip(canvas, 0, 1) * 255).astype(np.uint8), 'RGBA').save(out)
    print('preview', out)


if __name__ == '__main__':
    small_java()
    giant_java('GateGiantData', 48, False)
    giant_java('GateGiantLiteData', 24, True)
    sp = sprite()
    if len(sys.argv) > 1:
        preview(sys.argv[1])
        Image.fromarray(sp, 'RGBA').resize((512, 512), Image.NEAREST).save(sys.argv[1].replace('.png', '_sprite.png'))
