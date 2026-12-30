#!/usr/bin/env python3
"""Cierra en bucle un video propio y le devuelve el detalle de la foto original.

Uso: python3 bucle.py video.mp4 foto.jpg salida.mp4
"""
import subprocess, sys
import cv2
import numpy as np
W, H, X = 1080, 1920, 24
c = cv2.VideoCapture(sys.argv[1]); F = []
while True:
    k, a = c.read()
    if not k: break
    F.append(a)
s = cv2.resize(cv2.imread(sys.argv[2]), (W, H), interpolation=cv2.INTER_AREA).astype(np.float32)
low = cv2.resize(cv2.resize(s, (720, 1280), interpolation=cv2.INTER_AREA), (W, H), interpolation=cv2.INTER_CUBIC)
det = s - cv2.GaussianBlur(low, (0, 0), 1.2); sb = cv2.GaussianBlur(s, (0, 0), 3)
p = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'bgr24', '-s', f'{W}x{H}', '-r', '24', '-i', '-', '-vf', 'scale=out_color_matrix=bt709,format=yuv420p',
                      '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709', '-c:v', 'libx264', '-profile:v', 'main', '-preset', 'slow', '-b:v', '3400k', '-maxrate', '6000k',
                      '-bufsize', '8000k', '-g', '48', '-an', '-movflags', '+faststart', sys.argv[3]], stdin=subprocess.PIPE)
n = len(F) - X
for i in range(n):
    a = F[i + X].astype(np.float32)
    if i >= n - X:                      # el final se funde con el principio
        w = (i - (n - X) + 1) / (X + 1); w = w * w * (3 - 2 * w); a = a * (1 - w) + F[i - (n - X)].astype(np.float32) * w
    u = cv2.resize(a, (W, H), interpolation=cv2.INTER_CUBIC); ub = cv2.GaussianBlur(u, (0, 0), 3)
    m = np.clip(1.4 - np.abs(ub - sb).max(2) / 14, 0, 1); m = cv2.GaussianBlur(m, (0, 0), 2)[..., None]
    o = (cv2.GaussianBlur(u, (0, 0), 1.2) + det) * m + u * (1 - m)
    o = np.clip(o + .5, 0, 255).astype(np.uint8); p.stdin.write(o.tobytes())
    if i in (0, n // 2): cv2.imwrite(sys.argv[3][:-4].replace('vid_real_', '') + f'_{i:03d}.jpg', o)
p.stdin.close(); p.wait(); print(n, 'cuadros')
