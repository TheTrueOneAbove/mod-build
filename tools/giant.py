"""The last sword (the giant): the same holy sword as holy_sword.py, built finer and rounder, with smooth normals
per corner (sharp only where faces meet at more than CREASE degrees). Coordinates as in holy_sword.py."""
import math, numpy as np
from holy_sword import (BLADE, SHOULDER, blade_col, GUARD, GUARD_HI, COLLAR, GRIP_LO, GRIP_HI, POMMEL, INLAY, GEM,
                        FERRULE, EMIT_BLADE, EMIT_METAL, SUN, shade, fill, rot, hexc)

CREASE = 38.0

class SMesh:
    def __init__(self):
        self.q = []      # (4 x (s,w,k), rgb, emit)
        self.ref = []    # a point inside its part
        self.part = []   # smoothing group
        self.pid = 0
    def quad(self, a, b, c, d, rgb, emit, ref, part=None):
        self.q.append(([a, b, c, d], rgb, emit)); self.ref.append(ref)
        self.part.append(self.pid if part is None else part)
    def loft(self, rings, col, emit, mp, cap0=False, cap1=False):
        """rings: [(a, [(u,v),...])] all the same count, closed round; mp(a,u,v) -> (s,w,k). col: rgb or fn(i,j,a)."""
        self.pid += 1
        n = len(rings[0][1])
        for i in range(len(rings) - 1):
            a0, r0 = rings[i]; a1, r1 = rings[i + 1]
            cu = sum(p[0] for p in r0 + r1) / (2 * n); cv = sum(p[1] for p in r0 + r1) / (2 * n)
            ref = mp((a0 + a1) / 2, cu, cv)
            for j in range(n):
                jj = (j + 1) % n
                c = col(i, j, (a0 + a1) / 2) if callable(col) else col
                self.quad(mp(a0, *r0[j]), mp(a0, *r0[jj]), mp(a1, *r1[jj]), mp(a1, *r1[j]), c, emit, ref)
        for cap, (a, r), (a2, _) in ((cap0, rings[0], rings[1]), (cap1, rings[-1], rings[-2])):
            if not cap: continue
            self.pid += 1
            cu = sum(p[0] for p in r) / n; cv = sum(p[1] for p in r) / n
            ref = mp(a + 0.5 * (a2 - a), cu, cv)
            c = col(0, 0, a) if callable(col) else col
            for j in range(n):  # a fan round the middle, as quads with one corner doubled
                jj = (j + 1) % n
                self.quad(mp(a, cu, cv), mp(a, *r[j]), mp(a, *r[jj]), mp(a, *r[jj]), c, emit, ref)

ALONG_S = lambda a, u, v: (a, u, v)

def circle(r, n=16, rk=None, cu=0.0, cv=0.0):
    rk = r if rk is None else rk
    return [(cu + r * math.cos(2 * math.pi * (j + 0.5) / n), cv + rk * math.sin(2 * math.pi * (j + 0.5) / n)) for j in range(n)]

def rrect(hu, hv, rad, per=3):
    """A rounded rectangle, half sizes hu x hv, corner radius rad, per+1 points per corner."""
    rad = min(rad, hu * 0.95, hv * 0.95)
    pts = []
    for cx, cy, a0 in ((hu - rad, hv - rad, 0), (-hu + rad, hv - rad, 90), (-hu + rad, -hv + rad, 180), (hu - rad, -hv + rad, 270)):
        for t in range(per + 1):
            a = math.radians(a0 + 90 * t / per)
            pts.append((cx + rad * math.cos(a), cy + rad * math.sin(a)))
    return pts

