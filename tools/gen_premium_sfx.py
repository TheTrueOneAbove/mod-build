#!/usr/bin/env python3
"""Synthesises the "premium" layers: I am Atomic's katana, riser, slash flurry and blast, plus the generic
swell / impact / shimmer that every Alt ability puts under its own sounds.

Everything is built from scratch (sines, filtered noise, inharmonic bells, convolution reverb): nothing sampled.
Usage: python3 tools/gen_premium_sfx.py [out_dir]   (default: src/main/resources/assets/trueoneabove/sounds/fx)
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sfx as g  # noqa: E402
from gen_sfx import SR, tt, noise, filt, env_ad, sweep, reverb, sat, fade, pad_to, mix, at, norm, bell  # noqa: E402

METAL = (1.0, 2.32, 4.25, 6.63, 9.38, 12.7)
METAL_DECAY = (1.0, 0.8, 0.6, 0.45, 0.3, 0.2)
METAL_AMP = (1.0, 0.7, 0.5, 0.35, 0.25, 0.15)


def thump(d, f0=70, f1=24, decay=0.35, drive=2.2):
    return sat(sweep(d, f0, f1, "exp") * env_ad(d, 0.002, decay), drive)


def crack(d, seed, lo=1500, hi=9000, decay=0.05):
    n = filt(noise(d, seed), lo=lo, hi=hi, order=2)
    return n * env_ad(d, 0.0005, decay)


def air(d, seed, lo, hi, attack, decay):
    return filt(noise(d, seed), lo=lo, hi=hi, order=2) * env_ad(d, attack, decay)


def ring(f, d, seed, level=1.0):
    return level * bell(f, d, seed, METAL, METAL_DECAY, METAL_AMP)


def lowpass_sweep(x, f0, f1, seg=24):
    """Noise through a low-pass that opens (or closes) f0 -> f1: crossfaded stages of fixed cutoffs."""
    n = len(x)
    out = np.zeros(n)
    stages = np.geomspace(f0, f1, seg)
    for i, fc in enumerate(stages):
        w = np.exp(-0.5 * ((np.arange(n) / n * (seg - 1) - i) / 0.7) ** 2)
        out += filt(x, hi=fc, order=2) * w
    return out / np.sqrt(seg / 3.0)


# ------------------------------------------------------------------ I am Atomic

def s_atomic_draw():
    """A katana leaving its sheath: a bright scrape that climbs, then a long ring."""
    d = 2.6
    scrape = lowpass_sweep(filt(noise(d, 101), lo=1800), 2500, 11000) * env_ad(d, 0.03, 0.16)
    rise = sweep(d, 1400, 7200, "exp") * env_ad(d, 0.02, 0.1) * 0.35
    body = thump(d, 160, 60, 0.12, 1.5) * 0.5
    tail = ring(2350, d, 3, 1.0) * 0.7 + ring(1175, d, 5, 1.0) * 0.4
    x = mix(scrape * 0.9, rise, body, at(tail, 0.14, d))
    return fade(reverb(sat(x, 1.3), rt=1.8, mix=0.35, seed=9, damp=9000), fout=0.4)


def s_atomic_slash(seed=201, d=1.2, pitch=1.0):
    """One cut of the sword: a whoosh that falls away, the air snapping, a thin ring."""
    whoosh = lowpass_sweep(noise(d, seed), 6500 * pitch, 500 * pitch) * env_ad(d, 0.035, 0.12)
    drop = sweep(d, 1100 * pitch, 85, "exp") * env_ad(d, 0.01, 0.09) * 0.55
    snap = crack(d, seed + 1, 2500, 12000, 0.025) * 1.3
    ringing = ring(3100 * pitch, d, seed + 2, 0.5)
    body = thump(d, 110, 40, 0.16, 1.6) * 0.7
    x = mix(whoosh, drop, snap, at(ringing, 0.03, d) * 0.6, body)
    return fade(reverb(sat(x, 1.4), rt=1.1, mix=0.25, seed=seed + 3, damp=8000), fout=0.25)


def s_atomic_flurry():
    """Atomic Samurai's flurry: eight cuts in under a second, each a little different, then the air settles."""
    total = 2.6
    offs = (0.0, 0.085, 0.165, 0.255, 0.33, 0.43, 0.52, 0.64)
    pits = (1.0, 1.12, 0.92, 1.2, 0.85, 1.08, 1.25, 0.8)
    out = np.zeros(int(total * SR))
    for i, (o, p) in enumerate(zip(offs, pits)):
        s = s_atomic_slash(300 + i * 7, 1.0, p)
        out += at(s, o, total) * (0.7 + 0.04 * i)
    out += at(thump(1.2, 90, 28, 0.5, 2.0), 0.64, total) * 0.8
    return fade(reverb(sat(out, 1.2), rt=2.2, mix=0.3, seed=19, damp=7000), fout=0.6)


