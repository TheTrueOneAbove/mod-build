"""The Gate's portals: the 16 animated frames (128 px each, 4 x 4) in the top-left 512 px of textures/fx/gate.png.

Each frame is a golden gate seen face on: a double rim with engraved ticks and a crown of small spikes, a band of
runes turning inside it, liquid gold rippling outward from a white-hot core, and glints running round the rim.
The sheet is drawn additively in game (colour times alpha, added), so dark parts simply don't show.

Every moving part loops exactly over the 16 frames: the ripples move out by one wavelength, the rune band (eight
copies of four glyphs) turns by one eighth, the four glints by a quarter turn.

    python3 tools/gate_frames.py src/main/resources/assets/trueoneabove/textures/fx/gate.png [preview.png]
"""
import math, sys
import numpy as np
from PIL import Image

FRAME, SS = 128, 4          # frame size on the sheet, supersampling
N = FRAME * SS

# glyphs: strokes in a cell, u across (along the ring) 0..1, v up (outward) 0..1
GLYPHS = [
    [((0.2, 0.1), (0.2, 0.9)), ((0.2, 0.9), (0.8, 0.6)), ((0.2, 0.5), (0.7, 0.3))],
    [((0.5, 0.1), (0.5, 0.9)), ((0.15, 0.7), (0.85, 0.7)), ((0.25, 0.25), (0.75, 0.25))],
    [((0.2, 0.15), (0.8, 0.85)), ((0.8, 0.15), (0.2, 0.85)), ((0.5, 0.05), (0.5, 0.3))],
    [((0.25, 0.1), (0.25, 0.9)), ((0.75, 0.1), (0.75, 0.9)), ((0.25, 0.5), (0.75, 0.5)), ((0.5, 0.9), (0.5, 0.7))],
]
GLYPH_COPIES = 8
CELLS = GLYPH_COPIES * len(GLYPHS)


