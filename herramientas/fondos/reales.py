#!/usr/bin/env python3
"""Da movimiento a las imágenes realistas de Prisma (bucle sin corte).

Uso: python3 reales.py CARPETA_IMAGENES CARPETA_SALIDA [nombre…]
Las imágenes (960 × 2048) se generaron para Prisma con Z-Image-Turbo (Tongyi-MAI, licencia Apache-2.0).
Todo lo que se mueve (humo, lluvia, giro, agua, destellos) se calcula aquí, sin material de terceros.
"""
import subprocess
import sys
import cv2
import numpy as np

W, H, FPS, TAU = 960, 2048, 30, 2 * np.pi
X, Y = np.meshgrid(np.arange(W, dtype=np.float32), np.arange(H, dtype=np.float32))
G = lambda a, s: cv2.GaussianBlur(a, (0, 0), s)
ramp = lambda v, a, b: np.clip((v - a) / (b - a), 0, 1).astype(np.float32)


def poly(pts, soft=3):
    m = np.zeros((H, W), np.float32)
    cv2.fillPoly(m, [np.array(pts, np.int32)], 1.0)
    return G(m, soft) if soft else m


def tile(n, seed):
    a = np.random.RandomState(seed).rand(n, n).astype(np.float32)
    a = (a - a.min()) / (a.max() - a.min())
    return np.pad(a, ((0, 2), (0, 2)), mode='wrap')


def noise(N, sx, sy, ox=0.0, oy=0.0, x=None, y=None):
    """Ruido suave que se repite cada n celdas (0..1)."""
    n = N.shape[0] - 2
    u = ((X if x is None else x) / sx + ox) % n
    v = ((Y if y is None else y) / sy + oy) % n
    fu, fv = np.floor(u), np.floor(v)
    s = lambda f: f * f * (3 - 2 * f)
    return cv2.remap(N, (fu + s(u - fu)).astype(np.float32), (fv + s(v - fv)).astype(np.float32), cv2.INTER_LINEAR)


def warp(I, dx, dy):
    return cv2.remap(I, X + dx, Y + dy, cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT)


def load(d, n):
    return cv2.imread(f'{d}/{n}.png').astype(np.float32) / 255


def col(a, bgr):
    return a[..., None] * np.array(bgr, np.float32)


# --- escenas: cada una devuelve (cuadros, función t -> imagen) ------------------------------

def fogata(d):
    I = load(d, 'fogata')
    b, g, r = cv2.split(I)
    hot = ramp(r, .38, .73) * ramp(r - b, .18, .43)
    hot[Y < 300] = 0
    fl = hot.copy(); fl[Y > 1450] = 0
    fl = G(cv2.dilate(fl, np.ones((25, 25))), 14) * np.clip((1330 - Y) / 330, 0, 1) ** .8
    wat = ramp(Y, 1540, 1630) * G(((np.abs(X - 480) < 330) & (Y > 1540)).astype(np.float32), 40)
    glow = np.clip(G(hot, 150) * 3.5, 0, 1); amp = np.clip((1400 - Y) / 900, 0, 1)
    N1, N2 = tile(32, 1), tile(32, 2); rs = np.random.RandomState(2)
    sp = [(rs.normal(480, 120), rs.randint(1, 3), rs.rand(), rs.uniform(-90, 90), rs.uniform(1.2, 2.6), rs.uniform(.5, 1)) for _ in range(46)]

    def f(t):
        dx = ((noise(N1, 95, 150, 0, t * 32) * 2 - 1) * 20 + (noise(N2, 38, 60, 0, t * 64) * 2 - 1) * 8) * fl * (.35 + amp)
        wx = (np.sin(Y / 9 + TAU * 6 * t + X / 60) * 3.2 + np.sin(Y / 23 - TAU * 4 * t) * 3) * wat
        wy = np.sin(X / 31 + TAU * 4 * t) * 2 * wat
        acc = 0
        for k in range(2):
            ph = (t * 10 + k * .5) % 1
            acc = acc + (1 - abs(2 * ph - 1)) * warp(I, dx + wx, (ph - .5) * 120 * fl * (.4 + amp) + wy)
        fk = .05 * np.sin(TAU * 7 * t) + .035 * np.sin(TAU * 11 * t + 1) + .025 * np.sin(TAU * 17 * t + 2)
        S = np.zeros((H, W), np.float32)
        for x0, c, f0, dr, sz, br in sp:
            q = (t * c * 2 + f0) % 1
            y = 1150 - q * 1050; x = x0 * .6 + 192 + dr * q + 18 * np.sin(TAU * (q * 2 + f0))
            cv2.line(S, (int(x * 8), int(y * 8)), (int((x + dr * .02) * 8), int((y + 12) * 8)), float(br * np.sin(np.pi * q) ** .7), max(1, int(sz)), cv2.LINE_AA, 3)
        return acc * (1 + fk * glow)[..., None] + col(S + G(S, 5) * 1.6, [.10, .45, 1.])
    return 240, f


