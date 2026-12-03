# Bakes src/main/resources/assets/trueoneabove/textures/fx/blackhole.png and client/BlackHoleSprites.java:
#   python3 tools/blackhole_bake.py <out.png> <BlackHoleSprites.java>   (needs numpy, Pillow; ~90 s)
"""A black hole with a thin accretion disc, ray-traced through Schwarzschild space-time (M = 1) and baked into a
sprite sheet: INCL inclinations x PHASES rotation frames. The photon paths come from u'' = -u + 3u^2 (u = 1/r) integrated
once per impact parameter; each pixel then reads where its ray crosses the disc plane (up to three times: the direct
image, the lensed image of the far side bent over the top and under the bottom, and the photon ring), with Doppler
beaming and gravitational redshift (g), turbulence and spiral arms in the disc, and a soft bloom. Writes the sheet and
BlackHoleSprites.java (the layout constants)."""
import sys, math, numpy as np
from PIL import Image

BC = 3 * math.sqrt(3)          # the shadow's radius (critical impact parameter)
HALF = 24.0                    # the frame spans +-HALF in M
R_IN, R_OUT = 6.0, 19.0
INCL = [4, 20, 38, 56, 74, 87]
PHASES = 12
FRAME = 160
SS = 3                          # supersampling
COLS = 9

# ---------------------------------------------------------------- the photon paths
NB = 1400
bgrid = np.concatenate([np.linspace(0.02, 8.0, 900)[:-1], np.linspace(8.0, 40.0, 500)])
PHI_MAX = 3.0 * math.pi + 0.3
DPHI = 0.004
STRIDE = 5

def trace():
    b = bgrid
    u = np.zeros_like(b); w = 1.0 / b       # u(0) = 0, du/dphi = 1/b
    dead = np.zeros(b.shape, bool)
    esc = np.zeros(b.shape, bool)
    steps = int(PHI_MAX / DPHI)
    Us, Ws = [u.copy()], [w.copy()]
    def f(u, w): return w, -u + 3 * u * u
    for k in range(steps):
        k1u, k1w = f(u, w)
        k2u, k2w = f(u + 0.5 * DPHI * k1u, w + 0.5 * DPHI * k1w)
        k3u, k3w = f(u + 0.5 * DPHI * k2u, w + 0.5 * DPHI * k2w)
        k4u, k4w = f(u + DPHI * k3u, w + DPHI * k3w)
        u = u + DPHI / 6 * (k1u + 2 * k2u + 2 * k3u + k4u)
        w = w + DPHI / 6 * (k1w + 2 * k2w + 2 * k3w + k4w)
        dead |= u > 0.5
        esc |= (u < 1e-6) & (k > 3)                       # got away: u back to 0 (it must not come back as a mirror ray)
        u = np.where(dead, 1.0, np.where(esc, 0.0, u)); w = np.where(dead | esc, 0.0, w)   # captured / escaped: frozen
        if (k + 1) % STRIDE == 0:
            Us.append(u.copy()); Ws.append(w.copy())
    return np.array(Us).T, np.array(Ws).T   # [b, phi]

U, W = trace()
PHI_STEP = DPHI * STRIDE
NPHI = U.shape[1]

def lookup(tab, b, phi):
    """Bilinear in (b, phi). b, phi arrays."""
    ib = np.clip(np.searchsorted(bgrid, b) - 1, 0, len(bgrid) - 2)
    tb = np.clip((b - bgrid[ib]) / (bgrid[ib + 1] - bgrid[ib]), 0, 1)
    fp = np.clip(phi / PHI_STEP, 0, NPHI - 1.001)
    ip = fp.astype(int); tp = fp - ip
    a = tab[ib, ip] * (1 - tp) + tab[ib, ip + 1] * tp
    c = tab[ib + 1, ip] * (1 - tp) + tab[ib + 1, ip + 1] * tp
    return a * (1 - tb) + c * tb

# ---------------------------------------------------------------- noise
_rng = np.random.default_rng(7)
LAT = _rng.random((64, 64, 64)).astype(np.float32)