def pchip(xs, ys, x):
    """Monotone cubic through the points."""
    n = len(xs)
    if x <= xs[0]: return ys[0]
    if x >= xs[-1]: return ys[-1]
    h = [xs[i + 1] - xs[i] for i in range(n - 1)]
    d = [(ys[i + 1] - ys[i]) / h[i] for i in range(n - 1)]
    m = [0.0] * n
    m[0], m[-1] = d[0], d[-1]
    for i in range(1, n - 1):
        m[i] = 0.0 if d[i - 1] * d[i] <= 0 else 2 / (1 / d[i - 1] + 1 / d[i])
    i = max(j for j in range(n - 1) if xs[j] <= x)
    t = (x - xs[i]) / h[i]
    h00, h10, h01, h11 = 2*t**3 - 3*t**2 + 1, t**3 - 2*t**2 + t, -2*t**3 + 3*t**2, t**3 - t**2
    return h00 * ys[i] + h10 * h[i] * m[i] + h01 * ys[i + 1] + h11 * h[i] * m[i + 1]

def blade_ring(s, hw, ht):
    """16 corners: the edge (w = +hw) first, round through +k, the other edge (index 8), back through -k."""
    if s < SHOULDER:  # a diamond with a raised spine; the bevels slightly full
        tc = ht * 1.35; tr = tc * 0.58
        top = [(hw, 0), (0.71 * hw, 0.62 * tr), (0.42 * hw, tr), (0.20 * hw, tr + (tc - tr) * 0.62), (0, tc)]
    else:             # two rails with a hollow fuller between them
        tr = ht; tc = ht * 0.55
        top = [(hw, 0), (0.72 * hw, 0.70 * ht), (0.42 * hw, tr), (0.21 * hw, 0.64 * ht), (0, tc)]
    upper = top + [(-u, v) for u, v in reversed(top[:-1])]          # 9 points, +hw .. -hw over +k
    lower = [(u, -v) for u, v in reversed(upper[1:-1])]            # 7 points back under
    return upper + lower

