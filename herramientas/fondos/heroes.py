#!/usr/bin/env python3
"""Héroes y ciencia ficción: da movimiento a las imágenes generadas por el autor con Gemini.

Uso: ANCHO=1080 python3 heroes.py CARPETA_IMAGENES CARPETA_SALIDA [nombre…] [--prueba]
Las zonas se miden sobre 756 × 1344, como en paisajes.py.
"""
import sys
import cv2
import numpy as np
import paisajes as P
from paisajes import R, W, H, K, U, V, X, Y, N, G, TAU, ramp, tile, noise, col, poly, area, spot
from fantasia import F, E, chan, CYAN, WARM

RED = (.10, .12, 1.)


class Q(F):
    def float_(s, m, ay=5., turns=1, rot=0., cx=378, cy=690):
        """Un objeto entero que flota: sube, baja y se inclina apenas."""
        s.warps.append(lambda t: (m * rot * np.sin(TAU * turns * t + 1) * (V - cy), m * (ay * np.sin(TAU * turns * t) - rot * np.sin(TAU * turns * t + 1) * (U - cx)))); return s

    def traffic(s, path, n, c, turns=3, r0=1., r1=2., seed=1, back=False, m=None, off=0., a=1.):
        """Luces de autos que recorren una vía, con su estela."""
        p = np.array(path, float); L = np.r_[0, np.cumsum(np.hypot(*np.diff(p, axis=0).T))]; L /= L[-1]
        rs = np.random.RandomState(seed); D = [((i + rs.uniform(-.3, .3)) / n, rs.uniform(-1, 1), rs.uniform(.6, 1)) for i in range(n)]
        at = lambda q: (np.interp(q, L, p[:, 0]), np.interp(q, L, p[:, 1]))
        def f(t):
            A = np.zeros((H, W), np.float32)
            for f0, j, b in D:
                q = (t * turns + f0) % 1; q = 1 - q if back else q; r = r0 + (r1 - r0) * q
                x, y = at(q); x2, y2 = at(np.clip(q + (.05 if back else -.05), 0, 1)); w = off + j * 1.6 * r; e = float(b * np.clip(min(q, 1 - q) * 12, 0, 1))
                cv2.line(A, (int((x2 + w) * K * 8), int((y2 + w * .5) * K * 8)), (int((x + w) * K * 8), int((y + w * .5) * K * 8)), e * .35, max(1, int(r * K)), cv2.LINE_AA, 3)
                cv2.circle(A, (int((x + w) * K * 8), int((y + w * .5) * K * 8)), int(r * .8 * K * 8), e, -1, cv2.LINE_AA, 3)
            A = (G(A, .8) + G(A, 4 * K) * 1.2) * a
            return col(A if m is None else A * m, c), None
        s.adds.append(f); return s

    def dust(s, n=120, vx=260, seed=5, c=(.45, .66, 1.), a=.5, y0=700, y1=1344):
        """Polvo que cruza empujado por el viento."""
        rs = np.random.RandomState(seed); D = [(rs.rand(), rs.uniform(y0, y1), rs.uniform(.3, 1) ** 1.5, rs.randint(1, 4), rs.rand()) for _ in range(n)]
        def f(t):
            A = np.zeros((H, W), np.float32)
            for f0, y, z, k, f1 in D:
                q = (t * k + f0) % 1; x = -40 + 840 * q; yy = y - 30 * q + 10 * np.sin(TAU * (q * 2 + f1))
                cv2.line(A, (int(x * K * 8), int(yy * K * 8)), (int((x - 5 * z * k) * K * 8), int((yy + 1) * K * 8)), float(.25 + .6 * z), 1 if z < .7 else 2, cv2.LINE_AA, 3)
            return col((G(A, .9) + G(A, 4) * .6) * a, c), None
        s.adds.append(f); return s

    def twinkle(s, m, a=.5, seed=71, n=3, size=16):
        """Puntos y ventanas que se encienden y se apagan cada uno a su tiempo."""
        q1, q2 = N(48, seed, size, size) * TAU * 3, N(48, seed + 1, size, size) * TAU * 3
        s.lights.append(lambda t: 1 + m * a * (.6 * np.sin(q1 + TAU * n * t) + .4 * np.sin(q2 + TAU * (n + 2) * t))); return s


    def shimmer(s, m, a=.8, seed=77):
        """Las estrellas que ya están en la imagen titilan, sin sumar otras encima."""
        # Se mueve solo lo que cada estrella brilla de más sobre su cielo: nunca queda un punto oscuro
        d = np.clip(s.I - G(s.I, 4 * K), 0, 1) * (ramp(s.lum - G(s.lum, 4 * K), .02, .08) * m)[..., None]; q1, q2 = N(48, seed, 14, 14) * TAU * 3, N(48, seed + 1, 14, 14) * TAU * 3
        s.adds.append(lambda t: (d * (a * (.6 * np.sin(q1 + TAU * 3 * t) + .4 * np.sin(q2 + TAU * 5 * t)) - .1)[..., None], None)); return s

    def behind(s, m):
        """Lo último que se sumó pasa por detrás de [m]."""
        f = s.adds.pop(); k = (1 - m)[..., None]; s.adds.append(lambda t: (f(t)[0] * k, None)); return s


