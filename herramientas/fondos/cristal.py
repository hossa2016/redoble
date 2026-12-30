#!/usr/bin/env python3
"""Fondos de cristal propios de Prisma, dibujados por fórmula (sin fotos, videos ni texturas de terceros).

  python3 cristal.py cuadro <fondo> <paleta> <ancho> <alto> <t 0..1> <salida.png|webp>
  python3 cristal.py video  <fondo> <paleta> <ancho> <alto> <segundos> <salida.mp4>

Todo depende del tiempo solo con vueltas enteras (seno y coseno de 2·pi·t): el final empalma con el inicio.
"""
import subprocess, sys
from multiprocessing import Pool
import numpy as np

TAU = 2 * np.pi
F = np.float32


def rgb(h):  # color sRGB -> luz lineal
    return (np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], F) / 255) ** 2.2


# base, y luces: color, x, y, radio, vaivén x, vaivén y, fase, fuerza
PAL = {
    'amanecer': ('#06131C', [('#FF5A48', -.36, -.80, .32, .12, .08, 0, 1.15), ('#FFA63A', .30, -.46, .34, .12, .10, .22, 1.05), ('#0FB5B0', -.32, -.02, .36, .12, .10, .45, .9),
                             ('#1677E6', .34, .40, .38, .12, .10, .65, 1.0), ('#12C8DA', -.24, .82, .32, .14, .08, .85, .8)]),
    'hielo': ('#041018', [('#2F8CFF', -.36, -.66, .38, .14, .12, .1, .9), ('#8FE6FF', .34, -.30, .24, .16, .12, .3, .8), ('#0FA6B8', -.28, .20, .40, .12, .14, .55, .9),
                          ('#1B4FC4', .36, .62, .42, .14, .10, .75, .9), ('#D8F4FF', -.10, .92, .18, .16, .08, .9, .5)]),
    'esmeralda': ('#03110E', [('#18C08F', -.34, -.60, .38, .14, .12, .05, .85), ('#C9F27A', .36, -.34, .20, .14, .12, .3, .65), ('#0B7F86', -.24, .18, .42, .12, .12, .5, .95),
                              ('#2FE0B0', .36, .56, .30, .14, .12, .7, .75), ('#0E5BA8', -.26, .94, .34, .14, .08, .9, .8)]),
    'cobre': ('#120805', [('#FF8A3C', -.32, -.64, .34, .14, .12, .0, .9), ('#FFD08A', .34, -.36, .20, .14, .12, .25, .8), ('#C2402B', -.26, .14, .40, .12, .12, .5, .85),
                          ('#F0A040', .36, .54, .30, .14, .12, .7, .8), ('#7A2418', -.20, .92, .38, .14, .08, .9, .9)]),
    'lila': ('#0B0620', [('#9470FF', -.34, -.64, .36, .14, .12, .05, .95), ('#FF86EA', .34, -.36, .26, .14, .12, .3, .62), ('#5B4BE0', -.26, .16, .42, .12, .12, .5, .95),
                         ('#C48CFF', .36, .54, .30, .14, .12, .7, .8), ('#3C6CF0', -.22, .92, .34, .14, .08, .9, .75)]),
    'noche': ('#010204', [('#16305E', -.34, -.60, .40, .12, .10, .1, .55), ('#0C4A58', .36, .10, .40, .12, .12, .4, .5), ('#5A3214', -.20, .80, .34, .12, .10, .7, .45)]),
}


def grid(w, h):
    x = (np.arange(w, dtype=F) + .5) / w - .5
    y = ((np.arange(h, dtype=F) + .5) / h - .5) * (h / w)
    return np.meshgrid(x, y)


def field(u, v, t, pal, ch=None, tall=2.22):
    """Las luces del fondo vistas en (u, v). ch: un solo canal, para separar un poco los colores en el vidrio."""
    base, lights = PAL[pal]
    k = tall / 2.22
    chans = range(3) if ch is None else [ch]
    out = [np.full(u.shape, rgb(base)[c], F) for c in chans]
    for col, x, y, r, ax, ay, ph, s in lights:
        cx = x + ax * np.sin(TAU * (t + ph)); cy = (y + ay * np.cos(TAU * (t + ph * 1.7))) * k
        g = s * np.exp(-((u - cx) ** 2 + (v - cy) ** 2) / (2 * (r * .62) ** 2))
        for i, c in enumerate(chans):
            out[i] += g * rgb(col)[c]
    return out[0] if ch is not None else out