def cafe(d):
    I = load(d, 'cafe')
    # Fondo sin humo: por filas, con lo que hay a los lados del humo
    top = 752
    side = np.concatenate([I[:top, 40:250], I[:top, 720:920]], 1)
    left, right = G(I[:top, 60:240].mean(1, keepdims=True), 3), G(I[:top, 730:910].mean(1, keepdims=True), 3)
    del side
    k = ramp(X[:top], 150, 820)[..., None]
    bg = left * (1 - k) + right * k
    m = G(((X > 270) & (X < 680) & (Y > 225) & (Y < top)).astype(np.float32), 14)
    m = m[..., None]
    clean = I.copy(); clean[:top] = I[:top] * (1 - m[:top]) + bg * m[:top]
    st = np.zeros((H, W), np.float32)
    st[:top] = np.clip((I[:top] - bg).mean(2) - .006, 0, 1) * m[:top, :, 0]
    # La cima de la taza tapa el nacimiento del humo
    N1, N2 = tile(4, 3), tile(6, 4)
    K = 3

    def f(t):
        acc = np.zeros((H, W), np.float32)
        up = np.clip((760 - Y) / 540, 0, 1)
        bx = (noise(N1, 210, 260, 0, t * 4) - .5) * 120 * up + (noise(N2, 90, 130, 0, t * 6) - .5) * 34 * up
        for j in range(K):
            ph = (t * 2 + j / K) % 1
            grow = .82 + .36 * ph
            sx = (X - 480) / grow + 480 + bx
            sy = 760 - (760 - Y) / grow + (ph - .5) * 190 * np.clip(up * 3, 0, 1)
            a = cv2.remap(st, sx.astype(np.float32), sy.astype(np.float32), cv2.INTER_LINEAR)
            acc += a * np.sin(np.pi * ph) ** 2 * (2 / K) * 1.15
        acc *= ramp(Y, 60, 330) * (Y < top)
        return clean + col(acc, [1.02, 1, .99])
    return 300, f


def vinilo(d):
    I = load(d, 'vinilo')
    # Plano del disco: elipse medida sobre la etiqueta
    cx, cy, ax, ay, rot = 439., 1273., 221., 172., np.radians(6)
    u0, v0 = X - cx, Y - cy
    u = (u0 * np.cos(rot) + v0 * np.sin(rot)) / ax; v = (-u0 * np.sin(rot) + v0 * np.cos(rot)) / ay
    R, A = np.sqrt(u * u + v * v), np.arctan2(v, u)
    arm = poly([(960, 850), (850, 850), (845, 1010), (905, 1030), (800, 1300), (715, 1400), (690, 1500), (715, 1590), (800, 1590), (880, 1420), (880, 1330), (960, 1080)], 5)
    # Al girar, las marcas quietas del vinilo desaparecen: promedio a lo largo de cada surco
    acc, wt = np.zeros_like(I), np.zeros((H, W, 1), np.float32)
    free = (1 - np.clip(arm * 3, 0, 1)) * (R > 1.03) * (R < 2.62)
    for da in np.linspace(-.16, .16, 17):
        a2 = A + da
        px, py = R * np.cos(a2) * ax, R * np.sin(a2) * ay
        mx = (px * np.cos(rot) - py * np.sin(rot) + cx).astype(np.float32); my = (px * np.sin(rot) + py * np.cos(rot) + cy).astype(np.float32)
        w = cv2.remap(free.astype(np.float32), mx, my, cv2.INTER_LINEAR, borderValue=0)[..., None]
        acc += cv2.remap(I, mx, my, cv2.INTER_LINEAR) * w; wt += w
    vin = G((R > 1.12).astype(np.float32) * (R < 2.5), 4) * (1 - np.clip(arm * 1.6, 0, 1))
    J = I * (1 - vin[..., None]) + (acc / np.maximum(wt, 1e-3)) * vin[..., None]
    spin = poly([(405, 1215), (460, 1215), (462, 1290), (400, 1290)], 4)
    lab = G((R < .985).astype(np.float32), 1.2) * (1 - spin)
    red = J * (.96 + .04 * 1); lum = J.mean(2)
    N = tile(24, 5)
    light = np.clip(lum * 5, 0, 1)

    def f(t):
        a = (A - TAU * 4 * t) % TAU
        out = red.copy()
        # Etiqueta: dos arcos crema y un punto, para que el giro se note
        w = .012 / 1
        ring = np.clip(1 - np.abs(R - .80) / w, 0, 1) * ((a % np.pi) < 1.9)
        ring2 = np.clip(1 - np.abs(R - .55) / w, 0, 1) * ((a % np.pi) > 1.5)
        dot = np.clip((.055 - np.hypot(R * np.cos(a) - .66, R * np.sin(a))) / .012, 0, 1)
        ink = (np.clip(ring + ring2 + dot, 0, 1) * lab * .82)[..., None]
        out = out * (1 - ink) + np.array([.62, .80, .90], np.float32) * (lum[..., None] * 1.7 + .12) * ink
        # Vinilo: el brillo tiembla con el alabeo y pasan motas finas
        wob = noise(N, TAU / 6 * 1.0, .9, 0, 0, x=a / TAU * 24 * TAU / 6, y=R) - .5
        fine = noise(N, TAU / 24, .035, 0, 0, x=a, y=R) - .5
        out = out * (1 + (wob * .42 + fine * .30) * vin * light)[..., None]
        return out
    return 216, f