def sat(s): return s.I.max(2) - s.I.min(2)


# ------------------------------------------------------------------ héroes y sombras

def sombra(d):
    s = Q(d, 'sombra'); s.I = np.clip(s.I * 1.18, 0, 1)
    b, g, r = chan(s); eyes = G(ramp(r - g, .18, .5) * poly([(300, 630), (460, 630), (460, 700), (300, 700)], 6), 1.2)
    hood = poly([(255, 725), (300, 560), (380, 505), (450, 550), (505, 730), (560, 790), (640, 830), (650, 1000), (700, 1344), (60, 1344), (130, 1000), (160, 830), (250, 780)], 10)
    s.pulse(eyes, .24, 3, .05); beat = lambda t: 1 + .55 * np.sin(TAU * 3 * t) + .12 * np.sin(TAU * 17 * t) * np.sin(TAU * 5 * t)
    halo = spot(345, 667, 46) + spot(415, 667, 46); s.adds.append(lambda t: (col(halo * .085 * beat(t), RED), None))
    wisps = np.clip(area([(80, 560), (240, 560), (240, 790), (150, 850), (130, 1100), (50, 1100), (50, 760)], soft=16) + area([(500, 740), (560, 540), (640, 480), (650, 700), (700, 780), (690, 1080), (640, 1060), (650, 850), (560, 800)], soft=16), 0, 1)
    s.sway(wisps, 5., 13).sway(poly([(180, 1080), (640, 900), (640, 1344), (180, 1344)], 40), 3., 17)
    bg = 1 - hood
    s.mist(poly([(0, 420), (756, 420), (756, 1100), (0, 1100)], 90) * bg, (.17, .145, .13), .75, 7, (190, 150)).mist(poly([(120, 330), (640, 330), (640, 700), (120, 700)], 80) * bg, (.24, .21, .19), .5, 19, (120, 110))
    s.mist(poly([(0, 1060), (756, 1060), (756, 1344), (0, 1344)], 70), (.12, .10, .09), .55, 23, (170, 70))
    return s.sparks(380, 1150, 230, 800, 26, 6, .45).behind(np.clip(hood * 1.5, 0, 1)).go()


def guardian(d):
    s = Q(d, 'guardian')
    moon = ramp(s.lum, .45, .75) * poly([(120, 340), (640, 340), (640, 860), (120, 860)], 5); man = poly([(200, 930), (300, 860), (335, 750), (365, 690), (405, 690), (425, 760), (440, 890), (420, 960), (425, 1020), (330, 1030), (320, 975), (240, 965)], 5)
    wide = G(moon, 46 * K) * (1 - man); s.pulse(moon, .07, 2, .0)
    s.adds.append(lambda t: (col(wide * (.10 + .10 * np.sin(TAU * 2 * t)), (1., .92, .55)), None))
    s.stars(area([(0, 0), (756, 0), (756, 640), (640, 640), (560, 340), (380, 340), (150, 420), (110, 640), (0, 640)], soft=6), 70, thr=.05)
    cape = area([(195, 940), (215, 890), (300, 845), (345, 800), (350, 960), (330, 990), (240, 975)], soft=8); far = cape * np.clip((350 - U) / 130, 0, 1)
    s.warps.append(lambda t: (far * 3.5 * np.sin(TAU * 3 * t + V / 40), far * 7. * np.sin(TAU * 3 * t + U / 34)))
    rock = area([(0, 1090), (180, 1040), (400, 1000), (540, 1005), (530, 1100), (485, 1160), (495, 1200), (475, 1250), (600, 1344), (0, 1344)], soft=1)
    s.mist(poly([(0, 830), (756, 830), (756, 1150), (0, 1080)], 70) * (1 - rock) * (1 - man), (.60, .52, .42), .50, 9, (230, 80)).mist(poly([(480, 1090), (756, 1040), (756, 1344), (480, 1344)], 50) * (1 - rock), (.52, .44, .36), .50, 15, (180, 70))
    s.drift(area([(0, 850), (190, 850), (190, 1000), (0, 1000)], soft=20) + area([(450, 860), (756, 860), (756, 1120), (560, 1160), (550, 1000), (450, 990)], soft=20), 8)
    return s.meteor(640, 90, -190, 120, .55).go()