def smooth(a, b, x):
    x = np.clip((x - a) / (b - a), 0, 1)
    return x * x * (3 - 2 * x)


def tone(ch, u, v, vig=.35):
    """Curva suave (nada se quema) y esquinas algo más oscuras, para que se lea la hora encima."""
    img = np.stack(ch, -1)
    img = 1 - np.exp(-img * 1.15)
    tall = float(np.abs(v).max())
    img *= (1 - vig * np.clip((u / .5) ** 2 * .35 + (np.abs(v) / tall) ** 3 * .75, 0, 1))[..., None]
    return np.clip(img, 0, 1) ** (1 / 2.2)


# ------------------------------------------------------------------ los cinco fondos

def acanalado(u, v, t, pal):
    n = 9
    x = (u + .5) * n
    i = np.floor(x); p = x - i - .5                       # -.5 .. .5 dentro de cada estría
    tall = float(np.abs(v).max()) * 2
    cosp = np.clip(np.cos(p * np.pi), 0, 1)
    out = []
    for c, k in enumerate((1.75, 1.9, 2.05)):              # cada color se dobla un poco distinto
        uu = (i + .5) / n - .5 - np.sin(p * np.pi) * .5 * k / n * 2.1
        vv = v + .05 * cosp
        g = field(uu, vv, t, pal, c, tall)
        # dos cintas de luz en diagonal: al pasar por cada estría se quiebran
        q = vv + .75 * uu
        for off, wd, sp, ph in ((-.35, .16, 1.15, 0), (.55, .22, .85, .4)):
            g = g * (1 + sp * np.exp(-((q - off - .16 * np.sin(TAU * (t + ph))) / wd) ** 2))
        out.append(g * .86)
    shade = .16 + .98 * np.clip(np.cos((p + .13) * np.pi), 0, 1) ** 1.35
    hi = np.exp(-((p + .385) / .022) ** 2) * .75 + np.exp(-((p - .455) / .014) ** 2) * .30
    return [o * shade + hi * (o * 1.25 + .010) for o in out]


def _drops(u, v, t):
    tall = float(np.abs(v).max())
    B = [(-.24, -.62, .21, .07, .09, 0), (.22, -.44, .13, .10, .08, .3), (.12, -.05, .25, .09, .08, .55), (-.30, .16, .12, .08, .11, .15),
         (-.10, .52, .19, .10, .08, .75), (.30, .60, .12, .07, .10, .45), (.05, .88, .10, .12, .05, .9), (.36, -.80, .08, .06, .06, .6)]
    d = None
    for x, y, r, ax, ay, ph in B:
        cx = x + ax * np.sin(TAU * (t + ph)); cy = (y * tall + ay * np.cos(TAU * (t + ph)))
        e = np.sqrt((u - cx) ** 2 + (v - cy) ** 2) - r
        if d is None: d = e
        else:  # unión suave: dos gotas que se acercan se funden
            k = .11; q = np.clip(.5 + .5 * (d - e) / k, 0, 1)
            d = d * (1 - q) + e * q - k * q * (1 - q)
    return d


def gotas(u, v, t, pal):
    w = u.shape[1]
    d = _drops(u, v, t)
    gy, gx = np.gradient(d, 1.0 / w)
    bev = .13
    s = np.clip(-d / bev, 0, 1)                            # 0 en el borde, 1 en el centro
    z = np.sqrt(np.clip(1 - (1 - s) ** 2, 0, 1))
    slope = (1 - s) ** 1.6
    inside = smooth(0, 1.6 / w * 2, -d)
    tall = float(np.abs(v).max()) * 2
    # detrás: estrías finas y suaves, para que se note lo que dobla cada gota
    def back(uu, vv, c):
        st = .84 + .16 * np.cos((uu * .92 + vv * .38) * TAU * 7)
        return field(uu, vv, t, pal, c, tall) * .62 * st
    bg = [back(u, v, c) for c in range(3)]
    sh = np.exp(-np.clip(_drops(u - .015, v - .05, t), 0, None) / .05) * (1 - inside) * .5
    out = []
    lx, ly = -.55, -.83
    nl = (gx * lx + gy * ly)                               # hacia la luz de arriba a la izquierda
    for c, k in enumerate((.30, .33, .36)):
        g = back(u - gx * slope * k, v - gy * slope * k, c) * 1.35 + .012
        rim = (1 - z) ** 3.2
        g = g + rim * (np.clip(nl, 0, 1) ** 1.5 * 1.1 + np.clip(-nl, 0, 1) ** 3 * .55) * (np.array([1, .98, .95])[c]) * .9
        spec = np.exp(-(((s - .34) / .10) ** 2)) * smooth(.86, .99, nl) * 1.3
        out.append(bg[c] * (1 - sh) * (1 - inside) + (g + spec) * inside)
    return out


