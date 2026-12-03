"""The Gate's holy sword: one profile -> a 3D mesh (two detail levels), a preview, the far sprite, and Java arrays.
Coordinates: s along the sword from the tip (0) to the end of the pommel (1); w across the blade; k through it."""
import math, numpy as np

# ------------------------------------------------------------------ the profile
# blade: (s, half width, half thickness)
BLADE = [(0.000, 0.000, 0.0000), (0.030, 0.007, 0.0040), (0.080, 0.015, 0.0062), (0.150, 0.023, 0.0078),
         (0.230, 0.030, 0.0090), (0.300, 0.035, 0.0098), (0.350, 0.039, 0.0104), (0.370, 0.039, 0.0104),
         (0.380, 0.029, 0.0104), (0.420, 0.027, 0.0104), (0.560, 0.027, 0.0104), (0.640, 0.030, 0.0110),
         (0.662, 0.032, 0.0112)]
SHOULDER = 0.376

def lerp(a, b, t): return a + (b - a) * t

def hexc(h): return ((h >> 16) & 255, (h >> 8) & 255, h & 255)

def blade_col(s, part):
    # white-hot near the tip, light gold down the blade
    t = min(1.0, s / 0.30)
    hot = np.array(hexc(0xFFF6DA)); gold = np.array(hexc(0xEFC85E))
    c = hot * (1 - t ** 0.8) + gold * t ** 0.8
    if part == 'groove': c = c * 0.82
    if part == 'edge': c = np.minimum(255, c * 0.6 + np.array(hexc(0xFFF4CF)) * 0.4)
    return int(c[0]) << 16 | int(c[1]) << 8 | int(c[2])

GUARD, GUARD_HI, COLLAR, GRIP_LO, GRIP_HI, POMMEL = 0xDCA93C, 0xEDC458, 0xC9952E, 0xA9741F, 0xDDA93F, 0xD8A23A
INLAY, GEM, FERRULE = 0xFFF7DE, 0xFFFDF2, 0xF2CF66
EMIT_BLADE, EMIT_METAL = 0.22, 0.06

class Mesh:
    def __init__(self): self.q = []; self.ref = []  # (4 x (s,w,k)), rgb, emit; and a point inside its part
    def quad(self, a, b, c, d, rgb, emit=EMIT_METAL, ref=None):
        self.q.append(([a, b, c, d], rgb, emit))
        self.ref.append(ref if ref is not None else (sum(v[0] for v in (a, b, c, d)) / 4, 0.0, 0.0))
    def loft(self, rings, rgbs, emit=EMIT_METAL, cap0=False, cap1=False, mid_w=0.0, mid_k=0.0):
        """rings: list of (s, [(w,k)...]) with the same count; rgbs: per segment colour (or per side fn)."""
        n = len(rings[0][1])
        for i in range(len(rings) - 1):
            s0, r0 = rings[i]; s1, r1 = rings[i + 1]
            for j in range(n):
                jj = (j + 1) % n
                col = rgbs(i, j, (s0 + s1) / 2) if callable(rgbs) else rgbs
                self.quad((s0, *r0[j]), (s0, *r0[jj]), (s1, *r1[jj]), (s1, *r1[j]), col, emit, ((s0 + s1) / 2, mid_w, mid_k))
        for cap, (s, r), inward in ((cap0, rings[0], rings[1][0] - rings[0][0]), (cap1, rings[-1], rings[-2][0] - rings[-1][0])):
            if not cap: continue
            ref = (s + 0.5 * inward, mid_w, mid_k)
            col = rgbs(0, 0, s) if callable(rgbs) else rgbs
            for j in range(0, n - 2, 2):  # fan as quads: 0, j+1, j+2, j+3
                a, b, c = r[0], r[j + 1], r[j + 2]; d = r[(j + 3) % n] if j + 3 < n else r[j + 2]
                self.quad((s, *a), (s, *b), (s, *c), (s, *d), col, emit, ref)
    def box(self, s0, s1, w0, w1, k, rgb, emit=EMIT_METAL, k0=None):
        lo, hi = (-k, k) if k0 is None else (k0, k)
        ring = lambda: [(w1, hi), (w1, lo), (w0, lo), (w0, hi)]
        self.loft([(s0, ring()), (s1, ring())], rgb, emit, True, True, (w0 + w1) / 2, (lo + hi) / 2)
    def gem(self, sc, hs, w, kc, gw, gt, rgb, emit):
        """A cut stone sitting on a face: pointed along s (hs each way), gw wide, standing gt proud of kc."""
        e = 1e-4
        tipr = [(w + e, kc), (w, kc + e), (w - e, kc), (w, kc - e)]
        mid = [(w + gw, kc), (w, kc + gt), (w - gw, kc), (w, kc - gt * 0.3)]
        self.loft([(sc - hs, tipr), (sc, mid), (sc + hs, tipr)], rgb, emit, False, False, w, kc + gt * 0.2)