def guerrera(d):
    s = Q(d, 'guerrera'); b, g, r = chan(s)
    girl = poly([(210, 740), (230, 690), (320, 590), (385, 590), (410, 690), (430, 790), (690, 660), (700, 690), (470, 840), (440, 960), (475, 1060), (490, 1180), (400, 1170), (390, 1000), (330, 1060), (250, 1230), (200, 1220), (240, 1050), (160, 1060), (80, 1040), (230, 930), (220, 800)], 4)
    sky = (1 - girl) * (V < 780); red = np.clip(cv2.dilate(G(ramp(r - g, .24, .50) * ramp(s.lum, .30, .55), 1.4 * K), np.ones((3, 3))), 0, 1) * sky
    s.bolts(red, [(560, 150, 130, 80), (640, 170, 60, 70), (540, 510, 110, 70), (495, 640, 100, 120), (690, 480, 60, 90), (205, 620, 50, 90)], 91, (.30, .25, 1.))
    spear = G(ramp(r - b, .18, .45) * ramp(s.lum, .45, .7) * poly([(500, 780), (540, 690), (690, 650), (700, 690), (600, 790), (530, 830)], 8), 1.2)
    s.pulse(spear, .16, 4, .10).lamp(610, 710, 90, (.20, .70, 1.), .11).lamp(560, 745, 40, (.20, .70, 1.), .08)
    s.sparks(600, 720, 34, 120, 14, 8, .9)
    hair = area([(210, 745), (225, 690), (300, 610), (345, 592), (330, 650), (300, 700), (240, 750)], soft=8); far = hair * np.clip((345 - U) / 110, 0, 1)
    s.warps.append(lambda t: (far * 3. * np.sin(TAU * 4 * t + V / 24), far * 6. * np.sin(TAU * 4 * t + U / 26)))
    s.sway(area([(160, 1050), (240, 960), (400, 960), (390, 1040), (330, 1055), (250, 1010)], soft=9), 2.4, 21)
    s.sway(area([(0, 330), (300, 380), (340, 470), (250, 560), (60, 540), (0, 640)], soft=16) + area([(620, 560), (756, 480), (756, 820), (640, 820)], soft=16) + area([(0, 760), (140, 780), (150, 900), (0, 940)], soft=10), 2., 25)
    s.drift(area([(0, 0), (756, 0), (756, 400), (440, 420), (300, 360), (0, 310)], soft=18), 9)
    road = area([(330, 1000), (620, 1000), (640, 1100), (520, 1260), (440, 1344), (0, 1344), (0, 1190), (210, 1130)], soft=6) * (1 - girl)
    s.wet(road, .7, .18).splash(road, 90).mist(poly([(60, 700), (756, 700), (756, 900), (60, 900)], 50) * (1 - girl), (.40, .36, .30), .42, 13)
    return s.rain(170, -.34, .42, hide=girl * .4).go()


# ------------------------------------------------------------------ ciencia ficción

