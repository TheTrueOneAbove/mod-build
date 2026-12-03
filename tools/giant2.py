"""The last sword v2: a broad two-tone blade (white steel, gold trim, glowing fuller with runes), a winged guard of
layered feathers with rubies, a crimson-wrapped grip and a crowned pommel. Two detail levels (fine, lite) from one
design. Same coordinates as giant.py: s tip (0) .. pommel (1), w across, k through; fractions of the length."""
import math, sys, numpy as np
from giant import SMesh, circle, rrect, pchip, gem, sphere, smooth_normals, raster_smooth
from holy_sword import shade, rot

STEEL_HOT, STEEL, STEEL_LO = (0xFF, 0xF8, 0xE4), (0xFA, 0xF4, 0xE4), (0xE8, 0xE4, 0xD8)
GOLD_TRIM, GOLD, GOLD_HI, GOLD_LO = 0xF0C050, 0xDCA93C, 0xF6D878, 0xB98424
RUBY, RUBY_HI, CRIMSON, CRIMSON_HI = 0xD81E3C, 0xFF5A6E, 0x8E1328, 0xB3213A
RUNE = 0xFFFBEA

def mix(a, b, t): return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
def pack(c): return int(c[0]) << 16 | int(c[1]) << 8 | int(c[2])
def hexc(h): return ((h >> 16) & 255, (h >> 8) & 255, h & 255)

# blade profile: (s, half width, half thickness)
BL = [(0.000, 0.0000, 0.0000), (0.020, 0.0090, 0.0030), (0.060, 0.0200, 0.0055), (0.120, 0.0320, 0.0078),
      (0.200, 0.0420, 0.0095), (0.300, 0.0505, 0.0108), (0.420, 0.0550, 0.0114), (0.520, 0.0560, 0.0116),
      (0.585, 0.0540, 0.0118), (0.628, 0.0500, 0.0120)]
BLADE_END, GUARD_MID, POMMEL_MID, GUARD_TH = 0.628, 0.70, 0.962, 0.030
RIDGE_TO = 0.27   # diamond section with a ridge up to here, rails and a fuller below

def prof(s):
    xs = [p[0] for p in BL]
    return (max(1e-4, pchip(xs, [p[1] for p in BL], s)), max(1e-4, pchip(xs, [p[2] for p in BL], s)))

def blade_ring(s, hw, ht):
    if s < RIDGE_TO:
        tc = ht * 1.35; tr = tc * 0.55
        top = [(hw, 0), (0.70 * hw, 0.60 * tr), (0.40 * hw, tr), (0.18 * hw, tr + (tc - tr) * 0.6), (0, tc)]
    else:
        tr = ht; tc = ht * 0.50
        top = [(hw, 0), (0.74 * hw, 0.72 * ht), (0.46 * hw, tr), (0.22 * hw, 0.62 * ht), (0, tc)]
    upper = top + [(-u, v) for u, v in reversed(top[:-1])]
    lower = [(u, -v) for u, v in reversed(upper[1:-1])]
    return upper + lower

def blade_col(s, j):
    hot = np.array(STEEL_HOT, float); st = np.array(STEEL, float); lo = np.array(STEEL_LO, float); gold = np.array(hexc(GOLD_TRIM), float)
    body = mix(hot, st, min(1.0, s / 0.22) ** 0.7)
    body = mix(body, lo, max(0.0, (s - 0.45) / 0.18) * 0.55)
    jj = j % 16
    if jj in (0, 7, 8, 15):       # the cutting edges: polished
        return pack(mix(body, (255, 255, 250), 0.55))
    if jj in (1, 6, 9, 14):       # the bevels: a gold trim down both sides, fading in from the tip
        return pack(mix(body, gold, min(1.0, s / 0.12) * 0.92))
    if jj in (3, 4, 11, 12) and s > RIDGE_TO:   # the fuller: warm, glowing
        return pack(mix(body, hexc(0xFFE9B0), 0.55))
    return pack(body)

def wing(m, sg, base_s, reach, lift, h0, k0, col, lite, tw=0.0):
    """A swept feather plate from the middle of the guard out to the side (sg), curving up towards the tip."""
    n = 5 if lite else 8
    rings = []
    for i in range(n + 1):
        a = i / n
        h = h0 * (1 - 0.78 * a ** 1.25) + 1e-4
        kk = k0 * (1 - 0.55 * a) + 1e-4
        rings.append((a, rrect(h, kk, min(h, kk) * 0.8, 1 if lite else 2)))
    def mp(a, u, v):
        wc = 0.040 + reach * a
        sc = base_s - lift * a ** 1.7 + tw * a
        return (sc + u, sg * wc, v)
    m.loft(rings, col, 0.2, mp, False, True)

