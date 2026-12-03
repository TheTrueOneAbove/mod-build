"""Turns an AI-made sword (a GLB, geometry only) into the giant sword's data: GateGiantData.java (fine) and
GateGiantLiteData.java (lite), in the same format giant2_out.py writes.

    python3 tripo_out.py sword.glb FineData.java LiteData.java [preview.png]

Frame: s tip (0) .. pommel (1), w across, k through, all as fractions of the length. The GLB has the tip at -y, the
guard along z and the blade's thickness along x, so (s, w, k) = (y + 0.5, z, x), a proper rotation (handedness kept).
Needs numpy, trimesh, fast-simplification (and PIL for the preview); run from this directory like the other scripts.
"""
import math, sys, numpy as np, trimesh
sys.path.insert(0, '.')
from giant import raster_smooth
from holy_sword import rot

# ---- palette (as giant2.py)
STEEL_HOT, STEEL, STEEL_LO = (0xFF, 0xF8, 0xE4), (0xFA, 0xF4, 0xE4), (0xE8, 0xE4, 0xD8)
GOLD_TRIM, GOLD, GOLD_HI, GOLD_LO = 0xF0C050, 0xDCA93C, 0xF6D878, 0xB98424
RUBY, RUBY_HI, CRIMSON, CRIMSON_HI = 0xD81E3C, 0xFF5A6E, 0x8E1328, 0xB3213A
CREASE = 40.0


def hexc(h): return ((h >> 16) & 255, (h >> 8) & 255, h & 255)
def mix(a, b, t): return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
def pack(c): return int(max(0, min(255, c[0]))) << 16 | int(max(0, min(255, c[1]))) << 8 | int(max(0, min(255, c[2])))


def load(path):
    sc = trimesh.load(path)
    m = sc.to_geometry() if hasattr(sc, 'to_geometry') else sc.dump(concatenate=True)
    v = np.asarray(m.vertices, float)
    mesh = trimesh.Trimesh(np.stack([v[:, 1] + 0.5, v[:, 2], v[:, 0]], 1), m.faces, process=True)
    mesh.merge_vertices()
    mesh.update_faces(mesh.nondegenerate_faces())
    mesh.remove_unreferenced_vertices()
    # outward normals: the volume of a closed-ish mesh is positive when the winding faces out
    if mesh.volume < 0: mesh.invert()
    return mesh


def measure(mesh):
    """Where the parts are along s, from the widths: blade end, guard middle, grip and pommel."""
    v = mesh.vertices
    edges = np.linspace(0, 1, 101)
    wmax = np.array([np.abs(v[(v[:, 0] >= a) & (v[:, 0] < b), 1]).max(initial=0) for a, b in zip(edges[:-1], edges[1:])])
    kmax = np.array([np.abs(v[(v[:, 0] >= a) & (v[:, 0] < b), 2]).max(initial=0) for a, b in zip(edges[:-1], edges[1:])])
    return wmax, kmax


def band_blade(mesh, blade_end, step):
    """Cuts the blade into rings `step` tall along s, so a quad never spans more than that (the forming and burning
    effects colour a whole quad molten at once: a long sliver would flash as a slab, not as a thin line)."""
    from trimesh.intersections import slice_faces_plane
    V, F = mesh.vertices, mesh.faces
    # the part below the blade end is cut at every step; the rest is left alone
    lo_v, lo_f, _ = slice_faces_plane(V, F, np.array([-1.0, 0, 0]), np.array([blade_end, 0, 0]))
    hi_v, hi_f, _ = slice_faces_plane(V, F, np.array([1.0, 0, 0]), np.array([blade_end, 0, 0]))
    cuts = np.arange(step, blade_end - 1e-6, step)
    parts = [(hi_v, hi_f)]
    edges = [0.0] + list(cuts) + [blade_end]
    for a, b in zip(edges[:-1], edges[1:]):
        v1, f1 = (slice_faces_plane(lo_v, lo_f, np.array([1.0, 0, 0]), np.array([a, 0, 0]))[:2] if a > 0 else (lo_v, lo_f))
        if len(f1) == 0: continue
        v2, f2, _ = slice_faces_plane(v1, f1, np.array([-1.0, 0, 0]), np.array([b, 0, 0]))
        if len(f2): parts.append((v2, f2))
    out = trimesh.util.concatenate([trimesh.Trimesh(v, f, process=False) for v, f in parts])
    out.merge_vertices(merge_tex=True, merge_norm=True)
    out.update_faces(out.nondegenerate_faces())
    out.remove_unreferenced_vertices()
    return out