def s_atomic_riser():
    """Eight seconds of a purple charge: a stack of detuned harmonics climbing, noise opening, a tremolo that quickens."""
    d = 8.0
    t = tt(d)
    u = t / d
    f = 55.0 * (4.4) ** (u ** 1.3)
    ph = 2 * np.pi * np.cumsum(f) / SR
    stack = np.zeros_like(t)
    for k in range(1, 8):
        for det in (0.996, 1.0, 1.004):
            stack += np.sin(ph * k * det + k) / k
    stack *= (0.15 + 0.85 * u ** 2.2)
    rate = 2.0 + 13.0 * u ** 1.6
    trem = 1 - 0.38 + 0.38 * (0.5 + 0.5 * np.sin(2 * np.pi * np.cumsum(rate) / SR))
    wind = lowpass_sweep(noise(d, 77), 400, 9000) * u ** 2.5 * 1.6
    shim = filt(noise(d, 78), lo=5000, hi=14000, order=2) * u ** 3 * 0.5
    sub = np.sin(2 * np.pi * np.cumsum(np.full_like(t, 36.0) * (1 + 0.5 * u)) / SR) * (0.3 + 0.7 * u) * 0.9
    x = (stack * trem * 0.35 + wind * 0.55 + shim + sub) * np.clip(t / 0.4, 0, 1)
    x = sat(x, 1.5)
    # the last half second drops out so the word lands in silence
    x *= 1.0 - 0.92 * np.clip((t - (d - 0.35)) / 0.3, 0, 1)
    return fade(x, fin=0.3, fout=0.05)


def s_atomic_blast():
    """The column: a sub drop you feel in the chest, a crack, a roar of noise, then a long glassy tail."""
    d = 12.0
    sub = thump(d, 78, 14, 1.6, 2.6) * 1.0
    sub2 = sat(sweep(d, 42, 17, "exp") * env_ad(d, 0.01, 2.8), 1.8) * 0.7
    cr = crack(d, 401, 900, 9000, 0.35) * 1.2 + crack(d, 402, 3500, 14000, 0.06) * 0.8
    roar = lowpass_sweep(noise(d, 403), 5000, 160) * env_ad(d, 0.05, 2.4) * 1.1
    pressure = filt(noise(d, 404), hi=90, order=2) * env_ad(d, 0.2, 3.5) * 2.0
    glass = np.zeros(int(d * SR))
    for i, fr in enumerate((880, 1318, 1760, 2637, 3520)):
        glass += at(ring(fr, 6.0, 410 + i, 0.5), 0.08 + 0.11 * i, d) * (0.6 / (1 + 0.3 * i))
    x = mix(sub, sub2, cr, roar, pressure, glass, d=d)
    x = reverb(sat(x, 1.25), rt=5.5, mix=0.4, seed=29, damp=4500, pre=0.02)
    return fade(x, fout=2.5)


# ------------------------------------------------------------------ generic layers