def vnoise(x, y, z):
    xi, yi, zi = np.floor(x).astype(int), np.floor(y).astype(int), np.floor(z).astype(int)
    fx, fy, fz = x - xi, y - yi, z - zi
    sx, sy, sz = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy), fz * fz * (3 - 2 * fz)
    def g(a, b, c): return LAT[(xi + a) & 63, (yi + b) & 63, (zi + c) & 63]
    c00 = g(0, 0, 0) * (1 - sx) + g(1, 0, 0) * sx; c10 = g(0, 1, 0) * (1 - sx) + g(1, 1, 0) * sx
    c01 = g(0, 0, 1) * (1 - sx) + g(1, 0, 1) * sx; c11 = g(0, 1, 1) * (1 - sx) + g(1, 1, 1) * sx
    return (c00 * (1 - sy) + c10 * sy) * (1 - sz) + (c01 * (1 - sy) + c11 * sy) * sz

def fbm(x, y, z):
    s, a, o = 0.0, 0.55, 0.0
    for _ in range(4):
        s = s + a * vnoise(x, y, z); o += a; a *= 0.5; x, y, z = x * 2.03 + 11.1, y * 2.03 + 3.7, z * 2.03 + 5.9
    return s / o

def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)

# ---------------------------------------------------------------- the disc
RAMP = [(0.30, (0.20, 0.02, 0.00)), (0.55, (0.75, 0.16, 0.03)), (0.80, (1.0, 0.48, 0.12)), (1.05, (1.0, 0.76, 0.38)),
        (1.40, (1.0, 0.93, 0.76)), (2.0, (0.96, 0.97, 1.0)), (3.2, (0.78, 0.88, 1.0))]

def ramp(t):
    t = np.clip(t, RAMP[0][0], RAMP[-1][0])
    out = np.zeros(t.shape + (3,))
    for (t0, c0), (t1, c1) in zip(RAMP[:-1], RAMP[1:]):
        m = (t >= t0) & (t <= t1)
        k = ((t - t0) / (t1 - t0))[..., None]
        out = np.where(m[..., None], np.array(c0) * (1 - k) + np.array(c1) * k, out)
    return out

def spin_turns(r):
    """Whole turns per loop at radius r (integers, so the loop closes), blended over short radial ramps."""
    return 2 * (1 - smoothstep(7.8, 9.0, r)) + 1 * smoothstep(7.8, 9.0, r) * (1 - smoothstep(14.5, 15.7, r))

def disc(r, theta, g, t01):
    """Emission colour (rgb), opacity at disc radius r, azimuth theta (rad), Doppler factor g, loop time t01 in [0, 1)."""
    tn = ((r / 8.0) ** -0.75) * g
    bright = np.clip(tn, 0.05, None) ** 3.3
    th = theta - 2 * math.pi * spin_turns(r) * t01
    lr = np.log(np.maximum(r, 1.0))
    # streaky rings (high radial, low azimuthal frequency), blotches and two loose spiral arms
    n1 = fbm(2.0 * np.cos(th) + 20, 2.0 * np.sin(th) + 20, lr * 15.0)
    n2 = fbm(5.5 * np.cos(th + 1.3) + 40, 5.5 * np.sin(th + 1.3) + 40, lr * 5.0 + 9)
    arms = 0.5 + 0.5 * np.sin(2 * th + 3.2 * lr)
    turb = 0.30 + 1.15 * n1 * (0.50 + 0.8 * n2) + 0.35 * arms
    col = ramp(tn) * (bright * turb)[..., None]
    a = 0.92 * smoothstep(R_IN - 0.4, R_IN + 0.5, r) * (1 - smoothstep(12.5, R_OUT, r))
    return col, a