def corner_normals(mesh, crease=CREASE):
    """Per face corner: the area-weighted mean of the neighbours' face normals within `crease` degrees (sharp past it)."""
    F, fn, area = mesh.faces, mesh.face_normals, mesh.area_faces
    cosc = math.cos(math.radians(crease))
    at = [[] for _ in range(len(mesh.vertices))]
    for fi, f in enumerate(F):
        for c in f: at[c].append(fi)
    out = np.zeros((len(F), 3, 3))
    for fi, f in enumerate(F):
        n0 = fn[fi]
        for ci, c in enumerate(f):
            nb = np.array(at[c])
            sel = nb[(fn[nb] @ n0) >= cosc]
            acc = (fn[sel] * area[sel, None]).sum(0)
            l = np.linalg.norm(acc)
            out[fi, ci] = acc / l if l > 0 else n0
    return out


def pair(mesh, cn, max_span, min_dot=0.80):
    """Triangles into quads the GPU draws as the very same two triangles: for (p,q,r) and (r,q,s) sharing q-r the quad
    (q, s, r, p) is split along q-r. Returns quads as lists of (vertex index, corner normal) and the face pairs."""
    F, fn = mesh.faces, mesh.face_normals
    v = mesh.vertices
    edge = {}
    for fi, f in enumerate(F):
        for i in range(3):
            edge[(int(f[i]), int(f[(i + 1) % 3]))] = (fi, i)
    cand = []
    for (a, b), (fi, i) in edge.items():
        o = edge.get((b, a))
        if o is None or o[0] <= fi: continue
        gi, j = o
        d = float(fn[fi] @ fn[gi])
        if d < min_dot: continue
        t = F[gi][(j + 2) % 3]
        if max(v[F[fi][(i + 2) % 3], 0], v[t, 0], v[a, 0], v[b, 0]) - min(v[F[fi][(i + 2) % 3], 0], v[t, 0], v[a, 0], v[b, 0]) > max_span:
            continue
        cand.append((d, fi, i, gi, j))
    cand.sort(key=lambda c: -c[0])
    used = np.zeros(len(F), bool)
    quads = []
    for d, fi, i, gi, j in cand:
        if used[fi] or used[gi]: continue
        used[fi] = used[gi] = True
        f, g = F[fi], F[gi]
        q, r, p = f[i], f[(i + 1) % 3], f[(i + 2) % 3]      # tri1 = (q, r, p): edge q->r, p opposite
        s = g[(j + 2) % 3]                                   # tri2 = (r, q, s)
        # corner normals: tri1's at q, r, p; tri2's at s
        nq, nr, np_ = cn[fi][i], cn[fi][(i + 1) % 3], cn[fi][(i + 2) % 3]
        ns = cn[gi][(j + 2) % 3]
        quads.append(([int(q), int(s), int(r), int(p)], [nq, ns, nr, np_], fi, gi))
    for fi in range(len(F)):
        if used[fi]: continue
        a, b, c = [int(x) for x in F[fi]]
        quads.append(([a, b, c, c], [cn[fi][0], cn[fi][1], cn[fi][2], cn[fi][2]], fi, fi))
    return quads


def decimate(mesh, faces):
    if len(mesh.faces) <= faces: return mesh
    out = mesh.simplify_quadric_decimation(face_count=faces)
    out.merge_vertices()
    out.update_faces(out.nondegenerate_faces())
    out.remove_unreferenced_vertices()
    return out