def astronauta(d):
    s = Q(d, 'astronauta'); b, g, r = chan(s)
    man = poly([(165, 900), (185, 830), (225, 760), (270, 755), (318, 790), (330, 850), (375, 980), (365, 1030), (330, 1040), (350, 1190), (180, 1190), (205, 1010), (175, 1000)], 4)
    planet = E(610, 360, 216, 216, .03); ring = poly([(120, 590), (200, 480), (400, 395), (756, 370), (756, 440), (480, 560), (180, 625)], 4)
    sky = area([(0, 0), (756, 0), (756, 740), (560, 800), (330, 800), (230, 750), (80, 760), (0, 760)], soft=5) * (1 - np.clip(planet + ring, 0, 1))
    s.shimmer(sky)
    neb = sky * ramp(G(sat(s), 20 * K), .10, .30); q = N(5, 31, 150, 130) * TAU; s.lights.append(lambda t: 1 + neb * .20 * np.sin(q + TAU * 2 * t))
    # Las franjas del planeta corren despacio, cada una a su paso
    s.flow(planet * (1 - ring) * ramp(s.lum, .12, .3), .93, -.36, 3, 16, foam=False)
    lit = ramp(s.lum - G(s.lum, 6 * K), .08, .20) * (np.minimum(b, g) > r) * (V > 850) * (1 - man); s.twinkle(np.clip(cv2.dilate(lit, np.ones((3, 3))), 0, 1), .45, 71, 4)
    s.adds.append(lambda t: (col(G(lit, 22 * K) * .16 * (1 + .6 * np.sin(TAU * 3 * t)), (.95, 1., .35)), None))
    ground = area([(0, 1080), (110, 1130), (200, 1110), (440, 1150), (450, 1200), (600, 1280), (640, 1344), (0, 1344)], soft=2)
    air = (1 - ground) * (1 - man)
    s.mist(poly([(330, 980), (500, 960), (480, 1100), (600, 1200), (756, 1260), (756, 1344), (560, 1344), (440, 1180), (330, 1120)], 34) * air, (.86, .84, .36), .55, 9, (120, 90)).mist(poly([(60, 940), (200, 960), (200, 1100), (90, 1090)], 28) * air, (.80, .78, .34), .42, 15, (110, 80)).mist(poly([(330, 800), (756, 800), (756, 900), (330, 900)], 36) * air, (.80, .70, .42), .30, 21)
    s.smoke(415, 1130, 40, -190, 16, 70, .30, (.88, .86, .40), 20, 3).lamp(215, 859, 34, CYAN, .20).lamp(262, 791, 12, CYAN, .16)
    pack = E(215, 859, 14, 9); s.pulse(pack, .30, 5, .05)
    return s.flies((420, 960, 756, 1330), 12, (1., 1., .55), a=.55).meteor(330, 60, -210, 130, .4).go()


def hangar(d):
    s = Q(d, 'hangar'); b, g, r = chan(s)
    man = poly([(120, 830), (140, 700), (200, 650), (215, 580), (255, 565), (300, 590), (300, 660), (330, 710), (365, 930), (330, 950), (350, 1230), (260, 1220), (240, 1020), (190, 1270), (140, 1270), (170, 950), (130, 930)], 4)
    blue = G(ramp(b - r, .30, .55) * ramp(s.lum, .30, .5), 1.2) * man
    s.pulse(blue, .26, 3, .04); s.adds.append(lambda t: (col(G(blue, 20 * K) * .34 * (1 + .7 * np.sin(TAU * 3 * t)), (1., .62, .14)), None))
    lamps = [(370, 78), (515, 298), (185, 361), (358, 422), (697, 375), (540, 455), (275, 489), (435, 507), (648, 507), (513, 555)]
    for i, (x, y) in enumerate(lamps): s.lamp(x, y, 46, (1., .92, .70), .035, i)
    # Un tubo que falla: parpadea de vez en cuando
    bad = E(697, 375, 62, 40, .5) * ramp(s.lum, .35, .6); s.lights.append(lambda t: 1 - bad * .55 * (max(0., np.sin(TAU * 2 * t)) ** 12) * (np.sin(TAU * 37 * t) > 0))
    for x, y, r0, c, k, f in ((574, 783, 16, RED, 6, 0), (560, 836, 26, (1., .95, .85), 0, 0), (13, 755, 14, RED, 5, .4), (720, 450, 12, RED, 5, .1), (55, 354, 10, RED, 4, .6)):
        h = spot(x, y, r0); s.adds.append(lambda t, h=h, c=c, k=k, f=f: (col(h * (.55 * max(0., np.sin(TAU * (k * t + f))) ** 3 if k else .10 * (1 + .5 * np.sin(TAU * 5 * t))), c), None))
    free = 1 - man
    s.mist(poly([(30, 640), (330, 620), (340, 830), (40, 830)], 34) * free, (.66, .58, .48), .50, 9, (130, 90)).mist(poly([(380, 800), (756, 760), (756, 900), (380, 900)], 34) * free, (.50, .45, .38), .42, 15, (130, 70))
    s.mist(poly([(0, 1180), (756, 1180), (756, 1344), (0, 1344)], 60) * free, (.34, .30, .25), .38, 21, (190, 70))
    s.smoke(690, 860, -20, -190, 8, 60, .42, (.62, .57, .52), 24, 3, 2, hide=man).smoke(725, 1290, -60, -200, 10, 66, .34, (.46, .42, .40), 22, 5, hide=man).smoke(70, 830, 40, -180, 10, 60, .30, (.66, .60, .52), 20, 8, hide=man)
    s.sway(area([(20, 180), (70, 180), (70, 420), (20, 420)], soft=6) + area([(690, 130), (740, 130), (740, 460), (690, 460)], soft=6), 1.8, 9)
    s.wet(area([(0, 960), (130, 960), (250, 1100), (420, 1190), (560, 1344), (0, 1344)], soft=8) * free, .4, .12)
    return s.go()


