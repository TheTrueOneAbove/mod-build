# Builds flarial_skin.png (also the JayRSky boss skin): a dark-haired guy in a dark jacket, black shirt and red tie,
# with the Flarial logo's red-on-black corruption eating his left side. Run: python3 -I tools/flarial_skin.py
import random
from PIL import Image
random.seed(7)
S = Image.new('RGBA', (64, 64), (0, 0, 0, 0)); P = S.load()
SKIN, SKIN_S = (214, 160, 128), (184, 130, 104)
HAIR, HAIR_L, HAIR_D = (38, 36, 52), (60, 56, 82), (24, 22, 34)
JACKET, JACKET_L, JACKET_D = (52, 48, 68), (72, 68, 94), (36, 33, 48)
SHIRT, TIE, TIE_D = (22, 22, 26), (205, 30, 40), (140, 18, 26)
PANTS, PANTS_D, SHOE, SOLE = (62, 58, 78), (44, 41, 56), (232, 232, 238), (150, 150, 162)
RED, RED_D, RED_L, VOID, VOID_L = (240, 40, 48), (150, 16, 28), (255, 130, 120), (16, 10, 14), (40, 14, 22)

def jit(c, a=3):
    d = random.randint(-a, a); return tuple(max(0, min(255, v + d)) for v in c[:3]) + (255,)
def faces(u, v, w, h, d):
    return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h),
            'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}
def h2(*k): return random.Random(str(k)).random()  # stable per-pixel hash