def bateria(d):
    I = load(d, 'bateria')
    u8 = (I * 255).astype(np.uint8); m = np.zeros((H, W), np.uint8)
    cv2.fillPoly(m, [np.array([(631, 898), (668, 902), (668, 924), (633, 921)])], 255)
    cv2.fillPoly(m, [np.array([(465, 1428), (502, 1428), (500, 1446), (465, 1446)])], 255)
    I = cv2.inpaint(u8, m, 5, cv2.INPAINT_TELEA).astype(np.float32) / 255
    lum = I.max(2)
    N1, N2, N3 = tile(4, 6), tile(5, 7), tile(4, 8)
    back = 1 - ramp(G(lum, 2), .10, .34)              # el humo queda detrás de la batería
    beamL = np.exp(-((X + 60 - Y * .10) / 300) ** 2); beamR = np.exp(-((W + 60 - X - Y * .10) / 300) ** 2)
    veil = ramp(Y, 60, 420) * (1 - ramp(Y, 1180, 1500))
    low = ramp(Y, 1150, 1420) * (1 - ramp(Y, 1750, 2040))
    metal = ramp(lum, .35, .8)

    def f(t):
        wx = noise(N3, 260, 260, 0, t * 4) * 1.3
        s = noise(N1, 300, 230, t * 4 + wx, 0) * .6 + noise(N2, 150, 130, -t * 5 + wx, 0) * .4
        s = np.clip((s - .30) * 1.7, 0, 1) ** 1.5
        L = .5 + .5 * np.sin(TAU * t); Rr = .5 + .5 * np.sin(TAU * t + 2.4)
        a = s * back * (veil * .85 + low * .55)
        out = I * (1 + metal * (.16 * np.sin(TAU * 2 * t + X / 90) + .05))[..., None]
        out += col(a * beamL * (.30 + .18 * L), [1., .42, .10]) + col(a * beamR * (.30 + .18 * Rr), [.20, .10, 1.])
        out += col(a * .055, [1, .8, .9])
        return out
    return 300, f


