#!/usr/bin/env python3
"""Da movimiento a las imágenes de paisajes de Prisma (generadas por el autor con Gemini).

Uso: python3 paisajes.py CARPETA_IMAGENES CARPETA_SALIDA [nombre…]
Las zonas se miden sobre 756 × 1344; la imagen puede venir a cualquier tamaño 9:16.
"""
import os
import sys
import cv2
import numpy as np
import reales as R
from reales import TAU, G, ramp, tile, noise, col

W = int(os.environ.get('ANCHO', 900)); H = int(os.environ.get('ALTO', W * 16 // 9)) // 2 * 2; R.W, R.H = W, H
R.X, R.Y = X, Y = np.meshgrid(np.arange(W, dtype=np.float32), np.arange(H, dtype=np.float32))
K = W / 756
U, V = X / K, Y / K
FR = 300
N = lambda n, s, sx, sy, ox=0., oy=0., wx=0.: noise(tile(n, s), sx, sy, ox, oy, x=U + wx, y=V)


def load(d, n):
    a = cv2.imread(f'{d}/{n}.jpg').astype(np.float32) / 255
    big = a.shape[1] >= W; a = cv2.resize(a, (W, H), interpolation=cv2.INTER_AREA if big else cv2.INTER_CUBIC)
    return np.clip(a + (a - G(a, 1.6)) * (.15 if big else .45), 0, 1)


def poly(pts, soft=4):
    m = np.zeros((H, W), np.float32)
    cv2.fillPoly(m, [(np.array(pts) * K).astype(np.int32)], 1.)
    return G(m, soft * K) if soft else m


def area(base, holes=(), rocks=(), soft=4):
    m = np.zeros((H, W), np.float32)
    cv2.fillPoly(m, [(np.array(base) * K).astype(np.int32)], 1.)
    for h in holes: cv2.fillPoly(m, [(np.array(h) * K).astype(np.int32)], 0.)
    for x, y, a, b in rocks: cv2.ellipse(m, (int(x * K), int(y * K)), (int(a * K), int(b * K)), 0, 0, 360, 0., -1)
    # hacia adentro: lo sólido no se mueve
    e = int(soft * K) * 2 + 1
    return G(cv2.erode(m, np.ones((e, e))), soft * K * .6)


def spot(x, y, r):
    return np.exp(-((U - x) ** 2 + (V - y) ** 2) / (r * r))


class S:
    """Una escena: se le van sumando movimientos."""
    def __init__(s, d, n):
        s.I = load(d, n); s.lum = s.I.mean(2); s.warps, s.lights, s.adds, s.flows = [], [], [], []

    def water(s, m, amp=3., y0=670, y1=1344, seed=1, wl=(3.2, 10.)):
        """Agua: ondas más pequeñas a lo lejos y más grandes cerca."""
        p = .18 + .82 * ramp(V, y0, y1)
        Z = np.cumsum(np.ones_like(V) / K / (wl[0] + (wl[1] - wl[0]) * ramp(V, y0, y1)), 0)
        a = noise(tile(64, seed), 52, 2.6, x=U, y=Z) * 7; b = noise(tile(64, seed + 1), 110, 5, x=U, y=Z) * 7
        def w(t):
            dx = (.8 * np.sin(TAU * Z * .55 + a + TAU * 6 * t) + .9 * np.sin(TAU * Z * .27 + b - TAU * 4 * t)) * amp * p * m
            dy = (np.sin(a + b + U / 17 + TAU * 5 * t)) * amp * .55 * p * m
            return dx, dy
        s.warps.append(w)
        sh = m * ramp(s.lum, .02, .25)
        # Destellos cortos y sueltos (no líneas): cada mancha brilla a su tiempo
        q1 = noise(tile(64, seed + 2), 26, .8, x=U, y=Z) * TAU * 1.5; q2 = noise(tile(64, seed + 3), 60, 1.7, x=U, y=Z) * TAU * 1.5
        s.lights.append(lambda t: 1 + sh * (.055 * np.sin(q1 + TAU * 5 * t) + .05 * np.sin(q2 - TAU * 3 * t)))
        return s

    def flow(s, m, vx, vy, turns=8, length=26, foam=True):
        """Corriente: el agua avanza en dos capas que se relevan."""
        k = m * (ramp(s.lum - G(s.lum, 14 * K), -.03, .06) if foam else 1.)
        s.flows.append((G(k, 2.) , vx, vy, turns, length)); return s

    def sway(s, m, amp=1.6, seed=3):
        a, b = N(12, seed, 110, 110) * 9, N(24, seed + 1, 34, 34) * 9
        s.warps.append(lambda t: ((np.sin(a + TAU * 2 * t) * amp + np.sin(b + TAU * 5 * t) * amp * .45) * m, np.sin(b + TAU * 3 * t) * amp * .4 * m)); return s

    def drift(s, m, amp=9., seed=5):
        """Nubes: se deforman despacio."""
        a, b = N(8, seed, 210, 150) * 7, N(8, seed + 1, 170, 120) * 7
        s.warps.append(lambda t: (np.sin(a + TAU * t) * amp * m, np.sin(b + TAU * t) * amp * .5 * m)); return s

    def mist(s, m, c, a=.3, seed=7, size=(230, 90)):
        def f(t):
            q = N(3, seed, size[0], size[1], t * 3) * .55 + N(4, seed + 1, size[0] * .55, size[1] * .7, t * 4, 0) * .45
            return col(np.clip((q - .32) * 1.7, 0, 1) * m * a, c), np.clip((q - .32) * 1.7, 0, 1) * m * a
        s.adds.append(f); return s

    def lamp(s, x, y, r=60, c=(.25, .60, 1.), a=.10, seed=0):
        g = spot(x, y, r); q = np.random.RandomState(int(x * 7 + y + seed)).rand(3) * TAU
        fk = lambda t: .5 * np.sin(TAU * 7 * t + q[0]) + .3 * np.sin(TAU * 13 * t + q[1]) + .35 * np.sin(TAU * 4 * t + q[2])
        s.lights.append(lambda t: 1 + .20 * g * fk(t))
        s.adds.append(lambda t: (col(g * a * (1 + .55 * fk(t)), c), None)); return s

    def smoke(s, x, y, vx, vy, r0=7, r1=60, a=.35, c=(.72, .68, .66), n=26, seed=1, life=1, hide=None):
        rs = np.random.RandomState(seed); P = [(rs.rand(), rs.normal(), rs.normal(), rs.uniform(.7, 1.3)) for _ in range(n)]
        tex = tile(6, seed + 40)
        def f(t):
            A = np.zeros((H // 4, W // 4), np.float32); u, v = U[::4, ::4], V[::4, ::4]; q4 = K
            for f0, j1, j2, z in P:
                q = (t * life + f0) % 1
                r = (r0 + (r1 - r0) * q) * z
                px = x + vx * q ** 1.15 + j1 * r1 * .32 * q + 9 * np.sin(TAU * (q + f0)); py = y + vy * q ** .9 + j2 * r1 * .22 * q
                x0, x1, y0, y1 = [int(max(0, w)) for w in ((px - 2.6 * r) * q4 / 4, (px + 2.6 * r) * q4 / 4, (py - 2.6 * r) * q4 / 4, (py + 2.6 * r) * q4 / 4)]
                w = np.exp(-((u[y0:y1, x0:x1] - px) ** 2 + (v[y0:y1, x0:x1] - py) ** 2) / (r * r))
                A[y0:y1, x0:x1] += w * np.clip(q * 22, 0, 1) * (1 - q) ** 1.4 * (r0 / r) ** .55 * 26 / n
            A = cv2.resize(A, (W, H), interpolation=cv2.INTER_CUBIC)
            A = np.clip(A * (.35 + 1.3 * noise(tex, 34, 34, 0, t * 6, x=U, y=V)) * a, 0, .8)
            if hide is not None: A = A * (1 - hide)
            return col(A, c), A
        s.adds.append(f); return s

    def stars(s, m, extra=0, seed=2, thr=.10):
        d = s.lum - G(s.lum, 5); pk = (d == cv2.dilate(d, np.ones((9, 9)))) & (d > thr * .5) & (m > .5)
        ys, xs = np.nonzero(pk); rs = np.random.RandomState(seed)
        o = np.argsort(-d[ys, xs])[:260]; P = [(xs[i], ys[i], rs.rand(), rs.randint(2, 6), min(1, d[ys[i], xs[i]] * 3)) for i in o]
        yy, xx = np.nonzero(m > .9)
        for _ in range(extra):
            i = rs.randint(len(yy)); P.append((xx[i], yy[i], rs.rand(), rs.randint(1, 5), rs.uniform(.15, .8) ** 1.5))
        def f(t):
            A = np.zeros((H, W), np.float32)
            for x, y, f0, c, b in P:
                q = .5 + .5 * np.sin(TAU * (t * c + f0))
                cv2.circle(A, (int(x * 8), int(y * 8)), int((.7 + 1.0 * b * q) * 8), float(b * q * .9), -1, cv2.LINE_AA, 3)
            return col(G(A, .7) + G(A, 3) * .9, (1., .93, .86)), None
        s.adds.append(f); return s

    def meteor(s, x, y, dx, dy, t0=.62, hide=None):
        def f(t):
            q = (t - t0) / .07
            A = np.zeros((H, W), np.float32)
            if 0 < q < 1.6:
                for i in range(40):
                    e = q - i * .012
                    if 0 < e < 1: cv2.circle(A, (int((x + dx * e) * K * 8), int((y + dy * e) * K * 8)), int((1.7 - i * .035) * 8), float((1 - i / 40) ** 2 * np.sin(np.pi * min(1, e)) ** .5), -1, cv2.LINE_AA, 3)
            return col(G(A, .8) + G(A, 4), (1., .95, .9)), None
        s.adds.append(f); return s

    def flies(s, box, n=14, c=(.15, .95, .85), seed=4, r=2.0, a=1.):
        rs = np.random.RandomState(seed); x0, y0, x1, y1 = box
        P = [(rs.uniform(x0, x1), rs.uniform(y0, y1), rs.uniform(12, 46), rs.uniform(8, 26), rs.rand(), rs.rand(), rs.randint(1, 4)) for _ in range(n)]
        def f(t):
            A = np.zeros((H, W), np.float32)
            for x, y, ax, ay, f0, f1, c0 in P:
                px, py = x + ax * np.sin(TAU * (t + f0)), y + ay * np.sin(TAU * (2 * t + f1))
                b = max(0., np.sin(TAU * (t * c0 + f1))) ** 1.5
                cv2.circle(A, (int(px * K * 8), int(py * K * 8)), int(r * K * 8), float(b), -1, cv2.LINE_AA, 3)
            return col((G(A, 1.2) + G(A, 7) * 2.6 + G(A, 20) * 2.2) * a, c), None
        s.adds.append(f); return s

    def sparks(s, x, y, w, h, n=30, seed=6, a=1.):
        rs = np.random.RandomState(seed)
        P = [(rs.normal(x, w), rs.randint(2, 5), rs.rand(), rs.uniform(-60, 60), rs.uniform(.4, 1)) for _ in range(n)]
        def f(t):
            A = np.zeros((H, W), np.float32)
            for px, c, f0, dr, b in P:
                q = (t * c + f0) % 1; yy = y - q * h * (.5 + b * .5); xx = px + dr * q + 12 * np.sin(TAU * (q * 2 + f0))
                cv2.line(A, (int(xx * K * 8), int(yy * K * 8)), (int((xx + dr * .02) * K * 8), int((yy + 6) * K * 8)), float(b * np.sin(np.pi * q) ** .7), 1 if b < .8 else 2, cv2.LINE_AA, 3)
            return col((A + G(A, 4) * 2) * a, (.10, .45, 1.)), None
        s.adds.append(f); return s

    def petals(s, n=16, c=(.80, .78, .96), seed=9):
        rs = np.random.RandomState(seed)
        P = [(rs.uniform(150, 740), rs.rand(), rs.uniform(-120, -20), rs.uniform(3.2, 6.2), rs.randint(2, 5), rs.rand(), rs.uniform(.8, 1)) for _ in range(n)]
        def f(t):
            A, B = np.zeros((H, W, 3), np.float32), np.zeros((H, W), np.float32)
            for x, f0, dr, sz, c0, f1, b in P:
                q = (t + f0) % 1; px = x + dr * q + 26 * np.sin(TAU * (q * 2 + f1)); py = 420 + 840 * q
                al = float(np.clip(q * 12, 0, 1) * np.clip((1 - q) * 12, 0, 1)); an = 360 * (q * c0 + f1)
                ax = (int(sz * K * 8), int(max(.25, abs(np.sin(TAU * (q * c0 + f1)))) * sz * .62 * K * 8)); p = (int(px * K * 8), int(py * K * 8))
                cv2.ellipse(A, p, ax, an, 0, 360, [float(v * b * al) for v in c], -1, cv2.LINE_AA, 3); cv2.ellipse(B, p, ax, an, 0, 360, al, -1, cv2.LINE_AA, 3)
            return G(A, .7), G(B, .7)
        s.adds.append(f); return s

    def breathe(s, x, y, rx, ry, a=.02, turns=3):
        """Respiración: el costado se llena y se vacía apenas."""
        g = np.exp(-(((U - x) / rx) ** 2 + ((V - y) / ry) ** 2) * 1.1)
        def w(t):
            q = (.5 - .5 * np.cos(TAU * turns * t)) * a
            return -(U - x) * q * g, -(V - y + ry * .5) * q * 1.3 * g
        s.warps.append(w); return s

    def bob(s, x, y, rx, ry, ax=0., ay=4., turns=1, f=0., rot=0.):
        """Flota: una zona sube, baja y se inclina, con borde suave."""
        m = np.clip(1.7 * (1.25 - np.sqrt(((U - x) / rx) ** 2 + ((V - y) / ry) ** 2)), 0, 1); m = G(m * m * (3 - 2 * m), 4 * K)
        def w(t):
            q = TAU * (turns * t + f); an = rot * np.sin(q + .9)
            return m * (ax * np.sin(q) + (V - y) * an), m * (ay * np.cos(q) - (U - x) * an)
        s.warps.append(w); return s

    def rays(s, m, x0, y0, a=.5, c=(1., .72, .30), seed=61):
        an = np.arctan2(U - x0, V - y0 + 1)
        t1, t2 = tile(8, seed), tile(8, seed + 1)
        def f(t):
            q = noise(t1, .085, 1., 0, t * 8, x=an + 3, y=0 * V) * .6 + noise(t2, .04, 1., 0, t * 8, x=an + 3, y=0 * V) * .4
            return col(np.clip(q - .35, 0, 1) * m * a, c), None
        s.adds.append(f); return s

    def bubbles(s, spots, n=9, h=430, seed=63):
        rs = np.random.RandomState(seed)
        P = [(x + rs.normal() * 9, y, rs.rand(), rs.uniform(1.4, 5.2), rs.randint(1, 3), rs.rand()) for x, y in spots for _ in range(n)]
        def f(t):
            A = np.zeros((H, W), np.float32)
            for x, y, f0, r, c, f1 in P:
                q = (t * c + f0) % 1; px = x + 9 * np.sin(TAU * (q * 3 + f1)); py = y - q * h; r2 = r * (.7 + .5 * q); a = float(np.sin(np.pi * q) ** .5)
                p = (int(px * K * 8), int(py * K * 8))
                cv2.circle(A, p, int(r2 * K * 8), a * .55, max(1, int(K)), cv2.LINE_AA, 3)
                cv2.circle(A, (int((px - r2 * .35) * K * 8), int((py - r2 * .35) * K * 8)), int(r2 * .22 * K * 8), a, -1, cv2.LINE_AA, 3)
            return col(G(A, .6), (1., .92, .70)), None
        s.adds.append(f); return s

    def caustic(s, m, a=.5, seed=35):
        a1, b1 = tile(12, seed), tile(12, seed + 1); q1, q2 = N(12, seed + 2, 90, 60) * 10, N(12, seed + 3, 90, 60) * 10
        def ca(t):
            u = U + 9 * np.sin(q1 + TAU * 2 * t); v = V + 6 * np.sin(q2 - TAU * 2 * t)
            c = 1 - np.abs(noise(a1, 34, 17, x=u, y=v) - noise(b1, 34, 17, x=u, y=v)) * 5
            return 1 + m * a * np.clip(c, 0, 1) ** 3
        s.lights.append(ca); return s

    def snow(s, n=110, seed=65):
        rs = np.random.RandomState(seed); P = [(rs.uniform(-40, 800), rs.rand(), rs.uniform(.5, 1), rs.randint(1, 3), rs.rand()) for _ in range(n)]
        def f(t):
            A = np.zeros((H, W), np.float32)
            for x, f0, z, c, f1 in P:
                q = (t * c + f0) % 1
                cv2.circle(A, (int((x - 60 * q + 14 * np.sin(TAU * (2 * q + f1))) * K * 8), int((-20 + 1390 * q) * K * 8)), int((.7 + 2.2 * z ** 3) * K * 8), float(.25 + .55 * z * z), -1, cv2.LINE_AA, 3)
            return col(G(A, 1.1) + G(A, 4) * .5, (1., .95, .92)), None
        s.adds.append(f); return s

    def go(s):
        def f(t):
            dx = dy = 0
            for w in s.warps: a, b = w(t); dx = dx + a; dy = dy + b
            dx = (dx * K + np.zeros_like(X)).astype(np.float32); dy = (dy * K + np.zeros_like(X)).astype(np.float32)
            w = lambda ex, ey: cv2.remap(s.I, X + dx + ex, Y + dy + ey, cv2.INTER_CUBIC, borderMode=cv2.BORDER_REFLECT)
            o = w(0, 0)
            for m, vx, vy, turns, L in s.flows:
                acc = 0
                for k in range(2):
                    ph = (t * turns + k * .5) % 1; e = (ph - .5) * L * K * m
                    acc = acc + (1 - abs(2 * ph - 1)) * w((-vx * e).astype(np.float32), (-vy * e).astype(np.float32))
                kk = np.clip(m * 1.6, 0, 1)[..., None]; o = o * (1 - kk) + acc * kk
            for l in s.lights: o = o * l(t)[..., None]
            for a in s.adds:
                c, al = a(t); o = (o if al is None else o * (1 - al[..., None])) + c
            return o
        return FR, f


def vagon(d):
    s = S(d, 'vagon')
    s.sway(area([(0, 0), (175, 0), (180, 380), (280, 600), (230, 940), (140, 1150), (0, 1200)], soft=16), 1.3)
    s.mist(poly([(170, 400), (430, 400), (430, 520), (300, 760), (285, 930), (150, 940)], 34), (.44, .39, .34), .42)
    s.mist(poly([(0, 900), (290, 930), (330, 1010), (230, 1100), (0, 1080)], 34), (.40, .37, .33), .20, 17)
    return s.lamp(370, 1035, 95, a=.13).flies((30, 880, 330, 1240), 9, (.12, .62, .85), a=.7).go()


def niebla(d):
    s = S(d, 'niebla')
    m = area([(0, 652), (756, 655), (756, 960), (0, 1262)], [[(75, 742), (300, 735), (375, 762), (490, 800), (490, 910), (636, 985), (636, 868), (756, 860), (756, 1344), (130, 1344), (130, 1235), (282, 1205), (280, 1090), (216, 975), (216, 1046), (180, 1046), (180, 955), (120, 950), (75, 895)]])
    s.water(m, 3.2, 655, 1250)
    s.mist(poly([(0, 540), (756, 520), (756, 735), (0, 735)], 34), (.80, .77, .74), .62)
    s.mist(m * (1 - ramp(V, 700, 900)), (.78, .75, .72), .28, 21)
    return s.lamp(430, 1035, 44, a=.12).go()


def cabana(d):
    s = S(d, 'cabana')
    sky = area([(0, 0), (756, 0), (756, 700), (650, 700), (400, 680), (335, 640), (335, 555), (225, 555), (225, 600), (0, 545)], soft=14)
    s.drift(sky, 12); s.mist(sky * ramp(V, 180, 420), (.34, .27, .22), .22, 23, (300, 140))
    s.smoke(279, 519, 210, -150, 7, 62, .30, (.52, .46, .43), hide=poly([(225, 520), (335, 555), (335, 640), (225, 640)], 1))
    s.sway(area([(480, 1090), (756, 1040), (756, 1344), (440, 1344)], soft=16) + area([(0, 1060), (300, 1040), (320, 1170), (190, 1190), (0, 1240)], soft=12), 1.5)
    return s.lamp(206, 955, 90, a=.08).lamp(400, 1130, 100, a=.02).go()


def molino(d):
    s = S(d, 'molino')
    rocks = [(180, 1115, 54, 36), (290, 1145, 44, 26), (140, 1186, 60, 36), (470, 1182, 54, 32), (572, 1202, 42, 36), (376, 1326, 32, 22), (503, 1318, 88, 44), (535, 978, 36, 20), (60, 1172, 32, 18)]
    m = area([(520, 935), (650, 960), (650, 1000), (596, 1015), (600, 1065), (700, 1090), (690, 1130), (600, 1165), (560, 1175), (620, 1250), (430, 1344), (0, 1344), (0, 1215), (90, 1215), (200, 1165), (240, 1110), (330, 1075), (470, 1062), (480, 1030), (560, 1010)], rocks=rocks, soft=3)
    s.water(m, 1.8, 940, 1344); s.flow(m * (V > 1080), -.95, .30, 10, 30); s.flow(m * (V <= 1080), -.35, .95, 10, 24)
    s.flow(poly([(336, 1000), (356, 1000), (354, 1065), (340, 1065)], 2) + poly([(360, 868), (386, 868), (380, 888), (362, 888)], 2), 0, 1, 12, 26, False)
    s.mist(poly([(480, 760), (640, 740), (690, 960), (500, 960)], 36), (.55, .47, .40), .36)
    s.sway(area([(560, 0), (756, 0), (756, 880), (600, 860), (570, 560)], soft=16) + area([(0, 0), (190, 0), (180, 340), (0, 640)], soft=16) + area([(580, 1130), (756, 1130), (756, 1344), (600, 1344)], soft=12), 1.3)
    return s.lamp(242, 946, 58, a=.10).go()


def torii(d):
    s = S(d, 'torii')
    holes = [[(343, 785), (696, 820), (690, 885), (662, 940), (366, 898), (362, 835)], [(396, 840), (440, 840), (434, 1125), (382, 1125)], [(574, 868), (616, 868), (634, 1172), (572, 1172)], [(258, 935), (368, 935), (372, 1160), (258, 1160)]]
    m = area([(190, 742), (390, 718), (530, 690), (756, 680), (756, 955), (690, 965), (640, 1010), (480, 1030), (370, 985), (262, 985), (180, 930), (115, 875), (150, 828), (245, 806)], holes, soft=3)
    s.water(m, 2.6, 680, 1000)
    s.stars(area([(0, 0), (756, 0), (756, 660), (400, 655), (240, 635), (0, 600)], rocks=[(557, 307, 26, 26)], soft=6))
    s.meteor(650, 90, -260, 170)
    s.sway(area([(0, 880), (150, 920), (170, 1020), (90, 1060), (0, 1050)], soft=10) + area([(640, 980), (756, 950), (756, 1344), (640, 1240)], soft=12), 1.3)
    return s.lamp(316, 1018, 70, a=.12).flies((20, 960, 740, 1300), 20, (.12, .95, .88)).go()


def locomotora(d):
    s = S(d, 'locomotora')
    boil = poly([(0, 510), (45, 520), (60, 550), (165, 545), (190, 550), (255, 550), (262, 630), (315, 630), (360, 740), (395, 840), (385, 1030), (0, 1100)], 2)
    s.smoke(222, 548, 95, -430, 20, 105, .30, (.66, .64, .64), 60, 3, hide=poly([(188, 553), (256, 553), (256, 660), (188, 660)], 1))
    s.smoke(38, 505, 46, -120, 8, 40, .42, (.88, .86, .84), 18, 5, 2)
    s.smoke(400, 1000, 160, -70, 8, 46, .30, (.86, .86, .86), 22, 8, 2)
    s.mist(poly([(370, 590), (650, 580), (650, 700), (400, 740)], 32) * (1 - boil), (.80, .82, .84), .55)
    return s.sway(area([(440, 1110), (756, 960), (756, 1344), (380, 1344)], soft=16), 1.6).go()


def lago(d):
    s = S(d, 'lago')
    m = area([(0, 676), (625, 676), (756, 690), (756, 780), (560, 832), (440, 868), (330, 876), (190, 905), (108, 985), (104, 1090), (225, 1150), (130, 1215), (0, 1290)], rocks=[(505, 817, 32, 18), (105, 945, 34, 17), (58, 1035, 42, 20)])
    s.water(m, 3.0, 676, 1150)
    b, g, r = cv2.split(s.I)
    hot = ramp(r, .5, .85) * ramp(r - b, .25, .5) * poly([(290, 800), (480, 800), (480, 975), (290, 985)], 4)
    fl = np.clip(G(cv2.dilate(hot, np.ones((9, 9))), 7) * 1.7, 0, 1) * (1 - ramp(V, 930, 985))
    a = tile(8, 31); s.warps.append(lambda t: ((noise(a, 26, 44, 0, t * 32, x=U, y=V) - .5) * 26 * fl, 0 * U))
    s.flows.append((fl, 0, -1, 14, 46))
    q = N(8, 33, 30, 26) * TAU * 2; emb = ramp(r - b, .3, .6) * poly([(230, 920), (520, 920), (520, 1050), (230, 1050)], 10)
    s.lights.append(lambda t: 1 + .22 * emb * np.sin(q + TAU * 3 * t))
    return s.lamp(388, 950, 190, a=.045).sparks(390, 930, 26, 330, 26).stars(area([(0, 0), (756, 0), (756, 420), (0, 420)]), 40).go()


def muelle(d):
    s = S(d, 'muelle')
    H_ = [[(0, 843), (306, 802), (306, 763), (354, 763), (356, 797), (609, 823), (609, 888), (332, 967), (0, 1067)], [(270, 975), (332, 960), (334, 1214), (274, 1214)], [(548, 885), (594, 880), (597, 1067), (550, 1067)], [(74, 1030), (121, 1030), (121, 1110), (74, 1110)], [(166, 1000), (213, 1000), (213, 1135), (166, 1155)], [(438, 918), (474, 915), (474, 1032), (438, 1032)], [(353, 943), (389, 940), (389, 1007), (353, 1007)], [(126, 1020), (156, 1012), (262, 1190), (230, 1197)], [(143, 1108), (272, 1040), (276, 1072), (150, 1133)], [(393, 1006), (572, 922), (577, 952), (405, 1027)], [(403, 938), (432, 932), (532, 1032), (500, 1042)]]
    m = area([(0, 674), (756, 674), (756, 1344), (90, 1344), (95, 1290), (0, 1240)], H_, soft=2.5)
    s.water(m, 3.6, 674, 1344)
    s.drift(poly([(0, 380), (756, 300), (756, 640), (0, 640)], 30), 9)
    return s.stars(area([(0, 0), (756, 0), (756, 380), (0, 380)]), 60).go()


def jardin(d):
    s = S(d, 'jardin')
    b, g, r = cv2.split(s.I); leaf = G(ramp(g - np.maximum(r, b) * .92, -.01, .05), 6)
    tree = area([(0, 0), (756, 0), (756, 560), (660, 800), (560, 640), (430, 500), (300, 420), (0, 440)], soft=20)
    s.sway(np.clip(tree + .7 * leaf * (V > 380), 0, 1) * (1 - poly([(165, 800), (600, 800), (600, 1070), (165, 1130)], 6)), 1.5)
    for x, y in ((27, 606), (57, 602), (173, 590), (238, 626), (435, 625), (455, 636), (650, 637), (738, 612)): s.lamp(x, y, 15, a=.16)
    return s.lamp(665, 977, 46, a=.12).lamp(226, 1125, 46, a=.10).flies((40, 640, 730, 1250), 15, (.12, .80, .85), a=.8).go()


def luna(d):
    s = S(d, 'luna')
    sky = area([(0, 0), (756, 0), (756, 775), (380, 770), (250, 745), (0, 730)], soft=3)
    s.stars(sky, 170, thr=.05); s.meteor(120, 160, 330, 190, .30); s.meteor(690, 330, -240, 120, .74)
    s.mist(sky * np.exp(-((V - 1000 + U * .95) / 210) ** 2), (.32, .20, .15), .30, 27, (240, 160))
    g = ramp(V, 760, 860); a = N(4, 29, 260, 160) * TAU
    s.lights.append(lambda t: 1 + .10 * g * np.sin(a + TAU * t)); return s.go()


def bote(d):
    s = S(d, 'bote')
    boat = [(126, 1020), (190, 945), (330, 870), (500, 814), (545, 825), (634, 862), (628, 885), (480, 1020), (330, 1085), (180, 1120), (150, 1085)]
    m = area([(0, 134), (160, 128), (520, 122), (756, 128), (756, 1290), (300, 1330), (110, 1290), (0, 1260)], [boat, [(0, 1105), (70, 1112), (118, 1215), (60, 1260), (0, 1260)]], [(474, 1244, 88, 62)], 3)
    s.water(m, 3.4, 128, 1250, wl=(3.2, 15.))
    bm = np.clip(G(cv2.dilate(poly(boat, 0), np.ones((25, 25))), 9), 0, 1)
    s.warps.append(lambda t: (bm * (1.6 * np.sin(TAU * t) - (V - 960) * .006 * np.sin(TAU * 2 * t)), bm * (2.6 * np.sin(TAU * 2 * t + 1) + (U - 380) * .006 * np.sin(TAU * 2 * t))))
    a, b = tile(12, 35), tile(12, 36); sh = m * ramp(V, 760, 1000)
    q1, q2 = N(12, 37, 90, 60) * 10, N(12, 38, 90, 60) * 10
    def ca(t):
        u = U + 9 * np.sin(q1 + TAU * 2 * t); v = V + 6 * np.sin(q2 - TAU * 2 * t)
        c = 1 - np.abs(noise(a, 34, 17, x=u, y=v) - noise(b, 34, 17, x=u, y=v)) * 5
        return 1 + sh * .55 * np.clip(c, 0, 1) ** 3
    s.lights.append(ca); return s.go()


def bicicleta(d):
    s = S(d, 'bicicleta')
    m = area([(0, 30), (190, 80), (215, 200), (170, 420), (60, 400), (0, 440)], soft=16) + area([(330, 0), (756, 0), (756, 1000), (690, 960), (650, 850), (430, 740), (270, 740), (120, 700), (110, 560), (300, 520), (290, 440), (430, 330), (600, 200), (330, 190)], soft=16) + area([(118, 775), (300, 775), (300, 860), (130, 864)], soft=8) * .8
    s.sway(np.clip(m, 0, 1), 1.9)
    sun = N(4, 41, 190, 150) * TAU; s.lights.append(lambda t: 1 + .07 * np.sin(sun + TAU * 2 * t))
    return s.petals().go()


def puente(d):
    s = S(d, 'puente')
    m = area([(290, 925), (340, 955), (430, 1000), (505, 1040), (650, 1085), (756, 1085), (756, 1344), (430, 1344), (380, 1300), (400, 1225), (300, 1195), (195, 1180), (175, 1085), (235, 1000)], rocks=[(318, 1158, 62, 32), (440, 1260, 54, 30), (640, 1112, 44, 34), (742, 1150, 22, 15), (370, 1000, 32, 18)], soft=3)
    s.water(m, 2.0, 920, 1344); s.flow(m, .82, .55, 10, 30)
    s.flow(area([(290, 730), (355, 735), (340, 765), (190, 795), (230, 760)], soft=2), -.6, .5, 8, 10)
    s.mist(poly([(200, 470), (520, 470), (756, 400), (756, 540), (430, 640), (300, 720), (210, 690)], 38), (.84, .87, .90), .42)
    b, g, r = cv2.split(s.I); leaf = G(ramp(g - b, .03, .12), 6)
    s.sway(leaf * (1 - poly([(0, 770), (756, 770), (756, 1100), (0, 1140)], 6)) * (1 - m), 1.3)
    return s.go()


def faro(d):
    s = S(d, 'faro')
    m = area([(320, 872), (756, 868), (756, 1135), (640, 1130), (505, 1185), (440, 1205), (345, 1255), (230, 1212), (300, 1130), (380, 1085), (470, 1072), (440, 1030), (395, 985), (385, 940), (310, 895)], rocks=[(458, 1008, 66, 28), (352, 1200, 34, 18)], soft=3)
    s.water(m, 4.2, 868, 1230, wl=(4.5, 20.)); s.flow(m, -.85, .35, 6, 34)
    q = N(6, 43, 120, 60) * TAU; fo = m * ramp(s.lum, .15, .4)
    s.lights.append(lambda t: 1 + .22 * fo * np.sin(q + TAU * 2 * t))
    be = poly([(236, 688), (640, 630), (700, 760), (236, 704)], 9) + poly([(238, 706), (455, 865), (245, 868)], 9)
    s.lights.append(lambda t: 1 + be * (.30 * np.sin(TAU * t) + .9 * (N(4, 45, 120, 60, t * 4) - .5)))
    s.drift(area([(0, 0), (756, 0), (756, 860), (260, 860), (250, 640), (170, 640), (160, 860), (0, 850)], soft=16) * (1 - np.clip(be, 0, 1)), 10)
    return s.lamp(212, 697, 52, a=.12).go()


def brasas(d):
    s = S(d, 'brasas')
    b, g, r = cv2.split(s.I); red = G(ramp(r - b, .12, .5), 2)
    def f(t):
        q = N(6, 47, 95, 80, 0, t * 6) * .55 + N(9, 48, 40, 34, t * 9, 0) * .45
        return 1 + red * (2.4 * (q - .5) + .12 * np.sin(TAU * 3 * t))
    s.lights.append(f)
    s.adds.append(lambda t: (col(G(red, 40) * .07 * (1 + .5 * np.sin(TAU * 2 * t) + .3 * np.sin(TAU * 5 * t)), (.05, .22, 1.)), None))
    return s.sparks(380, 1050, 190, 900, 46, a=.9).go()


def geoda(d):
    s = S(d, 'geoda')
    m = area([(0, 1160), (300, 1125), (540, 1120), (756, 1155), (756, 1344), (0, 1344)], soft=4); s.water(m, 4., 1120, 1344)
    I = s.I; lum = s.lum; cry = poly([(98, 865), (190, 760), (330, 780), (480, 740), (545, 810), (660, 880), (645, 1030), (430, 1125), (130, 1040)], 8) * ramp(lum, .12, .35)
    core = np.clip(spot(430, 970, 130) + spot(270, 960, 110) * .6, 0, 1)
    s.lights.append(lambda t: 1 + (1 - np.clip(lum * 1.05, 0, 1)) * cry * (core * (.45 - .85 * np.cos(TAU * t)) * .5 + (N(5, 49, 80, 110, 0, t * 5) - .5) * .8 + .9 * np.exp(-(((U * .8 + V * .45) - (200 + 1700 * t)) / 70) ** 2)))
    s.lights.append(lambda t: 1 + .30 * m * (-np.cos(TAU * t)))
    s.adds.append(lambda t: (col((spot(430, 970, 190) * .10 * (.5 - .5 * np.cos(TAU * t))), (1., .66, .32)), None))
    return s.flies((60, 480, 700, 1050), 26, (1., .85, .62), r=.8, a=.7).go()


def ventana(d):
    s = S(d, 'ventana')
    q = N(8, 51, 60, 40) * TAU; br = ramp(s.lum, .2, .5)
    s.lights.append(lambda t: 1 + .10 * br * np.sin(q + TAU * 3 * t)); _, base = s.go()
    return FR, glass(base, G(s.I, 5))


def lluviacafe(d):
    """Una taza humeante frente a la ventana: dos imágenes propias (café y calle de neón) en una escena."""
    q = W / 960.; up = 100                                     # la taza baja un poco para dejarle sitio a la ventana
    c = cv2.imread(f'{d}/cafe.png').astype(np.float32) / 255; z = cv2.imread(f'{d}/ciudad.png').astype(np.float32) / 255
    top = 752; k = np.clip((np.arange(960, dtype=np.float32) - 150) / 670, 0, 1)[None, :, None]
    bg = G(c[:top, 60:240].mean(1, keepdims=True), 3).reshape(top, 1, 3) * (1 - k) + G(c[:top, 730:910].mean(1, keepdims=True), 3).reshape(top, 1, 3) * k
    m = np.zeros((2048, 960), np.float32); m[225:top, 270:680] = 1; m = G(m, 14)[:top, :, None]
    st = np.zeros((2048, 960), np.float32); st[:top] = np.clip((c[:top] - bg).mean(2) - .006, 0, 1) * m[..., 0]
    c[:top] = c[:top] * (1 - m) + bg * m
    fit = lambda a: cv2.resize(cv2.copyMakeBorder(a, up, 0, 0, 0, cv2.BORDER_REPLICATE)[:1707], (W, H), interpolation=cv2.INTER_CUBIC)
    cup, st = np.clip(fit(c), 0, 1), np.clip(fit(st), 0, 1); hz = int((680 + up) * q)
    # La calle, muy desenfocada, detrás del vidrio
    zz = cv2.resize(z[560:1560], (W, hz + 60), interpolation=cv2.INTER_AREA) ** 2.2; rr = int(20 * q); disc = np.zeros((2 * rr + 1,) * 2, np.float32); cv2.circle(disc, (rr, rr), rr, 1, -1, cv2.LINE_AA)
    street = np.zeros((H, W, 3), np.float32); street[:hz + 60] = (cv2.filter2D(G(zz, 5), -1, disc / disc.sum()) * 1.9) ** (1 / 2.2)
    street = np.clip(street + np.array([.045, .030, .026], np.float32), 0, 1)
    wall = 1 - ramp(Y, hz - 26 * q, hz - 18 * q)               # alféizar oscuro bajo el vidrio
    bar = np.clip(1.5 - np.abs(X - 838 * q) / (13 * q), 0, 1); edge = np.exp(-((X - 822 * q) / (2.2 * q)) ** 2) * wall
    win = (wall * (1 - np.clip(bar * 1.5, 0, 1)))[..., None]
    sill = np.exp(-((Y - (hz - 14 * q)) / (3 * q)) ** 2)
    glow = np.zeros((H, W, 3), np.float32); h2 = min(H - hz, hz); glow[hz:hz + h2] = street[hz - h2:hz][::-1]
    glow = G(glow, 34 * q) * (ramp(Y, hz - 4, hz + 30 * q) * (1 - ramp(Y, hz, hz + 620 * q)))[..., None]
    table = (Y >= hz).astype(np.float32)[..., None]
    room = np.zeros_like(cup) + np.array([.030, .024, .022], np.float32); room = room + col(sill, [.10, .07, .06]) + street * edge[..., None] * .35
    room = room * (1 - table) + (cup * .80 + glow * (.09 + cup * .55)) * table
    ph = noise(tile(8, 51), 80 * q, 60 * q) * TAU; br = ramp(street.max(2), .25, .6)
    rain = glass(lambda t: street * (1 + .14 * br * np.sin(ph + TAU * 2 * t))[..., None], cv2.resize(street[:hz - int(30 * q)], (W, H), interpolation=cv2.INTER_LINEAR))
    N1, N2 = tile(4, 3), tile(6, 4); x0, y0 = 480 * q, (760 + up) * q; rise = np.clip((y0 - Y) / (540 * q), 0, 1); tint = G(street, 60 * q)

    def f(t):
        o = rain(t) * win + room * (1 - win); a = 0
        bx = ((noise(N1, 210 * q, 260 * q, 0, t * 4) - .5) * 120 + (noise(N2, 90 * q, 130 * q, 0, t * 6) - .5) * 34) * rise * q
        for j in range(3):
            p = (t * 2 + j / 3) % 1; g = .82 + .36 * p
            a = a + cv2.remap(st, ((X - x0) / g + x0 + bx).astype(np.float32), (y0 - (y0 - Y) / g + (p - .5) * 190 * q * np.clip(rise * 3, 0, 1)).astype(np.float32), cv2.INTER_LINEAR) * np.sin(np.pi * p) ** 2 * .9
        a = np.clip(a * ramp(Y, 140 * q, 420 * q), 0, 1)[..., None]
        return o * (1 - a * .5) + a * (.75 + tint * 1.4)
    return FR, f


def glass(base, lin):
    """Gotas quietas y gotas que resbalan sobre [base], con la escena [lin] vista al revés dentro de cada una."""
    rs = np.random.RandomState(3)
    small = cv2.flip(cv2.resize(lin, (W // 4, H // 4), interpolation=cv2.INTER_AREA), -1)     # en la gota, la calle se ve al revés
    fixed = [(rs.uniform(0, 756), rs.uniform(0, 1344), rs.uniform(1.3, 6.5) * (1 if rs.rand() < .85 else 1.5)) for _ in range(620)]
    run = [(rs.uniform(20, 736), rs.rand(), rs.uniform(5.5, 9.5), rs.randint(1, 3), rs.rand()) for _ in range(16)]
    def stamp(h, x, y, r, e=1.25):
        x, y, r = x * K, y * K, r * K; x0, x1, y0, y1 = int(max(0, x - r - 1)), int(min(W, x + r + 2)), int(max(0, y - r * e - 1)), int(min(H, y + r * e + 2))
        if x1 <= x0 or y1 <= y0: return
        z = np.clip(1 - ((X[y0:y1, x0:x1] - x) / r) ** 2 - ((Y[y0:y1, x0:x1] - y) / (r * e)) ** 2, 0, 1) ** .5 * r
        h[y0:y1, x0:x1] = np.maximum(h[y0:y1, x0:x1], z)
    h0 = np.zeros((H, W), np.float32)
    for x, y, r in fixed: stamp(h0, x, y, r, 1.1)
    def f(t):
        h = h0.copy(); wipe = np.ones((H, W), np.float32)
        for x, f0, r, c, f1 in run:
            q = (t * c + f0) % 1; w = lambda e: -60 + 1480 * (e + .035 * np.sin(TAU * e * 5 + f1 * 9)); wx = lambda y: x + 5 * np.sin(y / 90 + f1 * 9)
            y = w(q); a = max(-60, y - 330)
            P = [(int(wx(v) * K), int(v * K)) for v in np.linspace(a, y - r, 14)]
            tr = np.zeros((H, W), np.uint8); cv2.polylines(tr, [np.array(P, np.int32)], False, 255, int(r * 1.5 * K), cv2.LINE_AA)
            fade = ramp(V, y - 330, y - 200); wipe *= 1 - tr / 255. * fade
            h *= 1 - tr / 255. * fade * .96
            for j in range(9): stamp(h, wx(y - 45 - j * 32) + 1.5 * np.sin(j * 7 + f1), y - 45 - j * 32, 1.2 + 1.5 * (np.sin(j * 13 + f1 * 20) ** 2) * (1 - j / 10), 1.1)
            stamp(h, wx(y), y, r, 1.45)
        gx, gy = cv2.Sobel(h, cv2.CV_32F, 1, 0, ksize=3) / 8, cv2.Sobel(h, cv2.CV_32F, 0, 1, ksize=3) / 8
        gx, gy = np.clip(gx, -2.2, 2.2), np.clip(gy, -2.2, 2.2); al = np.clip(h / (1.1 * K), 0, 1)[..., None]
        ref = cv2.remap(small, (W - X + gx * 100) / 4, (H - (Y * .55 + 560 * K) - gy * 110) / 4, cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT)
        rim = np.clip(-gy * .8 - gx * .35, 0, 1.4) ** 3; lit = ref * 1.35 + col(rim * .10, (1, .92, .86)) + .012
        lit = lit * (1 - .30 * np.clip(gy, 0, 1))[..., None]
        o = base(t); return o * (1 - al) + lit * al
    return f


CY = (1., .85, .45)          # turquesa
def E(x, y, a, b, soft=10):
    m = np.zeros((H, W), np.float32); cv2.ellipse(m, (int(x * K), int(y * K)), (int(a * K), int(b * K)), 0, 0, 360, 1., -1); return G(m, soft * K)


def faro2(d):
    s = S(d, 'faro2')
    sky = area([(0, 0), (756, 0), (756, 830), (320, 800), (300, 725), (230, 720), (225, 800), (0, 800)], soft=6)
    s.stars(sky * (V < 700)); s.drift(sky * ramp(V, 480, 600), 8); s.meteor(560, 60, -240, 190)
    m = area([(318, 857), (756, 857), (756, 1215), (640, 1200), (520, 1180), (432, 1165), (480, 1105), (452, 1050), (432, 1000), (400, 1010), (362, 960), (312, 950), (302, 870)], rocks=[(490, 1098, 54, 42), (522, 1148, 22, 13), (574, 1180, 28, 12), (627, 1197, 17, 9), (334, 879, 22, 13)], soft=3)
    m2 = area([(130, 880), (222, 862), (222, 940), (170, 990), (100, 1010), (0, 960), (0, 945), (110, 938), (130, 915)], rocks=[(155, 915, 32, 18)], soft=3)
    s.water(m + m2, 3.4, 857, 1200, wl=(4., 16.)); s.flow(m + m2, -.85, .4, 6, 26)
    be = poly([(293, 780), (756, 845), (756, 985), (620, 975), (293, 803)], 10); hz = tile(4, 45)
    s.lights.append(lambda t: 1 + be * (.22 * np.sin(TAU * t) + .7 * (noise(hz, 120, 60, t * 4, x=U, y=V) - .5)))
    s.sway(area([(380, 1190), (756, 1170), (756, 1344), (380, 1344)], soft=10) + area([(0, 1130), (170, 1150), (230, 1300), (0, 1344)], soft=10), 1.5)
    return s.lamp(264, 788, 46, a=.10).lamp(247, 877, 12, a=.08).lamp(247, 931, 12, a=.08).flies((20, 1070, 720, 1290), 18, (.12, .9, .95)).go()


def pozo(d):
    s = S(d, 'pozo')
    well = poly([(193, 835), (262, 708), (492, 738), (566, 832), (484, 852), (486, 1010), (264, 1040), (264, 852)], 4)
    s.stars(area([(430, 20), (480, 60), (540, 200), (620, 260), (560, 300), (240, 300), (320, 200)], rocks=[(500, 200, 34, 34)], soft=6), 14)
    s.sway(area([(0, 0), (430, 0), (380, 140), (310, 225), (180, 300), (0, 310)], soft=12) + area([(480, 0), (756, 0), (756, 320), (560, 320), (500, 120)], soft=12) + area([(0, 1165), (200, 1190), (210, 1344), (0, 1344)], soft=12), 1.5)
    s.mist(poly([(150, 750), (680, 750), (680, 920), (150, 920)], 34) * (1 - well), (.50, .36, .22), .32)
    g = np.clip(1.2 - np.hypot((U - 393) / 34, (V - 965) / 46), 0, 1); s.warps.append(lambda t: (g * 6 * np.sin(TAU * 2 * t) * ramp(V, 905, 990), 0 * U))
    s.water(E(392, 1032, 60, 11, 3), 2.4, 900, 1100); s.lamp(395, 1022, 66, (.45, .75, 1.), .09)
    for x, y, r in ((303, 1180, 26), (532, 1136, 20), (131, 984, 14)): s.lamp(x, y, r, a=.10)
    return s.flies((30, 860, 730, 1300), 30, (.12, .95, .92)).go()


def tren(d):
    s = S(d, 'tren')
    s.stars(area([(0, 0), (756, 0), (756, 560), (620, 590), (520, 570), (330, 590), (230, 560), (0, 540)], soft=6)); s.meteor(180, 70, 260, 170, .4)
    sm = poly([(484, 965), (472, 898), (420, 868), (330, 826), (240, 786), (100, 768), (0, 775), (0, 872), (60, 892), (180, 897), (240, 907), (300, 928), (400, 932), (470, 985)], 7)
    s.flows.append((sm, -.95, -.22, 5, 58))
    a = tile(5, 71); s.lights.append(lambda t: 1 + sm * .5 * (noise(a, 70, 60, t * 5, 0, x=U, y=V) - .5))
    s.smoke(481, 972, -250, -110, 6, 54, .34, (.66, .70, .74), 24, 9, 2)
    m = area([(150, 1242), (232, 1206), (270, 1180), (303, 1165), (303, 1252), (258, 1292), (180, 1344), (0, 1344), (0, 1312)], rocks=[(160, 1257, 24, 14), (290, 1253, 20, 12), (170, 1304, 20, 11)], soft=2)
    m2 = area([(377, 1080), (428, 1052), (430, 1110), (378, 1225)], soft=2) + area([(312, 942), (372, 906), (440, 917), (452, 934), (380, 958)], soft=2)
    s.water(m + m2, 2., 900, 1344); s.flow(m + m2, -.85, .5, 8, 26)
    s.mist(poly([(220, 660), (560, 640), (560, 760), (300, 770)], 34), (.44, .34, .24), .42)
    s.mist(E(400, 1035, 45, 12, 8), (.6, .56, .5), .5, 19)
    for x, y in ((20, 915), (95, 932), (190, 955), (245, 968), (357, 983)): s.lamp(x, y, 34, a=.03)
    return s.lamp(498, 990, 52, (.45, .80, 1.), .12).lamp(590, 1000, 90, (.35, .7, 1.), .03).go()


def sub(s, plants, jelly, fish, bub, sand):
    s.sway(sum(area(p, soft=8) for p in plants), 3.2)
    for i, (x, y, a, b) in enumerate(jelly): s.bob(x, y, a, b, 1.6, 6., 1 + i % 2, i * .37)
    for i, (x, y, a, b) in enumerate(fish): s.bob(x, y, a, b, 7., 1.6, 1, i * .29)
    s.rays(ramp(V, 420, 680) * (1 - ramp(V, 780, 1130)), 378, -250, .16)
    s.caustic(poly(sand, 26), .55); s.bubbles(bub)
    return s.flies((20, 760, 736, 1300), 26, (1., .9, .45), r=1.3, a=.8).go()


def ancla(d):
    s = S(d, 'ancla')
    return sub(s, [[(0, 1040), (120, 1070), (178, 1100), (165, 1250), (0, 1240)], [(40, 780), (150, 810), (140, 1020), (30, 1000)], [(235, 770), (340, 790), (330, 860), (225, 880)], [(640, 860), (756, 850), (756, 1070), (640, 1070)]],
               [(158, 1105, 52, 74), (140, 1012, 30, 46), (209, 950, 20, 36), (462, 1085, 28, 44), (643, 1105, 38, 56), (194, 1147, 22, 34)],
               [(660, 795, 80, 40), (645, 995, 95, 38), (570, 1235, 110, 60), (215, 1190, 56, 60)], [(175, 915), (560, 860)], [(130, 1170), (620, 1150), (640, 1344), (240, 1344)])


def ballena(d):
    s = S(d, 'ballena')
    s.bob(345, 980, 330, 175, 5., 9., 1, 0, .012)
    g = E(110, 890, 95, 60, 18); s.warps.append(lambda t: (0 * U, g * 5 * np.sin(TAU * t + 1.2)))
    for x, y, r in ((178, 1178, 34), (212, 1232, 34), (495, 1230, 28), (237, 1200, 24)): s.lamp(x, y, r, CY, .10)
    s.lamp(608, 1103, 18, a=.12)
    return sub(s, [[(30, 1000), (150, 1010), (150, 1190), (30, 1180)], [(630, 1110), (756, 1110), (756, 1344), (600, 1344)], [(110, 1250), (230, 1250), (230, 1344), (110, 1344)]],
               [(250, 1112, 30, 42), (621, 988, 20, 36), (142, 1003, 14, 20)], [(110, 1235, 95, 60), (437, 1142, 40, 22), (605, 1195, 32, 18), (270, 1285, 40, 26)], [(219, 800), (110, 880), (470, 850)], [(250, 1180), (450, 1160), (470, 1300), (300, 1344)])


def leon(d):
    s = S(d, 'leon')
    s.stars(area([(0, 0), (756, 0), (756, 590), (0, 590)], soft=4), 120, thr=.05); s.meteor(620, 120, -260, 130)
    s.sway(area([(0, 830), (185, 830), (175, 1050), (0, 1080)], soft=14) + area([(445, 760), (756, 760), (756, 1030), (690, 1000), (560, 925), (450, 915)], soft=14) + area([(0, 1190), (340, 1200), (330, 1344), (0, 1344)], soft=14), 1.5)
    s.sway(E(310, 1000, 110, 80, 26), .9, 13).breathe(560, 1000, 130, 90, .022).breathe(320, 960, 120, 130, .010)
    return s.lamp(264, 873, 7, (.10, .55, 1.), .05).lamp(327, 875, 7, (.10, .55, 1.), .05).mist(poly([(0, 640), (756, 640), (756, 760), (0, 760)], 30), (.16, .13, .10), .4).go()


def tigre(d):
    s = S(d, 'tigre')
    m = area([(212, 1200), (420, 1200), (500, 1150), (620, 1145), (756, 1170), (756, 1344), (205, 1344)], rocks=[(362, 1277, 22, 14), (735, 1262, 30, 20), (290, 1228, 34, 10)], soft=4); s.water(m, 3., 1140, 1344, wl=(6., 13.))
    s.sway(area([(0, 0), (360, 0), (340, 110), (210, 240), (160, 460), (0, 460)], soft=14) + area([(530, 0), (756, 0), (756, 260), (540, 220)], soft=14) + area([(0, 740), (110, 760), (280, 820), (100, 940), (0, 930)], soft=14), 1.6)
    s.breathe(270, 985, 130, 95, .024).breathe(490, 990, 80, 90, .008)
    s.lamp(470, 970, 6, (.10, .6, 1.), .05).lamp(528, 970, 6, (.10, .6, 1.), .05)
    return s.mist(poly([(240, 560), (600, 560), (640, 830), (260, 830)], 40), (.26, .24, .16), .40).flies((40, 560, 720, 860), 10, (.12, .85, .75), a=.6).go()


def pantera(d):
    s = S(d, 'pantera')
    s.sway(area([(0, 800), (200, 840), (200, 1040), (110, 1130), (0, 1110)], soft=10) + area([(0, 1180), (240, 1200), (400, 1310), (300, 1344), (0, 1344)], soft=10) + area([(580, 1010), (756, 1000), (756, 1200), (590, 1130)], soft=10) + area([(600, 600), (756, 600), (756, 960), (640, 900)], soft=14), 2.)
    s.breathe(490, 920, 110, 95, .022).breathe(330, 960, 80, 100, .007)
    t1 = E(700, 990, 40, 50, 14); s.warps.append(lambda t: (t1 * 5 * np.sin(TAU * 2 * t), t1 * 3 * np.sin(TAU * 2 * t + 1)))
    s.lamp(293, 971, 10, (.20, .95, .95), .10).lamp(368, 971, 10, (.20, .95, .95), .10)
    return s.mist(poly([(260, 560), (620, 560), (640, 780), (300, 780)], 40), (.20, .18, .13), .40).flies((30, 620, 730, 1300), 14, (.15, .9, .6), a=.7).go()


def castillo(d):
    s = S(d, 'castillo')
    sky = area([(0, 0), (756, 0), (756, 790), (430, 780), (400, 600), (240, 535), (115, 570), (105, 750), (0, 740)], soft=4)
    s.stars(sky, 130, thr=.05); s.meteor(660, 90, -300, 200, .55); s.mist(sky * np.exp(-((V - 760 + U * .8) / 200) ** 2), (.26, .16, .12), .3, 27, (240, 160))
    s.mist(poly([(430, 830), (756, 820), (756, 950), (560, 960)], 28), (.30, .25, .20), .5)
    s.sway(area([(530, 1190), (756, 1180), (756, 1344), (530, 1344)], soft=12) + area([(0, 1110), (190, 1130), (150, 1210), (0, 1230)], soft=12), 1.2)
    return s.lamp(292, 1002, 120, a=.07).lamp(292, 1002, 26, a=.16, seed=3).go()


def playa(d):
    s = S(d, 'playa')
    m = area([(0, 676), (756, 676), (756, 1205), (600, 1140), (480, 1128), (340, 1102), (290, 1068), (160, 1058), (170, 1030), (110, 1010), (0, 988)], rocks=[(168, 1002, 64, 30), (70, 894, 30, 16), (186, 923, 34, 16), (55, 966, 32, 14), (298, 1048, 30, 14), (386, 960, 26, 13), (326, 1000, 28, 9), (68, 998, 16, 7)], soft=2.5)
    s.water(m, 3.6, 676, 1180, wl=(4., 17.)); s.flow(m * (V > 780), -.35, .92, 6, 24)
    b, g, r = cv2.split(s.I); bl = G(ramp(b - r, .12, .5) * m, 3); a1, a2 = tile(5, 73), tile(7, 74)
    s.lights.append(lambda t: 1 + bl * (1.5 * (noise(a1, 170, 80, t * 5, 0, x=U, y=V) - .5) + .5 * (noise(a2, 50, 30, -t * 7, 0, x=U, y=V) - .5) + .16 * np.sin(TAU * 2 * t)))
    gl = G(bl, 28 * K); s.adds.append(lambda t: (col(gl * .10 * (1 + .6 * np.sin(TAU * 2 * t)), (1., .55, .12)), None))
    s.stars(area([(0, 0), (756, 0), (756, 620), (0, 620)], soft=4), 90, thr=.05); s.meteor(150, 110, 280, 150, .35)
    return s.flies((40, 800, 740, 1130), 30, (1., .72, .22), r=1.1, a=.8).go()


def buho(d):
    s = S(d, 'buho')
    s.sway(area([(0, 0), (390, 0), (370, 130), (290, 330), (180, 420), (0, 440)], soft=14) + area([(450, 140), (756, 140), (756, 560), (560, 560), (460, 480)], soft=14) + area([(0, 1160), (260, 1230), (250, 1344), (0, 1344)], soft=10), 1.4)
    s.breathe(470, 960, 110, 140, .016)
    s.mist(poly([(560, 680), (756, 660), (756, 1010), (650, 1010), (600, 860)], 34), (.32, .29, .25), .50).mist(poly([(190, 760), (300, 760), (320, 1000), (190, 1000)], 34), (.24, .22, .18), .35, 17)
    return s.lamp(343, 771, 12, (.05, .50, 1.), .07).lamp(403, 771, 12, (.05, .50, 1.), .07).flies((40, 600, 720, 1000), 8, (.12, .80, .75), a=.5).go()


def gato(d):
    s = S(d, 'gato')
    s.breathe(480, 1020, 95, 115, .016); t1 = E(452, 1150, 34, 30, 10); s.warps.append(lambda t: (t1 * 3 * np.sin(TAU * 2 * t), t1 * 2.4 * np.sin(TAU * 2 * t + 1)))
    s.sway(area([(290, 980), (350, 990), (350, 1060), (290, 1060)], soft=6) + area([(560, 910), (640, 920), (630, 960), (560, 960)], soft=6), 1.2)
    s.lamp(344, 861, 8, (.25, .95, .95), .06).lamp(393, 862, 8, (.25, .95, .95), .06)
    return s.lamp(240, 1078, 190, a=.05).lamp(240, 1078, 40, a=.16, seed=5).flies((60, 700, 560, 1200), 16, (.30, .62, .9), r=.8, a=.35).go()


def olivo(d):
    s = S(d, 'olivo')
    s.stars(area([(0, 0), (756, 0), (756, 860), (580, 860), (640, 780), (575, 650), (470, 640), (440, 570), (330, 480), (130, 465), (90, 530), (0, 530)], soft=5)); s.meteor(690, 100, -280, 170); s.meteor(120, 60, 230, 140, .22)
    s.sway(area([(0, 548), (130, 478), (310, 488), (440, 580), (570, 660), (625, 790), (560, 860), (330, 830), (200, 800), (0, 720)], soft=8), 2.).sway(area([(0, 1080), (360, 1190), (400, 1344), (0, 1344)], soft=14) + area([(600, 1060), (756, 1080), (756, 1200), (610, 1150)], soft=8), 1.4, 15)
    return s.water(area([(280, 880), (756, 880), (756, 1090), (595, 1090), (545, 985), (420, 960), (375, 950)], soft=5), 2.2, 880, 1120).go()


def artico(d):
    s = S(d, 'artico')
    s.breathe(460, 965, 110, 85, .024).breathe(325, 950, 60, 70, .008)
    s.stars(area([(0, 0), (756, 0), (756, 640), (0, 640)], soft=4), 90, thr=.05).stars(area([(0, 1020), (756, 1090), (756, 1344), (0, 1344)], soft=4), 0, 8, .3)
    s.drift(poly([(0, 180), (400, 200), (400, 640), (0, 640)], 40), 12).mist(poly([(0, 600), (756, 620), (756, 780), (0, 780)], 34), (.30, .25, .21), .40)
    return s.snow().go()


def ciervo(d):
    s = S(d, 'ciervo')
    sky = area([(0, 0), (756, 0), (756, 630), (430, 690), (310, 560), (190, 518), (0, 540)], rocks=[(503, 218, 44, 44)], soft=6)
    deer = poly([(195, 930), (320, 930), (310, 815), (450, 815), (425, 1000), (365, 1120), (185, 1120)], 6)
    s.stars(sky); s.drift(sky, 9); s.meteor(120, 70, 230, 120, .3)
    s.mist(poly([(420, 730), (756, 700), (640, 860), (560, 1080), (400, 1060)], 34) * (1 - deer), (.50, .40, .30), .42).mist(poly([(190, 740), (330, 740), (310, 900), (230, 920)], 26) * (1 - deer), (.46, .38, .28), .34, 17)
    s.sway(area([(0, 650), (230, 690), (240, 830), (120, 850), (0, 850)], soft=10) + area([(0, 1160), (170, 1190), (200, 1344), (0, 1344)], soft=10) + area([(570, 1120), (756, 1100), (756, 1200), (600, 1190)], soft=8), 1.5)
    s.breathe(290, 985, 90, 60, .014)
    s.lamp(208, 1238, 42, CY, .10).lamp(108, 1078, 20, CY, .10).lamp(540, 1208, 46, a=.10)
    return s.flies((30, 1040, 730, 1310), 26, (.12, .92, .95)).go()


def zorro(d):
    s = S(d, 'zorro')
    s.stars(area([(400, 10), (440, 10), (560, 200), (500, 400), (400, 420), (340, 330), (235, 250)], soft=6), 14)
    s.sway(area([(0, 0), (420, 0), (390, 160), (220, 200), (210, 270), (0, 310)], soft=12) + area([(460, 0), (756, 0), (756, 360), (590, 350), (480, 210)], soft=12) + area([(0, 900), (140, 930), (130, 1030), (0, 1040)], soft=8) + area([(0, 1090), (210, 1190), (240, 1344), (0, 1344)], soft=10) + area([(590, 1120), (756, 1100), (756, 1344), (640, 1344)], soft=10), 1.5)
    s.breathe(470, 1060, 95, 75, .030).breathe(310, 1080, 60, 50, .008)
    for x, y, r, c in ((559, 1000, 38, None), (565, 1190, 34, None), (187, 1112, 28, CY), (688, 988, 22, CY)): s.lamp(x, y, r, c or (.25, .60, 1.), .10)
    s.mist(poly([(200, 720), (560, 720), (560, 910), (200, 910)], 34), (.40, .30, .16), .32)
    return s.flies((40, 800, 720, 1300), 32, (.12, .92, .95)).go()


def lobo(d):
    s = S(d, 'lobo')
    wolf = poly([(20, 890), (90, 690), (240, 470), (330, 330), (400, 270), (470, 200), (530, 260), (510, 350), (525, 500), (470, 620), (470, 830), (510, 880), (560, 880), (600, 920), (620, 1080), (680, 1344), (0, 1344), (0, 980), (90, 970)], 4)
    s.drift(area([(0, 50), (180, 140), (330, 260), (310, 340), (260, 450), (0, 390)], soft=14) + area([(540, 370), (756, 340), (756, 590), (540, 580)], soft=14), 10)
    s.sway(E(270, 640, 210, 330, 30) * wolf, .9)
    s.mist(poly([(0, 420), (260, 400), (170, 600), (60, 760), (0, 900)], 26) * (1 - wolf), (.95, .55, .26), .34).mist(poly([(480, 700), (756, 700), (756, 1344), (640, 1344), (600, 900), (480, 860)], 30) * (1 - wolf), (.95, .56, .28), .40, 17)
    wf = poly([(150, 1030), (235, 1040), (300, 1100), (322, 1160), (400, 1200), (475, 1344), (370, 1344), (270, 1250), (230, 1130), (180, 1112), (165, 1050)], 5)
    s.flow(wf, .5, .87, 12, 40); a = tile(9, 77); s.lights.append(lambda t: 1 + wf * .6 * (noise(a, 26, 40, 0, -t * 9, x=U, y=V) - .5))
    s.mist(E(440, 1310, 90, 50, 22), (.95, .66, .40), .55, 23, (120, 70))
    mo = E(523, 191, 230, 230, 60) * (1 - wolf); s.lights.append(lambda t: 1 + .09 * mo * np.sin(TAU * t))
    return s.lamp(424, 263, 9, (1., .75, .35), .30).go()


ALL = dict(vagon=vagon, niebla=niebla, cabana=cabana, molino=molino, torii=torii, locomotora=locomotora, lago=lago, muelle=muelle, jardin=jardin,
           luna=luna, bote=bote, bicicleta=bicicleta, puente=puente, faro=faro, brasas=brasas, geoda=geoda, ventana=ventana, lluviacafe=lluviacafe,
           faro2=faro2, pozo=pozo, tren=tren, ancla=ancla, ballena=ballena, leon=leon, tigre=tigre, pantera=pantera, castillo=castillo, playa=playa, buho=buho, gato=gato, olivo=olivo,
           artico=artico, ciervo=ciervo, zorro=zorro, lobo=lobo)

if __name__ == '__main__':
    cv2.setNumThreads(1)
    test = '--prueba' in sys.argv; a = [x for x in sys.argv[1:] if not x.startswith('--')]
    for n in a[2:] or ALL:
        F, f = ALL[n](a[0])
        if test:
            for i in (0, 9, 150): cv2.imwrite(f'{a[1]}/{n}_{i:03d}.jpg', (np.clip(f(i / F), 0, 1) * 255).astype(np.uint8))
        else: R.render(n, F, f, a[1])
