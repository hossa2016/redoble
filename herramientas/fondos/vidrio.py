#!/usr/bin/env python3
"""Vidrio y luces: da movimiento a las imágenes generadas por el autor con Gemini.

Uso: ANCHO=1080 python3 vidrio.py CARPETA_IMAGENES CARPETA_SALIDA [nombre…] [--prueba]
Las zonas se miden sobre 756 × 1680.
"""
import os
import sys
os.environ['ALTO'] = str(int(os.environ.get('ANCHO', 900)) * 20 // 9)
import cv2
import numpy as np
from paisajes import R, W, H, K, U, V, N, G, TAU, ramp, tile, noise, col, FR
from heroes import Q


class Vidrio(Q):
    def __init__(s, d, n): super().__init__(d, n); s.tints = []

    def twist(s, amp=6., wl=230., turns=1, axis=378., dy=5.):
        """Gira un poco sobre sí mismo: cada altura va a su paso, y todo sube y baja."""
        q = V / wl; s.warps.append(lambda t: (amp * np.sin(TAU * turns * t + q) + (U - axis) * .018 * np.sin(TAU * turns * t + q * .7 + 1), dy * np.sin(TAU * turns * t + .6))); return s

    def breathe_all(s, amp=7., seed=3):
        s.warps.append(lambda t: (np.sin(V / 420 + TAU * t) * amp, np.sin(U / 380 + TAU * t + seed) * amp)); return s

    def iris(s, a=.34, turns=2, seed=5, size=150):
        """Los colores del vidrio corren como en una pompa de jabón."""
        m = ramp(s.lum, .02, .22) * (1 - .6 * ramp(s.lum, .6, .9)); q = N(8, seed, size, size) * TAU * 1.5 + (U + V) / 210
        s.tints.append(lambda t: np.dstack([1 + m * a * np.sin(q + TAU * turns * t + k * 2.1) for k in range(3)])); return s

    def sweep(s, a=.8, turns=1, width=110, angle=.5, f0=0., lo=None):
        """Un brillo que recorre la pieza y no toca el negro."""
        m = ramp(s.lum, .05, .45); d = U * np.cos(angle) + V * np.sin(angle); lo, hi = float(d.min()) + 300 if lo is None else lo, float(d.max()) + 260
        s.tints.append(lambda t: (1 + m * a * np.exp(-((d - (lo + (hi - lo) * ((t * turns + f0) % 1))) / width) ** 2))[..., None]); return s

    def go(s):
        F, f = super().go()
        def g(t):
            o = f(t)
            for k in s.tints: o = o * k(t)
            return o
        return F, g


def small(s, L, seed=1):
    """Las burbujas sueltas suben y bajan, cada una a su tiempo."""
    rs = np.random.RandomState(seed)
    for x, y, r in L: s.bob(x, y, r * 1.5 + 5, r * 1.5 + 5, rs.uniform(1, 4), rs.uniform(4, 8) + r * .03, rs.randint(1, 3), rs.rand())
    return s


def burbujas(d):
    s = Vidrio(d, 'burbujas').breathe_all(7.).iris(.22, 2, 5, 120).sweep(.7, 1, 90, .9)
    small(s, [(427, 750, 21), (305, 838, 35), (540, 849, 98), (389, 892, 12), (619, 1013, 57), (127, 1107, 46), (415, 1351, 22), (518, 1407, 31), (378, 1497, 52), (616, 1145, 9), (172, 1175, 9)])
    return s.bubbles([(150, 1560), (330, 1600), (560, 1580), (690, 1400), (60, 1300)], 4, 900).go()


def cinta(d):
    s = Vidrio(d, 'cinta').twist(7., 260., 1, 376., 6.).iris(.20, 2, 15).sweep(.75, 1, 100, 1.1)
    return small(s, [(245, 792, 18), (283, 760, 6), (541, 881, 24), (567, 837, 7), (265, 1322, 16), (450, 1447, 8)]).bubbles([(200, 1560), (560, 1540)], 4, 800).go()


def nudo(d):
    s = Vidrio(d, 'nudo'); cx, cy = 380, 1025; r = np.sqrt((U - cx) ** 2 + (V - cy) ** 2); m = 1 - ramp(r, 330, 420)
    # Se mece girando apenas sobre su centro
    s.warps.append(lambda t: (m * (V - cy) * .035 * np.sin(TAU * t), m * (-(U - cx) * .035 * np.sin(TAU * t) + 6 * np.sin(TAU * t + 1.2))))
    an = np.arctan2(V - cy, U - cx); k = ramp(s.lum, .05, .4) * m
    s.tints.append(lambda t: (1 + k * .55 * np.clip(np.cos(an - TAU * t), 0, 1) ** 6 + k * .35 * np.clip(np.cos(an - TAU * t + np.pi), 0, 1) ** 6)[..., None])
    return s.iris(.20, 2, 25).bubbles([(180, 1480), (420, 1540), (600, 1470)], 3, 900).go()


def ola(d):
    s = Vidrio(d, 'ola'); b = ramp(V, 740, 860) * (1 - ramp(V, 1230, 1330))
    s.warps.append(lambda t: (b * 5 * np.cos(U / 150 - TAU * t), b * 13 * np.sin(U / 150 - TAU * t)))
    s.iris(.20, 3, 35, 110).sweep(.9, 2, 110, .15, lo=-180.)
    return small(s, [(185, 776, 17), (239, 845, 13), (616, 878, 15), (687, 894, 7), (573, 840, 5), (146, 1132, 11), (256, 1125, 5)]).bubbles([(120, 1350), (420, 1420), (640, 1380)], 4, 760).go()


def espiral(d):
    s = Vidrio(d, 'espiral').twist(8., 240., 1, 385., 6.).iris(.18, 2, 45).sweep(.8, 1, 100, 1.3)
    return small(s, [(583, 851, 24), (540, 871, 7), (132, 1102, 23), (178, 1105, 6), (611, 1167, 17), (226, 1361, 11)]).bubbles([(150, 1560), (600, 1560)], 4, 850).go()


def luces(n, seed, amp=62.):
    """Luces de colores sin forma: se deforman mucho y despacio (se calcula en pequeño: no hay detalle que perder)."""
    def f(d):
        k = 6; I = cv2.imread(f'{d}/{n}.jpg').astype(np.float32) / 255; w, h = W // k, H // k; I = G(cv2.resize(I, (w, h), interpolation=cv2.INTER_AREA), 1.5)
        x, y = np.meshgrid(np.arange(w, dtype=np.float32), np.arange(h, dtype=np.float32)); A = amp * K / k
        p = np.random.RandomState(seed).rand(6) * TAU; u, v = x * k / K, y * k / K
        def g(t):
            # Ondas largas (no ruido por celdas): la deformación nunca marca cuadros
            dx = A * (np.sin(TAU * t + v / 260 + p[0]) + .5 * np.sin(TAU * 2 * t + u / 210 - v / 330 + p[1])); dy = A * 1.3 * (np.sin(TAU * t + u / 230 + v / 500 + p[2]) + .5 * np.sin(-TAU * 2 * t + u / 300 + v / 240 + p[3]))
            o = cv2.remap(I, (w / 2 + (x - w / 2) * .84 + dx).astype(np.float32), (y + dy).astype(np.float32), cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT_101) * (1.08 + .22 * np.sin(u / 240 + v / 290 + p[4] + TAU * 2 * t))[..., None]
            return cv2.resize(G(o.astype(np.float32), 1.2), (W, H), interpolation=cv2.INTER_CUBIC)
        return FR, g
    return f


ALL = dict(burbujas=burbujas, cinta=cinta, nudo=nudo, ola=ola, espiral=espiral, norte=luces('norte', 7), rubi=luces('rubi', 17), ambar=luces('ambar', 27), nebulosa=luces('nebulosa', 37))

if __name__ == '__main__':
    cv2.setNumThreads(1)
    test = '--prueba' in sys.argv; a = [x for x in sys.argv[1:] if not x.startswith('--')]
    for n in a[2:] or ALL:
        F_, f = ALL[n](a[0])
        if test:
            for i in (0, 75, 150, 225): cv2.imwrite(f'{a[1]}/{n}_{i:03d}.jpg', (np.clip(f(i / F_), 0, 1) * 255).astype(np.uint8))
        else: R.render(n, F_, f, a[1])
        print(n, 'ok', flush=True)