def bateria2(d):
    """La batería con luces de concierto que barren el escenario y humo más denso."""
    I = load(d, 'bateria')
    u8 = (I * 255).astype(np.uint8); m = np.zeros((H, W), np.uint8)
    cv2.fillPoly(m, [np.array([(631, 898), (668, 902), (668, 924), (633, 921)])], 255)
    cv2.fillPoly(m, [np.array([(465, 1428), (502, 1428), (500, 1446), (465, 1446)])], 255)
    I = cv2.inpaint(u8, m, 5, cv2.INPAINT_TELEA).astype(np.float32) / 255
    lum = I.max(2); N1, N2, N3, N4 = tile(4, 6), tile(5, 7), tile(4, 8), tile(9, 9)
    kit = np.zeros((H, W), np.uint8)
    for e in (((485, 1265), (205, 208), 0), ((228, 1088), (138, 128), 0), ((601, 920), (104, 88), 0), ((622, 1030), (110, 52), 0), ((231, 828), (178, 46), 12), ((791, 751), (134, 22), -7), ((821, 898), (116, 14), 0)):
        cv2.ellipse(kit, tuple(int(v) for v in e[0]), e[1], e[2], 0, 360, 255, -1)
    kit = G(kit.astype(np.float32) / 255, 5); back = (1 - kit) * (1 - ramp(G(lum, 2), .16, .42) * .8)
    floor = ramp(Y, 1185, 1240); air = 1 - ramp(Y, 1130, 1215)
    B, C, R_ = (1., .38, .08), (.95, .80, .20), (.16, .10, 1.)
    M, A = (.85, .15, .85), (.20, .55, 1.)
    # origen x, ángulo, barrido, vueltas, fase, ancho, color, fuerza
    beams = [(60, .22, .30, 1, .00, .050, B, .75), (250, .02, .34, 2, .30, .034, C, .50), (480, .00, .40, 1, .55, .042, M, .55), (710, -.02, .34, 2, .80, .034, A, .50), (900, -.22, .30, 1, .45, .050, R_, .85)]
    metal = ramp(lum, .30, .75)

    def f(t):
        wx = noise(N3, 260, 260, 0, t * 4) * 1.3
        s = noise(N1, 300, 230, t * 4 + wx, 0) * .6 + noise(N2, 150, 130, -t * 5 + wx, 0) * .4
        s = np.clip((s - .24) * 1.75, 0, 1) ** 1.25
        dust = .55 + .75 * (noise(N4, 120, 170, t * 9, -t * 9) * .5 + s * .6)
        out = I * (1 + metal * .10 * np.sin(TAU * 2 * t + X / 90))[..., None]
        for x0, a0, sw, n, ph, wd, c, k in beams:
            an = a0 + sw * np.sin(TAU * (n * t + ph)); y = Y + 130.; dx = X - x0 - y * np.tan(an); w = 14 + y * wd * 1.7
            q = np.exp(-(dx / w) ** 2); core = np.exp(-(dx / (w * .38)) ** 2)
            fall = np.exp(-Y / 1500.)
            out += col((q * .34 + core * .20) * dust * fall * air * back * k, c)
            # Donde pega la luz: el instrumento y el piso toman su color
            out += out * col(q * k * 1.5 * fall, c) * (kit * 1.0 + .25)[..., None]
            fx = x0 + 1580. * np.tan(an); spot = np.exp(-((X - fx) / 170) ** 2 - ((Y - 1450) / 110) ** 2) * floor
            out += col(spot * k * (.10 + lum * 1.6) * (1 - kit), c)
        low = ramp(Y, 1200, 1450) * (1 - ramp(Y, 1800, 2048) * .5)
        out += col(s * low * .16 * (1 - kit), [.85, .62, .72]) + col(s * air * back * .05, [1., .75, .80])
        # Lo que se pasa de luz se dobla en vez de quemarse
        return np.where(out > .8, .8 + .2 * np.tanh((out - .8) / .2), out)
    return 300, f