def obelisco(d):
    s = Q(d, 'obelisco'); b, g, r = chan(s)
    ob = [(378, 415), (418, 455), (470, 690), (486, 768), (470, 780), (486, 803), (430, 890), (378, 958), (325, 890), (267, 803), (285, 780), (267, 768), (285, 690), (340, 455)]
    core = poly(ob, 0); near = np.clip(G(cv2.dilate(core, np.ones((int(34 * K),) * 2)), 13 * K), 0, 1); near = np.maximum(near, G(core, 2))
    s.float_(near, 7., 1, .010)
    aur = area([(0, 420), (300, 340), (480, 0), (756, 0), (756, 860), (0, 900)], soft=20) * (1 - near) * ramp(G(sat(s), 9 * K), .08, .28)
    moons = E(235, 233, 124, 124, .05) + E(403, 141, 34, 34, .1); aur = aur * (1 - np.clip(moons, 0, 1))
    # La aurora: cortinas que corren de lado, se estiran y cambian de brillo
    a1, a2 = tile(16, 51), tile(24, 52); s.lights.append(lambda t: 1 + aur * (.75 * (noise(a1, 60, 900, t * 16, 0, x=U + V * .35, y=V) - .5) + .55 * (noise(a2, 24, 700, -t * 24, 0, x=U + V * .35, y=V) - .5)))
    s.warps.append(lambda t: (aur * (9 * np.sin(V / 95 + U / 160 + TAU * 2 * t) + 4 * np.sin(U / 40 - TAU * 3 * t)), aur * 7 * np.sin(U / 70 + TAU * 2 * t)))
    s.shimmer(area([(0, 0), (756, 0), (756, 780), (0, 780)], soft=4) * (1 - near) * (1 - np.clip(moons, 0, 1)) * (1 - ramp(aur, 0, .1)))
    run = np.clip(G(cv2.dilate(ramp(b - g, .12, .28) * cv2.erode(core, np.ones((int(18 * K),) * 2)), np.ones((int(5 * K),) * 2)), 3 * K), 0, 1); q = V / 60; s.lights.append(lambda t: 1 + run * .9 * np.sin(q - TAU * 4 * t))
    s.adds.append(lambda t: (col(G(run, 9 * K) * .55 * np.clip(np.sin(q - TAU * 4 * t), 0, 1), (1., .45, .70)), None))
    s.water(area([(0, 1004), (756, 1004), (756, 1344), (0, 1344)], soft=1), 4.5, 1004, 1344, wl=(2.4, 24.))
    def rip(t):
        o = np.zeros((H, W), np.float32); e = np.sqrt(((U - 378) / 1.) ** 2 + ((V - 1035) * 5.5) ** 2)
        for i in range(3):
            z = (t * 3 + i / 3) % 1; o += np.exp(-((e - 200 * z) / (5 + 9 * z)) ** 2) * np.sin(np.pi * z)
        return col(o * .16 * (V > 1004), (1., .80, .86)), None
    s.adds.append(rip); s.lamp(378, 1000, 90, (1., .70, .80), .05)
    return s.mist(poly([(0, 960), (756, 960), (756, 1040), (0, 1040)], 26) * (1 - core), (.66, .46, .52), .30, 11).go()