class Palette:
    """Colours by where on the sword a face is, as the hand-built giant: steel blade with gold bevels and a glowing
    fuller, gold wings with rubies, a crimson grip, a gold pommel."""
    def __init__(self, mesh, blade_end, guard_lo, guard_hi, pommel_lo):
        v = mesh.vertices
        self.be, self.glo, self.ghi, self.plo = blade_end, guard_lo, guard_hi, pommel_lo
        edges = np.linspace(0, blade_end, 65)
        hw = np.array([np.percentile(np.abs(v[(v[:, 0] >= a) & (v[:, 0] < b), 1]), 90) if ((v[:, 0] >= a) & (v[:, 0] < b)).any() else 0.0
                       for a, b in zip(edges[:-1], edges[1:])])
        self.hw = hw   # smoothed on use
        self.edges = edges

    def half_width(self, s):
        i = np.clip(np.searchsorted(self.edges, s) - 1, 0, len(self.hw) - 1)
        lo, hi = max(0, i - 2), min(len(self.hw), i + 3)
        return max(1e-3, float(np.mean(self.hw[lo:hi])))

    def colour(self, s, w, k, nrm, rough):
        """-> (rgb int, glow)"""
        if s < self.be:
            hw = self.half_width(s)
            t = min(1.0, abs(w) / hw)
            hot = np.array(STEEL_HOT, float); st = np.array(STEEL, float); lo = np.array(STEEL_LO, float)
            body = mix(hot, st, min(1.0, s / 0.22) ** 0.7)
            body = mix(body, lo, max(0.0, (s - 0.45) / 0.18) * 0.55)
            glow = 0.20 + 0.25 * max(0.0, 1 - s / 0.25)
            if t > 0.86:
                return pack(mix(body, (255, 255, 250), 0.55)), glow
            if 0.52 < t <= 0.86:
                return pack(mix(body, hexc(GOLD_TRIM), min(1.0, s / 0.12) * 0.92)), glow + 0.1
            if t < 0.30 and s > 0.27:
                return pack(mix(body, hexc(0xFFE9B0), 0.55)), glow + 0.15
            if rough > 0.35:    # engraved runes: gold
                return pack(mix(body, hexc(GOLD_TRIM), 0.8)), glow + 0.25
            return pack(body), glow
        if s < self.glo:        # the collar
            return GOLD, 0.2
        if s < self.ghi:        # the guard: gold, the bulging middle set with rubies
            if abs(w) < 0.034 and abs(k) > 0.052 and abs(nrm[2]) > 0.55:
                return RUBY, 1.0
            return (GOLD_HI if rough > 0.45 else GOLD), 0.2
        if s < self.plo:        # the grip
            return (CRIMSON_HI if int((s - self.ghi) / 0.0135) % 2 == 0 else CRIMSON), 0.05
        if abs(k) > 0.028 and abs(nrm[2]) > 0.6 and s < 0.99:
            return RUBY, 1.0
        return (GOLD_HI if rough > 0.45 else GOLD), 0.2


def build(mesh, faces, band, max_span, pal_args):
    m = decimate(mesh, faces)
    m = band_blade(m, pal_args[0], band)
    cn = corner_normals(m)
    quads = pair(m, cn, max_span)
    pal = Palette(mesh, *pal_args)
    out = []
    for idx, ns, fi, gi in quads:
        P = [m.vertices[i] for i in idx]
        c = np.mean([m.vertices[i] for i in set(idx)], 0)
        nrm = m.face_normals[fi]
        out.append((P, ns, c, nrm, fi))
    return m, out, pal


def finish(m, quads, pal):
    """Per-quad colour and glow (roughness measured on this mesh)."""
    rough = np.zeros(len(m.faces)); cnt = np.zeros(len(m.faces))
    for (a, b), x in zip(m.face_adjacency, m.face_adjacency_angles):
        rough[a] += x; rough[b] += x; cnt[a] += 1; cnt[b] += 1
    rough /= np.maximum(cnt, 1)
    q, n, rgb, em = [], [], [], []
    for P, ns, c, nrm, fi in quads:
        col, glow = pal.colour(c[0], c[1], c[2], nrm, rough[fi])
        q.append([tuple(p) for p in P]); n.append([tuple(x) for x in ns]); rgb.append(col); em.append(glow)
    return q, n, rgb, em


def f5(x): return ('%.5f' % x).rstrip('0').rstrip('.') or '0'
def f3(x):
    s = ('%.3f' % x).rstrip('0').rstrip('.')
    return '0' if s in ('', '-0') else s


def emit_java(cls, lite, outpath, q, n, rgb, em, extra):
    vals = []
    for verts, ns in zip(q, n):
        for v, nn in zip(verts, ns):
            vals += [f5(v[0]), f5(v[1]), f5(v[2]), f3(nn[0]), f3(nn[1]), f3(nn[2])]
    chunks, cur, size = [], [], 0
    for v in vals:
        if size + len(v) + 1 > 60000:
            chunks.append(' '.join(cur)); cur = []; size = 0
        cur.append(v); size += len(v) + 1
    if cur: chunks.append(' '.join(cur))
    rgbs = ' '.join('%06X' % c for c in rgb)
    ems = ' '.join(f3(e) for e in em)
    assert len(rgbs) < 65000 and len(ems) < 65000, (len(rgbs), len(ems))
    body = ',\n            '.join('"%s"' % c for c in chunks)
    src = f'''package com.trueoneabove.client;

/**
 * The last sword, the giant ({'lighter version, for far off and for phones' if lite else 'fine version, up close'}), as data written by
 * tools/tripo_out.py from an AI-made mesh (tools/assets/giant_sword.glb): quads as four corners, each (s, w, k) then its
 * normal (along s, w, k) for smooth shading, s from the tip (0) to the pommel (1), all as fractions of its length; then
 * each quad's colour and how much it glows.
 */
final class {cls} {{
    private {cls}() {{}}

    static final int N = {len(q)};
    static final String[] Q = {{
            {body}
    }};
    static final String RGB = "{rgbs}";
    static final String E = "{ems}";
{extra}}}
'''
    open(outpath, 'w').write(src)
    print(cls, 'quads', len(q), 'bytes', len(src))