def ciudad(d):
    I = load(d, 'ciudad')
    # Enfoque en el asfalto: lo del fondo queda en luces suaves (y sin letreros)
    lin = I ** 2.2; r = 13
    disc = np.zeros((2 * r + 1, 2 * r + 1), np.float32); cv2.circle(disc, (r, r), r, 1, -1, cv2.LINE_AA); disc /= disc.sum()
    far = cv2.filter2D(G(lin, 4), -1, disc) ** (1 / 2.2)
    k = (1 - ramp(Y, 1300, 1430))[..., None]
    J = far * k + I * (1 - k)
    road = ramp(Y, 1330, 1480)
    N1, N2 = tile(32, 9), tile(16, 10); rs = np.random.RandomState(5)
    drops = [(rs.uniform(-80, W + 40), rs.randint(3, 6), rs.rand(), rs.uniform(.25, 1)) for _ in range(330)]
    hits = [(rs.uniform(0, W), rs.uniform(1380, 2040), rs.randint(6, 13), rs.rand()) for _ in range(120)]
    ph1, ph2 = noise(N1, 40, 26) * 9, noise(N2, 90, 50) * 9
    neon = ramp(G(J.max(2) - J.min(2), 6), .12, .5)

    def f(t):
        p = .4 + 1.0 * ramp(Y, 1330, 2048)
        dx = (np.sin(Y / 5.5 + ph1 + TAU * 7 * t) * 4 + np.sin(Y / 13 + ph2 - TAU * 5 * t) * 5) * road * p
        dy = np.sin(X / 24 + ph2 + TAU * 6 * t) * 3 * road * p
        out = warp(J, dx, dy)
        out = out * (1 + neon * (.07 * np.sin(TAU * 2 * t + X / 200) + .04 * np.sin(TAU * 5 * t)))[..., None]
        S = np.zeros((H, W), np.float32)
        for x, c, f0, z in drops:
            q = (t * c * 3 + f0) % 1; y = -160 + q * (H + 260); L = 34 + 74 * z
            cv2.line(S, (int((x + q * 60) * 8), int(y * 8)), (int((x + q * 60 + L * .05) * 8), int((y + L) * 8)), .10 + .20 * z, 1 if z < .75 else 2, cv2.LINE_AA, 3)
        S = G(S, .8) * (1 - .55 * road)
        rip = np.zeros((H, W), np.float32)
        for x, y, c, f0 in hits:
            q = (t * c + f0) % 1; s = .35 + .9 * (y - 1330) / 700
            cv2.ellipse(rip, (int(x * 8), int(y * 8)), (int((3 + 26 * q) * s * 8), int((1 + 8 * q) * s * 8)), 0, 0, 360, float((1 - q) ** 1.5) * .5, 1, cv2.LINE_AA, 3)
        amb = G(J, 30) if not hasattr(f, 'a') else f.a
        f.a = amb
        return out + S[..., None] * (amb * 1.3 + np.array([.26, .20, .20], np.float32)) + rip[..., None] * (amb * 1.8 + .10)
    return 240, f


def cuarzo(d):
    I = load(d, 'cristales')
    m = np.zeros((H, W), np.uint8); cv2.ellipse(m, (365, 1162), (17, 24), 0, 0, 360, 255, -1)
    I = cv2.inpaint((I * 255).astype(np.uint8), m, 6, cv2.INPAINT_TELEA).astype(np.float32) / 255
    lum = I.mean(2); wat = ramp(Y, 1545, 1640)
    blue = ramp(I[..., 0] - I[..., 2], .08, .4)
    core = G(blue * (Y < 1700), 40); core /= core.max()
    N1, N2 = tile(5, 11), tile(32, 12); rs = np.random.RandomState(8); ph1 = noise(N2, 70, 40) * 8
    # Destellos: en los puntos más brillantes de las aristas
    pk = lum.copy(); pk[Y > 1500] = 0; pts = []
    pk = G(pk, 1.2)
    for _ in range(26):
        y, x = np.unravel_index(pk.argmax(), pk.shape); pts.append((x, y, rs.rand(), rs.randint(1, 3))); cv2.circle(pk, (int(x), int(y)), 60, 0, -1)
    dust = [(rs.uniform(0, W), rs.uniform(150, 1650), rs.rand(), rs.uniform(-40, 40), rs.uniform(.25, 1)) for _ in range(60)]
    body = ramp(lum, .08, .3)

    def f(t):
        dx = (np.sin(Y / 11 + TAU * 3 * t + ph1) * 2.6 + np.sin(Y / 27 + ph1 - TAU * 2 * t) * 2.6) * wat
        out = warp(I, dx, np.sin(X / 45 - TAU * 2 * t) * 1.8 * wat)
        br = .5 - .5 * np.cos(TAU * t)
        flow = noise(N1, 120, 170, 0, t * 5)
        out = out + out * (1 - np.clip(out, 0, 1)) * col((core * (.8 * br - .45) + core * (flow - .5) * .9) * body, [1.25, 1., .75])
        band = np.exp(-(((X * .8 + Y * .45) - (-300 + 2300 * t)) / 120) ** 2)
        out = out + out * (1 - np.clip(out, 0, 1)) * (.8 * band * body)[..., None]
        out += col(core * .10 * br, [1., .62, .30])
        S = np.zeros((H, W), np.float32)
        for x, y, f0, c in pts:
            a = max(0, np.sin(TAU * (t * c + f0))) ** 10
            if a < .02: continue
            for L, ang in ((26, 0), (26, np.pi / 2)):
                vx, vy = np.cos(ang) * L * a, np.sin(ang) * L * a
                cv2.line(S, (int((x - vx) * 8), int((y - vy) * 8)), (int((x + vx) * 8), int((y + vy) * 8)), float(a) * .7, 1, cv2.LINE_AA, 3)
            cv2.circle(S, (int(x * 8), int(y * 8)), int(2.2 * 8), float(a), -1, cv2.LINE_AA, 3)
        P = np.zeros((H, W), np.float32)
        for x, y, f0, dr, z in dust:
            q = (t + f0) % 1
            cv2.circle(P, (int((x + dr * np.sin(TAU * q)) * 8), int((y + 90 - 180 * q) * 8)), int((.8 + 1.5 * z) * 8), float(np.sin(np.pi * q) ** 2 * .5 * z), -1, cv2.LINE_AA, 3)
        return out + col(G(S, .7) + G(S, 6) * 1.8 + G(P, .9), [1., .92, .82])
    return 300, f