def blade_ring(s, hw, ht, full):
    if not full:
        return [(hw, 0), (0, ht * 1.25), (-hw, 0), (0, -ht * 1.25)]
    if s < SHOULDER:  # a diamond with a raised spine
        tc = ht * 1.35; r = 0.42; tr = tc * (1 - r)
    else:             # twin rails with a fuller between them
        tc = ht * 0.55; r = 0.42; tr = ht
    ring = [(hw, 0), (r * hw, tr), (0, tc), (-r * hw, tr), (-hw, 0), (-r * hw, -tr), (0, -tc), (r * hw, -tr)]
    return ring

def octagon(rw, rk=None, n=8):
    rk = rw if rk is None else rk
    return [(rw * math.cos(2 * math.pi * (j + 0.5) / n), rk * math.sin(2 * math.pi * (j + 0.5) / n)) for j in range(n)]

def build(full):
    m = Mesh()
    # the blade (between the shoulder's two sections the cross-section changes: no extra segment needed)
    prof = BLADE if full else [BLADE[i] for i in (0, 2, 4, 6, 7, 8, 10, 12)]
    rings = [(s, blade_ring(s, max(hw, 1e-4), max(ht, 1e-4), full)) for s, hw, ht in prof]
    nside = len(rings[0][1])
    def bcol(i, j, s):
        if not full: return blade_col(s, 'edge' if j in (0, 2) else 'face')
        if j in (0, 3, 4, 7): return blade_col(s, 'edge')
        return blade_col(s, 'groove' if s > SHOULDER else 'face')
    if full:
        # split the loft at the shoulder so the two cross-sections don't share a segment
        up = [r for r in rings if r[0] <= 0.370]; lo = [r for r in rings if r[0] >= 0.380]
        m.loft(up, bcol, EMIT_BLADE)
        # the shoulder's step: from the upper section to the lower one
        s0, r0 = up[-1]; s1, r1 = lo[0]
        for j in range(8):
            jj = (j + 1) % 8
            m.quad((s0, *r0[j]), (s0, *r0[jj]), (s1, *r1[jj]), (s1, *r1[j]), blade_col(0.376, 'edge'), EMIT_BLADE)
        m.loft(lo, bcol, EMIT_BLADE)
    else:
        m.loft(rings, bcol, EMIT_BLADE)
    # the blade's light: a glowing inlay down the fuller on both faces, three studs along it
    if full:
        for sg in (1, -1):
            kk = 0.0104 * 0.55
            m.box(0.405, 0.630, -0.0035, 0.0035, sg * (kk + 0.0022), INLAY, 0.9, sg * kk * 0.6) if sg > 0 else \
                m.box(0.405, 0.630, -0.0035, 0.0035, sg * kk * 0.6, INLAY, 0.9, sg * (kk + 0.0022))
            for sc in (0.45, 0.52, 0.59):
                m.gem(sc, 0.009, 0.0, sg * kk, 0.0065, sg * 0.0055, INLAY, 0.9)
    # a collar where the blade meets the guard
    m.box(0.648, 0.662, -0.037, 0.037, 0.014, FERRULE)
    # the upper guard: a bar, two short prongs hanging from its ends, a collar under it
    m.box(0.660, 0.690, -0.062, 0.062, 0.016, GUARD)
    if full:
        # small spikes rising from the bar's ends, along the blade
        for sg in (-1, 1):
            wc = sg * 0.056
            m.loft([(0.622, [(wc + 1e-4, 1e-4), (wc - 1e-4, 1e-4), (wc - 1e-4, -1e-4), (wc + 1e-4, -1e-4)]),
                    (0.660, [(wc + 0.006, 0.010), (wc - 0.006, 0.010), (wc - 0.006, -0.010), (wc + 0.006, -0.010)])],
                   GUARD_HI, EMIT_METAL, False, False, wc)
    if full:
        for sg in (-1, 1):
            m.box(0.690, 0.722, min(sg * 0.050, sg * 0.062), max(sg * 0.050, sg * 0.062), 0.012, GUARD_HI)
    m.loft([(0.690, [(0.026, 0.020), (0.026, -0.020), (-0.026, -0.020), (-0.026, 0.020)]),
            (0.738, [(0.020, 0.018), (0.020, -0.018), (-0.020, -0.018), (-0.020, 0.018)])], COLLAR, EMIT_METAL, False, False)
    # the lower guard: two long bars with knobs at their ends, a diamond block between them
    for s0 in (0.738, 0.790):
        m.box(s0, s0 + 0.015, -0.100, 0.100, 0.012, GUARD)
        if full:
            for sg in (-1, 1):
                m.box(s0 - 0.004, s0 + 0.019, min(sg * 0.098, sg * 0.110), max(sg * 0.098, sg * 0.110), 0.015, GUARD_HI)
    dia = lambda hw, hk: [(hw, 0), (0, hk), (-hw, 0), (0, -hk)] if not full else \
        [(hw, hk * 0.5), (hw * 0.5, hk), (-hw * 0.5, hk), (-hw, hk * 0.5), (-hw, -hk * 0.5), (-hw * 0.5, -hk), (hw * 0.5, -hk), (hw, -hk * 0.5)]
    m.loft([(0.738, dia(0.030, 0.022)), (0.770, dia(0.046, 0.026)), (0.805, dia(0.030, 0.022)), (0.836, dia(0.017, 0.016))],
           GUARD_HI if full else GUARD, EMIT_METAL)
    # the guard's heart: a glowing stone on each face
    for sg in (1, -1):
        m.gem(0.771, 0.020 if full else 0.018, 0.0, sg * 0.024, 0.016, sg * 0.013, GEM, 1.0)
    # the grip: ridged
    n = 8 if full else 4
    ridges = 8 if full else 3
    s0, s1 = 0.836, 0.950
    rings = []
    steps = ridges * 2
    for i in range(steps + 1):
        s = lerp(s0, s1, i / steps)
        r = 0.0185 if i % 2 == 1 else 0.0150
        rings.append((s, octagon(r, n=n)))
    m.loft(rings, lambda i, j, s: GRIP_HI if i % 2 == 0 else GRIP_LO, EMIT_METAL)
    # metal rings at both ends of the grip
    for a, b in ((0.836, 0.845), (0.941, 0.950)):
        m.loft([(a, octagon(0.022, n=n)), (b, octagon(0.022, n=n))], FERRULE, EMIT_METAL, True, True)
    # the pommel: a neck, a faceted ball, a cap
    pr = [(0.950, 0.016), (0.958, 0.021), (0.968, 0.028), (0.984, 0.029), (0.995, 0.022), (1.000, 0.011)] if full else \
         [(0.950, 0.016), (0.968, 0.028), (0.990, 0.026), (1.000, 0.012)]
    m.loft([(s, octagon(r, n=n)) for s, r in pr], POMMEL, EMIT_METAL, False, False)
    # a spike capping the pommel, and a stone on each face
    m.loft([(1.000 if full else 1.000, octagon(0.011 if full else 0.012, n=n)), (1.012, octagon(0.0005, n=n))], FERRULE, EMIT_METAL)
    for sg in (1, -1):
        m.gem(0.976, 0.010, 0.0, sg * 0.026, 0.010, sg * 0.008, GEM, 1.0)
    return m