def preview(q, n, rgb, em, out, W=1500, H=760):
    from PIL import Image
    class M: pass
    M.q = [(P, c, e) for P, c, e in zip(q, rgb, em)]
    panels = []
    for yaw, pitch, zoom, centre in ((0.5, 0.35, 1.0, 0.5), (1.45, -0.25, 1.0, 0.5), (0.3, 0.3, 3.0, 0.78)):
        R = rot(yaw, pitch)
        def view(s, w, k, R=R, zoom=zoom, centre=centre):
            p = R @ np.array([w, -(s - centre), k])
            return (np.array([W / 6 + p[0] * H * zoom * 0.95, H / 2 + p[1] * H * zoom * 0.95, -p[2]]),
                    lambda nn, R=R: R @ np.array([nn[1], -nn[0], nn[2]]))
        panels.append(raster_smooth(M, [[np.array(x) for x in ns] for ns in n], W // 3, H, view, None))
    img = np.concatenate(panels, axis=1)
    bg = np.zeros(img.shape[:2] + (3,)); bg[:] = (0.09, 0.1, 0.13)
    rgbim = img[..., :3] * img[..., 3:4] + bg * (1 - img[..., 3:4])
    Image.fromarray((np.clip(rgbim, 0, 1) * 255).astype(np.uint8)).save(out)


if __name__ == '__main__':
    glb = sys.argv[1]
    FINE_FACES = int(sys.argv[5]) if len(sys.argv) > 5 else 5200
    LITE_FACES = int(sys.argv[6]) if len(sys.argv) > 6 else 1500
    BAND_F = float(sys.argv[7]) if len(sys.argv) > 7 else 0.035
    BAND_L = float(sys.argv[8]) if len(sys.argv) > 8 else 0.07
    mesh = load(glb)
    wmax, kmax = measure(mesh)
    print('faces', len(mesh.faces), 'extent', mesh.extents, 'volume', round(mesh.volume, 5))
    # landmarks measured off the profile (see the slice table in the commit message): blade -> collar -> guard -> grip -> pommel
    BLADE_END, COLLAR_END, GUARD_END, GRIP_END = 0.675, 0.70, 0.826, 0.950
    GUARD_MID, POMMEL_MID = 0.76, 0.975
    pal_args = (BLADE_END, COLLAR_END, GUARD_END, GRIP_END)
    # the blade's half width at 129 even steps (a robust 90th percentile per slice), 0 past the blade end
    v = mesh.vertices
    hw = []
    for i in range(129):
        s = i / 128
        if s > BLADE_END: hw.append(0.0); continue
        sel = np.abs(v[(v[:, 0] >= s - 0.012) & (v[:, 0] <= s + 0.012), 1])
        hw.append(float(np.percentile(sel, 90)) if len(sel) else 0.0)
    hw = list(np.convolve(np.pad(hw, 2, mode='edge'), np.ones(5) / 5, mode='valid'))
    hw = [h if i / 128 <= BLADE_END else 0.0 for i, h in enumerate(hw)]
    guard_th = float(np.abs(v[(v[:, 0] > COLLAR_END) & (v[:, 0] < GUARD_END), 2]).max())
    print('guard half thickness', round(guard_th, 4))
    extra = f'''
    /** Where (as a fraction of the length from the tip) the blade ends, the guard's middle and the pommel's; half the guard's thickness. */
    static final float BLADE_END = {BLADE_END}f, GUARD_MID = {GUARD_MID}f, POMMEL_MID = {POMMEL_MID}f, GUARD_TH = {guard_th:.3f}f;
    /** The blade's half width at 129 even steps along the sword. */
    static final String HW = "{' '.join(f5(x) for x in hw)}";
'''
    res = {}
    for name, lite, faces, band, span, out_path in (('fine', False, FINE_FACES, BAND_F, 0.06, sys.argv[2]),
                                                    ('lite', True, LITE_FACES, BAND_L, 0.12, sys.argv[3])):
        m, quads, pal = build(mesh, faces, band, span, pal_args)
        q, n, rgb, em = finish(m, quads, pal)
        spans = [max(p[0] for p in P) - min(p[0] for p in P) for P in q]
        print(name, 'tris', len(m.faces), 'quads', len(q), 'max s span', round(max(spans), 3))
        emit_java('GateGiantLiteData' if lite else 'GateGiantData', lite, out_path, q, n, rgb, em, '' if lite else extra)
        res[name] = (q, n, rgb, em)
    if len(sys.argv) > 4 and sys.argv[4] != '-':
        preview(*res['fine'], sys.argv[4])
        preview(*res['lite'], sys.argv[4].replace('.png', '_lite.png'))