def guitarra(d):
    I = load(d, 'guitarra2')
    lum = I.max(2); wood = ramp(G(lum, 3), .10, .35)
    rs = np.random.RandomState(9)
    dust = [(rs.uniform(0, W), rs.uniform(100, 1950), rs.rand(), rs.uniform(-60, 60), rs.uniform(.2, 1)) for _ in range(90)]
    # Cuerdas: de la cejuela visible al puente; vibran más en el centro
    strings = [((12, 0), (14, 1468)), ((49, 0), (64, 1466)), ((87, 0), (117, 1464)), ((125, 0), (170, 1460))]
    prof = np.sin(np.pi * np.clip((Y + 500) / 1960, 0, 1)) * (Y < 1440)
    bands = []
    for (xa, ya), (xb, yb) in strings:
        xs = xa + (xb - xa) * (Y - ya) / (yb - ya)
        bands.append(np.exp(-((X - xs) / 5.5) ** 4) * prof)

    def f(t):
        dx = np.zeros((H, W), np.float32)
        for i, b in enumerate(bands):
            q = (t * 2 - i * .045) % 1                     # un rasgueo suave cada 5 segundos
            dx += b * 3.4 * np.exp(-q * 5) * (1 - np.exp(-q * 60)) * np.sin(TAU * q * (62 + 6 * i))
        out = warp(I, dx.astype(np.float32), np.zeros_like(X))
        c = 430 + 330 * np.sin(TAU * t); y0 = 1100 + 420 * np.cos(TAU * t)
        spot = np.exp(-(((X - c) / 330) ** 2 + ((Y - y0) / 620) ** 2))
        out = out * (.60 + .72 * spot * wood + .12 * (1 - wood))[..., None]
        P = np.zeros((H, W), np.float32)
        for x, y, f0, dr, z in dust:
            q = (t + f0) % 1
            cv2.circle(P, (int((x + dr * np.sin(TAU * q)) * 8), int((y + 110 - 220 * q) * 8)), int((.8 + 1.7 * z) * 8), float(np.sin(np.pi * q) ** 2 * .42 * z), -1, cv2.LINE_AA, 3)
        return out + col(G(P, 1.) * (.45 + spot), [.45, .75, 1.])
    return 300, f


ALL = dict(fogata=fogata, cafe=cafe, vinilo=vinilo, bateria=bateria, bateria2=bateria2, ciudad=ciudad, cuarzo=cuarzo, guitarra=guitarra)


def main():
    src, dst = sys.argv[1:3]
    for n in sys.argv[3:] or ALL:
        cv2.setNumThreads(1)
        F, f = ALL[n](src); render(n, F, f, dst)


def render(n, F, f, dst):
    with open(f"{dst}/{n}.log", "w"):
        rs = np.random.RandomState(1)
        grain = [rs.normal(0, .55, (H, W, 1)).astype(np.float32) for _ in range(4)]   # evita franjas en los negros
        p = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'bgr24', '-s', f'{W}x{H}', '-r', str(FPS), '-i', '-',
                              '-vf', 'scale=out_color_matrix=bt709,format=yuv420p', '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709',
                              '-c:v', 'libx264', '-profile:v', 'main', '-preset', 'slow', '-b:v', '2800k', '-maxrate', '6000k', '-bufsize', '8000k',
                              '-g', '60', '-movflags', '+faststart', f'{dst}/vid_real_{n}.mp4'], stdin=subprocess.PIPE)
        for i in range(F):
            o = np.clip(f(i / F), 0, 1) * 255 + grain[i % 4]
            o = np.clip(o + .5, 0, 255).astype(np.uint8)
            p.stdin.write(o.tobytes())
            if i in (0, F // 4, F // 2, 3 * F // 4): cv2.imwrite(f'{dst}/{n}_{i:03d}.jpg', o)
        p.stdin.close(); p.wait(); print(n, F, flush=True)


if __name__ == '__main__':
    main()