def s_swell():
    """A short rising bloom under an ability's first moment."""
    d = 1.5
    t = tt(d)
    u = t / d
    f = 180.0 * (3.2) ** u
    tone = np.zeros_like(t)
    ph = 2 * np.pi * np.cumsum(f) / SR
    for k, a in ((1, 1), (2, 0.5), (3, 0.3), (5, 0.15)):
        tone += a * np.sin(ph * k)
    tone *= u ** 1.5 * np.exp(-np.maximum(t - 1.1, 0) / 0.08)
    wind = lowpass_sweep(noise(d, 511), 700, 8500) * u ** 2 * 0.8
    sparkle = filt(noise(d, 512), lo=6000, hi=15000, order=2) * u ** 3 * 0.4
    x = sat(mix(tone * 0.5, wind, sparkle), 1.3)
    return fade(reverb(x, rt=1.4, mix=0.3, seed=51, damp=9000), fin=0.05, fout=0.35)


def s_impact():
    """Let go: sub thump, snap, a roll of air and a short tail."""
    d = 3.0
    x = mix(thump(d, 72, 22, 0.5, 2.2) * 1.0, crack(d, 521, 1800, 11000, 0.05) * 0.9,
            lowpass_sweep(noise(d, 522), 4500, 300) * env_ad(d, 0.01, 0.35) * 0.8,
            at(ring(1480, 2.0, 523, 0.4), 0.02, d), d=d)
    return fade(reverb(sat(x, 1.3), rt=2.4, mix=0.32, seed=53, damp=6500), fout=0.7)


def s_shimmer():
    """Glassy sparks falling away: a scatter of tiny inharmonic bells in a bright room."""
    d = 3.2
    r = np.random.default_rng(61)
    out = np.zeros(int(d * SR))
    for i in range(26):
        f = float(r.choice([1568, 1976, 2349, 2637, 3136, 3951, 4699, 5274]))
        o = r.uniform(0, 2.2) ** 1.1
        out += at(ring(f, 1.0, 600 + i, 0.5), o, d) * r.uniform(0.25, 0.8) * (1 - o / 3.0)
    return fade(reverb(out, rt=2.6, mix=0.45, seed=63, damp=11000), fout=0.9)


PREMIUM = {
    "atomic_draw": s_atomic_draw,
    "atomic_slash": s_atomic_slash,
    "atomic_flurry": s_atomic_flurry,
    "atomic_riser": s_atomic_riser,
    "atomic_blast": s_atomic_blast,
    "swell": s_swell,
    "impact": s_impact,
    "shimmer": s_shimmer,
}


# ------------------------------------------------------------------ hits (played by the client on every ability's blow)

def debris(d, seed, n, span, lo=700, hi=5000, level=0.5):
    """Rubble: n tiny filtered noise ticks scattered over span seconds, thinning out."""
    r = np.random.default_rng(seed)
    out = np.zeros(int(d * SR))
    for i in range(n):
        o = span * r.random() ** 1.8
        f0 = r.uniform(lo, hi)
        tick = filt(noise(0.06, seed * 100 + i), lo=f0 * 0.6, hi=f0 * 1.6, order=2) * env_ad(0.06, 0.0005, r.uniform(0.008, 0.02))
        out += at(tick, o, d) * r.uniform(0.3, 1.0) * level * (1 - 0.6 * o / span)
    return out


def s_hit_arcane_s():
    d = 1.8
    x = mix(thump(d, 120, 45, 0.18, 1.8) * 0.8, crack(d, 701, 3000, 13000, 0.03) * 0.9,
            at(ring(2093, 1.5, 702, 0.6), 0.005, d), at(ring(3136, 1.2, 703, 0.4), 0.02, d), d=d)
    return fade(reverb(sat(x, 1.3), rt=1.4, mix=0.3, seed=71, damp=10000), fout=0.4)


