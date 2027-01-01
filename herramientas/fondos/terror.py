#!/usr/bin/env python3
"""Terror: da movimiento a las imágenes generadas por el autor con Gemini.

Uso: ANCHO=1080 python3 terror.py CARPETA_IMAGENES CARPETA_SALIDA nombre… [--prueba]
Las altas (máscara, bosque, catedral) se miden sobre 756 × 1680 y las otras sobre 756 × 1344: van en corridas separadas.
"""
import os
import sys
ALTAS = ('mascara', 'bosque', 'catedral')
if any(a in ALTAS for a in sys.argv): os.environ['ALTO'] = str(int(os.environ.get('ANCHO', 900)) * 20 // 9)
import cv2
import numpy as np
from paisajes import R, W, H, K, U, V, N, G, TAU, ramp, tile, noise, col, poly, area, spot
from fantasia import E, chan, CYAN, WARM
from heroes import Q, RED


def mascara(d):
    s = Q(d, 'mascara')
    hole = poly([(450, 770), (470, 840), (430, 880), (480, 960), (480, 1050), (440, 1080), (430, 1100), (560, 1100), (570, 1080), (510, 1040), (515, 950), (545, 880), (560, 840), (540, 800), (480, 760)], 4)
    face = np.clip(poly([(140, 1000), (160, 900), (210, 820), (300, 770), (380, 760), (450, 768), (540, 800), (600, 900), (620, 1040), (600, 1180), (560, 1290), (490, 1410), (400, 1460), (330, 1450), (240, 1370), (190, 1280), (150, 1180)], 4) - hole, 0, 1)
    smoke = (1 - face) * np.clip(poly([(390, 600), (700, 580), (730, 900), (730, 1120), (600, 1180), (560, 1110), (500, 1000), (450, 800), (400, 760)], 24) + poly([(40, 940), (150, 900), (140, 1160), (230, 1240), (180, 1270), (50, 1190)], 20) + poly([(140, 700), (220, 700), (210, 810), (150, 840)], 14) + poly([(150, 1290), (290, 1400), (290, 1500), (240, 1500), (140, 1370)], 18) + poly([(500, 1390), (620, 1240), (640, 1330), (560, 1520), (480, 1660), (390, 1680), (400, 1520)], 20), 0, 1)
    near = np.clip(G(cv2.dilate((face > .5).astype(np.float32), np.ones((int(30 * K),) * 2)), 7 * K), 0, 1); smoke = smoke * np.clip(1 - near * (1 - G(hole, 2)), 0, 1)
    s.flow(smoke, .10, -1, 5, 34, foam=False).sway(smoke, 6., 13)
    beat = lambda t: .5 * (np.exp(-(((t * 9) % 1 - .22) / .10) ** 2) + .7 * np.exp(-(((t * 9) % 1 - .50) / .12) ** 2))
    halo = np.exp(-(((U - 380) / 300) ** 2 + ((V - 1120) / 390) ** 2) ** 1.5) * (1 - face); b, g, r = chan(s); rim = G(ramp(r - g, .10, .30), 2)
    s.adds.append(lambda t: (col(halo * (.03 + .12 * beat(t)), (.06, .05, 1.)), None)); s.lights.append(lambda t: 1 + rim * .55 * beat(t))
    c = (.52, .44, .44)
    s.smoke(515, 900, 40, -330, 9, 60, .34, c, 30, 3, 1, hide=face * .9).smoke(500, 1080, 150, -120, 6, 40, .26, c, 22, 5, 1, hide=face * .5).smoke(190, 1240, -120, -240, 6, 44, .26, c, 22, 7, 1, hide=face).smoke(530, 1420, 30, -150, 18, 44, .13, c, 18, 9, 1, hide=face)
    # Muy al fondo de los ojos, una luz que late
    eyes = E(252, 1078, 52, 30, .8) + E(500, 1085, 40, 24, .8); s.adds.append(lambda t: (col(eyes * (.02 + .22 * beat(t)), (.04, .03, 1.)), None))
    return s.sparks(380, 1500, 240, 900, 20, 6, .35).behind(face).go()


EYES = [(119, 132, 1128, 8), (247, 259, 1183, 8), (245, 259, 1222, 8), (336, 342, 1225, 6), (355, 364, 1246, 6), (281, 281, 1265, 6), (302, 319, 1266, 7), (413, 430, 1231, 8), (473, 481, 1257, 7), (435, 453, 1287, 8),
        (510, 527, 1211, 7), (531, 544, 1180, 8), (628, 644, 1177, 9), (603, 625, 1246, 9), (530, 562, 1286, 14), (174, 201, 1281, 12), (235, 263, 1323, 12), (77, 126, 1389, 21), (632, 681, 1389, 21), (512, 549, 1449, 14)]


def bosque(d):
    s = Q(d, 'bosque'); rs = np.random.RandomState(8); L = []
    for i, (x0, x1, y, r) in enumerate(EYES):
        bx = (slice(int((y - r * 1.6) * K), int((y + r * 1.6) * K)), slice(int((min(x0, x1) - r * 1.7) * K), int((max(x0, x1) + r * 1.7) * K)))
        u, v, l = U[bx], V[bx], s.lum[bx]; br = np.clip(G(cv2.dilate(ramp(l, .16, .34), np.ones((int(3 * K),) * 2)), 1.2 * K), 0, 1)
        m = np.maximum(*[1 - ramp(np.sqrt(((u - x) / (r * 1.35)) ** 2 + ((v - y) / (r * 1.1)) ** 2), .8, 1.) for x in (x0, x1)]) * br
        # Parpadeos cortos y, en casi todos, un rato con los ojos cerrados
        bl = [(rs.rand(), .012) for _ in range(rs.randint(1, 4))] + ([(rs.rand(), rs.uniform(.05, .12))] if i % 4 else [])
        L.append((bx, m, v - y, r, bl, rs.rand()))
    def lid(t, bl): return max(float(np.clip((w + .012 - abs((t - c + .5) % 1 - .5)) / .012, 0, 1)) for c, w in bl)
    # Cerrados se ve lo que habría detrás: se rellena con lo de alrededor
    hole = np.zeros((H, W), np.uint8)
    for x0, x1, y, r in EYES:
        for x in (x0, x1): cv2.ellipse(hole, (int(x * K), int(y * K)), (int(r * 1.5 * K), int(r * 1.15 * K)), 0, 0, 360, 255, -1)
    back = cv2.inpaint((s.I * 255).astype(np.uint8), hole, 7, cv2.INPAINT_TELEA).astype(np.float32) / 255; diff = (G(back, 1.5) - s.I) * G(hole.astype(np.float32) / 255, 1.5 * K)[..., None]
    def f(t):
        o = np.zeros((H, W, 3), np.float32)
        for bx, m, dy, r, bl, f0 in L:
            q = lid(t, bl)
            if q > 0: o[bx] = diff[bx] * (ramp(np.abs(dy), r * 1.25 * (1 - q) - 4 * q, r * 1.25 * (1 - q) + 3 - 4 * q) * min(1., q * 3))[..., None]
        return o, None
    s.adds.append(f)
    glow = [(spot((x0 + x1) / 2, y, r * 3.2), bl) for x0, x1, y, r, bl in [(*e, L[i][4]) for i, e in enumerate(EYES)] if r > 11]
    s.adds.append(lambda t: (col(sum(g * (1 - lid(t, bl)) for g, bl in glow) * .05, (.65, .85, 1.)), None))
    sky = poly([(0, 380), (756, 380), (756, 640), (560, 800), (540, 940), (320, 940), (200, 760), (0, 700)], 50)
    moon = spot(455, 805, 110) + .5 * spot(455, 805, 220); q = N(4, 31, 130, 90) * TAU; s.lights.append(lambda t: 1 + np.clip(moon, 0, 1) * (.12 * np.sin(TAU * 2 * t) + .10 * np.sin(q + TAU * 2 * t)))
    s.sway(area([(0, 440), (756, 440), (756, 860), (500, 900), (260, 900), (0, 800)], soft=40), 2.2, 9)
    fog = (.40, .36, .31)
    s.mist(sky, (.24, .21, .18), .38, 7, (200, 110)).mist(poly([(180, 1060), (580, 1060), (620, 1340), (140, 1340)], 50), fog, .42, 9, (160, 70)).mist(poly([(0, 1340), (756, 1340), (756, 1680), (0, 1680)], 60), (.33, .30, .26), .62, 15, (220, 75)).mist(poly([(0, 1180), (756, 1180), (756, 1440), (0, 1440)], 60), (.30, .27, .23), .34, 21, (190, 60))
    return s.go()


def catedral(d):
    s = Q(d, 'catedral'); b, g, r = chan(s)
    man = poly([(378, 1085), (410, 1140), (460, 1235), (430, 1290), (440, 1345), (320, 1345), (325, 1290), (292, 1240), (340, 1140)], 4)
    win = G(ramp(r - g, .14, .34) * ramp(s.lum, .22, .45) * np.clip(poly([(185, 690), (270, 690), (270, 985), (185, 985)], 4) + poly([(320, 690), (432, 690), (432, 990), (320, 990)], 4) + poly([(480, 690), (560, 690), (560, 985), (480, 985)], 4), 0, 1), 1)
    a1 = tile(5, 33); s.lights.append(lambda t: 1 + win * (.55 * (noise(a1, 120, 150, t * 5, 0, x=U, y=V) - .5) + .10 * np.sin(TAU * 2 * t)))
    s.adds.append(lambda t: (col(G(win, 40 * K) * .16 * (1 + .5 * np.sin(TAU * 2 * t)), (.20, .16, 1.)), None))
    s.rays(poly([(325, 900), (432, 900), (560, 1340), (200, 1340)], 40) * (1 - man * .6), 378, 640, .26, (.30, .26, 1.))
    sky = area([(110, 260), (180, 140), (378, 66), (560, 140), (655, 270), (620, 330), (520, 380), (378, 345), (240, 400), (110, 290)], soft=8); s.drift(sky, 13)
    s.mist(sky, (.20, .14, .22), .42, 27, (120, 80)).pulse(poly([(200, 420), (300, 420), (290, 500), (200, 520)], 8) + poly([(470, 430), (570, 450), (575, 520), (500, 490)], 8), .14, 2)
    halo = np.exp(-(((U - 378) / 130) ** 2 + ((V - 1180) / 150) ** 2)) * (1 - man); s.adds.append(lambda t: (col(halo * (.05 + .07 * np.sin(TAU * 3 * t)), (.08, .07, 1.)), None))
    s.sway(area([(300, 1220), (460, 1220), (445, 1345), (315, 1345)], soft=14) * (np.abs(U - 378) > 18), 2.6, 17).bob(300, 1245, 26, 34, 1.5, 2., 2).bob(455, 1245, 26, 34, 1.5, 2., 2, .3)
    fl = [(152, 1183), (246, 1154), (273, 1159), (221, 1195), (251, 1207), (199, 1228), (234, 1222), (246, 1248), (103, 1295), (142, 1295), (160, 1281), (198, 1321), (224, 1339), (468, 1136), (487, 1191), (524, 1180), (502, 1225), (532, 1253), (587, 1209), (605, 1192), (587, 1275), (613, 1288), (555, 1320), (529, 1343)]
    alt = [(277, 1298), (295, 1275), (310, 1299), (443, 1302), (459, 1277), (473, 1297)]
    for i, (x, y) in enumerate(fl): s.bob(x, y + 20, 11, 38, .8, 2.4, 1 + i % 2, i * .37 % 1)
    for x, y in fl + alt: s.lamp(x, y, 24, WARM, .13)
    s.fire(np.clip(sum(E(x, y - 2, 5, 10, .5) for x, y in fl + alt), 0, 1), 0, -1, 12, 7, 3)
    s.mist(poly([(0, 1350), (756, 1350), (756, 1460), (0, 1460)], 34) * (1 - man), (.20, .19, .42), .50, 9, (150, 60)).mist(poly([(0, 1540), (756, 1540), (756, 1680), (0, 1680)], 44), (.17, .16, .24), .62, 15, (190, 70))
    return s.sparks(378, 1560, 260, 1100, 30, 6, .6).behind(man).go()


def kraken(d):
    s = Q(d, 'kraken'); man = poly([(135, 950), (175, 870), (205, 830), (225, 870), (240, 910), (222, 1015), (172, 1012), (170, 965)], 4)
    horizon = 917; rock = area([(0, 1000), (290, 985), (300, 1180), (360, 1250), (375, 1344), (0, 1344)], soft=1)
    body = poly([(330, 560), (400, 500), (540, 520), (560, 560), (500, 650), (640, 680), (620, 830), (500, 930), (300, 920), (250, 820), (90, 800), (80, 740), (150, 740), (160, 670), (320, 700)], 12)
    b, g, r = chan(s); sky = (V < 915) * (1 - body); m = np.clip(cv2.dilate(G(ramp(s.lum, .42, .68), 1.4 * K), np.ones((3, 3))), 0, 1) * (V < 915) * (1 - man) * np.clip(1.6 * sum(np.exp(-(((U - x) / a) ** 2 + ((V - y) / c) ** 2)) for x, y, a, c in ((190, 590, 110, 80), (290, 640, 60, 70), (530, 425, 90, 60), (530, 640, 60, 40), (722, 830, 50, 75))), 0, 1) * .62
    s.bolts(m, [(190, 610, 90, 90), (285, 640, 60, 80), (530, 430, 80, 60), (530, 640, 60, 40), (720, 840, 60, 90)], 93, (1., .55, .78))
    s.drift(sky * (1 - ramp(V, 480, 640)), 10)
    for x, y, rx, ry, ax, ay, f in ((100, 775, 62, 50, 4., 6., 0), (190, 700, 80, 55, 2., 5., .2), (685, 625, 58, 58, 5., 5., .5), (600, 720, 70, 70, 3., 5., .35), (545, 830, 80, 75, 4., 4., .75), (360, 830, 60, 75, 3., 3., .1), (275, 845, 50, 60, 3., 3., .6)): s.bob(x, y, rx, ry, ax, ay, 2, f, .03)
    s.breathe(430, 600, 120, 130, .016, 2); spk = ramp(s.lum - G(s.lum, 5 * K), .05, .15) * (np.clip(b - r, 0, 1) > .02) * poly([(440, 560), (530, 560), (540, 810), (440, 810)], 8); s.twinkle(G(spk, .8), .7, 71, 4, 12)
    sea = area([(150, 919), (756, 919), (756, 1344), (380, 1344), (365, 1240), (300, 1170), (300, 990), (250, 985), (150, 975)], soft=2) * (1 - man); s.water(sea, 4.4, horizon, 1344, wl=(2.6, 24.)); s.flow(sea * (V > 1050), -.85, .2, 6, 30)
    fo = sea * ramp(s.lum, .30, .6); q = N(6, 43, 110, 50) * TAU; s.lights.append(lambda t: 1 + .22 * fo * np.sin(q + TAU * 3 * t))
    s.mist(poly([(230, 840), (640, 840), (640, 940), (230, 940)], 30) * (1 - man), (.72, .60, .62), .42, 9, (110, 60)).mist(poly([(0, 560), (756, 480), (756, 760), (0, 800)], 70) * (1 - body), (.32, .22, .25), .32, 15)
    s.lamp(243, 938, 70, (.35, .72, 1.), .15).lamp(243, 938, 18, (.45, .80, 1.), .20)
    far = area([(135, 955), (180, 880), (220, 900), (215, 975), (150, 975)], soft=6) * np.clip((215 - U) / 75, 0, 1); s.warps.append(lambda t: (far * 2.5 * np.sin(TAU * 4 * t + V / 22), far * 4.5 * np.sin(TAU * 4 * t + U / 20)))
    return s.rain(190, -.30, .42, hide=np.clip(rock * .4, 0, 1)).go()


def pasillo(d):
    s = Q(d, 'pasillo'); man = poly([(345, 890), (365, 875), (400, 910), (415, 990), (395, 1000), (400, 1050), (355, 1050), (360, 980), (345, 1000)], 4)
    # Las luces fallan de vez en cuando: bajan y suben en varios cuadros, menos de tres veces por segundo
    dip = lambda t, L: min(1., sum(a * np.exp(-(((t - c + .5) % 1 - .5) / w) ** 2) for c, a, w in L))
    A = [(.14, .75, .010), (.19, .45, .010), (.24, .9, .014), (.63, .6, .010), (.69, 1., .018)]; B = [(.33, .7, .012), (.40, 1., .020), (.69, .8, .018), (.86, .7, .012)]
    l1 = np.clip(np.exp(-(((U - 375) / 330) ** 2 + ((V - 620) / 330) ** 2)) * 1.25, 0, 1); l2 = np.clip(np.exp(-(((U - 378) / 130) ** 2 + ((V - 860) / 200) ** 2)) * 1.2, 0, 1)
    hum = lambda t: .03 * np.sin(TAU * 23 * t) * np.sin(TAU * 3 * t)
    s.lights.append(lambda t: (1 + l1 * (hum(t) - .58 * dip(t, A))) * (1 + l2 * (hum(t + .2) - .50 * dip(t, B))))
    tube = lambda x0, x1, y, h: poly([(x0, y - h), (x1, y - h), (x1, y + h), (x0, y + h)], 2); t1 = tube(252, 494, 558, 12); t2 = tube(325, 427, 792, 7) + tube(338, 410, 834, 5)
    s.lights.append(lambda t: 1 - t1 * .55 * dip(t, A) - t2 * .5 * dip(t, B)); h1 = np.exp(-(((U - 373) / 190) ** 2 + ((V - 558) / 60) ** 2))
    s.adds.append(lambda t: (col(t1 * dip(t, A) + t2 * dip(t, B), (-.01, 0., -.06)), None))
    s.adds.append(lambda t: (col(h1 * .09 * (1 - dip(t, A)), (.90, 1., .85)), None))
    L = [[(512, 240), (498, 320), (485, 380), (470, 480), (458, 560), (445, 612), (430, 636), (415, 625)], [(490, 350), (489, 420), (489, 510)], [(413, 640), (415, 700), (417, 765)], [(405, 640), (395, 740), (388, 778), (378, 760)]]
    c = np.zeros((H, W), np.float32)
    for l in L: cv2.polylines(c, [(np.array(l) * K).astype(np.int32)], False, 1., int(13 * K))
    c = G(c, 4 * K) * np.clip((V - 240) / 300, 0, 1); s.warps.append(lambda t: (c * (4.5 * np.sin(TAU * 2 * t + V / 300) + 1.2 * np.sin(TAU * 5 * t)), 0 * U))
    # La figura se balancea apenas y ladea la cabeza
    s.bob(380, 960, 60, 105, 2.2, 1., 2, 0, .02).bob(357, 888, 26, 26, 2.2, 1., 3, .2, .10)
    fog = (.44, .46, .40)
    s.mist(poly([(270, 860), (480, 860), (560, 1090), (200, 1090)], 34) * (1 - man * .4), fog, .40, 9, (110, 70)).mist(poly([(0, 1180), (756, 1180), (756, 1344), (0, 1344)], 50), (.34, .36, .31), .62, 15, (200, 70)).mist(poly([(60, 1020), (290, 1020), (250, 1160), (0, 1200)], 34) + poly([(480, 1020), (700, 1020), (756, 1200), (520, 1150)], 34), fog, .34, 21, (120, 60))
    return s.flies((180, 560, 600, 1100), 26, (.85, .95, .85), 12, 1.0, .35).go()


ALL = dict(mascara=mascara, bosque=bosque, catedral=catedral, kraken=kraken, pasillo=pasillo)

if __name__ == '__main__':
    cv2.setNumThreads(1)
    test = '--prueba' in sys.argv; a = [x for x in sys.argv[1:] if not x.startswith('--')]
    for n in a[2:]:
        F_, f = ALL[n](a[0])
        if test:
            for i in (0, 41, 72, 150): cv2.imwrite(f'{a[1]}/{n}_{i:03d}.jpg', (np.clip(f(i / F_), 0, 1) * 255).astype(np.uint8))
        else: R.render(n, F_, f, a[1])
        print(n, 'ok', flush=True)