def neonciudad(d):
    s = Q(d, 'neonciudad')
    # La nave grande se separa del cielo para que cruce la ciudad
    zone = poly([(22, 240), (120, 250), (215, 300), (215, 345), (150, 345), (70, 325), (22, 300)], 0); bg = cv2.inpaint((s.I * 255).astype(np.uint8), (cv2.dilate(zone, np.ones((9, 9))) > 0).astype(np.uint8), 9, cv2.INPAINT_TELEA).astype(np.float32) / 255
    z2 = G(zone, 6); bg = bg * (1 - z2[..., None]) + G(bg, 12) * z2[..., None]
    # Ventana que se recorta: de la nave, con su estela
    x0, x1, y0, y1 = [int(v * K) for v in (30, 225, 225, 350)]
    hull = poly([(82, 300), (95, 278), (130, 276), (165, 292), (196, 314), (192, 326), (160, 326), (110, 312)], 1.2)[y0:y1, x0:x1]; dif = np.clip(s.I - bg, 0, 1)[y0:y1, x0:x1]
    fade = np.clip((U[y0:y1, x0:x1] - 30) / 45, 0, 1) * np.clip((225 - U[y0:y1, x0:x1]) / 15, 0, 1) * np.clip((V[y0:y1, x0:x1] - 225) / 15, 0, 1) * np.clip((350 - V[y0:y1, x0:x1]) / 12, 0, 1); dif = dif * fade[..., None]; ship = s.I[y0:y1, x0:x1].copy()
    s.I = bg; s.lum = bg.mean(2)
    def fly(t):
        q = t * 1.0 % 1; x = 800 - 1040 * q; y = 520 - 300 * q + 5 * np.sin(TAU * 3 * t); z = 1.12 - .25 * q
        M = np.array([[z, 0, x * K], [0, z, y * K]], np.float32); A = cv2.warpAffine(hull, M, (W, H), flags=cv2.INTER_LINEAR); C = cv2.warpAffine(ship * hull[..., None] + dif * (1 - hull[..., None]), M, (W, H), flags=cv2.INTER_LINEAR)
        return C, A
    b, g, r = chan(s); neon = G(ramp(sat(s), .32, .60) * ramp(s.I.max(2), .45, .75), 1.2)
    front = poly([(480, 1344), (480, 1050), (455, 1040), (480, 840), (500, 775), (680, 775), (700, 1344)], 2); roads = poly([(80, 955), (370, 860), (375, 890), (200, 950)], 5) + poly([(290, 1344), (290, 1230), (480, 1080), (480, 1250), (300, 1344)], 5) + poly([(280, 990), (400, 1030), (390, 1050), (270, 1010)], 5)
    signs = neon * (1 - np.clip(roads, 0, 1)) * (V > 300); s.twinkle(signs, .30, 71, 3, 70)
    s.adds.append(lambda t: (G(s.I * signs[..., None], 16 * K) * (.16 + .10 * np.sin(TAU * 3 * t)), None))
    # Un letrero que falla y anillos que laten
    bad = E(208, 666, 14, 46, .3); s.lights.append(lambda t: 1 - bad * .6 * (max(0., np.sin(TAU * 3 * t)) ** 6) * (np.sin(TAU * 41 * t) > -.2))
    for bx in (E(434, 418, 80, 24, .3), E(635, 665, 34, 12, .3)): s.pulse(bx * neon, .35, 5, .04)
    win = ramp(r - b, .10, .3) * front * ramp(s.lum, .35, .6); s.twinkle(win, .35, 81, 2, 26)
    for x, y, a in ((295, 385, 26), (330, 503, 34), (225, 557, 26), (325, 568, 32), (540, 392, 14)): s.bob(x, y, a, 13, 3., 2.6, 2, x / 90)
    s.traffic([(90, 945), (180, 922), (375, 868)], 9, (.55, .80, 1.), 4, 1., 1., 1).traffic([(100, 955), (190, 932), (375, 878)], 8, (.12, .20, 1.), 4, 1., 1., 2, True)
    s.traffic([(300, 1335), (400, 1220), (478, 1125)], 7, (.12, .20, 1.), 4, 2.4, 1.3, 3, m=1 - front).traffic([(290, 1270), (390, 1165), (475, 1090)], 7, (.60, .85, 1.), 4, 2.2, 1.2, 4, True, m=1 - front)
    s.traffic([(270, 1000), (395, 1042)], 5, (.55, .80, 1.), 4, 1., 1., 5).traffic([(694, 975), (756, 905)], 4, (.55, .80, 1.), 4, 1.2, 1.2, 6)
    for x, y in ((426, 227), (696, 278), (590, 438), (127, 362), (246, 481)):
        h = spot(x, y, 4); f0 = x / 97 % 1; s.adds.append(lambda t, h=h, f0=f0: (col(h * .8 * max(0., np.sin(TAU * (7 * t + f0))) ** 3, RED), None))
    s.mist(poly([(180, 560), (756, 560), (756, 780), (180, 780)], 50) * (1 - front), (.46, .28, .36), .30, 9).mist(poly([(280, 1180), (756, 1180), (756, 1344), (280, 1344)], 50), (.42, .24, .46), .32, 15)
    s.smoke(640, 1060, 60, -150, 6, 46, .22, (.52, .44, .50), 18, 4)
    s.adds.append(fly); return s.go()


