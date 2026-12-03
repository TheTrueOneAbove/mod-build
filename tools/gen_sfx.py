#!/usr/bin/env python3
"""Synthesises the Alt abilities' sound effects from scratch (nothing sampled or copied from anywhere).

Usage: python3 tools/gen_sfx.py [out_dir] [--spectrograms dir]
Writes mono Ogg Vorbis files (mono, so Minecraft can place them in the world) to
src/main/resources/assets/trueoneabove/sounds/fx by default.
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np

SR = 44100
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources/assets/trueoneabove/sounds/fx")


# ------------------------------------------------------------------ building blocks

def tt(d):
    return np.arange(int(d * SR)) / SR


def rng(seed):
    return np.random.default_rng(seed)


def noise(d, seed):
    return rng(seed).standard_normal(int(d * SR))


def filt(x, lo=None, hi=None, order=4):
    """Zero-phase band limiting in the frequency domain (smooth slopes)."""
    n = len(x)
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1.0 / SR)
    m = np.ones_like(f)
    if hi:
        m *= 1.0 / (1.0 + (f / hi) ** order)
    if lo:
        with np.errstate(divide="ignore", invalid="ignore"):
            hp = 1.0 / (1.0 + (lo / np.maximum(f, 1e-6)) ** order)
        m *= hp
    return np.fft.irfft(X * m, n)


def env_ad(d, attack, decay, power=1.0):
    t = tt(d)
    a = np.clip(t / max(attack, 1e-4), 0, 1)
    return a * np.exp(-np.maximum(t - attack, 0) / decay) ** power


def sweep(d, f0, f1, curve="exp", phase=0.0):
    """Sine with frequency gliding f0 -> f1 over the duration."""
    t = tt(d)
    u = t / d
    if curve == "exp":
        f = f0 * (f1 / f0) ** u
    else:
        f = f0 + (f1 - f0) * u
    return np.sin(2 * np.pi * np.cumsum(f) / SR + phase)


def reverb(x, rt=1.5, mix=0.3, seed=7, damp=6000.0, pre=0.0):
    n = int(rt * SR)
    t = np.arange(n) / SR
    ir = rng(seed).standard_normal(n) * np.exp(-6.9 * t / rt)
    ir = filt(ir, hi=damp, order=2)
    ir[: int(pre * SR)] = 0
    ir /= np.sqrt(np.sum(ir ** 2)) + 1e-9
    size = len(x) + n
    y = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(ir, size), size)
    x = np.pad(x, (0, size - len(x)))
    return x * (1 - mix * 0.6) + y * mix * 1.1


def sat(x, drive=1.5):
    return np.tanh(x * drive) / np.tanh(drive)


def fade(x, fin=0.004, fout=0.05):
    x = x.copy()
    a = max(int(fin * SR), 1)
    b = max(int(fout * SR), 1)
    x[:a] *= np.linspace(0, 1, a)
    x[-b:] *= np.linspace(1, 0, b)
    return x


def pad_to(x, d):
    n = int(d * SR)
    return np.pad(x, (0, max(0, n - len(x))))[:n]


def mix(*parts, d=None):
    n = max(len(p) for p in parts) if d is None else int(d * SR)
    out = np.zeros(n)
    for p in parts:
        k = min(len(p), n)
        out[:k] += p[:k]
    return out


def at(x, delay, total):
    out = np.zeros(int(total * SR))
    s = int(delay * SR)
    k = min(len(x), len(out) - s)
    if k > 0:
        out[s:s + k] = x[:k]
    return out


def norm(x, peak=0.89):
    m = np.max(np.abs(x)) + 1e-9
    return x / m * peak


def bell(f, d, seed, partials=(1.0, 2.0, 2.76, 5.4, 8.93), decays=(1.0, 0.7, 0.5, 0.3, 0.2), amps=(1, 0.6, 0.45, 0.25, 0.15)):
    t = tt(d)
    out = np.zeros_like(t)
    r = rng(seed)
    for p, dc, a in zip(partials, decays, amps):
        out += a * np.sin(2 * np.pi * f * p * t + r.uniform(0, 6.28)) * np.exp(-t / (dc * d * 0.25))
    out *= np.clip(t / 0.002, 0, 1) * np.clip((d - t) / 0.1, 0, 1)
    return out


def tremolo(x, rate, depth):
    t = np.arange(len(x)) / SR
    return x * (1 - depth + depth * (0.5 + 0.5 * np.sin(2 * np.pi * rate * t)))


# ------------------------------------------------------------------ the sounds

def s_boom(seed, d=2.8, big=1.0):
    n = noise(d, seed)
    sub = sweep(d, 85 * big ** 0.3, 26, "exp") * env_ad(d, 0.003, 0.55 * big)
    thud = sweep(d, 220, 55) * env_ad(d, 0.002, 0.16)
    crack = filt(n, lo=250, hi=7000) * env_ad(d, 0.001, 0.07) * 1.1
    body = filt(noise(d, seed + 1), hi=900) * env_ad(d, 0.004, 0.45 * big) * 1.4
    debris = filt(noise(d, seed + 2), lo=900, hi=5000) * env_ad(d, 0.02, 0.5) * (rng(seed + 3).random(int(d * SR)) > 0.985) * 3.0
    x = mix(sub * 1.2, thud * 0.8, crack * 0.9, body, debris)
    x = sat(x, 1.6)
    x = reverb(x, rt=1.2 + 0.8 * big, mix=0.28, seed=seed + 4, damp=3500)
    return fade(norm(x), fout=0.25)


def s_boom_huge(seed):
    d = 6.5
    core = s_boom(seed, d=d, big=2.2)
    rumble = filt(noise(d + 1.5, seed + 9), hi=140) * env_ad(d + 1.5, 0.15, 2.6) * 6.0
    bursts = np.zeros(int((d + 1.5) * SR))
    for i, dl in enumerate((0.35, 0.9, 1.6, 2.5)):
        b = filt(noise(1.4, seed + 20 + i), lo=40, hi=500) * env_ad(1.4, 0.02, 0.35) * (1.6 - 0.3 * i)
        bursts += at(b, dl, d + 1.5)
    x = mix(core, rumble, bursts, d=d + 1.5)
    x = sat(x, 1.3)
    return fade(norm(x), fout=0.5)


def s_crack(seed):
    d = 1.6
    n = noise(d, seed)
    snap = filt(n, lo=800) * env_ad(d, 0.0006, 0.012) * 2.0
    tone = sweep(d, 2400, 140) * env_ad(d, 0.001, 0.11)
    punch = sweep(d, 160, 50) * env_ad(d, 0.002, 0.25)
    ring = filt(noise(d, seed + 1), lo=2000, hi=9000) * env_ad(d, 0.002, 0.35) * 0.35
    x = sat(mix(snap, tone * 0.8, punch * 1.0, ring), 1.8)
    x = reverb(x, rt=1.3, mix=0.3, seed=seed + 2, damp=5000)
    return fade(norm(x), fout=0.2)


def s_thunder(seed):
    d = 6.0
    r = rng(seed)
    base = filt(noise(d, seed), hi=420) * 3.0
    env = np.zeros(int(d * SR))
    for dl, amp, dc in ((0.0, 1.0, 0.5), (0.5, 0.7, 0.8), (1.3, 0.55, 1.0), (2.4, 0.4, 1.2), (3.6, 0.25, 1.0)):
        e = env_ad(d, 0.03, dc)
        env += np.roll(e, int(dl * SR)) * amp * (np.arange(len(e)) / SR >= dl)
    crack = filt(noise(0.5, seed + 1), lo=700, hi=6000) * env_ad(0.5, 0.0008, 0.05) * 1.5
    x = mix(base * env, at(crack, 0, d), sweep(d, 70, 30) * env_ad(d, 0.02, 1.2) * 0.9)
    x = reverb(sat(x, 1.4), rt=2.5, mix=0.35, seed=seed + 5, damp=2500)
    return fade(norm(x), fout=0.6)


def s_surge():
    d = 3.2
    t = tt(d)
    u = t / d
    f = 70 * (14 ** u ** 1.6)
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = sum(np.sin(ph * k) / k for k in (1, 2, 3, 4)) * (u ** 1.5)
    nz = noise(d, 11)
    wind = (filt(nz, lo=300, hi=900) * (1 - u) + filt(nz, lo=300, hi=9000) * u) * (u ** 2) * 2.0
    sub = np.sin(2 * np.pi * 45 * t) * (1 - u) * 0.5
    x = sat((tone * 0.7 + wind + sub) * np.minimum(1, t / 0.2), 1.4)
    x = reverb(x, rt=1.0, mix=0.2, seed=12)
    return fade(norm(x), fout=0.08)


def s_power_up():
    d = 2.0
    notes = [220, 277.2, 329.6, 440, 554.4, 659.3, 880]
    x = np.zeros(int(d * SR))
    for i, f in enumerate(notes):
        b = bell(f, 1.2, 30 + i, partials=(1, 2, 3.01), decays=(1, .6, .3), amps=(1, .35, .15)) * 0.5
        x += at(b, i * 0.075, d)
    glide = sweep(d, 110, 880, "exp") * np.exp(-tt(d) / 0.9) * 0.35
    air = filt(noise(d, 31), lo=2000, hi=9000) * env_ad(d, 0.2, 0.5) * 0.2
    x = reverb(sat(mix(x, glide, air), 1.2), rt=1.6, mix=0.3, seed=32)
    return fade(norm(x), fout=0.4)


def s_power_down():
    d = 2.4
    t = tt(d)
    g = sweep(d, 700, 55, "exp") * np.exp(-t / 0.9)
    h = sweep(d, 1400, 110, "exp") * np.exp(-t / 0.5) * 0.4
    air = filt(noise(d, 41), lo=300, hi=3500) * env_ad(d, 0.01, 0.5) * 0.3
    x = reverb(sat(mix(g, h, air), 1.3), rt=1.4, mix=0.25, seed=42)
    return fade(norm(x), fout=0.4)


def s_hum():
    d = 3.0
    t = tt(d)
    x = np.zeros_like(t)
    for f, a in ((55, 1.0), (82.4, 0.7), (110, 0.6), (164.8, 0.35), (220, 0.2)):
        x += a * np.sin(2 * np.pi * f * t + 0.3 * np.sin(2 * np.pi * 0.4 * t))
    x += filt(noise(d, 51), lo=200, hi=1500) * 0.1
    x = tremolo(x, 3.0, 0.25)
    x *= np.minimum(1, t / 0.5) * np.minimum(1, (d - t) / 0.7)
    x = reverb(sat(x, 1.2), rt=1.5, mix=0.25, seed=52)
    return fade(norm(x, 0.8), fout=0.3)


def s_pulse():
    d = 1.6
    t = tt(d)
    core = sweep(d, 150, 60) * env_ad(d, 0.004, 0.22)
    ring = np.sin(2 * np.pi * 440 * t) * env_ad(d, 0.002, 0.35) * 0.18 + np.sin(2 * np.pi * 659 * t) * env_ad(d, 0.002, 0.3) * 0.1
    x = mix(core, ring)
    x = mix(x, at(x * 0.5, 0.18, d), at(x * 0.25, 0.36, d))
    x = reverb(sat(x, 1.3), rt=1.4, mix=0.3, seed=61)
    return fade(norm(x), fout=0.3)


def s_heartbeat():
    d = 1.0
    def thump(delay, amp):
        b = sweep(0.5, 90, 38) * env_ad(0.5, 0.004, 0.09) + filt(noise(0.5, 71), hi=250) * env_ad(0.5, 0.003, 0.05) * 0.8
        return at(b * amp, delay, d)
    x = reverb(sat(mix(thump(0, 1.0), thump(0.26, 0.75)), 1.5), rt=0.9, mix=0.2, seed=72, damp=1500)
    return fade(norm(x), fout=0.15)


def s_chime(seed=81):
    d = 3.0
    x = mix(bell(1318, d, seed), at(bell(1760, d, seed + 1) * 0.6, 0.06, d), at(bell(2093, d, seed + 2) * 0.4, 0.12, d))
    x = reverb(x, rt=2.2, mix=0.4, seed=seed + 3, damp=8000)
    return fade(norm(x), fout=0.5)


def s_toll():
    d = 5.0
    x = bell(98, d, 91, partials=(1, 1.5, 2.0, 2.52, 3.0, 4.2), decays=(1, .9, .8, .6, .5, .3), amps=(1, .5, .6, .35, .3, .15))
    x += bell(196, d, 92) * 0.3
    x = reverb(sat(x, 1.2), rt=3.0, mix=0.35, seed=93, damp=5000)
    return fade(norm(x), fout=0.8)


def s_slam(seed):
    d = 1.8
    t = tt(d)
    thud = sweep(d, 140, 40) * env_ad(d, 0.002, 0.28)
    clang = bell(310, d, seed, partials=(1, 1.59, 2.14, 3.5), decays=(0.4, 0.3, 0.25, 0.2), amps=(1, 0.7, 0.5, 0.3)) * 0.5
    crack = filt(noise(d, seed + 1), lo=500, hi=6000) * env_ad(d, 0.0008, 0.04)
    x = reverb(sat(mix(thud * 1.2, clang, crack), 1.6), rt=1.0, mix=0.25, seed=seed + 2)
    return fade(norm(x), fout=0.25)


def s_grind():
    d = 1.8
    t = tt(d)
    base = filt(noise(d, 101), lo=80, hi=1200)
    mod = 0.5 + 0.5 * np.sin(2 * np.pi * 11 * t + 1.5 * np.sin(2 * np.pi * 2.3 * t))
    grit = filt(noise(d, 102), lo=1500, hi=6000) * (rng(103).random(len(t)) > 0.93) * 0.6
    x = (base * 1.8 * mod + grit) * np.minimum(1, t / 0.15) * np.minimum(1, (d - t) / 0.4)
    x = reverb(sat(x, 1.5), rt=0.8, mix=0.2, seed=104)
    return fade(norm(x), fout=0.3)


def s_zap(seed):
    d = 1.1
    t = tt(d)
    n = noise(d, seed)
    burst = filt(n, lo=1500) * env_ad(d, 0.0005, 0.03) * 2.0
    crackle = filt(noise(d, seed + 1), lo=1000, hi=9000) * (rng(seed + 2).random(len(t)) > 0.96) * env_ad(d, 0.01, 0.3) * 3.0
    buzz = sum(np.sin(2 * np.pi * 120 * k * t) / k for k in range(1, 9)) * env_ad(d, 0.002, 0.18) * 0.5
    sweepd = sweep(d, 3500, 300) * env_ad(d, 0.001, 0.08) * 0.6
    x = reverb(sat(mix(burst, crackle, buzz, sweepd), 1.8), rt=0.9, mix=0.25, seed=seed + 3)
    return fade(norm(x), fout=0.2)


def s_ignite():
    d = 1.5
    t = tt(d)
    w = filt(noise(d, 111), lo=200, hi=500 + 5000 * np.exp(-3) ) * 1.0
    swell = filt(noise(d, 112), lo=300, hi=6000) * np.clip(t / 0.15, 0, 1) * np.exp(-np.maximum(t - 0.15, 0) / 0.5)
    sp = filt(noise(d, 113), lo=2500, hi=9000) * (rng(114).random(len(t)) > 0.97) * env_ad(d, 0.01, 0.6) * 2
    x = reverb(sat(mix(swell * 1.6, sp, w * 0.2), 1.4), rt=0.9, mix=0.2, seed=115)
    return fade(norm(x), fout=0.25)


def s_fireball():
    d = 2.2
    t = tt(d)
    roar = filt(noise(d, 121), lo=120, hi=3500) * env_ad(d, 0.04, 0.7) * 2.0
    wh = sweep(d, 900, 120) * env_ad(d, 0.01, 0.25) * 0.4
    low = sweep(d, 90, 40) * env_ad(d, 0.01, 0.5) * 0.8
    x = reverb(sat(mix(roar, wh, low), 1.6), rt=1.2, mix=0.25, seed=122)
    return fade(norm(x), fout=0.4)


def s_flame():
    d = 1.4
    t = tt(d)
    base = filt(noise(d, 131), lo=200, hi=4000)
    mod = 0.5 + 0.5 * np.sin(2 * np.pi * 7 * t + 3 * np.sin(2 * np.pi * 1.7 * t))
    pops = filt(noise(d, 132), lo=1800, hi=8000) * (rng(133).random(len(t)) > 0.985) * 3
    x = (base * mod + pops) * np.minimum(1, t / 0.1) * np.minimum(1, (d - t) / 0.3)
    x = reverb(sat(x, 1.4), rt=0.6, mix=0.15, seed=134)
    return fade(norm(x, 0.8), fout=0.2)


def s_sonic_charge():
    d = 3.4
    t = tt(d)
    u = t / d
    f = 300 * (10 ** (u ** 1.3))
    ph = 2 * np.pi * np.cumsum(f) / SR
    a = np.sin(ph) + 0.5 * np.sin(ph * 1.004) + 0.3 * np.sin(ph * 2.0)
    low = sweep(d, 55, 110) * 0.6
    x = (a * 0.5 + low) * (0.2 + 0.8 * u ** 1.4)
    x += filt(noise(d, 141), lo=1500, hi=9000) * u ** 3 * 0.4
    x = reverb(sat(x, 1.3), rt=1.0, mix=0.2, seed=142)
    return fade(norm(x), fout=0.05)


def s_awaken():
    d = 5.2
    t = tt(d)
    x = np.zeros_like(t)
    r = rng(151)
    for f in (65.4, 98.0, 130.8, 196.0, 261.6, 392.0):
        for det in (-0.004, 0.0, 0.004):
            ph = r.uniform(0, 6.28)
            vib = 0.004 * np.sin(2 * np.pi * (4.5 + r.uniform(-.5, .5)) * t)
            for h, a in ((1, 1.0), (2, 0.5), (3, 0.42), (4, 0.2), (5, 0.12)):
                x += a * np.sin(2 * np.pi * f * (1 + det + vib) * h * t + ph) / (1 + f / 400.0)
    x *= (1 - np.exp(-t / 1.4)) * np.minimum(1, (d - t) / 1.2)
    x = filt(x, lo=50, hi=5500)
    x = reverb(sat(x * 0.15, 1.1), rt=3.0, mix=0.4, seed=152, damp=4500)
    return fade(norm(x, 0.85), fout=1.0)


def s_rift():
    d = 3.4
    t = tt(d)
    u = t / d
    swell = filt(noise(d, 161), lo=150, hi=4000) * (u ** 2.5) * 1.5
    suck = sweep(d, 1800, 90) * (u ** 2) * 0.5
    drop = sweep(d, 80, 28) * env_ad(d, 0.002, 0.6) * (u > 0.88) * 0.0
    x = sat(mix(swell, suck) * np.minimum(1, (d - t) / 0.05), 1.4)
    tail = at(sweep(1.4, 90, 26) * env_ad(1.4, 0.004, 0.45) * 1.3, d - 0.05, d + 1.4) + at(filt(noise(1.4, 162), hi=400) * env_ad(1.4, 0.004, 0.35) * 1.2, d - 0.05, d + 1.4)
    x = mix(np.pad(x, (0, int(1.4 * SR))), tail)
    x = reverb(sat(x, 1.2), rt=1.8, mix=0.3, seed=163, damp=3000)
    return fade(norm(x), fout=0.5)


def s_whoosh(seed):
    d = 1.2
    t = tt(d)
    n = noise(d, seed)
    out = np.zeros_like(t)
    for c, bw in ((300, 200), (900, 500), (2400, 1200)):
        out += filt(n, lo=c, hi=c * 1.8) * 0.5
    sw = np.sin(np.pi * t / d) ** 2
    nz = noise(d, seed + 1)
    x = (out + (filt(nz, lo=200, hi=1500) * (1 - sw) + filt(nz, lo=200, hi=5500) * sw) * 0.5) * sw
    x = reverb(sat(x, 1.2), rt=0.6, mix=0.15, seed=seed + 2)
    return fade(norm(x, 0.8), fout=0.2)


def s_rock(seed):
    d = 1.6
    t = tt(d)
    thud = sweep(d, 180, 45) * env_ad(d, 0.002, 0.14)
    crunch = filt(noise(d, seed), lo=200, hi=4000) * env_ad(d, 0.001, 0.12) * 1.4
    shards = filt(noise(d, seed + 1), lo=1500, hi=7000) * (rng(seed + 2).random(len(t)) > 0.975) * env_ad(d, 0.03, 0.5) * 3
    x = reverb(sat(mix(thud * 1.1, crunch, shards), 1.7), rt=0.9, mix=0.2, seed=seed + 3)
    return fade(norm(x), fout=0.25)


def s_beam():
    d = 2.6
    t = tt(d)
    g = sweep(d, 1500, 220, "exp") * env_ad(d, 0.003, 0.55)
    g2 = sweep(d, 3000, 440, "exp") * env_ad(d, 0.003, 0.4) * 0.4
    n = filt(noise(d, 171), lo=800, hi=9000) * env_ad(d, 0.002, 0.25) * 0.6
    low = sweep(d, 120, 45) * env_ad(d, 0.003, 0.4) * 0.8
    x = reverb(sat(mix(g, g2, n, low), 1.6), rt=1.3, mix=0.3, seed=172)
    return fade(norm(x), fout=0.4)


def s_implosion():
    d = 2.2
    t = tt(d)
    u = t / d
    nz = noise(d, 181)
    suck = (filt(nz, lo=100, hi=800) * (1 - u) + filt(nz, lo=100, hi=5800) * u) * (u ** 2.2) * 2.0
    tone = sweep(d, 200, 1400, "exp") * (u ** 2) * 0.35
    hit = at(sweep(1.0, 120, 35) * env_ad(1.0, 0.002, 0.3) * 1.5, d - 0.02, d + 1.0)
    x = mix(np.pad(suck + tone, (0, SR)), hit)
    x = reverb(sat(x, 1.4), rt=1.0, mix=0.25, seed=182)
    return fade(norm(x), fout=0.3)


def s_tick():
    d = 0.35
    t = tt(d)
    x = bell(1900, d, 191, partials=(1, 2.3), decays=(0.4, 0.2), amps=(1, 0.3)) * 0.6 + filt(noise(d, 192), lo=3000) * env_ad(d, 0.0005, 0.008)
    return fade(norm(x, 0.7), fout=0.08)


def s_purple_boom():
    d = 7.0
    core = s_boom(201, d=d, big=2.4)
    shimmer = mix(*[at(bell(f, 3.0, 210 + i) * 0.22, 0.05 + i * 0.07, d) for i, f in enumerate((523, 784, 1046, 1568, 2093))])
    rumble = filt(noise(d, 202), hi=120) * env_ad(d, 0.1, 2.8) * 6.0
    x = sat(mix(core, shimmer, rumble), 1.3)
    x = reverb(x, rt=3.0, mix=0.25, seed=203, damp=4000)
    return fade(norm(x), fout=0.8)


SOUNDS = {
    "boom_a": lambda: s_boom(1),
    "boom_b": lambda: s_boom(2, big=1.3),
    "boom_huge_a": lambda: s_boom_huge(3),
    "boom_huge_b": lambda: fade(s_purple_boom()[: int(8.5 * SR)], fout=1.0),
    "crack_a": lambda: s_crack(11),
    "crack_b": lambda: s_crack(12),
    "thunder": lambda: s_thunder(21),
    "surge": s_surge,
    "power_up": s_power_up,
    "power_down": s_power_down,
    "hum": s_hum,
    "pulse": s_pulse,
    "heartbeat": s_heartbeat,
    "chime": lambda: s_chime(81),
    "chime_b": lambda: s_chime(85),
    "toll": s_toll,
    "slam_a": lambda: s_slam(31),
    "slam_b": lambda: s_slam(32),
    "grind": s_grind,
    "zap_a": lambda: s_zap(41),
    "zap_b": lambda: s_zap(42),
    "ignite": s_ignite,
    "fireball": s_fireball,
    "flame": s_flame,
    "sonic_charge": s_sonic_charge,
    "awaken": s_awaken,
    "rift": s_rift,
    "whoosh_a": lambda: s_whoosh(51),
    "whoosh_b": lambda: s_whoosh(52),
    "rock_a": lambda: s_rock(61),
    "rock_b": lambda: s_rock(62),
    "beam": s_beam,
    "implosion": s_implosion,
    "tick": s_tick,
}


def write_ogg(x, path):
    x = np.clip(x, -1, 1)
    pcm = (x * 32767).astype("<i2")
    with tempfile.TemporaryDirectory() as td:
        wav = os.path.join(td, "a.wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes(pcm.tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-ac", "1", "-c:a", "libvorbis", "-q:a", "4", path], check=True)


def main():
    out = OUT
    specs = None
    args = sys.argv[1:]
    if "--spectrograms" in args:
        i = args.index("--spectrograms")
        specs = args[i + 1]
        del args[i:i + 2]
    if args:
        out = args[0]
    os.makedirs(out, exist_ok=True)
    if specs:
        os.makedirs(specs, exist_ok=True)
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
    total = 0
    for name, fn in SOUNDS.items():
        x = fn()
        assert np.isfinite(x).all(), name
        p = os.path.join(out, name + ".ogg")
        write_ogg(x, p)
        sz = os.path.getsize(p)
        total += sz
        print("%-14s %5.2fs peak %.2f rms %.3f %6d bytes" % (name, len(x) / SR, np.max(np.abs(x)), np.sqrt(np.mean(x ** 2)), sz))
        if specs:
            fig, ax = plt.subplots(2, 1, figsize=(8, 4))
            ax[0].plot(np.arange(len(x)) / SR, x, lw=0.3)
            ax[0].set_title(name)
            ax[1].specgram(x, NFFT=1024, Fs=SR, noverlap=768, cmap="magma")
            ax[1].set_ylim(0, 10000)
            fig.tight_layout()
            fig.savefig(os.path.join(specs, name + ".png"), dpi=60)
            plt.close(fig)
    print("total %d bytes" % total)


if __name__ == "__main__":
    main()