def build(lite):
    m = SMesh()
    S = lambda f, l: l if lite else f
    # ---- the blade
    us = sorted(set([RIDGE_TO * (i / S(22, 9)) ** 1.35 for i in range(S(23, 10))]))
    ls = [RIDGE_TO + (BLADE_END - RIDGE_TO) * i / S(9, 3) for i in range(S(10, 4))]
    ring = lambda s: blade_ring(s, *prof(s))
    ru = [(s, ring(s)) for s in us]; rl = [(s, ring(s)) for s in ls]
    emit = lambda s: 0.20 + 0.25 * max(0.0, 1 - s / 0.25)
    m.loft(ru, lambda i, j, s: blade_col(s, j), 0.55, lambda a, u, v: (a, u, v))
    m.loft([ru[-1], rl[0]], lambda i, j, s: blade_col(s, j), 0.55, lambda a, u, v: (a, u, v))
    m.loft(rl, lambda i, j, s: blade_col(s, j), 0.5, lambda a, u, v: (a, u, v))
    # ---- the fuller's inlay: a low glowing strip both faces, and runes down it
    kk = 0.0120 * 0.50
    if not lite:
        for sg in (1, -1):
            mp = (lambda a, u, v, sg=sg: (a, u, sg * v))
            rings = []
            for a in (0.318, 0.322, 0.600, 0.604):
                f = 0.5 if a in (0.318, 0.604) else 1.0
                rings.append((a, [(u, kk * 0.6 + 0.0013 + v) for u, v in rrect(0.0042 * f, 0.0012 * f, 0.001, 2)]))
            m.loft(rings, RUNE, 0.95, mp, True, True)
        for sg in (1, -1):
            for sc, sz in ((0.36, 0.010), (0.405, 0.012), (0.455, 0.014), (0.51, 0.016), (0.565, 0.015)):
                gem(m, sc, sz, 0.0, sg * kk, 0.0075, sg * 0.0062, RUNE, 1.0)
        # gold studs on the rails, between the runes
        for sg in (1, -1):
            for side in (1, -1):
                for sc in (0.34, 0.385, 0.43, 0.48, 0.535, 0.585):
                    gem(m, sc, 0.0075, side * 0.036, sg * 0.0118, 0.0042, sg * 0.0034, GOLD_HI, 0.6)
    # ---- the collar where the blade meets the guard (gold, rounded, with a step)
    m.loft([(a, rrect(hu, hv, 0.007, 1 if lite else 2)) for a, hu, hv in
            ((0.622, 0.056, 0.0185), (0.630, 0.060, 0.0215), (0.646, 0.060, 0.0225), (0.660, 0.054, 0.0215), (0.668, 0.046, 0.020))],
           GOLD, 0.2, lambda a, u, v: (a, u, v), True, True)
    # ---- the guard: the central block (a cut stone's shape), ruby set into both faces
    dia = lambda hw, hk: [(hw, hk * 0.5), (hw * 0.5, hk), (-hw * 0.5, hk), (-hw, hk * 0.5),
                          (-hw, -hk * 0.5), (-hw * 0.5, -hk), (hw * 0.5, -hk), (hw, -hk * 0.5)]
    blk = [(0.666, dia(0.040, 0.026)), (0.684, dia(0.064, 0.032)), (0.702, dia(0.070, 0.034)),
           (0.720, dia(0.060, 0.032)), (0.738, dia(0.042, 0.028)), (0.754, dia(0.028, 0.024))]
    m.loft(blk, GOLD_HI, 0.24, lambda a, u, v: (a, u, v), True, True)
    for sg in (1, -1):
        gem(m, 0.700, 0.034, 0.0, sg * 0.034, 0.026, sg * 0.020, RUBY, 1.0)
        if not lite: gem(m, 0.700, 0.016, 0.0, sg * 0.041, 0.012, sg * 0.010, RUBY_HI, 1.0)
    # ---- the wings: three tiers of swept feathers each side, longest on top, curving up towards the tip
    tiers = ((0.672, 0.150, 0.092, 0.024, 0.0105, GOLD_HI, 0.0), (0.690, 0.125, 0.072, 0.020, 0.0095, GOLD, 0.004),
             (0.708, 0.098, 0.052, 0.016, 0.0085, GOLD_LO, 0.008))
    for sg in (-1, 1):
        for base, reach, lift, h0, k0, col, tw in tiers[: (2 if lite else 3)]:
            wing(m, sg, base, reach, lift, h0, k0, col, lite, tw)
        # a spike up each wing tip and a horn hanging down from under it
        if not lite:
            wc = 0.040 + 0.150
            rings = [(a, circle(r, 8, r * 1.3, sg * (wc + 0.006 * i), 0.0)) for i, (a, r) in
                     enumerate(((0.655, 0.0002), (0.620, 0.0045), (0.590, 0.0075), (0.572, 0.0085)))]
            m.loft(rings[::-1], GOLD_HI, 0.24, lambda a, u, v: (a, u, v))
    # lower horns: small downward claws from the block
    for sg in (-1, 1):
        n = 4 if lite else 6
        rings = []
        for i in range(n + 1):
            a = i / n
            h = 0.014 * (1 - 0.9 * a) + 1e-4; kk2 = 0.0085 * (1 - 0.7 * a) + 1e-4
            rings.append((a, rrect(h, kk2, min(h, kk2) * 0.8, 1 if lite else 2)))
        m.loft(rings, GOLD, 0.2, lambda a, u, v, sg=sg: (0.738 + 0.060 * a ** 1.4 + u, sg * (0.040 + 0.085 * a), v), False, True)
    # ---- the grip: crimson wrap in ridges between gold bands
    s0, s1 = 0.752, 0.915
    ridges, per, nn = (3, 2, 8) if lite else (8, 3, 10)
    rings = []
    for i in range(ridges * per + 1):
        t = i / (ridges * per)
        r = 0.0150 + 0.0030 * (0.5 - 0.5 * math.cos(2 * math.pi * t * ridges)) + 0.0014 * math.sin(math.pi * t)
        rings.append((s0 + (s1 - s0) * t, circle(r, nn)))
    m.loft(rings, lambda i, j, s: CRIMSON_HI if (i // per) % 2 == 0 else CRIMSON, 0.05, lambda a, u, v: (a, u, v))
    for a, b in ((0.746, 0.762), (0.832, 0.842), (0.905, 0.921)):
        pr = [0.0170, 0.0225, 0.0245, 0.0225, 0.0170]
        m.loft([(a + (b - a) * i / 4, circle(r, 8 if lite else 12)) for i, r in enumerate(pr)], GOLD_HI, 0.22, lambda a, u, v: (a, u, v))
    # ---- the pommel: a neck into a big gold ball set with rubies, a crown of spikes behind it
    pr = [(0.918, 0.0170), (0.926, 0.0230), (0.934, 0.0320), (0.944, 0.0385), (0.954, 0.0420), (0.962, 0.0430), (0.970, 0.0420),
          (0.980, 0.0385), (0.988, 0.0320), (0.994, 0.0230), (0.998, 0.0120)]
    if lite: pr = pr[::2] + [pr[-1]]
    m.loft([(s, circle(r, 8 if lite else 14)) for s, r in pr], GOLD, 0.2, lambda a, u, v: (a, u, v), False, True)
    for sg in (1, -1):
        gem(m, 0.954, 0.020, 0.0, sg * 0.042, 0.016, sg * 0.012, RUBY, 1.0)
        gem(m, 0.954, 0.020, sg * 0.042, 0.0, 0.016, sg * 0.012, RUBY, 1.0)
    cnt = 5 if lite else 8
    for j in range(cnt):
        ang = 2 * math.pi * (j + 0.5) / cnt
        cw, ck = math.cos(ang), math.sin(ang)
        rings = []
        for a, r, off in ((0.975, 0.0060, 0.040), (0.990, 0.0040, 0.052), (1.004, 0.0022, 0.062), (1.018, 0.0001, 0.072)):
            rings.append((a, circle(r, 6, r, cw * off, ck * off)))
        m.loft(rings, GOLD_HI, 0.24, lambda a, u, v: (a, u, v), False, False)
    m.loft([(s, circle(r, 8 if lite else 12)) for s, r in ((0.998, 0.0120), (1.002, 0.0090), (1.010, 0.0045), (1.018, 0.0002))],
           RUBY_HI, 0.9, lambda a, u, v: (a, u, v))
    return m

def hw_table(n=129):
    return [prof(min(BLADE_END, i / (n - 1)))[0] if i / (n - 1) <= BLADE_END else 0.0 for i in range(n)]

if __name__ == '__main__':
    from PIL import Image
    out = sys.argv[1]
    for lite in (False, True):
        g = build(lite); nm, _ = smooth_normals(g)
        print('lite' if lite else 'fine', 'quads', len(g.q))
    lite = len(sys.argv) > 2 and sys.argv[2] == 'lite'
    G = build(lite); N, _ = smooth_normals(G)
    W, H = 1500, 760
    panels = []
    for yaw, pitch, zoom, centre in ((0.5, 0.35, 1.0, 0.5), (1.45, -0.25, 1.0, 0.5), (0.3, 0.3, 3.0, 0.78)):
        R = rot(yaw, pitch)
        def view(s, w, k, R=R, zoom=zoom, centre=centre):
            p = R @ np.array([w, -(s - centre), k])
            return (np.array([W / 6 + p[0] * H * zoom * 0.95, H / 2 + p[1] * H * zoom * 0.95, -p[2]]),
                    lambda n, R=R: R @ np.array([n[1], -n[0], n[2]]))
        panels.append(raster_smooth(G, N, W // 3, H, view, None))
    img = np.concatenate(panels, axis=1)
    bg = np.zeros(img.shape[:2] + (3,)); bg[:] = (0.09, 0.1, 0.13)
    rgb = img[..., :3] * img[..., 3:4] + bg * (1 - img[..., 3:4])
    Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8)).save(out)