FULL, LOW = build(True), build(False)

# ------------------------------------------------------------------ shading (the same as the mod's)
SUN = np.array([0.375, 0.85, 0.375]); SUN /= np.linalg.norm(SUN)

def shade(rgb, emit, n, v):
    br = np.array(hexc(rgb)) / 255.0
    ndl = max(0.0, float(n @ SUN)); ndv = float(n @ v)
    lit = min(1.1, max(0.0, 0.42 + emit * 0.5 + 0.38 * ndl + 0.3 * max(0.0, ndv)))
    rim = (1 - min(1.0, abs(ndv))) ** 4 * 0.25
    h = SUN + v; h /= np.linalg.norm(h) + 1e-6
    spec = max(0.0, float(n @ h)) ** 18 * 0.45
    return np.minimum(1, br * lit + np.array([rim, rim * 0.95, rim * 0.8]) + np.array([spec, spec, spec * 0.9]))

def raster(mesh, W, H, view_fn, bg=None, scale=1.0, persp=False, java_rule=True):
    """view_fn(s,w,k) -> (x,y,z) screen (x right, y down, z depth, smaller nearer) and normal transform."""
    img = np.zeros((H, W, 4)); zb = np.full((H, W), 1e9)
    for (verts, rgb, emit), ref in zip(mesh.q, mesh.ref):
        P = np.array([view_fn(*v) for v in verts])
        a, b, c, d = P
        nrm = np.cross(c - a, d - b)
        ln = np.linalg.norm(nrm)
        if ln < 1e-12: continue
        nrm = nrm / ln
        if java_rule:
            R = np.array(view_fn(*ref))
            if nrm @ (P.mean(0) - R) < 0: nrm = -nrm
            # facing away from the viewer: it lights as the game would (from behind)
        else:
            vdir = np.array([0, 0, -1.0])
            if nrm @ vdir < 0: nrm = -nrm
        # screen y is down: flip for lighting into a y-up frame
        nl = np.array([nrm[0], -nrm[1], -nrm[2]]); vl = np.array([0, 0, 1.0])
        col = shade(rgb, emit, nl, vl)
        for tri in ((a, b, c), (a, c, d)):
            fill(img, zb, tri, col)
    return img

def fill(img, zb, tri, col):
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
    im[upd, :3] = col; im[upd, 3] = 1

def rot(yaw, pitch):
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]); Rx = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]])
    return Rx @ Ry

def glow(img, radius, strength, tint=(1.0, 0.93, 0.75)):
    from PIL import Image, ImageFilter
    a = (img[..., :3] * img[..., 3:4]).max(axis=2)
    lum = np.clip((a - 0.75) / 0.25, 0, 1) * img[..., 3]
    g = Image.fromarray((lum * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(radius))
    g = np.asarray(g) / 255.0 * strength
    return np.stack([g * tint[0], g * tint[1], g * tint[2]], -1)
