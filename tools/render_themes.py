#!/usr/bin/env python3
"""Renders the widget backgrounds into res/drawable-nodpi. Needs numpy, scipy and Pillow.

The centre of every picture stays calm because the countdown is drawn over it, and the
subjects sit near the bottom and sides because widgets crop the picture to their shape.
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter, map_coordinates

W, H = 1080, 720
S = 2  # supersampling for vector shapes
Y, X = np.mgrid[0:H, 0:W].astype(np.float32)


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
    for _ in range(count):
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
    a, wave = 1.0, 380.0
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
    img = stars(img, 1, 1500, H * 0.7, 9)
    mx, my = 880, 215
    img = glow(img, mx, my, 150, '8fb0ff', 0.38)
    crescent = disc(mx, my, 56) * (1 - disc(mx - 27, my - 15, 52))
    img = blend(img, 'f4f1df', crescent)
    for i, (base, amp, col) in enumerate([(520, 190, '2b4274'), (590, 160, '1a2c56'), (665, 130, '0a1433')]):
        line = ridge(10 + i, base, amp, 0.6)
        img = blend(img, col, below(line))
        img = blend(img, '5d7cbc', np.exp(-((Y - base - 75) / 45) ** 2) * 0.22)
    return img


def aurora():
    img = vgrad((0, '030b18'), (0.6, '071d30'), (1, '0d3040'))
    img = stars(img, 2, 1100, H * 0.75, 6)
    wobble = noise(3, 300, octaves=3)
    rays = noise(4, 60, sx=0.45, sy=14, octaves=4)
    for base, amp, col, top, k, seed in [(430, 90, '2dffb0', '7a3cff', 0.85, 5), (300, 70, '35d8ff', 'b14cff', 0.5, 9)]:
        line = base + (ridge(seed, 0, amp * 2.2, 0.45))[None, :] + (wobble - 0.5) * 90
        d = line - Y
        body = np.where(d > 0, np.exp(-d / 170), np.exp(-(d / 22) ** 2))
        streak = np.clip((rays - 0.3) * 2.4, 0.12, 1.25)
        mix = np.clip(d / 230, 0, 1)[..., None]
        color = rgb(col) * (1 - mix) + rgb(top) * mix
        img = screen(img, color, gaussian_filter(body * streak * k, 2))
    far = ridge(21, 590, 170, 0.62)
    img = blend(img, '08202b', below(far))
    img = blend(img, '030d13', forest(22, ridge(23, 665, 60), 46, 50, 125))
    return img


def sunset():
    img = vgrad((0, '24144a'), (0.3, '63296b'), (0.55, 'c4496a'), (0.72, 'f57d52'), (0.85, 'ffb460'), (1, 'ffd07a'))
    sx, sy = 800, 505
    img = glow(img, sx, sy, 260, 'ffb25a', 0.6)
    img = glow(img, sx, sy, 110, 'ffe3a0', 0.8)
    img = blend(img, 'fff0c2', disc(sx, sy, 72))
    clouds = noise(31, 130, sx=4.5, sy=0.55)
    band = np.exp(-((Y - 250) / 130) ** 2)
    img = blend(img, 'ff9a7a', np.clip((clouds - 0.54) * 4.5, 0, 1) * band * 0.55)
    for base, amp, col, haze in [(555, 130, 'a8456a', 0.3), (600, 150, '6f2a5c', 0.22), (655, 135, '431a48', 0.12), (710, 110, '21102f', 0)]:
        line = ridge(int(base), base, amp, 0.55)
        img = blend(img, col, below(line))
        img = blend(img, 'ff9f6e', np.exp(-((Y - base - 55) / 35) ** 2) * haze)
    return img


def ocean():
    hz = 468
    img = vgrad((0, '031a33'), (0.45, '0b4a6e'), (hz / H, '4fb3bd'), (1, '4fb3bd'))
    img = stars(img, 41, 500, H * 0.4, 3)
    mx, my = 830, 270
    img = glow(img, mx, my, 190, 'bff8ff', 0.4)
    img = blend(img, 'f2fffb', disc(mx, my, 48))
    clouds = noise(42, 110, sx=5, sy=0.5)
    img = blend(img, '9adbe0', np.clip((clouds - 0.56) * 4, 0, 1) * np.exp(-((Y - 390) / 60) ** 2) * 0.45)
    sea = np.clip(Y - hz + 0.5, 0, 1)
    depth = np.clip((Y - hz) / (H - hz), 0, 1)
    water = rgb('16708a') * (1 - depth[..., None] ** 0.6) + rgb('02131f') * depth[..., None] ** 0.6
    img = img * (1 - sea[..., None]) + water * sea[..., None]
    persp = (Y - hz + 6).clip(6)
    u = (X - W / 2) / persp * 120 + W / 2
    v = np.log(persp) * 420
    rough = noise(43, 90, sx=2.6, sy=0.5, octaves=4)
    ripples = map_coordinates(rough, [v % (H - 1), u % (W - 1)], order=1)
    img = screen(img, '6fd0d8', np.clip((ripples - 0.55) * 3, 0, 1) * sea * 0.3)
    path = np.exp(-((X - mx) / (18 + (Y - hz).clip(0) * 0.55)) ** 2)
    img = screen(img, 'e9fffb', np.clip((ripples - 0.46) * 6, 0, 1) * path * sea * 0.95)
    img = screen(img, 'bff5f2', np.exp(-((Y - hz) / 5) ** 2) * 0.35)
    return img


def emerald():
    img = vgrad((0, '06221d'), (0.4, '17513f'), (0.75, '6fa37a'), (1, '8dbb8a'))
    img = glow(img, 850, 170, 260, 'e9ffc4', 0.45)
    fog = noise(51, 220, sx=3, sy=0.8)
    layers = [(470, 70, 40, 80, '4d8564'), (540, 56, 60, 120, '2f6a4d'), (615, 40, 90, 165, '174a37'), (705, 26, 130, 250, '062118')]
    for i, (base, count, hmin, hmax, col) in enumerate(layers):
        img = blend(img, col, forest(52 + i, ridge(60 + i, base, 80), count, hmin, hmax))
        if i < 3:
            img = blend(img, 'a9cfa4', np.exp(-((Y - base - 25) / 42) ** 2) * (0.25 + fog * 0.55))
    r = np.random.default_rng(58)
    for _ in range(45):
        x, y = r.uniform(0, W), r.uniform(430, 700)
        img = glow(img, x, y, r.uniform(3, 7), 'eaff8a', r.uniform(0.4, 0.95))
    return img


def galaxy():
    img = vgrad((0, '07061a'), (1, '120a2b'))
    a = math.radians(-24)
    du = (X - W * 0.6) * math.cos(a) + (Y - H * 0.55) * math.sin(a)
    dv = -(X - W * 0.6) * math.sin(a) + (Y - H * 0.55) * math.cos(a)
    band = np.exp(-(dv / 150) ** 2)
    n1, n2, n3 = noise(61, 190, octaves=6), noise(62, 120, octaves=6), noise(63, 75, octaves=6)
    img = screen(img, '6b3fd1', band * np.clip((n1 - 0.32) * 2.2, 0, 1) * 0.85)
    img = screen(img, 'e0559d', np.exp(-(dv / 95) ** 2) * np.clip((n2 - 0.45) * 3, 0, 1) * 0.75)
    img = screen(img, '39a7e8', np.exp(-((dv + 90) / 120) ** 2) * np.clip((n1[::-1, ::-1] - 0.48) * 3, 0, 1) * 0.6)
    core = np.exp(-(du / 260) ** 2 - (dv / 70) ** 2)
    img = screen(img, 'ffd9b8', core * (0.35 + n3 * 0.55))
    dust = np.clip((n3 - 0.5) * 4, 0, 1) * np.exp(-((dv - 10) / 45) ** 2)
    img = blend(img, '150a22', dust * 0.8)
    img = stars(img, 64, 2600, H, 14)
    r = np.random.default_rng(65)
    dense = np.zeros((H, W), np.float32)
    ys, xs = r.integers(0, H, 26000), r.integers(0, W, 26000)
    dense[ys, xs] = r.random(26000)
    return screen(img, 'f6e9ff', gaussian_filter(dense, 0.5) * band * 1.5)


def minimal():
    img = vgrad((0, 'fbfcfe'), (1, 'e3e9f4'))
    for x, y, radius, col, shade in [(1010, 90, 250, 'c3d3f5', 0.9), (70, 700, 300, 'f6d5cc', 0.85), (930, 760, 210, 'd6cdf3', 0.8)]:
        img = blend(img, '42557f', gaussian_filter(disc(x - 10, y + 22, radius), 28) * 0.13)
        lit = np.clip(((X - x) + (y - Y)) / (radius * 2) + 0.5, 0, 1)[..., None]
        color = rgb(col) * (1 - lit * 0.55) + lit * 0.55
        a = (disc(x, y, radius) * shade)[..., None]
        img = img * (1 - a) + color * a
    return img


def new_year():
    img = vgrad((0, '040b22'), (0.5, '0e2a5c'), (0.82, '3a6ea8'), (1, '6c9ccb'))
    img = stars(img, 71, 900, H * 0.6, 7)
    r = np.random.default_rng(72)
    for x, y, col, size in [(175, 150, 'ffd27a', 92), (915, 120, 'ff86a8', 76), (740, 62, '8fe0ff', 48)]:
        burst = np.zeros((H, W), np.float32)
        rays = 38
        for k in range(rays):
            ang = 2 * math.pi * k / rays + r.uniform(-0.05, 0.05)
            reach = size * (r.uniform(0.85, 1.05) if k % 2 == 0 else r.uniform(0.5, 0.68))
            for t in np.linspace(0.38, 1, 120):
                px = int(x + math.cos(ang) * reach * t)
                py = int(y + math.sin(ang) * reach * t + t ** 3 * 18)
                if 0 <= px < W and 0 <= py < H:
                    burst[py, px] = max(burst[py, px], ((t - 0.38) / 0.62) ** 1.6)
            ex, ey = int(x + math.cos(ang) * reach), int(y + math.sin(ang) * reach + 18)
            if 1 <= ex < W - 1 and 1 <= ey < H - 1:
                burst[ey - 1:ey + 2, ex - 1:ex + 2] = 1.3
        img = screen(img, col, gaussian_filter(burst, 0.6) * 1.7 + gaussian_filter(burst, 6) * 1.6)
        img = glow(img, x, y, 9, 'ffffff', 0.7)
        img = glow(img, x, y, size * 0.8, col, 0.16)
    img = blend(img, '2b5288', forest(73, ridge(74, 605, 70), 64, 25, 70))

    def snowfield(img, line, light, dark, seed):
        mask = below(line)
        t = np.clip((Y - line[None, :]) / 150, 0, 1)[..., None]
        color = rgb(light) * (1 - t) + rgb(dark) * t + (noise(seed, 90)[..., None] - 0.5) * 0.09
        return img * (1 - mask[..., None]) + color * mask[..., None]

    img = snowfield(img, ridge(75, 632, 55, 0.4), 'a9c8ec', '3f649c', 1)

    # Cottage with warm windows.
    hx, hy = 150, 668
    img = glow(img, hx, hy - 25, 100, 'ffa53d', 0.45)

    def poly(*pts):
        return shape(lambda d, s: d.polygon([(x * s, y * s) for x, y in pts], fill=255))
    img = blend(img, '241d33', poly((hx - 62, hy - 52), (hx + 62, hy - 52), (hx + 62, hy + 14), (hx - 62, hy + 14)))
    img = blend(img, '241d33', poly((hx + 26, hy - 112), (hx + 45, hy - 112), (hx + 45, hy - 70), (hx + 26, hy - 70)))
    img = blend(img, 'eaf4ff', poly((hx - 82, hy - 48), (hx, hy - 110), (hx + 82, hy - 48), (hx + 72, hy - 39), (hx, hy - 93), (hx - 72, hy - 39)))
    img = blend(img, '33284a', poly((hx - 70, hy - 40), (hx, hy - 93), (hx + 70, hy - 40)))
    for wx, wy, ww, wh in [(-44, -30, 26, 24), (18, -30, 26, 24), (-9, -20, 18, 34), (-8, -66, 16, 16)]:
        pane = poly((hx + wx, hy + wy), (hx + wx + ww, hy + wy), (hx + wx + ww, hy + wy + wh), (hx + wx, hy + wy + wh))
        img = screen(img, 'ff9c2e', gaussian_filter(pane, 7) * 0.9)
        img = blend(img, 'ffdc84', pane)
        img = blend(img, '5a3420', poly((hx + wx + ww / 2 - 1.5, hy + wy), (hx + wx + ww / 2 + 1.5, hy + wy),
                                       (hx + wx + ww / 2 + 1.5, hy + wy + wh), (hx + wx + ww / 2 - 1.5, hy + wy + wh)))

    img = snowfield(img, ridge(76, 692, 35, 0.4), 'd8e9fc', '6f93c6', 2)

    def fir(img, x, ground, height, seed, dark):
        body = shape(lambda d, s: pine(d, s, x, ground, height, height * 0.56, np.random.default_rng(seed)))
        caps = shape(lambda d, s: pine(d, s, x, ground, height, height * 0.56, np.random.default_rng(seed), True))
        img = blend(img, '16335c', gaussian_filter(np.roll(body, 14, axis=1), 12) * 0.25)
        img = blend(img, dark, body)
        return blend(img, 'cfe4fb', caps * body.clip(0, 1) * 0.92)

    for x, ground, height, seed in [(40, 718, 250, 81), (262, 700, 125, 82), (335, 706, 85, 83),
                                    (770, 702, 115, 84), (1048, 712, 215, 85)]:
        img = fir(img, x, ground, height, seed, '0c2d3c')

    # The decorated tree: garlands, baubles and a star.
    tx, ground, th = 925, 716, 340
    img = glow(img, tx, ground - th * 0.45, 190, 'ffb45c', 0.2)
    img = fir(img, tx, ground, th, 86, '0a3a36')
    bulbs = []
    for row, level in enumerate([0.24, 0.40, 0.57, 0.74]):
        y = ground - th + th * level
        half = th * 0.56 * 0.5 * (0.1 + 0.9 * level) * 0.82
        for t in np.linspace(-1, 1, int(5 + level * 9)):
            bulbs.append((tx + t * half, y + (1 - t * t) * 20 + t * 9, row))
    for i, (x, y, row) in enumerate(bulbs):
        col = ['ffd36b', 'ff6b6b', '7fd8ff', 'ffd36b', 'b9ff9a'][(i + row) % 5]
        img = glow(img, x, y, 11, col, 0.75)
        img = blend(img, col, disc(x, y, 4.2))
        img = blend(img, 'ffffff', disc(x - 1, y - 1, 1.6))
    sx, sy = tx, ground - th - 6

    def star(d, s):
        pts = []
        for k in range(10):
            ang, rad = -math.pi / 2 + k * math.pi / 5, 28 if k % 2 == 0 else 12
            pts.append(((sx + math.cos(ang) * rad) * s, (sy + math.sin(ang) * rad) * s))
        d.polygon(pts, fill=255)
    img = glow(img, sx, sy, 46, 'ffd96b', 0.8)
    img = blend(img, 'ffe79a', shape(star))

    for count, rmin, rmax, blur, alpha in [(520, 0.8, 2.0, 0.4, 0.75), (90, 2.2, 4, 1.2, 0.7), (16, 6, 12, 4, 0.45)]:
        pts = [(r.uniform(0, W), r.uniform(0, H), r.uniform(rmin, rmax)) for _ in range(count)]
        flakes = shape(lambda d, s: [d.ellipse([(x - q) * s, (y - q) * s, (x + q) * s, (y + q) * s], fill=255)
                                     for x, y, q in pts], blur)
        img = blend(img, 'f4f9ff', flakes * alpha)
    return img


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
    img = screen(img, atmosphere, np.exp(-((dist - 1).clip(0) * radius / 26)) * rim * (1 - mask) * 0.85)
    img = blend(img, surface * shade, mask)
    return screen(img, atmosphere, mask * np.clip(dist, 0, 1) ** 7 * rim * 0.9)


def space():
    img = vgrad((0, '03040f'), (1, '0b0a22'))
    n1, n2 = noise(91, 260, octaves=6), noise(92, 150, octaves=6)
    img = screen(img, '4b2a9a', np.clip((n1 - 0.42) * 2.4, 0, 1) * np.exp(-((X - 180) / 430) ** 2) * 0.6)
    img = screen(img, '0f7d93', np.clip((n2 - 0.46) * 2.6, 0, 1) * np.exp(-((Y - 80) / 260) ** 2) * 0.45)
    img = stars(img, 93, 2300, H, 13)

    # Ringed giant, with the ring split so it passes behind and in front of the planet.
    cx, cy, radius = 905, 600, 205
    tilt = math.radians(-17)
    u = (X - cx) * math.cos(tilt) + (Y - cy) * math.sin(tilt)
    v = -(X - cx) * math.sin(tilt) + (Y - cy) * math.cos(tilt)
    q = np.hypot(u, v / 0.27) / radius
    ring = np.clip((q - 1.28) * 40, 0, 1) * np.clip((2.02 - q) * 40, 0, 1)
    grooves = 0.62 + 0.38 * np.sin(q * 61) * np.sin(q * 23 + 1)
    gap = 1 - 0.85 * np.exp(-((q - 1.70) / 0.022) ** 2)
    alpha = ring * grooves * gap * 0.9
    t = np.clip((q - 1.28) / 0.74, 0, 1)[..., None]
    color = rgb('f3cfa8') * (1 - t) + rgb('8f7bd6') * t
    behind = alpha * (v < 0)
    img = img * (1 - behind[..., None]) + color * behind[..., None]
    img = planet(img, cx, cy, radius, (-0.75, -0.55, 0.45), ('6c3f9e', 'f0a17c'), 13, 94, '9fb8ff')
    front = alpha * (v >= 0)
    img = img * (1 - front[..., None]) + color * front[..., None]

    img = planet(img, 150, 150, 52, (0.8, 0.35, 0.45), ('5a5f78', 'c9ccd8'), 3, 95, '8fa4d8')
    return img


def sakura():
    img = vgrad((0, 'ffd9e8'), (0.55, 'ffeef3'), (1, 'f8c3d6'))
    img = glow(img, 540, 330, 420, 'ffffff', 0.55)
    r = np.random.default_rng(101)
    for _ in range(26):
        x, y, q = r.uniform(0, W), r.uniform(0, H), r.uniform(20, 55)
        img = blend(img, 'ffffff' if r.random() < 0.6 else 'f59abd', gaussian_filter(disc(x, y, q), 12) * 0.35)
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

    grow(1125, 15, math.radians(163), 140, 21, 3)
    grow(-30, 705, math.radians(-18), 115, 15, 2)

    def wood(d, s):
        for x1, y1, x2, y2, w in segments:
            d.line([x1 * s, y1 * s, x2 * s, y2 * s], fill=255, width=max(2, int(w * s)))
            d.ellipse([(x2 - w / 2) * s, (y2 - w / 2) * s, (x2 + w / 2) * s, (y2 + w / 2) * s], fill=255)
    img = blend(img, '5b2b3c', shape(wood))

    def petal(cx, cy, ang, size, narrow=0.62):
        pts = []
        for t in np.linspace(0, 1, 14):
            w = math.sin(math.pi * t ** 0.8) * size * narrow * 0.72
            pts.append((t * size, w))
        pts = pts[:-1] + [(size * 0.86, 0)] + [(a, -b) for a, b in pts[:-1]][::-1]
        ca, sa = math.cos(ang), math.sin(ang)
        return [((cx + a * ca - b * sa) * S, (cy + a * sa + b * ca) * S) for a, b in pts]

    canvas = Image.new('RGBA', (W * S, H * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(canvas)

    def flower(x, y, size):
        turn = r.uniform(0, 2 * math.pi)
        fill, inner = [((255, 182, 208, 255), (255, 214, 229, 255)), ((246, 141, 180, 255), (255, 184, 208, 255)),
                       ((255, 219, 231, 255), (255, 241, 246, 255))][r.integers(0, 3)]
        for k in range(5):
            a = turn + k * 2 * math.pi / 5
            d.polygon(petal(x, y, a, size), fill=fill, outline=(222, 106, 148, 255))
            d.polygon(petal(x, y, a, size * 0.62, 0.45), fill=inner)
        for k in range(7):
            a = turn + k * 2 * math.pi / 7
            ex, ey = x + math.cos(a) * size * 0.34, y + math.sin(a) * size * 0.34
            d.line([x * S, y * S, ex * S, ey * S], fill=(190, 64, 110, 255), width=2)
            d.ellipse([(ex - 1.8) * S, (ey - 1.8) * S, (ex + 1.8) * S, (ey + 1.8) * S], fill=(255, 196, 90, 255))
        q = size * 0.11
        d.ellipse([(x - q) * S, (y - q) * S, (x + q) * S, (y + q) * S], fill=(200, 70, 118, 255))

    for x, y in tips:
        for _ in range(r.integers(1, 3)):
            flower(x + r.uniform(-24, 24), y + r.uniform(-24, 24), r.uniform(19, 36))
    for _ in range(34):
        d.polygon(petal(r.uniform(0, W), r.uniform(60, H), r.uniform(0, 6.3), r.uniform(10, 22)),
                  fill=(244, 138, 177, int(r.uniform(130, 235))))
    layer = np.asarray(canvas.resize((W, H), Image.LANCZOS), np.float32) / 255
    a = layer[..., 3:]
    return img * (1 - a) + layer[..., :3] * a


THEMES = {0: midnight, 1: aurora, 2: sunset, 3: ocean, 4: emerald, 5: galaxy, 6: minimal,
          7: new_year, 8: space, 10: sakura}


def main():
    out = os.path.join(os.path.dirname(__file__), '..', 'app/src/main/res/drawable-nodpi')
    os.makedirs(out, exist_ok=True)
    dither = np.random.default_rng(0).random((H, W, 1)) - 0.5
    for index in [int(a) for a in sys.argv[1:]] or THEMES:
        img = np.clip(THEMES[index]() * 255 + dither, 0, 255).astype(np.uint8)
        Image.fromarray(img).save(os.path.join(out, f'theme_{index}.jpg'), quality=91)
        print('rendered', index)


if __name__ == '__main__':
    main()