def part(box, color, spread, overlay=None):
    """color(face, x, y, w, h) -> clean pixel; spread(face, x, y, w, h) -> 0..1 corruption. Clean pixels next to
    corruption bleed red; heavy corruption also throws glitch pixels onto the overlay layer."""
    for f, (u, v, w, h) in faces(*box).items():
        bad = {(x, y) for x in range(w) for y in range(h)
               if 0.55 * h2(box, f, x, y) + 0.45 * h2(box, f, x // 2, y // 2, 1) < spread(f, x, y, w, h)}
        for x in range(w):
            for y in range(h):
                if (x, y) in bad:
                    r = h2(box, f, x, y, 2)
                    c = RED_L if r < .12 else RED if r < .4 else RED_D if r < .55 else VOID_L if r < .7 else VOID
                else:
                    c = color(f, x, y, w, h)
                    if any((x + dx, y + dy) in bad for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))) and h2(box, f, x, y, 3) < .6:
                        c = tuple((a + b) // 2 for a, b in zip(c, RED_D))
                P[u + x, v + y] = jit(c)
                if overlay and (x, y) in bad and spread(f, x, y, w, h) > .55 and h2(box, f, x, y, 4) < .3:
                    P[u + overlay[0] - box[0] + x, v + overlay[1] - box[1] + y] = jit(RED if h2(box, f, x, y, 5) < .5 else VOID)

# player's left = front x high, back x low, the 'left' face
side = lambda f, x, w: {'front': x / (w - 1), 'back': 1 - x / (w - 1), 'left': 1, 'right': 0}.get(f, x / (w - 1))

def head(f, x, y, w, h):
    if f == 'top': return HAIR_L if (x + y) % 3 == 0 else HAIR
    if f == 'bottom': return SKIN_S
    if f == 'back': return HAIR_D if y == 7 else HAIR
    if f in ('right', 'left'):
        fx = 7 - x if f == 'right' else x  # distance from the face
        return HAIR if y < 3 or fx > 3 or (y < 5 and fx > 1) else SKIN
    if y < 2 or (y == 2 and x not in (2, 3, 6)) or (x in (0, 7) and y < 5): return HAIR_L if y == 1 and x % 3 == 1 else HAIR
    if y == 4 and x in (1, 6): return (240, 240, 245)
    if y == 4 and x == 2: return (40, 40, 70)
    if y == 6 and x in (3, 4): return SKIN_S
    return SKIN
part((0, 0, 8, 8, 8), head, lambda f, x, y, w, h: 0.25 + 0.6 * side(f, x, w) if f == 'front' else side(f, x, w) * 0.85, (32, 0))
P[9, 12], P[10, 12] = (240, 240, 245, 255), (40, 40, 70, 255)  # right eye survives
P[13, 12], P[14, 12] = RED + (255,), RED_L + (255,)  # left eye burned red
for x in range(8):  # hat layer: fringe and side/back hair for volume
    P[40 + x, 8] = jit(HAIR)
    if x in (0, 1, 4, 7): P[40 + x, 9] = jit(HAIR)
    for y in range(8, 11): P[32 + x, y] = P[56 + x, y] = jit(HAIR)

def jacket_body(f, x, y, w, h):
    if f == 'front':
        if x in (3, 4) and y < 9: return TIE_D if y == 1 or x == 4 else TIE
        if 2 <= x <= 5: return SHIRT
        return JACKET_L if x in (1, 6) and y < 4 else JACKET
    return JACKET_D if y == h - 1 else JACKET
part((16, 16, 8, 12, 4), jacket_body, lambda f, x, y, w, h: max(0, side(f, x, w) * 1.3 - 0.75) * (1.1 - 0.5 * y / h), (16, 32))

def arm(f, x, y, w, h):
    if f == 'bottom' or (f != 'top' and y > 8): return SKIN_S if f == 'bottom' or y == 11 else SKIN
    return JACKET_D if y == 8 else JACKET
part((40, 16, 4, 12, 4), arm, lambda *a: 0.03)
part((32, 48, 4, 12, 4), arm, lambda f, x, y, w, h: 0.8 - 0.75 * y / h, (48, 48))  # left arm: almost gone

def leg(f, x, y, w, h):
    if f == 'bottom' or y == 11: return SOLE
    if f != 'top' and y > 8: return SHOE
    return PANTS_D if f == 'front' and x == w - 1 else PANTS
part((0, 16, 4, 12, 4), leg, lambda *a: 0.03)
part((16, 48, 4, 12, 4), leg, lambda f, x, y, w, h: 0 if f == 'right' else max(0, 0.6 - 0.6 * y / h), (0, 48))

assert S.getpixel((13, 12))[:3] == RED and S.getpixel((20, 26))[3] == 255  # red eye; body front filled

# HD: 8px can't carry the logo, so upscale the pixel art and burn in the real logo (tools/flarial_logo.png, from Flarial's client repo)
from PIL import ImageOps, ImageFilter, ImageChops
LOGO_HD = Image.open('tools/flarial_logo.png').convert('RGBA'); LOGO_HD = LOGO_HD.crop(LOGO_HD.getbbox())
def hd(k):
    I = S.resize((64 * k, 64 * k), Image.NEAREST)
    for fx, fy, fw, fh, size in ((16, 8, 8, 8, 6.5), (20, 20, 8, 12, 6.5), (32, 20, 8, 12, 7.5)):  # head side, chest, back
        # work on the face alone so the glow never bleeds into a neighbouring UV face
        F = I.crop((fx * k, fy * k, (fx + fw) * k, (fy + fh) * k))
        L = ImageOps.contain(LOGO_HD, (int(size * k), int(size * k)), Image.LANCZOS)
        a = Image.new('L', F.size); a.paste(L.getchannel('A'), ((F.width - L.width) // 2, int(1.5 * k) if fh > 8 else (F.height - L.height) // 2))
        soot = a.filter(ImageFilter.MaxFilter(2 * (k // 2) + 1)).filter(ImageFilter.GaussianBlur(1.2 * k)).point(lambda p: min(255, p * 2))
        F.alpha_composite(Image.merge('RGBA', (*Image.new('RGB', F.size, VOID).split(), soot.point(lambda p: p * .8))))  # scorched cloth
        F.alpha_composite(Image.merge('RGBA', (*Image.new('RGB', F.size, RED).split(), a.filter(ImageFilter.GaussianBlur(.6 * k)).point(lambda p: p * .7))))  # glow
        lit = Image.new('RGBA', F.size, RED); lit.paste(RED_L, (0, 0, F.width, F.height // 3))  # light top edge like the corruption pixels
        F.alpha_composite(Image.merge('RGBA', (*Image.blend(Image.new('RGBA', F.size, RED), lit, .25).convert('RGB').split(), a)))
        I.paste(F, (fx * k, fy * k))
    return I
hd(2).save('flarial_skin.png')  # 128x128: Bedrock/Flarial takes HD skins
hd(4).save('src/main/resources/resourcepacks/jayrsky_illusioner/assets/illusioner/textures/entity/illusioner.png')  # boss UVs are normalised, any size works