def build():
    m = SMesh()
    xs = [p[0] for p in BLADE]
    up = [p for p in BLADE if p[0] <= 0.370]; lo = [p for p in BLADE if p[0] >= 0.380]
    def prof(pts, s):
        return (max(1e-4, pchip([p[0] for p in pts], [p[1] for p in pts], s)),
                max(1e-4, pchip([p[0] for p in pts], [p[2] for p in pts], s)))
    # finer near the tip, where it curves
    us = sorted(set([0.370 * (i / 24) ** 1.35 for i in range(25)]))
    ls = [0.380 + (0.662 - 0.380) * i / 8 for i in range(9)]
    def bcol(i, j, s):
        jj = j % 16
        if jj in (0, 7, 8, 15): return blade_col(s, 'edge')
        if jj in (3, 4, 11, 12): return blade_col(s, 'groove' if s > SHOULDER else 'face')
        return blade_col(s, 'face')
    ru = [(s, blade_ring(s, *prof(up, s))) for s in us]
    rl = [(s, blade_ring(s, *prof(lo, s))) for s in ls]
    m.loft(ru, bcol, EMIT_BLADE, ALONG_S)
    m.loft([ru[-1], rl[0]], lambda i, j, s: blade_col(0.376, 'edge'), EMIT_BLADE, ALONG_S)  # the shoulder's step
    m.loft(rl, bcol, EMIT_BLADE, ALONG_S)
    # the inlay down the fuller, both faces: a low rounded strip, and three stones along it
    kk = 0.0104 * 0.55
    for sg in (1, -1):
        mp = (lambda a, u, v, sg=sg: (a, u, sg * v))
        prof_s = [0.405, 0.409, 0.626, 0.630]
        rings = []
        for a in prof_s:
            f = 0.55 if a in (0.405, 0.630) else 1.0
            rings.append((a, rrect(0.0035 * f, 0.0011 * f, 0.0009, 2)))
        rings = [(a, [(u, kk * 0.6 + 0.0011 + v) for u, v in r]) for a, r in rings]
        m.loft(rings, INLAY, 0.9, mp, True, True)
        for sc in (0.45, 0.52, 0.59):
            gem(m, sc, 0.009, 0.0, sg * kk, 0.0065, sg * 0.0055, INLAY, 0.9)
    # a collar where the blade meets the guard
    m.loft([(a, rrect(0.037, 0.014, 0.006, 2)) for a in (0.648, 0.651, 0.659, 0.662)], FERRULE, EMIT_METAL, ALONG_S, True, True)
    # the upper guard: a rounded bar along w, its ends domed
    bar(m, 0.675, 0.015, 0.016, 0.062, 0.0065, GUARD, swell=0.0)
    # spikes rising from the bar's ends towards the tip
    for sg in (-1, 1):
        wc = sg * 0.056
        rings = [(a, circle(r, 12, r * 1.45, wc, 0.0)) for a, r in
                 ((0.618, 0.0002), (0.630, 0.0024), (0.645, 0.0048), (0.662, 0.0064))]
        m.loft(rings, GUARD_HI, EMIT_METAL, ALONG_S)
    # claws hanging from the bar's ends
    for sg in (-1, 1):
        wc = sg * 0.056
        rings = []
        for a, f in ((0.688, 1.0), (0.700, 1.0), (0.712, 0.85), (0.722, 0.55), (0.728, 0.12)):
            rings.append((a, [(wc + u, v) for u, v in rrect(0.0065 * f, 0.012 * f, 0.004 * f + 1e-4, 2)]))
        m.loft(rings, GUARD_HI, EMIT_METAL, ALONG_S)
    # the collar under the bar, tapering
    m.loft([(a, rrect(hu, hv, 0.007, 2)) for a, hu, hv in
            ((0.688, 0.027, 0.020), (0.700, 0.025, 0.0195), (0.728, 0.021, 0.0182), (0.740, 0.020, 0.018))],
           COLLAR, EMIT_METAL, ALONG_S)
    # the lower guard: two long bars, fuller in the middle, with a ball at each end
    for s0 in (0.738, 0.790):
        sc = s0 + 0.0075
        bar(m, sc, 0.0075, 0.012, 0.100, 0.005, GUARD, swell=0.25)
        for sg in (-1, 1):
            sphere(m, sc, sg * 0.104, 0.0, 0.0125, GUARD_HI, n=10, rings=6, rk=1.15)
    # the diamond block between them: faceted, like a cut stone
    dia = lambda hw, hk: [(hw, hk * 0.5), (hw * 0.5, hk), (-hw * 0.5, hk), (-hw, hk * 0.5),
                          (-hw, -hk * 0.5), (-hw * 0.5, -hk), (hw * 0.5, -hk), (hw, -hk * 0.5)]
    m.loft([(0.736, dia(0.027, 0.021)), (0.752, dia(0.040, 0.025)), (0.770, dia(0.046, 0.026)),
            (0.788, dia(0.040, 0.025)), (0.805, dia(0.030, 0.022)), (0.822, dia(0.022, 0.018)),
            (0.836, dia(0.017, 0.016))], GUARD_HI, EMIT_METAL, ALONG_S)
    for sg in (1, -1):
        gem(m, 0.771, 0.020, 0.0, sg * 0.024, 0.016, sg * 0.013, GEM, 1.0)
    # the grip: smooth ridges, a little fuller in the middle
    s0, s1, ridges, per = 0.840, 0.946, 8, 4
    rings = []
    for i in range(ridges * per + 1):
        t = i / (ridges * per)
        s = s0 + (s1 - s0) * t
        r = 0.0150 + 0.0034 * (0.5 - 0.5 * math.cos(2 * math.pi * t * ridges)) + 0.0012 * math.sin(math.pi * t)
        rings.append((s, circle(r, 10)))
    m.loft(rings, lambda i, j, s: GRIP_HI if (i // (per // 2)) % 2 == 0 else GRIP_LO, EMIT_METAL, ALONG_S)
    # rounded metal rings at both ends of the grip
    for a, b in ((0.834, 0.846), (0.940, 0.952)):
        prof_r = [0.0170, 0.0212, 0.0226, 0.0212, 0.0170]
        m.loft([(a + (b - a) * i / 4, circle(r, 12)) for i, r in enumerate(prof_r)], FERRULE, EMIT_METAL, ALONG_S)
    # the pommel: a neck into a ball, a spike on top
    pr = [(0.950, 0.0160), (0.955, 0.0182), (0.960, 0.0222), (0.966, 0.0262), (0.972, 0.0284), (0.978, 0.0290),
          (0.984, 0.0283), (0.990, 0.0258), (0.995, 0.0215), (0.9985, 0.0160), (1.000, 0.0112)]
    m.loft([(s, circle(r, 12)) for s, r in pr], POMMEL, EMIT_METAL, ALONG_S)
    m.loft([(s, circle(r, 12)) for s, r in ((1.000, 0.0112), (1.004, 0.0075), (1.008, 0.0035), (1.012, 0.0002))],
           FERRULE, EMIT_METAL, ALONG_S)
    for sg in (1, -1):
        gem(m, 0.976, 0.010, 0.0, sg * 0.027, 0.010, sg * 0.008, GEM, 1.0)
    return m

def bar(m, sc, hs, hk, hw, rad, rgb, swell=0.0):
    """A bar along w from -hw to hw, centred at s = sc, rounded across, its ends domed."""
    mp = lambda a, u, v: (sc + u, a, v)
    rings = []
    end = hk * 0.9
    steps = [(-hw, 0.0)]
    for t in (0.4, 0.8):
        steps.append((-hw + end * (1 - math.cos(t * math.pi / 2)), math.sin(t * math.pi / 2)))
    mid = [-hw + end, 0.0, hw - end] if swell > 0 else [-hw + end, hw - end]
    steps += [(a, 1.0) for a in mid]
    steps += [(-a, f) for a, f in reversed(steps[:3])]
    for a, f in steps:
        sw = 1.0 + swell * max(0.0, 1 - abs(a) / hw) ** 2
        f = max(f, 0.06)
        rings.append((a, rrect(hs * f * sw, hk * f * sw, rad * f * sw, 2)))
    m.loft(rings, rgb, EMIT_METAL, mp)

def sphere(m, sc, wc, kc, r, rgb, n=16, rings=9, rk=1.0):
    rs = []
    for i in range(rings + 1):
        th = math.pi * i / rings
        a = sc - r * math.cos(th)
        rr = max(1e-4, r * math.sin(th))
        rs.append((a, circle(rr, n, rr * rk, wc, kc)))
    m.loft(rs, rgb, EMIT_METAL, ALONG_S)

def gem(m, sc, hs, w, kc, gw, gt, rgb, emit):
    """A cut stone sitting on a face: pointed along s, gw wide, standing gt proud of kc (as in holy_sword.py), with
    more facets."""
    e = 1e-4
    def ring(f):
        return [(w + gw * f, kc), (w + gw * f * 0.6, kc + gt * f * 0.75), (w, kc + gt * f),
                (w - gw * f * 0.6, kc + gt * f * 0.75), (w - gw * f, kc), (w, kc - gt * 0.3 * f)]
    m.loft([(sc - hs, ring(e)), (sc - hs * 0.45, ring(0.8)), (sc, ring(1.0)), (sc + hs * 0.45, ring(0.8)), (sc + hs, ring(e))],
           rgb, emit, ALONG_S)

# ------------------------------------------------------------------ normals
def face_normal(v, ref):
    P = np.array(v, float)
    n = np.cross(P[2] - P[0], P[3] - P[1])
    l = np.linalg.norm(n)
    if l < 1e-14: return None, 0.0
    n /= l
    if n @ (P.mean(0) - np.array(ref)) < 0: n = -n
    return n, l * 0.5

def smooth_normals(m, crease=CREASE):
    cosc = math.cos(math.radians(crease))
    fn = [face_normal(v, r) for (v, _, _), r in zip(m.q, m.ref)]
    key = lambda part, p: (part, round(p[0], 7), round(p[1], 7), round(p[2], 7))
    at = {}
    for qi, ((v, _, _), part) in enumerate(zip(m.q, m.part)):
        if fn[qi][0] is None: continue
        for p in v: at.setdefault(key(part, p), []).append(qi)
    out = []
    for qi, ((v, _, _), part) in enumerate(zip(m.q, m.part)):
        n0 = fn[qi][0]
        corners = []
        for p in v:
            if n0 is None: corners.append(np.array([0.0, 0.0, 0.0])); continue
            acc = np.zeros(3)
            for o in set(at.get(key(part, p), [])):
                no, area = fn[o]
                if no @ n0 >= cosc: acc += no * max(area, 1e-12)
            l = np.linalg.norm(acc)
            corners.append(acc / l if l > 0 else n0)
        out.append(corners)
    return out, fn

GIANT = build()
NORMALS, FACE_N = smooth_normals(GIANT)

def raster_smooth(mesh, normals, W, H, view, vdir_fn):
    """Per-corner shading, interpolated (as the game does it)."""
    img = np.zeros((H, W, 4)); zb = np.full((H, W), 1e9)
    for (verts, rgb, emit), ns in zip(mesh.q, normals):
        P = np.array([view(*v)[0] for v in verts])
        cols = []
        for v, n in zip(verts, ns):
            nw = view(*v)[1](n)
            nl = np.array([nw[0], -nw[1], -nw[2]])
            cols.append(shade(rgb, emit, nl, np.array([0, 0, 1.0])) if np.linalg.norm(n) > 0 else np.zeros(3))
        for tri, cs in (((0, 1, 2), None), ((0, 2, 3), None)):
            fill_g(img, zb, [P[i] for i in tri], [cols[i] for i in tri])
    return img

def fill_g(img, zb, tri, cols):
    H, W = zb.shape
    (x0, y0, z0), (x1, y1, z1), (x2, y2, z2) = tri
    xmin, xmax = int(max(0, math.floor(min(x0, x1, x2)))), int(min(W - 1, math.ceil(max(x0, x1, x2))))
    ymin, ymax = int(max(0, math.floor(min(y0, y1, y2)))), int(min(H - 1, math.ceil(max(y0, y1, y2))))
    if xmin > xmax or ymin > ymax: return
    den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
    if abs(den) < 1e-12: return
    ys, xs = np.mgrid[ymin:ymax + 1, xmin:xmax + 1] + 0.5
    l0 = ((y1 - y2) * (xs - x2) + (x2 - x1) * (ys - y2)) / den
    l1 = ((y2 - y0) * (xs - x2) + (x0 - x2) * (ys - y2)) / den
    l2 = 1 - l0 - l1
    inside = (l0 >= -1e-6) & (l1 >= -1e-6) & (l2 >= -1e-6)
    z = l0 * z0 + l1 * z1 + l2 * z2
    sub = zb[ymin:ymax + 1, xmin:xmax + 1]
    upd = inside & (z < sub)
    sub[upd] = z[upd]
    im = img[ymin:ymax + 1, xmin:xmax + 1]
    c = l0[..., None] * cols[0] + l1[..., None] * cols[1] + l2[..., None] * cols[2]
    im[upd, :3] = c[upd]; im[upd, 3] = 1

if __name__ == '__main__':
    import sys
    from PIL import Image
    out = sys.argv[1]
    print('quads', len(GIANT.q))
    W, H = 1400, 700
    panels = []
    for yaw, pitch, zoom, centre in ((0.5, 0.35, 1.0, 0.5), (1.2, -0.3, 1.0, 0.5), (0.35, 0.25, 3.2, 0.79)):
        R = rot(yaw, pitch)
        def view(s, w, k, R=R, zoom=zoom, centre=centre):
            # sword along screen y (tip up)
            p = R @ np.array([w, -(s - centre), k])
            return (np.array([W / 2 / 3 + p[0] * H * zoom * 0.95, H / 2 + p[1] * H * zoom * 0.95, -p[2]]),
                    lambda n, R=R: R @ np.array([n[1], -n[0], n[2]]))
        panels.append(raster_smooth(GIANT, NORMALS, W // 3, H, view, None))
    img = np.concatenate(panels, axis=1)
    bg = np.zeros(img.shape[:2] + (3,)); bg[:] = (0.09, 0.1, 0.13)
    rgb = img[..., :3] * img[..., 3:4] + bg * (1 - img[..., 3:4])
    Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8)).save(out)