def seg_dist(px, py, a, b):
    ax, ay = a; bx, by = b
    dx, dy = bx - ax, by - ay
    t = np.clip(((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy + 1e-9), 0.0, 1.0)
    return np.hypot(px - (ax + t * dx), py - (ay + t * dy))


def band(r, c, w):
    return np.exp(-((r - c) / w) ** 2)


def frame(f):
    ph = f / 16.0
    ys, xs = np.mgrid[0:N, 0:N]
    x = (xs + 0.5) / (N / 2) - 1.0
    y = (ys + 0.5) / (N / 2) - 1.0
    r = np.hypot(x, y)
    th = np.arctan2(y, x)
    I = np.zeros_like(r)

    # a soft glow round the whole gate
    I += 0.22 * band(r, 0.90, 0.09)
    # the rim: two bright lines, a lit band between them with engraved ticks
    I += 1.00 * band(r, 0.925, 0.012)
    I += 0.80 * band(r, 0.862, 0.009)
    rim = (r > 0.866) & (r < 0.921)
    tick = np.abs(((th / (2 * math.pi) * 48.0) % 1.0) - 0.5)
    I += np.where(rim, 0.30 + 0.55 * (tick < 0.09), 0.0)
    # the crown: 16 long spikes and 16 short ones, out from the rim
    a16 = (th / (2 * math.pi) * 16.0) % 1.0
    for centre, length, bright in ((0.0, 0.07, 0.85), (0.5, 0.035, 0.6)):
        d = np.abs(a16 - centre)
        d = np.minimum(d, 1.0 - d)
        h = (r - 0.93) / length
        width = 0.10 * (1.0 - np.clip(h, 0, 1))
        I += np.where((h >= 0) & (h <= 1) & (d < width), bright * (1.0 - 0.5 * h), 0.0)

    # the rune band: two thin lines and the glyphs between them, turning one eighth of a turn a loop
    I += 0.55 * band(r, 0.825, 0.007)
    I += 0.55 * band(r, 0.695, 0.007)
    rot = th / (2 * math.pi) - ph / GLYPH_COPIES
    cell = rot * CELLS
    ci = np.floor(cell).astype(int) % CELLS
    u = cell - np.floor(cell)
    v = (r - 0.712) / (0.808 - 0.712)
    inband = (v >= -0.1) & (v <= 1.1)
    stroke = np.full_like(r, 9.0)
    for gi, strokes in enumerate(GLYPHS):
        m = inband & ((ci % len(GLYPHS)) == gi)
        if not m.any():
            continue
        d = np.full_like(r, 9.0)
        # cells are about as wide as they are tall at this radius: scale u to match
        uu = u * (2 * math.pi * 0.76 / CELLS) / (0.808 - 0.712)
        for a, b in strokes:
            a2 = (a[0] * (2 * math.pi * 0.76 / CELLS) / (0.808 - 0.712) * 0.8 + 0.1, a[1])
            b2 = (b[0] * (2 * math.pi * 0.76 / CELLS) / (0.808 - 0.712) * 0.8 + 0.1, b[1])
            d = np.minimum(d, seg_dist(uu, v, a2, b2))
        stroke = np.where(m, d, stroke)
    I += 0.85 * np.exp(-(stroke / 0.09) ** 2) * inband
    I += np.where((r > 0.70) & (r < 0.82), 0.10, 0.0)

    # liquid gold: ripples running outward from the core, the surface wobbling a little
    rd = r + 0.014 * np.sin(6.0 * th + 2 * math.pi * ph) + 0.008 * np.sin(11.0 * th - 2 * math.pi * ph)
    wave = (0.5 + 0.5 * np.cos(2 * math.pi * (4.0 * rd - ph))) ** 3
    env = np.clip((0.68 - r) / 0.12, 0, 1) * np.clip(r / 0.12, 0, 1)
    I += np.where(r < 0.68, 0.16 + 0.55 * wave * env, 0.0)
    # the white-hot core
    I += 1.1 * np.exp(-(r / 0.15) ** 2) + 0.35 * np.exp(-(r / 0.36) ** 2)

    # four glints running round the rim (a quarter turn a loop)
    for k in range(4):
        ang = 2 * math.pi * (k / 4.0 + ph / 4.0)
        gx, gy = 0.893 * math.cos(ang), 0.893 * math.sin(ang)
        dx, dy = x - gx, y - gy
        dd = np.hypot(dx, dy)
        star = np.exp(-(dd / 0.03) ** 2) + 0.6 * np.exp(-(np.abs(dx) / 0.008) ** 2 - (np.abs(dy) / 0.11) ** 2) \
            + 0.6 * np.exp(-(np.abs(dy) / 0.008) ** 2 - (np.abs(dx) / 0.11) ** 2)
        I += 1.4 * star

    I *= np.clip((1.0 - r) / 0.02, 0, 1)  # nothing past the edge of the cell
    a = np.clip(I, 0, 1)
    # colour: deep gold where faint, bright gold, white-hot where strongest
    t = np.clip(I, 0, 1.6) / 1.6
    deep, gold, hot = np.array([0.86, 0.56, 0.16]), np.array([1.0, 0.80, 0.38]), np.array([1.0, 0.97, 0.88])
    k1 = np.clip(t / 0.55, 0, 1)[..., None]
    k2 = np.clip((t - 0.55) / 0.45, 0, 1)[..., None]
    rgb = deep * (1 - k1) + gold * k1
    rgb = rgb * (1 - k2) + hot * k2
    img = np.concatenate([rgb, a[..., None]], axis=-1)
    # down to the sheet's size (box filter over the supersamples)
    img = img.reshape(FRAME, SS, FRAME, SS, 4).mean(axis=(1, 3))
    return img


def main():
    path = sys.argv[1]
    sheet = Image.open(path).convert('RGBA')
    arr = np.asarray(sheet).astype(np.float32) / 255.0
    arr = arr.copy()
    for f in range(16):
        fx, fy = (f & 3) * FRAME, (f >> 2) * FRAME
        arr[fy:fy + FRAME, fx:fx + FRAME] = frame(f)
    Image.fromarray((np.clip(arr, 0, 1) * 255 + 0.5).astype(np.uint8), 'RGBA').save(path)
    if len(sys.argv) > 2:
        prev = arr[:512, :512].copy()
        bg = np.zeros((512, 512, 3)); bg[:] = (0.07, 0.08, 0.12)
        out = bg + prev[..., :3] * prev[..., 3:4]
        Image.fromarray((np.clip(out, 0, 1) * 255).astype(np.uint8)).resize((1024, 1024), Image.LANCZOS).save(sys.argv[2])


if __name__ == '__main__':
    main()
