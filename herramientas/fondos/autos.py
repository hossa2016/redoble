#!/usr/bin/env python3
"""Autos inventados: da movimiento a las imágenes generadas por el autor con Gemini (sin emblemas).

Uso: ANCHO=1080 python3 autos.py CARPETA_IMAGENES CARPETA_SALIDA [nombre…] [--prueba]
Las zonas se miden sobre 756 × 1680.
"""
import os
import sys
os.environ['ALTO'] = str(int(os.environ.get('ANCHO', 900)) * 20 // 9)
import cv2
import numpy as np
from paisajes import R, W, H, K, U, V, N, G, TAU, ramp, tile, noise, col, poly, area, spot
from fantasia import E, chan, CYAN, WARM
from vidrio import Vidrio

CLARO = (1., .96, .88)


class Auto(Vidrio):
    def listo(s, car, sky, nubes=(.62, .56, .52), k=.85):
        """Lo común: nubes que pasan, un reflejo que recorre la carrocería y bruma baja sobre el piso."""
        s.car = poly(car, 2.5); cie = area(sky, soft=9); s.drift(cie, 15).mist(cie, nubes, .30, 7, (260, 90))
        m = s.car * ramp(s.lum, .06, .42); d = U * .94 + V * .34; x0 = min(p[0] for p in car) + 260; x1 = max(p[0] for p in car) + 420
        # Dos pasadas por vuelta; entre una y otra queda fuera del auto
        s.tints.append(lambda t: (1 + m * (k * np.exp(-((d - (x0 - 200 + (x1 - x0 + 400) * ((t * 2) % 1))) / 46) ** 2) + .4 * k * np.exp(-((d - (x0 - 290 + (x1 - x0 + 400) * ((t * 2) % 1))) / 22) ** 2)))[..., None])
        piso = ramp(V, 1000, 1180) * (1 - s.car)
        return s.mist(piso, (.34, .33, .33), .26, 21, (230, 60)).mist(ramp(V, 760, 900) * (1 - ramp(V, 1060, 1160)) * (1 - s.car), (.52, .50, .50), .16, 27, (260, 50))

    def faros(s, m, c, refl, turns=3, a=.30, glow=.22):
        """Las luces del auto respiran y su reflejo en el piso respira con ellas."""
        b = lambda t: .5 + .5 * np.sin(TAU * turns * t) + .10 * np.sin(TAU * 13 * t) * np.sin(TAU * 2 * t); m = np.clip(m, 0, 1); h = G(m, 16 * K)
        s.tints.append(lambda t: (1 + m * a * (b(t) - .3))[..., None]); s.adds.append(lambda t: (col(h * glow * b(t), c), None))
        for x, y, rx, ry, k in refl:
            e = np.exp(-(((U - x) / rx) ** 2 + ((V - y) / ry) ** 2)) * (1 - s.car); s.tints.append(lambda t, e=e, k=k: (1 + e * .32 * (b(t) - .4))[..., None]); s.adds.append(lambda t, e=e, k=k: (col(e * k * b(t), c), None))
        return s

    def rin(s, x, y, rx, ry, turns=4, a=.9):
        """Una luz que da vueltas por el aro."""
        u, v = (U - x) / rx, (V - y) / ry; d = np.sqrt(u * u + v * v); m = (1 - ramp(d, .95, 1.1)) * ramp(d, .3, .6) * ramp(s.lum, .25, .6); an = np.arctan2(v, u)
        s.tints.append(lambda t: (1 + m * a * np.clip(np.cos(an - TAU * turns * t), 0, 1) ** 4 - m * .18)[..., None]); return s


def brillo(s, lo, hi): return G(ramp(s.I.max(2), lo, hi), 1.)


def cobre(d):
    s = Auto(d, 'cobre').listo([(38, 1060), (60, 960), (90, 898), (180, 885), (270, 830), (380, 808), (480, 790), (704, 798), (714, 850), (722, 960), (685, 985), (560, 1012), (490, 1055), (440, 1100), (400, 1092), (320, 1114), (200, 1110), (100, 1087)],
        [(300, 0), (756, 0), (756, 345), (560, 348), (412, 405), (405, 455), (255, 418), (290, 330)])
    b, g, r = chan(s); hot = s.car * ramp(r - b, .28, .55) * brillo(s, .72, .95)
    s.faros(hot, (.22, .55, 1.), [(70, 1150, 60, 70, .05), (335, 1180, 80, 90, .05)])
    for x, y in ((318, 759), (420, 757), (543, 781), (668, 793), (497, 666)): s.lamp(x, y, 20, WARM, .12)
    return s.go()


def pickup(d):
    s = Auto(d, 'pickup').listo([(46, 1050), (52, 920), (120, 870), (210, 850), (290, 790), (400, 774), (580, 778), (640, 830), (706, 850), (714, 940), (690, 1035), (640, 1030), (480, 1060), (440, 1122), (390, 1100), (200, 1086), (90, 1080)],
        [(0, 0), (756, 0), (756, 360), (600, 495), (540, 520), (250, 560), (140, 525), (203, 450), (200, 385), (100, 300), (0, 258)])
    b, g, r = chan(s); led = s.car * brillo(s, .90, .99) * (V < 1000) * (V > 905) * (U < 380); azul = s.car * G(ramp(b - r, .5, .7) * ramp(b, .85, .98), 1.) * (U > 560) * (V > 940)
    s.faros(led, CLARO, [(330, 1330, 70, 120, .05)], a=.10, glow=.30).faros(azul, (1., .55, .15), [(612, 1040, 60, 40, .10)], 4, .4, .5)
    for x, y in ((99, 685), (160, 712), (183, 697), (564, 595), (440, 722), (737, 850), (711, 726)): s.lamp(x, y, 20, WARM, .12)
    return s.go()


def todoterreno(d):
    s = Auto(d, 'todoterreno').listo([(58, 940), (62, 850), (90, 815), (190, 775), (320, 765), (470, 770), (560, 840), (680, 880), (700, 960), (692, 1070), (640, 1092), (570, 1060), (480, 1050), (440, 1120), (370, 1124), (335, 1060), (180, 1020), (130, 1068), (75, 1040)],
        [(565, 0), (756, 0), (756, 345), (695, 315), (690, 285), (607, 238), (498, 283), (495, 330), (400, 353), (400, 372), (488, 405), (488, 436), (230, 330), (95, 255)])
    led = s.car * brillo(s, .88, .99) * (V < 960)
    s.faros(led, CLARO, [(560, 1190, 130, 90, .05)], a=.10, glow=.30)
    for x, y in ((21, 1040), (22, 901), (732, 900), (560, 681), (83, 708), (300, 613), (460, 748), (490, 375), (694, 380)): s.lamp(x, y, 30, WARM, .10)
    return s.go()


def monoplaza(d):
    s = Auto(d, 'monoplaza').listo([(36, 1000), (45, 900), (80, 845), (200, 835), (270, 780), (340, 770), (420, 705), (440, 660), (725, 672), (725, 730), (718, 870), (680, 885), (560, 960), (530, 1050), (400, 1085), (280, 1075), (100, 1040)],
        [(0, 0), (486, 0), (486, 55), (448, 60), (446, 98), (518, 118), (518, 285), (380, 252), (380, 172), (254, 172), (254, 218), (100, 210), (0, 210)], k=.42)
    b, g, r = chan(s); led = G(s.car * ramp(r - b, .55, .8) * ramp(s.I.max(2), .93, 1.) * (V > 930), 1.)
    s.faros(np.clip(led * 1.6, 0, 1), (.10, .42, 1.), [(70, 1090, 60, 40, .05), (380, 1090, 90, 45, .07)], 4, .5, .6)
    for x, y in ((48, 268), (160, 407), (246, 372), (418, 307), (484, 303), (685, 275)): s.lamp(x, y, 30, WARM, .10)
    return s.mist(poly([(0, 560), (756, 560), (756, 700), (0, 720)], 40) * (1 - s.car), (.50, .46, .44), .26, 33, (200, 60)).go()


def angular(d):
    s = Auto(d, 'angular').listo([(52, 900), (62, 830), (200, 782), (330, 774), (480, 785), (590, 850), (690, 900), (710, 1020), (690, 1040), (540, 1062), (330, 1060), (290, 1068), (250, 1010), (130, 985), (70, 988)],
        [(0, 0), (615, 0), (500, 172), (246, 325), (246, 382), (498, 452), (260, 548), (256, 618), (246, 620), (246, 667), (520, 695), (538, 800), (0, 800)])
    b, g, r = chan(s); led = s.car * ramp(np.minimum(b, g) - r, .12, .28) * brillo(s, .70, .92) * (V < 985)
    s.faros(led, (1., .92, .45), [(450, 1180, 70, 110, .07), (440, 1330, 70, 90, .04)], 3, .22, .5).rin(294, 979, 32, 74, 3, .7).rin(80, 934, 22, 54, 3, .7)
    s.water(area([(0, 806), (200, 806), (120, 826), (60, 850), (0, 862)], soft=2), 1.4, 800, 870)
    for x, y in ((16, 890), (740, 896), (357, 576), (750, 333), (752, 644)): s.lamp(x, y, 30, WARM, .12)
    return s.go()


def blanco(d):
    s = Auto(d, 'blanco').listo([(46, 1080), (52, 980), (90, 925), (180, 912), (290, 850), (400, 838), (560, 850), (680, 855), (710, 920), (708, 1020), (660, 1030), (480, 1085), (440, 1132), (380, 1124), (230, 1134), (100, 1105)],
        [(0, 0), (510, 0), (612, 212), (622, 245), (560, 405), (400, 498), (140, 556), (203, 450), (204, 395), (100, 262), (0, 185)], k=.42)
    b, g, r = chan(s); led = s.car * ramp(np.minimum(b, g) - r, .06, .20) * brillo(s, .78, .95) * (U < 560)
    s.faros(led, (1., .95, .55), [(290, 1270, 75, 130, .07), (60, 1180, 40, 70, .05)], 3, .16, .45).rin(436, 1049, 38, 72, 5, 1.1).rin(690, 969, 22, 52, 5, 1.1)
    tira = brillo(s, .80, .98) * (1 - s.car) * ((V > 820) & (V < 900)); s.faros(tira, WARM, [], 2, .12, .25)
    for x, y in ((291, 583), (588, 424), (550, 463)): s.lamp(x, y, 24, WARM, .12)
    return s.go()


ALL = dict(blanco=blanco, cobre=cobre, angular=angular, monoplaza=monoplaza, pickup=pickup, todoterreno=todoterreno)

if __name__ == '__main__':
    cv2.setNumThreads(1)
    test = '--prueba' in sys.argv; a = [x for x in sys.argv[1:] if not x.startswith('--')]
    for n in a[2:] or ALL:
        F_, f = ALL[n](a[0])
        if test:
            for i in (0, 50, 75, 100): cv2.imwrite(f'{a[1]}/{n}_{i:03d}.jpg', (np.clip(f(i / F_), 0, 1) * 255).astype(np.uint8))
        else: R.render(n, F_, f, a[1])
        print(n, 'ok', flush=True)
