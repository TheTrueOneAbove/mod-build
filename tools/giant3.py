"""The last sword v3, after a reference picture: a slender gold blade with a notched fang near the tip and a thin barb on
the back edge, scrolls and a row of beads down the spine; a sunburst disc (a gold face, a star of orange rays, a dark
ring and two flame wings) at the guard; a long dark beaded grip with gold rings; a crescent pommel with a lime spike.
Two detail levels. Same coordinates as giant.py: s tip (0) .. pommel (1), w across, k through; fractions of the length."""
import math, sys, numpy as np
from giant import SMesh, circle, rrect, pchip, sphere, smooth_normals, raster_smooth
from holy_sword import rot

GOLD, GOLD_HI, GOLD_LO, GOLD_BRIGHT = 0xE2B040, 0xFFE58C, 0xB98424, 0xFFDA6A
DISC = 0xFFE9A0
EDGE, SCROLL = 0xFFF1BE, 0xFFD870
ORANGE, ORANGE_HI, DARK = 0xE8892A, 0xF6A63A, 0x2B1B14
AMBER, LIME = 0xFFB347, 0xA6E03A
GRIP, GRIP_HI = 0x3A2418, 0x5C3A25

BLADE_END, GUARD_MID, POMMEL_MID, GUARD_TH = 0.665, 0.722, 0.968, 0.025
DISC_S = 0.722

# the blade's half width and thickness along s
BW = [(0.0, 0.0), (0.02, 0.007), (0.06, 0.015), (0.15, 0.022), (0.30, 0.030), (0.45, 0.034), (0.58, 0.036), (0.665, 0.034)]
BT = [(0.0, 0.0), (0.02, 0.002), (0.10, 0.0045), (0.30, 0.0060), (0.60, 0.0072), (0.665, 0.0075)]
def bw(s): return max(1e-4, pchip([p[0] for p in BW], [p[1] for p in BW], s))
def bt(s): return max(1e-4, pchip([p[0] for p in BT], [p[1] for p in BT], s))

FANG_A, FANG_B, FANG_R = 0.05, 0.135, 0.052      # the fang on the edge side: from its root to its point, how far it reaches
BARB_A, BARB_B, BARB_R = 0.205, 0.320, 0.046     # the barb on the back, pointing to the tip

def edge_ext(s):
    if FANG_A <= s <= FANG_B: return FANG_R * ((s - FANG_A) / (FANG_B - FANG_A)) ** 0.85
    return 0.0
def back_ext(s):
    if BARB_A <= s <= BARB_B: return BARB_R * ((BARB_B - s) / (BARB_B - BARB_A)) ** 0.9
    return 0.0

def blade_ring(s):
    b, t = bw(s), bt(s)
    e, k = b + edge_ext(s), b + back_ext(s)
    return [(e, 0), (0.5 * e, t * 0.95), (-0.4 * k, t), (-k, t * 0.6), (-k, -t * 0.6), (-0.4 * k, -t), (0.5 * e, -t * 0.95)]

def blade_col(i, j, s):
    if j in (0, 6): return EDGE
    if j in (3,): return GOLD_LO
    if j in (2, 4): return GOLD_BRIGHT
    return GOLD_HI if 0.34 < s < 0.64 else GOLD_BRIGHT

def torus(m, sc, wc, kc, R, r, col, emit, nseg, nsec, rk=1.0):
    rings = [(2 * math.pi * i / nseg, circle(r, nsec, r * rk)) for i in range(nseg + 1)]
    m.loft(rings, col, emit, lambda a, u, v: (sc + (R + u) * math.cos(a), wc + (R + u) * math.sin(a), kc + v))

def ray(m, sc, wc, kc, th, r0, length, width, thick, col, emit):
    ct, st = math.cos(th), math.sin(th)
    rings = []
    for a, f in ((0.0, 1.0), (0.5, 0.6), (1.0, 0.03)):
        hw, hk = width * f, thick * f
        rings.append((a, [(hw, 0), (0, hk), (-hw, 0), (0, -hk)]))
    m.loft(rings, col, emit, lambda a, u, v: (sc + (r0 + a * length) * ct - u * st, wc + (r0 + a * length) * st + u * ct, kc + v))

def arc(m, sc, wc, kc, R, a0, a1, hu, hv, col, emit, n, per=2):
    rings = []
    for i in range(n + 1):
        t = i / n
        f = max(0.04, math.sin(math.pi * t) ** 0.7)
        rings.append((math.radians(a0 + (a1 - a0) * t), rrect(hu * f, hv * f, min(hu, hv) * f * 0.8, per)))
    m.loft(rings, col, emit, lambda a, u, v: (sc + (R + u) * math.cos(a), wc + (R + u) * math.sin(a), kc + v))