def pliegues(u, v, t, pal):
    a = TAU * t
    x = u * 1.0; y = v * .72
    wx = x + .16 * np.sin(2.2 * y + a) + .07 * np.sin(4.7 * y - 2.1 * x - a + 1.0)
    wy = y + .15 * np.sin(2.6 * x - a + .7) + .06 * np.sin(5.3 * x + 3.1 * y + a)
    h = np.sin(7.2 * (wx * .62 + wy * .78) + .8 * np.sin(a)) + .5 * np.sin(12.5 * (wx * .85 - wy * .42) + 1.3 + a) * .6 + .22 * np.sin(23 * (wx * .5 + wy * .6) - a)
    w = u.shape[1]
    gy, gx = np.gradient(h, 1.0 / w)
    n = np.sqrt(gx * gx + gy * gy + 38.0); nx = gx / n; ny = gy / n; nz = np.sqrt(38.0) / n
    tall = float(np.abs(v).max()) * 2
    out = []
    lx, ly, lz = -.42, -.52, .74
    dif = np.clip(nx * lx + ny * ly + nz * lz, 0, 1)
    spec = np.clip(2 * nz * (nx * lx + ny * ly + nz * lz) - lz, 0, 1)
    edge = (1 - nz) ** 2
    for c, k in enumerate((.52, .58, .64)):
        f = field(u * .7 + nx * k, v * .8 + ny * k, t, pal, c, tall)
        out.append(f * (.16 + 1.15 * dif ** 1.6) + spec ** 34 * .85 + spec ** 7 * .10 * (f + .1) + edge * f * .9)
    return out


_MESH = {}


def _mesh(u, v):
    """Triángulos de cristal: a qué faceta pertenece cada punto, su centro y la distancia al borde más cercano."""
    key = u.shape
    if key not in _MESH:
        from scipy.spatial import Delaunay
        rng = np.random.RandomState(5)
        tall = float(np.abs(v).max())
        cols, rows = 4, 8
        P = [((i + rng.uniform(-.34, .34) + (.5 if j % 2 else 0)) / cols - .55, ((j + rng.uniform(-.34, .34)) / rows * 2 - 1.06) * tall)
             for j in range(-1, rows + 3) for i in range(-1, cols + 3)]
        P = np.array(P); D = Delaunay(P)
        q = np.stack([u.ravel(), v.ravel()], -1).astype(np.float64)
        ident = D.find_simplex(q)
        T = D.transform[ident]
        b2 = np.einsum('nij,nj->ni', T[:, :2], q - T[:, 2]); bar = np.concatenate([b2, 1 - b2.sum(1, keepdims=True)], 1)
        tri = P[D.simplices]                                   # alturas de cada triángulo: pasan de baricéntricas a distancia
        area = np.abs((tri[:, 1, 0] - tri[:, 0, 0]) * (tri[:, 2, 1] - tri[:, 0, 1]) - (tri[:, 1, 1] - tri[:, 0, 1]) * (tri[:, 2, 0] - tri[:, 0, 0]))
        L = np.stack([np.linalg.norm(tri[:, 2] - tri[:, 1], axis=1), np.linalg.norm(tri[:, 0] - tri[:, 2], axis=1), np.linalg.norm(tri[:, 1] - tri[:, 0], axis=1)], 1)
        dist = (bar * (area[:, None] / L)[ident]).min(1)
        z = rng.uniform(-1, 1, len(P))[D.simplices]            # altura de cada vértice -> inclinación de la faceta
        e1 = np.concatenate([tri[:, 1] - tri[:, 0], (z[:, 1] - z[:, 0])[:, None] * .11], 1)
        e2 = np.concatenate([tri[:, 2] - tri[:, 0], (z[:, 2] - z[:, 0])[:, None] * .11], 1)
        N = np.cross(e1, e2); N /= np.linalg.norm(N, axis=1, keepdims=True); N *= np.sign(N[:, 2:3])
        ph = rng.uniform(0, 1, len(N)); mid = tri.mean(1)
        sh = u.shape
        _MESH[key] = tuple(np.asarray(a, F).reshape(sh) for a in (dist, N[ident, 0], N[ident, 1], N[ident, 2], ph[ident], mid[ident, 0], mid[ident, 1]))
    return _MESH[key]