def render(incl_deg, t01, n=FRAME * SS):
    i = math.radians(incl_deg)
    ys, xs = np.mgrid[0:n, 0:n]
    X = (xs + 0.5 - n / 2) / (n / 2) * HALF
    Y = -(ys + 0.5 - n / 2) / (n / 2) * HALF
    b = np.hypot(X, Y); al = np.arctan2(Y, X)
    sa, ca = np.sin(al), np.cos(al)
    phi0 = np.arctan2(math.cos(i), -math.sin(i) * sa)           # in (0, pi]
    out = np.zeros((n, n, 3)); T = np.ones((n, n))
    nvec = np.array([0.0, math.sin(i), math.cos(i)])
    for k in range(3):
        phi = phi0 + k * math.pi
        u = lookup(U, b, phi); wv = lookup(W, b, phi)
        r = 1.0 / np.maximum(u, 1e-9)
        valid = (r > R_IN - 0.6) & (r < R_OUT + 0.5) & (phi < PHI_MAX - 0.1)
        # the point, in (x, y, c) coordinates: r (cos phi c + sin phi e), e = (ca, sa, 0)
        P = np.stack([r * np.sin(phi) * ca, r * np.sin(phi) * sa, r * np.cos(phi)], -1)
        Ph = P / r[..., None]
        # the photon's direction there (towards the camera), in the static frame
        f = np.clip(1 - 2 / r, 1e-3, None)
        dr = -wv / np.maximum(u, 1e-9) ** 2 / np.sqrt(f)
        ephi = np.stack([-np.sin(phi) * 0 + np.cos(phi) * ca, np.cos(phi) * sa, -np.sin(phi)], -1)
        d = dr[..., None] * Ph + r[..., None] * ephi
        d = -d / np.maximum(np.linalg.norm(d, axis=-1, keepdims=True), 1e-9)
        vhat = np.cross(nvec, Ph)
        beta = np.clip(np.sqrt(1.0 / np.maximum(r - 2, 0.5)), 0, 0.7)
        gam = 1 / np.sqrt(1 - beta ** 2)
        g = np.sqrt(f) / (gam * (1 - beta * np.sum(vhat * d, -1)))
        # azimuth in the disc plane: (x, n x x) coordinates
        dx = P[..., 0]; dy = P[..., 1] * math.cos(i) - P[..., 2] * math.sin(i)
        theta = np.arctan2(dy, dx)
        col, a = disc(np.where(valid, r, 10.0), theta, g, t01)
        a = np.where(valid, a, 0.0)
        out += (T * a)[..., None] * col / np.maximum(a, 1e-6)[..., None] * (a > 1e-6)[..., None]
        T = T * (1 - a)
    return out, b

def blur(img, sigma):
    """Gaussian blur by FFT (wraps at the edges, where the image is dark anyway)."""
    n = img.shape[0]
    k = np.fft.fftfreq(n)
    g = np.exp(-2 * (math.pi * sigma) ** 2 * (k[:, None] ** 2 + k[None, :] ** 2))
    return np.stack([np.real(np.fft.ifft2(np.fft.fft2(img[..., c]) * g)) for c in range(3)], -1)

def finish(img, b):
    n = img.shape[0]
    sig = SS
    bloom = blur(img, 2.2 * sig) * 0.30 + blur(img, 8 * sig) * 0.35
    x = img * 1.0 + bloom
    x = 1 - np.exp(-1.9 * x)                         # soft shoulder
    # (no mask over the shadow: the near side of the disc passes in front of it; the game draws a black disc behind)
    # fade to nothing at the frame's edge
    x = x * (1 - smoothstep(HALF * 0.80, HALF * 0.995, b))[..., None]
    return x

def frame(incl_deg, t01):
    img, b = render(incl_deg, t01)
    x = finish(img, b)
    im = Image.fromarray((np.clip(x, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGB').resize((FRAME, FRAME), Image.LANCZOS)
    return im

if __name__ == '__main__':
    out_png, out_java = sys.argv[1], sys.argv[2]
    rows = (len(INCL) * PHASES + COLS - 1) // COLS
    sheet = Image.new('RGB', (COLS * FRAME, rows * FRAME))
    n = 0
    for ii, inc in enumerate(INCL):
        for p in range(PHASES):
            im = frame(inc, p / PHASES)
            sheet.paste(im, ((n % COLS) * FRAME, (n // COLS) * FRAME)); n += 1
        print('inclination', inc, 'done', flush=True)
    sheet.save(out_png, optimize=True)
    src = f'''package com.trueoneabove.client;

/** Layout of textures/fx/blackhole.png (written by the script that ray-traced it: do not edit by hand). */
final class BlackHoleSprites {{
    private BlackHoleSprites() {{}}

    /** Frames per row, the number of rows, and a frame's size in pixels. */
    static final int COLS = {COLS}, ROWS = {rows}, FRAME = {FRAME};
    /** Inclination (degrees from the disc's axis) of each set of frames; each set has PHASES rotation frames. */
    static final float[] INCL = {{{', '.join(str(float(a)) + 'f' for a in INCL)}}};
    static final int PHASES = {PHASES};
    /** A frame spans +-HALF_R shadow radii. */
    static final float HALF_R = {HALF / BC:.5f}f;
}}
'''
    open(out_java, 'w').write(src)
    print('sheet', sheet.size)