def marte(d):
    s = Q(d, 'marte'); bot = poly([(340, 950), (380, 860), (385, 720), (440, 708), (470, 780), (545, 795), (590, 900), (560, 1030), (610, 1050), (610, 1110), (500, 1135), (490, 1000), (400, 1000), (410, 1130), (325, 1140), (370, 1090)], 4)
    s.drift(area([(0, 0), (756, 0), (756, 690), (460, 690), (380, 690), (0, 700)], soft=30), 12)
    s.rays(poly([(0, 180), (60, 200), (420, 720), (0, 720)], 60) * (1 - bot), -160, 120, .26, (.45, .70, 1.))
    s.lamp(408, 770, 34, (.10, .55, 1.), .28); eye = E(408, 770, 12, 8); s.pulse(eye, .30, 3, .08)
    chest = E(515, 880, 12, 16) * ramp(s.lum, .4, .6); s.pulse(chest, .3, 3, .05).lamp(515, 878, 18, (.12, .50, 1.), .10)
    for x, y in ((102, 826), (104, 846), (180, 850), (298, 846)): s.lamp(x, y, 12, (.25, .65, 1.), .12)
    h = spot(133, 722, 7); s.adds.append(lambda t: (col(h * .8 * max(0., np.sin(TAU * 6 * t)) ** 3, RED), None))
    s.smoke(500, 735, 190, -260, 12, 84, .42, (.16, .22, .48), 30, 3, hide=bot)
    free = 1 - bot
    s.mist(poly([(0, 800), (756, 760), (756, 940), (0, 960)], 46) * free, (.36, .56, .95), .42, 9, (230, 70)).mist(poly([(0, 950), (330, 960), (330, 1130), (0, 1150)], 44) * free, (.30, .48, .90), .55, 15, (200, 80)).mist(poly([(0, 1090), (756, 1090), (756, 1344), (0, 1344)], 60) * free, (.22, .38, .80), .26, 21, (240, 70))
    s.dust(150, a=.5)
    return s.go()


ALL = dict(sombra=sombra, guardian=guardian, guerrera=guerrera, astronauta=astronauta, hangar=hangar, obelisco=obelisco, neonciudad=neonciudad, marte=marte)

if __name__ == '__main__':
    cv2.setNumThreads(1)
    test = '--prueba' in sys.argv; a = [x for x in sys.argv[1:] if not x.startswith('--')]
    for n in a[2:] or ALL:
        F_, f = ALL[n](a[0])
        if test:
            for i in (0, 40, 150): cv2.imwrite(f'{a[1]}/{n}_{i:03d}.jpg', (np.clip(f(i / F_), 0, 1) * 255).astype(np.uint8))
        else: R.render(n, F_, f, a[1])
        print(n, 'ok', flush=True)