def facetas(u, v, t, pal):
    dist, nx, ny, nz, ph, mx, my = _mesh(u, v)
    tall = float(np.abs(v).max())
    a = TAU * t
    lx, ly = .62 * np.cos(a), .62 * np.sin(a)              # la luz da una vuelta lenta
    dif = np.clip(nx * lx + ny * ly + nz * .62, 0, 1)
    glint = np.clip(nx * lx * 1.2 + ny * ly * 1.2 + nz * .52, 0, 1) ** 14
    line = 1 - smooth(.0008, .0026, dist); bevel = np.exp(-dist / .012)
    out = []
    for c, k in enumerate((.62, .68, .74)):
        f = field(u * .55 + mx * .45 + nx * k, v * .55 + my * .45 + ny * k + .02 * np.sin(TAU * (t + ph)), t, pal, c, tall * 2)
        out.append(f * (.10 + 1.25 * dif ** 1.7) + glint * (f * 1.1 + .05) + bevel * f * .20 + line * (f * .55 + .012) * (.3 + dif))
    return out


def anillos(u, v, t, pal):
    tall = float(np.abs(v).max())
    w = u.shape[1]
    out = [f * .55 for f in field(u, v, t, pal, None, tall * 2)]
    R = [(-.10, -.46, .46, 0, '#9FD8FF', .05), (.22, .02, .38, .33, '#FFC27A', .06), (-.20, .46, .42, .66, '#6FE6DC', .05), (.28, .78, .24, .15, '#FF8F78', .06)]
    for x, y, r, ph, col, a in R:
        cx = x + a * np.sin(TAU * (t + ph)); cy = y * tall + a * np.cos(TAU * (t + ph))
        dx, dy = u - cx, v - cy
        dist = np.sqrt(dx * dx + dy * dy); d = dist - r
        ang = np.arctan2(dy, dx) - TAU * (t + ph)
        lit = np.clip(np.cos(ang), 0, 1) ** 3 + .55 * np.clip(np.cos(ang + 2.5), 0, 1) ** 5 + .035
        inner = np.exp(np.clip(d, None, 0) / .035) * (d < 0)
        line = np.exp(-(d / (1.5 / 864)) ** 2)
        glow = np.exp(-np.abs(d) / .018) * .10
        sheen = np.clip(-d / r, 0, 1) * (d < 0) * .012
        for c in range(3):
            out[c] = out[c] + rgb(col)[c] * (line * lit * 1.1 + glow * lit + inner * lit * .20 + sheen)
    return out


FONDOS = {'acanalado': acanalado, 'gotas': gotas, 'pliegues': pliegues, 'facetas': facetas, 'anillos': anillos}


def frame(name, pal, w, h, t, seed=0):
    u, v = grid(w, h)
    img = tone(FONDOS[name](u, v, F(t), pal), u, v)
    # Ruido de medio nivel: evita las franjas en los degradados oscuros
    img = img * 255 + np.random.RandomState(seed).uniform(-.7, .7, img.shape[:2])[..., None]
    return np.clip(img + .5, 0, 255).astype(np.uint8)


def _job(a): return frame(*a).tobytes()


def main():
    mode, name, pal, w, h, x, out = sys.argv[1:8]
    w, h = int(w), int(h)
    if mode == 'cuadro':
        from PIL import Image
        big = Image.fromarray(frame(name, pal, w * 3 // 2, h * 3 // 2, float(x))).resize((w, h), Image.LANCZOS)
        big.save(out, quality=90, method=6) if out.endswith('.webp') else big.save(out)
        return
    n = int(float(x) * 30)
    p = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{w}x{h}', '-r', '30', '-i', '-',
                          '-vf', 'scale=out_color_matrix=bt709:out_range=tv,format=yuv420p', '-c:v', 'libx264', '-profile:v', 'main', '-preset', 'slow', '-crf', '24', '-maxrate', '2500k', '-bufsize', '5000k',
                          '-g', '60', '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709', '-movflags', '+faststart', '-an', out], stdin=subprocess.PIPE)
    with Pool(2) as pool:
        for b in pool.imap(_job, [(name, pal, w, h, i / n, 0) for i in range(n)], 4): p.stdin.write(b)
    p.stdin.close(); sys.exit(p.wait())


if __name__ == '__main__': main()