def build(lite):
    m = SMesh()
    S = lambda f, l: l if lite else f
    # ---- the blade: rings along s, denser where the fang and the barb have sharp ends
    ss = set(round(BLADE_END * (i / S(26, 12)) ** 1.15, 5) for i in range(S(27, 13)))
    for lo, hi in ((FANG_A, FANG_B), (BARB_A, BARB_B)):
        for i in range(S(5, 3) + 1): ss.add(round(lo + (hi - lo) * i / S(5, 3), 5))
    ss.update([FANG_B + 0.0015, BARB_A - 0.0015])
    ss = sorted(x for x in ss if 0.0 < x <= BLADE_END)
    rings = [(s, blade_ring(s)) for s in ss]
    rings.insert(0, (0.0, [(1e-4, 0), (5e-5, 1e-4), (-5e-5, 1e-4), (-1e-4, 0), (-5e-5, -1e-4), (-5e-5, -1e-4), (5e-5, -1e-4)]))
    m.loft(rings, lambda i, j, s: blade_col(i, j, s), 0.28, lambda a, u, v: (a, u, v), False, True)
    # ---- a row of beads down the spine, a run of scrolls on both faces
    if not lite:
        for i in range(14):
            sc = 0.405 + 0.0185 * i
            sphere(m, sc, -bw(sc) - 0.001, 0.0, 0.0050, GOLD_HI, 6, 4)
        for sg in (1, -1):
            for i in range(7):
                sc = 0.375 + 0.0395 * i
                w = (0.006 if i % 2 == 0 else -0.006)
                torus(m, sc, w, sg * (bt(sc) + 0.0008), 0.0105, 0.0014, SCROLL, 0.4, 8, 4)
    else:
        for i in range(5):
            sc = 0.42 + 0.05 * i
            sphere(m, sc, -bw(sc), 0.0, 0.0055, GOLD_HI, 5, 3)
    # ---- the mount under the disc: a gold flare with orange flames up its sides
    m.loft([(a, rrect(hu, hv, 0.006, S(2, 1))) for a, hu, hv in
            ((0.622, 0.024, 0.0075), (0.646, 0.029, 0.0105), (0.668, 0.033, 0.0120), (0.690, 0.024, 0.0105))],
           GOLD, 0.25, lambda a, u, v: (a, u, v), True, True)
    # ---- the sunburst disc, centre (DISC_S, 0): face, star of rays, dark ring, flame wings
    dc = DISC_S
    n = S(20, 12)
    sphere(m, dc, 0.0, 0.0, 0.046, DISC, n, S(8, 5), 0.30)
    torus(m, dc, 0.0, -0.002, 0.060, 0.0075, DARK, 0.0, S(26, 16), S(8, 6))
    for i in range(16):
        th = math.radians(11.25 + i * 22.5)
        if i % 2 == 0: ray(m, dc, 0.0, 0.0, th, 0.040, 0.076, 0.0150, 0.0070, ORANGE_HI, 0.35)
        else:          ray(m, dc, 0.0, 0.0, th, 0.047, 0.024, 0.0085, 0.0050, GOLD_HI, 0.25)
    for a0 in (105, 285):
        arc(m, dc, 0.0, -0.006, 0.075, a0, a0 + 100, 0.013, 0.0065, ORANGE, 0.3, S(12, 7))
    for sg in (1, -1):
        sphere(m, dc, 0.0, sg * 0.0115, 0.0150, AMBER, S(10, 6), S(6, 4), 0.55)
    # ---- the grip: dark beads between gold rings
    s0, s1 = 0.790, 0.938
    ridges, per, nn = (3, 2, 8) if lite else (9, 3, 10)
    rr = []
    for i in range(ridges * per + 1):
        t = i / (ridges * per)
        r = 0.0112 + 0.0040 * (0.5 - 0.5 * math.cos(2 * math.pi * t * ridges))
        rr.append((s0 + (s1 - s0) * t, circle(r, nn)))
    m.loft(rr, lambda i, j, s: GRIP_HI if (i // per) % 2 == 0 else GRIP, 0.0, lambda a, u, v: (a, u, v))
    for a, b in ((0.784, 0.802), (0.930, 0.946)):
        pr = [0.0150, 0.0195, 0.0210, 0.0195, 0.0150]
        m.loft([(a + (b - a) * i / 4, circle(r, S(12, 8))) for i, r in enumerate(pr)], GOLD_HI, 0.22, lambda a, u, v: (a, u, v))
    # ---- the pommel: a knob, a crescent, a lime spike
    m.loft([(s, circle(r, S(12, 8))) for s, r in ((0.944, 0.0150), (0.950, 0.0205), (0.958, 0.0215), (0.964, 0.0150), (0.968, 0.0070))],
           GOLD, 0.22, lambda a, u, v: (a, u, v), False, True)
    R = 0.031
    rings = []
    nseg = S(14, 8)
    for i in range(nseg + 1):
        t = i / nseg
        ph = math.radians(-112 + 224 * t)
        r = 0.0078 * (1 - abs(2 * t - 1) ** 2.2) + 0.0012
        rings.append((ph, circle(r, S(8, 6))))
    m.loft(rings, GOLD_BRIGHT, 0.25, lambda ph, u, v: (0.986 - (R + u) * math.cos(ph), (R + u) * math.sin(ph), v), True, True)
    m.loft([(a, circle(r, 8)) for a, r in ((0.960, 0.0055), (0.976, 0.0048), (0.990, 0.0026), (1.000, 0.0002))],
           LIME, 0.7, lambda a, u, v: (a, u, v))
    m.q = [(v, c, 1.0 if c == AMBER else 0.4 if c == DISC else e) for v, c, e in m.q]
    return m


def hw_table(n=129):
    return [bw(i / (n - 1)) if i / (n - 1) <= BLADE_END else 0.0 for i in range(n)]


if __name__ == '__main__':
    from PIL import Image
    out = sys.argv[1]
    for lite in (False, True):
        g = build(lite)
        print('lite' if lite else 'fine', 'quads', len(g.q))
    lite = len(sys.argv) > 2 and sys.argv[2] == 'lite'
    G = build(lite); N, _ = smooth_normals(G)
    W, H = 1500, 760
    panels = []
    for yaw, pitch, zoom, centre in ((0.5, 0.35, 1.0, 0.5), (1.45, -0.25, 1.0, 0.5), (0.35, 0.2, 3.0, 0.76)):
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
