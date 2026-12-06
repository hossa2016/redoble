# Prisma Widgets

Widget premium para la pantalla de inicio de Android, con fondos de pantalla animados. Funciona sobre el launcher original del teléfono (pensado para Xiaomi / HyperOS), así que se conservan los gestos de navegación.

## Qué trae
- **8 estilos:** Rock, Glaciar, Ámbar, Esmeralda, Claro, Neón, Lujo y Líquido (cristal líquido), cada uno con su propia letra.
- **Siempre activa con esfera de cristal:** la hora en vidrio sobre negro, encima de la pantalla de bloqueo, desde la app o desde el panel de control.
- **Botones en el panel de control:** «Siempre activa» y «Cristal Líquido» (pone o quita el estilo en los widgets).
- **Cabecera:** día, fecha y hora (con el reloj del sistema, siempre al día), clima de tu ciudad (Open-Meteo, sin clave) y batería.
- **Reproductor:** muestra lo que suena en tu app de música o en cualquier app, con controles en el mismo widget.
- **Accesos:** hasta 8 apps en 3 o 4 por fila, con nombre editable.
- **Cada parte se puede mostrar u ocultar,** y se elige el color de acento y el fondo del widget.
- **Fondos animados** y fondos fijos a partir de tus fotos (recorte, zoom y oscurecido).
- **Actualización en vivo** opcional: batería al instante y hora con la letra del tema (pide una notificación fija).

## Nuevo en la 18
- **7 widgets nuevos:** Píxel (reloj de puntos LED), Titular (hora con degradado y el clima en una frase), Cartel · Próximo show, Pedalera, Banda del día, Hora dorada y Para dormir.
- **Profundidad:** fondo de pantalla con la hora detrás del sujeto de tu foto (recorte con ML Kit en el teléfono).
- **Estilos de íconos:** silueta, color, tinte, cristal y neón; y un tema de íconos .mtz experimental para todo el teléfono.
- **Botones del centro de control** (dormir, música, estilo y panel) y un **panel propio** experimental.

## Compilar
GitHub Actions compila el APK y el paquete para Play Store (.aab) en cada cambio a `main` y los publica en **Releases**. Los layouts del widget se generan con `python3 tools/layouts.py`.

## Privacidad
Ver [PRIVACY.md](PRIVACY.md).

## Fuentes
Anton, Barlow, Barlow Condensed, Cormorant, Inter, Inter Tight, Plus Jakarta Sans, Montserrat, Orbitron y Rajdhani, todas bajo SIL Open Font License 1.1, incluidas en `app/src/main/res/font`.
