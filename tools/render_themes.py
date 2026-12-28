#!/usr/bin/env python3
"""Renders the widget backgrounds into res/drawable-nodpi. Needs numpy, scipy and Pillow.

The centre of every picture stays calm because the countdown is drawn over it, and the
subjects sit near the bottom and sides because every picture exists in several shapes (see VARIANTS).
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter, map_coordinates

S = 2  # supersampling for vector shapes
HERE = os.path.dirname(os.path.abspath(__file__))

# One picture per widget shape, so nothing important is cut off: strip, wide, square, tall.
VARIANTS = {'w': (1440, 360), 'm': (1080, 540), 's': (720, 720), 't': (540, 810)}


def canvas_size(w, h):
    """Scenes place things as fractions of W/H and size them in units of U."""
    global W, H, U, X, Y
    W, H, U = w, h, min(w, h) / 720
    Y, X = np.mgrid[0:h, 0:w].astype(np.float32)


canvas_size(*VARIANTS['m'])


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], np.float32) / 255


def vgrad(*stops):
    pos = [p for p, _ in stops]
    cols = np.array([rgb(c) for _, c in stops])
    t = Y / (H - 1)
    return np.dstack([np.interp(t, pos, cols[:, i]) for i in range(3)]).astype(np.float32)


def blend(img, color, alpha):
    a = np.clip(alpha, 0, 1)[..., None]
    c = rgb(color) if isinstance(color, str) else color
    return img * (1 - a) + c * a


def screen(img, color, alpha):
    a = np.clip(alpha, 0, 1)[..., None]
    c = rgb(color) if isinstance(color, str) else color
    return 1 - (1 - img) * (1 - c * a)


def noise(seed, scale, sx=1.0, sy=1.0, octaves=5):
    r = np.random.default_rng(seed)
    total = np.zeros((H, W), np.float32)
    amp, norm = 1.0, 0.0
    for o in range(octaves):
        cell = scale / 2 ** o
        grid = r.random((64, 64)).astype(np.float32)
        coords = np.array([Y / (cell * sy), X / (cell * sx)])
        total += amp * map_coordinates(grid, coords, order=3, mode='grid-wrap')
        norm += amp
        amp *= 0.55
    return total / norm


def glow(img, x, y, radius, color, strength):
    d = np.hypot(X - x, Y - y)
    return screen(img, color, strength * np.exp(-(d / radius) ** 2))


def disc(x, y, r):
    return np.clip(r - np.hypot(X - x, Y - y) + 0.5, 0, 1)


def stars(img, seed, count, horizon=H, bright=8):
    r = np.random.default_rng(seed)
    layer = np.zeros((H, W), np.float32)
    for _ in range(int(count * W * H / 777600)):
        x, y = r.integers(1, W - 2), r.integers(1, max(2, int(horizon)))
        layer[y, x] = r.random() ** 3 * 2.2 + 0.15
    img = screen(img, 'ffffff', gaussian_filter(layer, 0.7) * 2.2)
    for _ in range(bright):
        x, y = r.integers(0, W), r.integers(0, int(horizon * 0.8))
        dx, dy = np.abs(X - x), np.abs(Y - y)
        flare = np.exp(-dx / 7 - dy / 0.8) + np.exp(-dy / 7 - dx / 0.8) + np.exp(-(dx ** 2 + dy ** 2) / 5)
        img = screen(img, 'e8f0ff', flare * 0.75 + np.exp(-(dx ** 2 + dy ** 2) / 260) * 0.18)
    return img


def shape(draw_fn, blur=0):
    """Antialiased mask from PIL drawing; draw_fn receives the draw object and the scale."""
    m = Image.new('L', (W * S, H * S), 0)
    draw_fn(ImageDraw.Draw(m), S)
    a = np.asarray(m.resize((W, H), Image.LANCZOS), np.float32) / 255
    return gaussian_filter(a, blur) if blur else a


def ridge(seed, base, amp, rough=0.55):
    r = np.random.default_rng(seed)
    x = np.arange(W)
    y = np.zeros(W)
    a, wave = 1.0, 520.0 * U + 80
    for _ in range(7):
        pts = r.random(int(W / wave) + 4)
        i = x / wave + r.random()
        k = i.astype(int)
        f = i - k
        f = f * f * (3 - 2 * f)
        y += a * (pts[k] * (1 - f) + pts[k + 1] * f - 0.5)
        a *= rough
        wave /= 2.1
    return base + y * amp


def below(line):
    return np.clip(Y - line[None, :] + 0.5, 0, 1)


def pine(d, s, x, ground, height, width, r, snow=False):
    """A fir with ragged, drooping tiers. With snow=True draws only the snow on the tiers."""
    tiers = 9
    for i in range(tiers):
        t = i / (tiers - 1)
        top = ground - height + height * 0.83 * t - height * 0.03
        half = width * (0.10 + 0.90 * t ** 0.9) / 2
        depth = height * 0.19
        left, right = [], []
        for k in range(1, 7):
            u = k / 6
            jag = (k % 2) * depth * 0.16 + r.uniform(-0.04, 0.04) * depth
            py = top + depth * u ** 1.5 + jag
            left.append((x - half * u * r.uniform(0.9, 1.08), py))
            right.append((x + half * u * r.uniform(0.9, 1.08), py))
        if snow:
            for side in (left, right):
                upper = [(x, top)] + side
                lower = [(px, py + depth * 0.16 * (1 - k / 7)) for k, (px, py) in enumerate(upper)]
                d.polygon([(px * s, py * s) for px, py in upper + lower[::-1]], fill=255)
        else:
            hem = [(x + half * 0.35, top + depth * 0.82), (x, top + depth * 1.02), (x - half * 0.35, top + depth * 0.82)]
            d.polygon([(px * s, py * s) for px, py in [(x, top)] + right + hem + left[::-1]], fill=255)
    if not snow:
        d.rectangle([(x - width * 0.035) * s, (ground - height * 0.12) * s,
                     (x + width * 0.035) * s, (ground + 4) * s], fill=255)


def forest(seed, line, count, hmin, hmax):
    r = np.random.default_rng(seed)

    def draw(d, s):
        for x in np.linspace(-20, W + 20, count) + r.uniform(-14, 14, count):
            h = r.uniform(hmin, hmax)
            pine(d, s, x, line[int(np.clip(x, 0, W - 1))] + 8, h, h * r.uniform(0.38, 0.5), r)
    return np.maximum(shape(draw), below(line + 6))


def midnight():
    img = vgrad((0, '050a1c'), (0.55, '12214a'), (1, '33508a'))
    img = stars(img, 1, 1500, H * 0.7, 7)
    mx, my = W * 0.84, H * 0.24
    img = glow(img, mx, my, 170 * U, '8fb0ff', 0.38)
    crescent = disc(mx, my, 66 * U) * (1 - disc(mx - 32 * U, my - 18 * U, 61 * U))
    img = blend(img, 'f4f1df', crescent)
    for i, (base, amp, col) in enumerate([(0.72, 0.22, '2b4274'), (0.82, 0.19, '1a2c56'), (0.92, 0.15, '0a1433')]):
        line = ridge(10 + i, H * base, H * amp, 0.6)
        img = blend(img, col, below(line))
        img = blend(img, '5d7cbc', np.exp(-((Y - H * base - H * 0.1) / (H * 0.06)) ** 2) * 0.22)
    return img


def aurora():
    img = vgrad((0, '030b18'), (0.6, '071d30'), (1, '0d3040'))
    img = stars(img, 2, 1100, H * 0.75, 5)
    wobble = noise(3, 300, octaves=3)
    rays = noise(4, 60 * U + 12, sx=0.45, sy=14, octaves=4)
    for base, amp, col, top, k, seed in [(0.6, 0.13, '2dffb0', '7a3cff', 0.85, 5), (0.42, 0.1, '35d8ff', 'b14cff', 0.5, 9)]:
        line = H * base + (ridge(seed, 0, H * amp * 2.2, 0.45))[None, :] + (wobble - 0.5) * H * 0.12
        d = line - Y
        body = np.where(d > 0, np.exp(-d / (H * 0.23)), np.exp(-(d / (H * 0.03)) ** 2))
        streak = np.clip((rays - 0.3) * 2.4, 0.12, 1.25)
        mix = np.clip(d / (H * 0.32), 0, 1)[..., None]
        color = rgb(col) * (1 - mix) + rgb(top) * mix
        img = screen(img, color, gaussian_filter(body * streak * k, 2))
    img = blend(img, '08202b', below(ridge(21, H * 0.82, H * 0.23, 0.62)))
    return blend(img, '030d13', forest(22, ridge(23, H * 0.93, H * 0.07), int(W / (23 * U + 4)), H * 0.07, H * 0.18))


def sunset():
    img = vgrad((0, '24144a'), (0.3, '63296b'), (0.55, 'c4496a'), (0.72, 'f57d52'), (0.85, 'ffb460'), (1, 'ffd07a'))
    sx, sy = W * 0.76, H * 0.68
    img = glow(img, sx, sy, 300 * U, 'ffb25a', 0.6)
    img = glow(img, sx, sy, 130 * U, 'ffe3a0', 0.8)
    img = blend(img, 'fff0c2', disc(sx, sy, 86 * U))
    clouds = noise(31, 130 * U + 30, sx=4.5, sy=0.55)
    band = np.exp(-((Y - H * 0.34) / (H * 0.18)) ** 2)
    img = blend(img, 'ff9a7a', np.clip((clouds - 0.54) * 4.5, 0, 1) * band * 0.55)
    for seed, base, amp, col, haze in [(555, 0.77, 0.18, 'a8456a', 0.3), (600, 0.83, 0.2, '6f2a5c', 0.22),
                                       (655, 0.9, 0.18, '431a48', 0.12), (710, 0.98, 0.14, '21102f', 0)]:
        img = blend(img, col, below(ridge(seed, H * base, H * amp, 0.55)))
        img = blend(img, 'ff9f6e', np.exp(-((Y - H * base - H * 0.08) / (H * 0.05)) ** 2) * haze)
    return img


def ocean():
    hz = H * 0.66
    img = vgrad((0, '031a33'), (0.45, '0b4a6e'), (0.66, '4fb3bd'), (1, '4fb3bd'))
    img = stars(img, 41, 500, H * 0.4, 3)
    mx, my = W * 0.79, H * 0.32
    img = glow(img, mx, my, 220 * U, 'bff8ff', 0.4)
    img = blend(img, 'f2fffb', disc(mx, my, 58 * U))
    sea = np.clip(Y - hz + 0.5, 0, 1)
    depth = np.clip((Y - hz) / (H - hz), 0, 1)[..., None] ** 0.6
    img = img * (1 - sea[..., None]) + (rgb('16708a') * (1 - depth) + rgb('02131f') * depth) * sea[..., None]
    persp = (Y - hz + 6).clip(6)
    u = (X - W / 2) / persp * 120 + W / 2
    v = np.log(persp) * 420
    rough = noise(43, 90, sx=2.6, sy=0.5, octaves=4)
    ripples = map_coordinates(rough, [v % (H - 1), u % (W - 1)], order=1)
    img = screen(img, '6fd0d8', np.clip((ripples - 0.55) * 3, 0, 1) * sea * 0.3)
    path = np.exp(-((X - mx) / (20 * U + (Y - hz).clip(0) * 0.55)) ** 2)
    img = screen(img, 'e9fffb', np.clip((ripples - 0.46) * 6, 0, 1) * path * sea * 0.95)
    return screen(img, 'bff5f2', np.exp(-((Y - hz) / 5) ** 2) * 0.35)


def emerald():
    img = vgrad((0, '06221d'), (0.4, '17513f'), (0.75, '6fa37a'), (1, '8dbb8a'))
    img = glow(img, W * 0.8, H * 0.2, 320 * U, 'e9ffc4', 0.45)
    fog = noise(51, 220, sx=3, sy=0.8)
    layers = [(0.66, 17, .06, .11, '4d8564'), (0.76, 21, .08, .17, '2f6a4d'), (0.86, 29, .13, .23, '174a37'), (0.98, 44, .18, .34, '062118')]
    for i, (base, gap, hmin, hmax, col) in enumerate(layers):
        img = blend(img, col, forest(52 + i, ridge(60 + i, H * base, H * 0.1), int(W / (gap * U + 4)), H * hmin, H * hmax))
        if i < 3:
            img = blend(img, 'a9cfa4', np.exp(-((Y - H * base - H * 0.03) / (H * 0.06)) ** 2) * (0.25 + fog * 0.55))
    r = np.random.default_rng(58)
    for _ in range(45):
        img = glow(img, r.uniform(0, W), r.uniform(H * 0.6, H * 0.97), r.uniform(3, 7), 'eaff8a', r.uniform(0.4, 0.95))
    return img


def galaxy():
    img = vgrad((0, '07061a'), (1, '120a2b'))
    a = -math.atan2(H * 0.6, W)
    du = (X - W * 0.6) * math.cos(a) + (Y - H * 0.55) * math.sin(a)
    dv = (-(X - W * 0.6) * math.sin(a) + (Y - H * 0.55) * math.cos(a)) / (U * 1.1)
    band = np.exp(-(dv / 150) ** 2)
    n1, n2, n3 = noise(61, 190, octaves=6), noise(62, 120, octaves=6), noise(63, 75, octaves=6)
    img = screen(img, '6b3fd1', band * np.clip((n1 - 0.32) * 2.2, 0, 1) * 0.85)
    img = screen(img, 'e0559d', np.exp(-(dv / 95) ** 2) * np.clip((n2 - 0.45) * 3, 0, 1) * 0.75)
    img = screen(img, '39a7e8', np.exp(-((dv + 90) / 120) ** 2) * np.clip((n1[::-1, ::-1] - 0.48) * 3, 0, 1) * 0.6)
    core = np.exp(-(du / (W * 0.25)) ** 2 - (dv / 70) ** 2)
    img = screen(img, 'ffd9b8', core * (0.35 + n3 * 0.55))
    img = blend(img, '150a22', np.clip((n3 - 0.5) * 4, 0, 1) * np.exp(-((dv - 10) / 45) ** 2) * 0.8)
    img = stars(img, 64, 2600, H, 11)
    r = np.random.default_rng(65)
    dense = np.zeros((H, W), np.float32)
    count = W * H // 30
    dense[r.integers(0, H, count), r.integers(0, W, count)] = r.random(count)
    return screen(img, 'f6e9ff', gaussian_filter(dense, 0.5) * band * 1.5)


def minimal():
    img = vgrad((0, 'fbfcfe'), (1, 'e3e9f4'))
    for fx, fy, radius, col, shade in [(0.94, 0.12, 270, 'c3d3f5', 0.9), (0.05, 0.98, 320, 'f6d5cc', 0.85), (0.86, 1.06, 230, 'd6cdf3', 0.8)]:
        x, y, radius = W * fx, H * fy, radius * U
        img = blend(img, '42557f', gaussian_filter(disc(x - 10 * U, y + 22 * U, radius), 28 * U) * 0.13)
        lit = np.clip(((X - x) + (y - Y)) / (radius * 2) + 0.5, 0, 1)[..., None]
        color = rgb(col) * (1 - lit * 0.55) + lit * 0.55
        a = (disc(x, y, radius) * shade)[..., None]
        img = img * (1 - a) + color * a
    return img


def poly(*pts):
    return shape(lambda d, s: d.polygon([(x * s, y * s) for x, y in pts], fill=255))


def snowfall(img, r, scale=1.0):
    area = W * H / 583200
    for count, rmin, rmax, blur, alpha in [(520, 0.8, 2.0, 0.4, 0.75), (90, 2.2, 4, 1.2, 0.7), (14, 6, 12, 4, 0.45)]:
        pts = [(r.uniform(0, W), r.uniform(0, H), r.uniform(rmin, rmax) * scale) for _ in range(int(count * area))]
        flakes = shape(lambda d, s: [d.ellipse([(x - q) * s, (y - q) * s, (x + q) * s, (y + q) * s], fill=255)
                                     for x, y, q in pts], blur)
        img = blend(img, 'f4f9ff', flakes * alpha)
    return img


def new_year():
    img = vgrad((0, '040b22'), (0.5, '0e2a5c'), (0.82, '3a6ea8'), (1, '6c9ccb'))
    img = stars(img, 71, 900, H * 0.6, 6)
    r = np.random.default_rng(72)
    for fx, fy, col, size in [(0.14, 0.22, 'ffd27a', 110), (0.87, 0.17, 'ff86a8', 92), (0.66, 0.09, '8fe0ff', 58)]:
        x, y, size = W * fx, H * fy, size * U
        burst = np.zeros((H, W), np.float32)
        for k in range(38):
            ang = 2 * math.pi * k / 38 + r.uniform(-0.05, 0.05)
            reach = size * (r.uniform(0.85, 1.05) if k % 2 == 0 else r.uniform(0.5, 0.68))
            for t in np.linspace(0.38, 1, 120):
                px = int(x + math.cos(ang) * reach * t)
                py = int(y + math.sin(ang) * reach * t + t ** 3 * 18 * U)
                if 0 <= px < W and 0 <= py < H:
                    burst[py, px] = max(burst[py, px], ((t - 0.38) / 0.62) ** 1.6)
        img = screen(img, col, gaussian_filter(burst, 0.6) * 1.9 + gaussian_filter(burst, 6 * U + 1) * 1.6)
        img = glow(img, x, y, 10 * U, 'ffffff', 0.7)
    img = blend(img, '2b5288', forest(73, ridge(74, H * 0.85, H * 0.09), int(W / (17 * U + 3)), H * 0.035, H * 0.1))

    def snowfield(img, line, light, dark, seed):
        mask = below(line)
        t = np.clip((Y - line[None, :]) / (H * 0.2), 0, 1)[..., None]
        color = rgb(light) * (1 - t) + rgb(dark) * t + (noise(seed, 90)[..., None] - 0.5) * 0.09
        return img * (1 - mask[..., None]) + color * mask[..., None]

    img = snowfield(img, ridge(75, H * 0.89, H * 0.07, 0.4), 'a9c8ec', '3f649c', 1)

    # Cottage with warm windows, anchored to the lower left corner.
    k = U * 1.05
    hx, hy = 150 * U, H - 62 * U

    def box(x, y, w, h):
        return poly((hx + x * k, hy + y * k), (hx + (x + w) * k, hy + y * k),
                    (hx + (x + w) * k, hy + (y + h) * k), (hx + x * k, hy + (y + h) * k))

    def roof(*pts):
        return poly(*[(hx + x * k, hy + y * k) for x, y in pts])
    img = glow(img, hx, hy - 25 * k, 100 * k, 'ffa53d', 0.45)
    img = blend(img, '241d33', box(-62, -52, 124, 66))
    img = blend(img, '241d33', box(26, -112, 19, 42))
    img = blend(img, 'eaf4ff', roof((-82, -48), (0, -110), (82, -48), (72, -39), (0, -93), (-72, -39)))
    img = blend(img, '33284a', roof((-70, -40), (0, -93), (70, -40)))
    for wx, wy, ww, wh in [(-44, -30, 26, 24), (18, -30, 26, 24), (-9, -20, 18, 34), (-8, -66, 16, 16)]:
        pane = box(wx, wy, ww, wh)
        img = screen(img, 'ff9c2e', gaussian_filter(pane, 7 * U) * 0.9)
        img = blend(img, 'ffdc84', pane)
        img = blend(img, '5a3420', box(wx + ww / 2 - 1.5, wy, 3, wh))

    img = snowfield(img, ridge(76, H - 26 * U, H * 0.045, 0.4), 'd8e9fc', '6f93c6', 2)

    def fir(img, x, ground, height, seed, dark):
        body = shape(lambda d, s: pine(d, s, x, ground, height, height * 0.56, np.random.default_rng(seed)))
        caps = shape(lambda d, s: pine(d, s, x, ground, height, height * 0.56, np.random.default_rng(seed), True))
        img = blend(img, '16335c', gaussian_filter(np.roll(body, int(14 * U), axis=1), 12 * U) * 0.25)
        img = blend(img, dark, body)
        return blend(img, 'cfe4fb', caps * body.clip(0, 1) * 0.92)

    for x, lift, height, seed in [(34 * U, -2, 260, 81), (270 * U, 18, 125, 82), (345 * U, 12, 85, 83),
                                  (W - 300 * U, 14, 115, 84), (W - 30 * U, 6, 220, 85)]:
        img = fir(img, x, H - lift * U, height * U, seed, '0c2d3c')

    # The decorated tree in the lower right corner.
    tx, ground, th = W - 150 * U, H - 4 * U, 350 * U
    img = glow(img, tx, ground - th * 0.45, 190 * U, 'ffb45c', 0.2)
    img = fir(img, tx, ground, th, 86, '0a3a36')
    bulbs = []
    for row, level in enumerate([0.24, 0.40, 0.57, 0.74]):
        y = ground - th + th * level
        half = th * 0.56 * 0.5 * (0.1 + 0.9 * level) * 0.82
        for t in np.linspace(-1, 1, int(5 + level * 9)):
            bulbs.append((tx + t * half, y + ((1 - t * t) * 20 + t * 9) * U, row))
    for i, (x, y, row) in enumerate(bulbs):
        col = ['ffd36b', 'ff6b6b', '7fd8ff', 'ffd36b', 'b9ff9a'][(i + row) % 5]
        img = glow(img, x, y, 12 * U, col, 0.75)
        img = blend(img, col, disc(x, y, 4.6 * U))
        img = blend(img, 'ffffff', disc(x - U, y - U, 1.8 * U))
    sx, sy = tx, ground - th - 6 * U

    def star(d, s):
        pts = []
        for i in range(10):
            ang, rad = -math.pi / 2 + i * math.pi / 5, (30 if i % 2 == 0 else 13) * U
            pts.append(((sx + math.cos(ang) * rad) * s, (sy + math.sin(ang) * rad) * s))
        d.polygon(pts, fill=255)
    img = glow(img, sx, sy, 50 * U, 'ffd96b', 0.8)
    img = blend(img, 'ffe79a', shape(star))
    return snowfall(img, r)


def planet(img, cx, cy, radius, light, base, bands, seed, atmosphere):
    dx, dy = (X - cx) / radius, (Y - cy) / radius
    d2 = dx * dx + dy * dy
    nz = np.sqrt(np.clip(1 - d2, 0, 1))
    lx, ly, lz = np.array(light) / np.linalg.norm(light)
    lambert = np.clip(dx * lx + dy * ly + nz * lz, 0, 1)
    lon = np.arctan2(dx, nz.clip(1e-3))
    lat = np.arcsin(np.clip(dy, -1, 1))
    tex = noise(seed, 140, octaves=6)
    warp = map_coordinates(tex, [((lat + 2) * 190) % (H - 1), ((lon + 3.2) * 160) % (W - 1)], order=1)
    t = np.clip(0.5 + 0.5 * np.sin(lat * bands + (warp - 0.5) * 9), 0, 1) * 0.6 + np.clip((warp - 0.35) * 2, 0, 1) * 0.4
    surface = rgb(base[0]) * (1 - t[..., None]) + rgb(base[1]) * t[..., None]
    shade = (lambert ** 0.9 * 1.1 + 0.045)[..., None]
    mask = disc(cx, cy, radius)
    rim = np.clip(dx * lx + dy * ly + 0.55, 0, 1)
    dist = np.sqrt(d2)
    img = screen(img, atmosphere, np.exp(-((dist - 1).clip(0) * radius / (26 * U))) * rim * (1 - mask) * 0.85)
    img = blend(img, surface * shade, mask)
    return screen(img, atmosphere, mask * np.clip(dist, 0, 1) ** 7 * rim * 0.9)


def space():
    img = vgrad((0, '03040f'), (1, '0b0a22'))
    n1, n2 = noise(91, 260, octaves=6), noise(92, 150, octaves=6)
    img = screen(img, '4b2a9a', np.clip((n1 - 0.42) * 2.4, 0, 1) * np.exp(-((X - W * 0.17) / (W * 0.4)) ** 2) * 0.6)
    img = screen(img, '0f7d93', np.clip((n2 - 0.46) * 2.6, 0, 1) * np.exp(-((Y - H * 0.11) / (H * 0.36)) ** 2) * 0.45)
    img = stars(img, 93, 2300, H, 10)
    cx, cy, radius = W - 190 * U, H - 130 * U, 215 * U
    tilt = math.radians(-17)
    u = (X - cx) * math.cos(tilt) + (Y - cy) * math.sin(tilt)
    v = -(X - cx) * math.sin(tilt) + (Y - cy) * math.cos(tilt)
    q = np.hypot(u, v / 0.27) / radius
    ring = np.clip((q - 1.28) * 40, 0, 1) * np.clip((2.02 - q) * 40, 0, 1)
    grooves = 0.62 + 0.38 * np.sin(q * 61) * np.sin(q * 23 + 1)
    alpha = ring * grooves * (1 - 0.85 * np.exp(-((q - 1.70) / 0.022) ** 2)) * 0.9
    t = np.clip((q - 1.28) / 0.74, 0, 1)[..., None]
    color = rgb('f3cfa8') * (1 - t) + rgb('8f7bd6') * t
    behind = alpha * (v < 0)
    img = img * (1 - behind[..., None]) + color * behind[..., None]
    img = planet(img, cx, cy, radius, (-0.75, -0.55, 0.45), ('6c3f9e', 'f0a17c'), 13, 94, '9fb8ff')
    front = alpha * (v >= 0)
    img = img * (1 - front[..., None]) + color * front[..., None]
    return planet(img, 130 * U + W * 0.03, 130 * U + H * 0.04, 62 * U, (0.8, 0.35, 0.45), ('5a5f78', 'c9ccd8'), 3, 95, '8fa4d8')


def petal(cx, cy, ang, size, narrow=0.62):
    pts = []
    for t in np.linspace(0, 1, 14):
        pts.append((t * size, math.sin(math.pi * t ** 0.8) * size * narrow * 0.72))
    pts = pts[:-1] + [(size * 0.86, 0)] + [(a, -b) for a, b in pts[:-1]][::-1]
    ca, sa = math.cos(ang), math.sin(ang)
    return [((cx + a * ca - b * sa) * S, (cy + a * sa + b * ca) * S) for a, b in pts]


def overlay(img, layer_image):
    layer = np.asarray(layer_image.resize((W, H), Image.LANCZOS), np.float32) / 255
    a = layer[..., 3:]
    return img * (1 - a) + layer[..., :3] * a


def sakura():
    img = vgrad((0, 'ffd9e8'), (0.55, 'ffeef3'), (1, 'f8c3d6'))
    img = glow(img, W * 0.5, H * 0.46, W * 0.4, 'ffffff', 0.55)
    r = np.random.default_rng(101)
    for _ in range(26):
        x, y, q = r.uniform(0, W), r.uniform(0, H), r.uniform(20, 55) * U
        img = blend(img, 'ffffff' if r.random() < 0.6 else 'f59abd', gaussian_filter(disc(x, y, q), 12 * U) * 0.35)
    segments, tips = [], []

    def grow(x, y, ang, length, width, depth):
        for _ in range(3):
            ang += r.uniform(-0.22, 0.22)
            nx, ny = x + math.cos(ang) * length / 3, y + math.sin(ang) * length / 3
            segments.append((x, y, nx, ny, width))
            x, y, width = nx, ny, width * 0.9
            if depth < 3:
                tips.append((x, y))
        if depth > 0:
            for turn in (r.uniform(-0.8, -0.3), r.uniform(0.3, 0.8)):
                grow(x, y, ang + turn, length * r.uniform(0.62, 0.78), width * 0.72, depth - 1)
        else:
            tips.append((x, y))

    k = U * 1.1
    grow(W + 45 * k, 15 * k, math.radians(163), 140 * k, 21 * k, 3)
    grow(-30 * k, H - 15 * k, math.radians(-18), 115 * k, 15 * k, 2)

    def wood(d, s):
        for x1, y1, x2, y2, w in segments:
            d.line([x1 * s, y1 * s, x2 * s, y2 * s], fill=255, width=max(2, int(w * s)))
            d.ellipse([(x2 - w / 2) * s, (y2 - w / 2) * s, (x2 + w / 2) * s, (y2 + w / 2) * s], fill=255)
    img = blend(img, '5b2b3c', shape(wood))
    canvas = Image.new('RGBA', (W * S, H * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)

    def flower(x, y, size):
        turn = r.uniform(0, 2 * math.pi)
        fill, inner = [((255, 182, 208, 255), (255, 214, 229, 255)), ((246, 141, 180, 255), (255, 184, 208, 255)),
                       ((255, 219, 231, 255), (255, 241, 246, 255))][r.integers(0, 3)]
        for i in range(5):
            a = turn + i * 2 * math.pi / 5
            d.polygon(petal(x, y, a, size), fill=fill, outline=(222, 106, 148, 255))
            d.polygon(petal(x, y, a, size * 0.62, 0.45), fill=inner)
        for i in range(7):
            a = turn + i * 2 * math.pi / 7
            ex, ey = x + math.cos(a) * size * 0.34, y + math.sin(a) * size * 0.34
            d.line([x * S, y * S, ex * S, ey * S], fill=(190, 64, 110, 255), width=2)
            q = size * 0.06
            d.ellipse([(ex - q) * S, (ey - q) * S, (ex + q) * S, (ey + q) * S], fill=(255, 196, 90, 255))
        q = size * 0.11
        d.ellipse([(x - q) * S, (y - q) * S, (x + q) * S, (y + q) * S], fill=(200, 70, 118, 255))

    for x, y in tips:
        for _ in range(r.integers(1, 3)):
            flower(x + r.uniform(-24, 24) * k, y + r.uniform(-24, 24) * k, r.uniform(19, 36) * k)
    for _ in range(34):
        d.polygon(petal(r.uniform(0, W), r.uniform(H * 0.08, H), r.uniform(0, 6.3), r.uniform(10, 22) * k),
                  fill=(244, 138, 177, int(r.uniform(130, 235))))
    return overlay(img, canvas)


def photo_scene(name):
    """The hat pictures: the square photo sits to the right (or bottom), with a painted backdrop around it."""
    source = Image.open(os.path.join(HERE, 'assets', name + '.jpg')).convert('RGB')
    side = min(W, H)
    sharp = np.asarray(source.resize((side, side), Image.LANCZOS), np.float32) / 255
    if W == H:
        return sharp
    top = H - side

    def level(f):
        return top + f * side

    def gradient(*stops):
        ys = [level(f) for f, _ in stops]
        cols = np.array([rgb(c) for _, c in stops])
        return np.dstack([np.interp(Y, ys, cols[:, i]) for i in range(3)]).astype(np.float32)

    r = np.random.default_rng(151)
    if name == 'hat_beach':
        img = gradient((0, '3f8fe0'), (0.2, '7fbdf0'), (0.365, 'e4f0f6'), (0.366, '2b86b8'), (0.45, '4fb4c8'), (0.53, 'bfe4e0'))
        clouds = noise(153, 120 * U + 20, sx=2.2, sy=0.8)
        img = blend(img, 'ffffff', np.clip((clouds - 0.52) * 4, 0, 1) * (Y < level(0.34)) * 0.8)
        sparkle = noise(154, 9, sx=3, sy=0.6, octaves=2)
        img = screen(img, 'ffffff', np.clip((sparkle - 0.66) * 5, 0, 1) * np.clip(Y - level(0.37), 0, 1) * 0.7)
        sand = np.clip((Y - level(0.53) - (noise(155, 90) - 0.5) * 30 * U) / 3, 0, 1)
        grain = (noise(156, 60 * U + 10) - 0.5) * 0.3 + (r.random((H, W)) - 0.5) * 0.14
        beach = gradient((0.53, 'f1cf98'), (0.75, 'dca66a'), (1, 'b98250')) + grain[..., None].astype(np.float32)
        img = img * (1 - sand[..., None]) + np.clip(beach, 0, 1) * sand[..., None]
        img = glow(img, 0, level(0.05), side * 0.7, 'fff2cf', 0.6)
    else:
        winter = name == 'hat_winter'
        img = gradient((0, '12151f' if winter else '0d0c11'), (0.55, '495066' if winter else '2a242a'),
                       (1, '6a7288' if winter else '17151a'))
        folds = noise(157, 150 * U + 20, sx=2.4, sy=0.7, octaves=4)
        line = ridge(158, level(0.66), side * 0.05, 0.4)
        floor = gaussian_filter(below(line), 6 * U + 0.5)[..., None]
        light = np.clip((folds - 0.36) * 2.2, 0, 1)[..., None]
        dark, bright = ('6f7890', 'd3d9e8') if winter else ('121015', '6a5a5c')
        ground = rgb(dark) * (1 - light) + rgb(bright) * light
        img = img * (1 - floor) + ground.astype(np.float32) * floor
        if winter:
            img = snowfall(img, r, 0.8)
        else:
            beam = np.exp(-(((X - (Y - top) * 0.55 - side * 0.12) / (side * 0.2)) ** 2))
            img = screen(img, 'ffe4cf', beam * np.clip(1.1 - (Y - top) / side, 0, 1) * 0.5)
            for _ in range(int(60 * W * H / 583200)):
                dot = gaussian_filter(disc(r.uniform(0, W), r.uniform(0, H), r.uniform(2, 9) * U), 2 * U + 0.5)
                img = screen(img, 'ffe9d8', dot * r.uniform(0.1, 0.45))
    ramp = np.clip(np.linspace(0, 1 / 0.28, side), 0, 1)
    ramp = ramp * ramp * (3 - 2 * ramp)
    alpha = np.ones((side, side), np.float32) * (ramp[None, :] if W > H else ramp[:, None])
    a = alpha[..., None]
    img[top:, W - side:] = img[top:, W - side:] * (1 - a) + sharp * a
    return img


def moon_girl():
    """An anime-style girl seen from behind, sitting on a hill and looking at the moon."""
    img = vgrad((0, '0b0b2e'), (0.45, '2a2668'), (0.8, '7a4f9a'), (1, 'd985a8'))
    img = stars(img, 111, 1300, H * 0.8, 9)
    wide = W > H * 1.3
    gx = W * (0.77 if wide else 0.6)
    k = min(W, H) / 720 * (1.12 if wide else 1.0)
    mx, my, mr = gx - 70 * k, H - 390 * k, 205 * k
    img = glow(img, mx, my, mr * 1.9, 'ffc9e6', 0.45)
    face = np.clip(1 - 0.16 * np.clip((noise(112, 70 * U + 10) - 0.45) * 4, 0, 1), 0, 1)[..., None]
    a = disc(mx, my, mr)[..., None]
    img = img * (1 - a) + rgb('fff1e6') * face * a
    clouds = noise(113, 120 * U + 20, sx=5, sy=0.5)
    img = blend(img, 'b77fb8', np.clip((clouds - 0.55) * 4, 0, 1) * np.exp(-((Y - H * 0.7) / (H * 0.1)) ** 2) * 0.6)
    img = blend(img, '2d1d4e', below(ridge(114, H * 0.93, H * 0.09, 0.45)))

    base = H - 72 * k
    hill = base + ((X[0] - gx) / (420 * k)) ** 2 * 70 * k
    ink = '100a22'
    img = blend(img, ink, below(hill))

    def curve(points, steps=18):
        """Smooth closed outline through the points (Catmull-Rom)."""
        out, n = [], len(points)
        for i in range(n):
            p0, p1, p2, p3 = [np.array(points[(i + j - 1) % n], float) for j in range(4)]
            for t in np.linspace(0, 1, steps, endpoint=False):
                out.append(0.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t
                                  + (3 * p1 - p0 - 3 * p2 + p3) * t ** 3))
        return out

    def blob(points):
        pts = curve(points)
        return shape(lambda d, s: d.polygon([((gx + x * k) * s, (base + y * k) * s) for x, y in pts], fill=255))

    skirt = blob([(-30, -100), (30, -100), (62, -52), (104, -4), (70, 16), (0, 10), (-72, 18), (-112, -2), (-66, -50)])
    torso = blob([(-20, -218), (20, -218), (48, -196), (50, -158), (36, -116), (40, -86), (0, -80), (-40, -86),
                  (-34, -116), (-48, -158), (-46, -196)])
    arms = np.maximum(blob([(-44, -196), (-30, -172), (-52, -112), (-80, -48), (-96, -30), (-92, -56), (-70, -124), (-62, -176)]),
                      blob([(44, -196), (30, -172), (52, -112), (74, -50), (92, -32), (90, -58), (68, -124), (60, -176)]))
    neck = blob([(-12, -240), (12, -240), (14, -212), (-14, -212)])
    # Hair: a round head and long locks carried to the left by the wind.
    head = blob([(0, -322), (34, -311), (48, -278), (42, -244), (18, -224), (-18, -224), (-42, -244), (-48, -278), (-34, -311)])
    locks = blob([(-40, -288), (8, -268), (36, -250), (30, -196), (38, -150), (16, -170), (10, -112), (-10, -168),
                  (-34, -132), (-42, -182), (-92, -150), (-78, -192), (-150, -186), (-108, -214), (-190, -238),
                  (-112, -244), (-150, -282), (-84, -274)])
    scarf = np.maximum(blob([(-30, -232), (0, -224), (30, -232), (34, -214), (0, -204), (-34, -214)]),
                       blob([(22, -220), (70, -214), (120, -230), (178, -214), (168, -198), (116, -206), (68, -192), (24, -204)]))
    body = np.clip(skirt + torso + arms + neck + head + locks, 0, 1)
    rim = np.clip(body - np.roll(np.roll(body, int(5 * k) + 1, axis=0), int(2 * k), axis=1), 0, 1)
    img = blend(img, ink, body)
    img = blend(img, 'ffbfe0', rim * 0.85)
    img = blend(img, 'd8486f', scarf)

    # Ribbon in the hair and grass along the hill.
    ribbon = np.maximum(poly((gx + 24 * k, base - 290 * k), (gx + 62 * k, base - 312 * k), (gx + 56 * k, base - 276 * k)),
                        poly((gx + 24 * k, base - 290 * k), (gx + 54 * k, base - 260 * k), (gx + 26 * k, base - 254 * k)))
    img = blend(img, 'e85d86', np.maximum(ribbon, disc(gx + 27 * k, base - 289 * k, 8 * k)))
    r = np.random.default_rng(115)

    def grass(d, s):
        for x in r.uniform(0, W, int(W * 0.8)):
            y = hill[int(x)] + r.uniform(0, 14) * k
            h = r.uniform(8, 26) * k
            d.line([x * s, y * s, (x - h * r.uniform(0.2, 0.7)) * s, (y - h) * s], fill=255, width=max(1, int(1.6 * k * s)))
    img = blend(img, ink, shape(grass))
    canvas = Image.new('RGBA', (W * S, H * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)
    for _ in range(int(46 * W * H / 583200)):
        d.polygon(petal(r.uniform(0, W), r.uniform(H * 0.1, H), r.uniform(0, 6.3), r.uniform(8, 19) * U),
                  fill=(255, 172, 208, int(r.uniform(120, 230))))
    return overlay(img, canvas)


def neon():
    """Synthwave sun over a perspective grid."""
    hz = H * 0.68
    img = vgrad((0, '10052b'), (0.45, '3b0d5e'), (0.68, 'c2247e'), (1, '14032b'))
    img = stars(img, 121, 700, H * 0.45, 5)
    sx, sy, sr = W * 0.5, hz - 60 * U, 190 * U
    img = glow(img, sx, hz, 420 * U, 'ff3d9a', 0.45)
    t = np.clip((Y - (sy - sr)) / (2 * sr), 0, 1)[..., None]
    sun = rgb('ffe66d') * (1 - t) + rgb('ff2d8b') * t
    cut = (Y > sy) & (((Y - sy) % (26 * U + 3)) < (Y - sy) * 0.11)
    a = (disc(sx, sy, sr) * ~cut * np.clip(hz - Y, 0, 1))[..., None]
    img = img * (1 - a) + sun * a
    for seed, amp, col in [(122, 0.2, '2a0a4e'), (123, 0.12, '170633')]:
        line = ridge(seed, hz - H * 0.02, H * amp, 0.55)
        line = line + (hz - line) * np.exp(-((np.arange(W) - sx) / (W * 0.2)) ** 2)
        img = blend(img, col, below(line) * np.clip(hz - Y, 0, 1))
    ground = np.clip(Y - hz + 0.5, 0, 1)
    img = blend(img, '0d0221', ground)
    def grid(d, s):
        y, gap = hz + 7 * U + 2, 7 * U + 2
        while y < H:
            d.line([0, y * s, W * s, y * s], fill=255, width=max(2, int(2.2 * U * s)))
            y, gap = y + gap, gap * 1.32
        for i in range(-24, 25):
            d.line([(W / 2 + i * 26 * U) * s, hz * s, (W / 2 + i * 190 * U) * s, H * s], fill=255, width=max(2, int(2.2 * U * s)))
    lines = shape(grid) * ground * np.clip((Y - hz) / (H * 0.08), 0, 1)
    img = screen(img, '2de2ff', gaussian_filter(lines, 4 * U + 1) * 0.6 + lines * 0.85)
    return screen(img, 'ff5fc0', np.exp(-((Y - hz) / (3 + 3 * U)) ** 2) * 0.9)


def pixel_night():
    """Pixel art: a night city drawn small and enlarged without smoothing."""
    cell = max(3, round(min(W, H) / 120))
    w, h = math.ceil(W / cell), math.ceil(H / cell)
    im = Image.new('RGB', (w, h))
    d = ImageDraw.Draw(im)
    r = np.random.default_rng(131)
    sky = ['0e0b2a', '151142', '1d1857', '282069', '3a2a78', '533282', '753b86', '9c4a86']
    for i, col in enumerate(sky):
        d.rectangle([0, h * i // len(sky), w, h], fill='#' + col)
    for _ in range(w * h // 130):
        d.point((r.integers(0, w), r.integers(0, h // 2 + 1)), fill=['#ffffff', '#9fb4ff', '#ffe9a8'][r.integers(0, 3)])
    u = min(w, h)
    mx, my, mr = int(w * 0.82), int(h * 0.2), max(5, u // 11)
    d.ellipse([mx - mr, my - mr, mx + mr, my + mr], fill='#fff3c4')
    for ox, oy, q in [(-0.3, -0.2, 0.22), (0.3, 0.2, 0.28), (-0.1, 0.45, 0.14)]:
        d.ellipse([mx + (ox - q) * mr, my + (oy - q) * mr, mx + (ox + q) * mr, my + (oy + q) * mr], fill='#e6d69a')
    for col, low, high, lit in [('#2b1f55', 0.18, 0.4, 0.08), ('#150f33', 0.08, 0.3, 0.22)]:
        x = -2
        while x < w:
            bw = int(r.integers(max(5, u // 14), max(9, u // 6)))
            top = h - int(h * r.uniform(low, high))
            d.rectangle([x, top, x + bw, h], fill=col)
            if r.random() < 0.3:
                d.line([x + bw // 2, top - u // 20, x + bw // 2, top], fill=col)
            for wx in range(x + 2, x + bw - 1, 3):
                for wy in range(top + 3, h - 2, 4):
                    if r.random() < lit:
                        d.rectangle([wx, wy, wx, wy + 1], fill=['#ffd166', '#ff9f68', '#8fe3ff'][r.integers(0, 3)])
            x += bw + int(r.integers(0, 2))
    big = im.resize((w * cell, h * cell), Image.NEAREST).crop((0, h * cell - H, W, h * cell))
    return np.asarray(big, np.float32) / 255


def rain():
    """A blurred night street behind a wet window."""
    img = vgrad((0, '07111f'), (0.6, '10263a'), (1, '0a1622'))
    r = np.random.default_rng(141)
    colors = ['ffb45c', 'ff6f91', '6fd3ff', 'ffe08a', '9d8cff']
    for _ in range(int(90 * W * H / 583200) + 20):
        x, y, q = r.uniform(0, W), r.triangular(H * 0.3, H * 0.75, H * 1.05), r.uniform(12, 46) * U
        a = gaussian_filter(disc(x, y, q), 3 * U + 1) * r.uniform(0.15, 0.55)
        img = screen(img, colors[r.integers(0, 5)], a)
    img = gaussian_filter(img, (2.5, 2.5, 0))

    def streaks(d, s):
        for _ in range(int(W * H / 2600)):
            x, y, n = r.uniform(0, W * 1.2), r.uniform(-40, H), r.uniform(10, 34) * U
            d.line([x * s, y * s, (x - n * 0.22) * s, (y + n) * s], fill=int(r.uniform(50, 150)), width=s)
    img = screen(img, 'bcd9ff', shape(streaks) * 0.8)
    for _ in range(int(W * H / 5200)):
        x, y = int(r.uniform(8, W - 8)), int(r.uniform(8, H - 8))
        q = r.uniform(1.5, 7 * U + 1.5) if r.random() < 0.97 else r.uniform(8, 14) * U
        n = int(q) + 3
        ys, xs = slice(max(0, y - n), min(H, y + n)), slice(max(0, x - n), min(W, x + n))
        dx, dy = (X[ys, xs] - x) / q, (Y[ys, xs] - y) / (q * 1.15)
        drop = np.clip((1 - np.hypot(dx, dy)) * q, 0, 1)[..., None]
        lens = img[np.clip(y + q * 3, 0, H - 1).astype(int), x] * 1.25
        shade = lens * np.clip(0.75 + dy * 0.5, 0.35, 1.3)[..., None]
        img[ys, xs] = img[ys, xs] * (1 - drop) + shade * drop
        spark = np.exp(-(((dx + 0.3) / 0.22) ** 2 + ((dy + 0.35) / 0.22) ** 2))[..., None]
        img[ys, xs] = 1 - (1 - img[ys, xs]) * (1 - spark * drop * 0.8)
    return np.clip(img, 0, 1)


THEMES = {0: midnight, 1: aurora, 2: sunset, 3: ocean, 4: emerald, 5: galaxy, 6: minimal,
          7: new_year, 8: space, 10: sakura,
          12: lambda: photo_scene('hat_stage'), 13: lambda: photo_scene('hat_beach'),
          14: lambda: photo_scene('hat_winter'), 15: moon_girl, 16: neon, 17: pixel_night, 18: rain}


def main():
    out = os.path.join(HERE, '..', 'app/src/main/res/drawable-nodpi')
    os.makedirs(out, exist_ok=True)
    for index in [int(a) for a in sys.argv[1:]] or THEMES:
        for suffix, size in VARIANTS.items():
            canvas_size(*size)
            dither = np.random.default_rng(0).random((H, W, 1)) - 0.5
            img = np.clip(THEMES[index]() * 255 + dither, 0, 255).astype(np.uint8)
            Image.fromarray(img).save(os.path.join(out, f'theme_{index}_{suffix}.jpg'), quality=88)
        print('rendered', index, flush=True)


if __name__ == '__main__':
    main()