def s_hit_arcane_l():
    d = 4.0
    x = mix(thump(d, 80, 24, 0.5, 2.4), crack(d, 711, 1800, 13000, 0.07) * 1.0,
            lowpass_sweep(noise(d, 712), 7000, 400) * env_ad(d, 0.005, 0.4) * 0.7,
            at(ring(1568, 3.0, 713, 0.55), 0.01, d), at(ring(2349, 2.5, 714, 0.4), 0.04, d),
            at(ring(3951, 2.0, 715, 0.3), 0.07, d), d=d)
    return fade(reverb(sat(x, 1.35), rt=3.2, mix=0.4, seed=73, damp=8000), fout=1.0)


def s_hit_heavy_s():
    d = 2.2
    x = mix(thump(d, 95, 32, 0.28, 2.2) * 1.0, crack(d, 721, 600, 6000, 0.06) * 1.0,
            debris(d, 722, 22, 0.9, 500, 4500, 0.6), air(d, 723, 120, 900, 0.004, 0.25) * 0.9, d=d)
    return fade(reverb(sat(x, 1.4), rt=1.6, mix=0.28, seed=75, damp=5000), fout=0.5)


def s_hit_heavy_l():
    d = 5.0
    x = mix(thump(d, 70, 20, 0.8, 2.6), thump(d, 150, 50, 0.2, 2.0) * 0.5, crack(d, 731, 400, 7000, 0.12) * 1.1,
            debris(d, 732, 60, 2.2, 400, 5000, 0.6), lowpass_sweep(noise(d, 733), 3500, 120) * env_ad(d, 0.01, 0.7) * 0.9,
            filt(noise(d, 734), hi=70, order=2) * env_ad(d, 0.05, 1.6) * 1.6, d=d)
    return fade(reverb(sat(x, 1.35), rt=3.6, mix=0.36, seed=77, damp=4200), fout=1.4)


def s_hit_huge():
    d = 9.0
    x = mix(thump(d, 60, 12, 1.4, 2.8), sat(sweep(d, 36, 14, "exp") * env_ad(d, 0.01, 2.2), 1.8) * 0.8,
            crack(d, 741, 600, 11000, 0.25) * 1.2, debris(d, 742, 90, 4.0, 300, 6000, 0.5),
            lowpass_sweep(noise(d, 743), 6000, 140) * env_ad(d, 0.03, 2.0) * 1.0,
            filt(noise(d, 744), hi=80, order=2) * env_ad(d, 0.1, 2.8) * 1.8, d=d)
    return fade(reverb(sat(x, 1.3), rt=5.0, mix=0.4, seed=79, damp=4000), fout=2.2)


def s_rumble():
    d = 4.5
    t = tt(d)
    u = t / d
    sub = np.sin(2 * np.pi * np.cumsum(34 + 8 * np.sin(2 * np.pi * 0.7 * t)) / SR)
    grit = filt(noise(d, 751), lo=40, hi=260, order=2) * (0.6 + 0.4 * np.sin(2 * np.pi * 5.3 * t))
    x = (sub * 0.9 + grit * 1.2) * np.minimum(u * 6, 1) * (1 - u) ** 0.6
    return fade(sat(x, 1.3), fin=0.1, fout=1.2)


PREMIUM.update({
    "hit_arcane_s": s_hit_arcane_s, "hit_arcane_l": s_hit_arcane_l, "hit_heavy_s": s_hit_heavy_s,
    "hit_heavy_l": s_hit_heavy_l, "hit_huge": s_hit_huge, "rumble": s_rumble,
})


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else g.OUT
    os.makedirs(out, exist_ok=True)
    for name, fn in PREMIUM.items():
        x = fn()
        assert np.isfinite(x).all(), name
        # equal loudness within the set: peaks at .89 but the long ones sit lower so they don't overpower
        x = norm(x, 0.89)
        p = os.path.join(out, name + ".ogg")
        g.write_ogg(x, p)
        print("%-14s %5.2fs rms %.3f %7d bytes" % (name, len(x) / SR, np.sqrt(np.mean(x ** 2)), os.path.getsize(p)))


if __name__ == "__main__":
    main()
