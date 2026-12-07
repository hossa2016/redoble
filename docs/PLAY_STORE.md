# Prisma Widgets · Paquete para publicar en Google Play

Lista de lo que hay que hacer en la consola de Google Play (no se puede hacer desde el código).

## 1. Clave de firma (antes de todo)
Pasos completos en `docs/FIRMA.md`.
1. Crear una clave nueva (ver «Clave nueva» abajo) y guardarla **solo** en GitHub → Settings → Secrets and variables → Actions,
   con estos nombres exactos (son los que lee el flujo de compilación):
   `PRISMA_KEYSTORE_B64`, `PRISMA_KEYSTORE_PASSWORD`, `PRISMA_KEY_ALIAS`, `PRISMA_KEY_PASSWORD`.
   Mientras falten, la compilación muestra un aviso y firma con la clave vieja del repositorio.
2. Activar **Play App Signing** al crear la app en la consola (Google guarda la clave final; la tuya es la de subida).
3. Sacar `app/redoble.keystore` y la contraseña de `app/build.gradle.kts` del repositorio.
4. Ojo: con una clave nueva, el APK ya instalado no se puede actualizar encima. Antes: *App → Guardar una copia de mis ajustes*, desinstalar, instalar el nuevo y *Restaurar una copia*.

### Clave nueva
Sin computador, se puede crear con un flujo manual de GitHub Actions o en Termux:
```
keytool -genkeypair -v -keystore prisma.jks -keyalg RSA -keysize 4096 -validity 10000 -alias prisma
base64 -w0 prisma.jks > prisma.b64
```
El contenido de `prisma.b64` va en `PRISMA_KEYSTORE_B64`; la contraseña elegida en `PRISMA_KEYSTORE_PASSWORD` y `PRISMA_KEY_PASSWORD`; `prisma` en `PRISMA_KEY_ALIAS`. Guarda una copia de `prisma.jks` y la contraseña en un lugar seguro: sin ellas no podrás subir actualizaciones.

## 2. Prueba cerrada (cuenta personal nueva)
1. Crear la app en la consola y subir el `.aab` (GitHub lo genera junto al APK) a **Pruebas → Prueba cerrada**.
2. Crear la lista de probadores: una lista de correos o un Grupo de Google con **al menos 12 personas**.
3. Compartir el **enlace de participación** (opt-in) que da la consola; cada persona lo acepta y luego instala desde Play.
4. Los 12 deben seguir inscritos **14 días seguidos**; conviene pedirles que abran la app algunos días y dejen comentarios.
5. Al cumplirse, la consola habilita **Solicitar acceso a producción**, con un cuestionario sobre la prueba (cuántos probadores, qué cambió con sus comentarios).

## 3. Servicio en primer plano (specialUse)
Desde la 19.6 hay **uno solo** (se quitó el Panel con su servicio y el permiso de mostrar sobre otras apps).
Texto sugerido para la declaración:
> «Actualización en vivo» es opcional y la activa el usuario. Mantiene al día la batería y la hora dibujada con la letra del tema en el widget de la pantalla de inicio. Si el sistema detiene el servicio, el widget vuelve al reloj del sistema y la batería se actualiza con las alarmas periódicas; nada se pierde.
- Grabar un video corto: abrir Prisma → Estilo → Tema → activar «Actualización en vivo» → ver la notificación fija y el widget actualizándose.
- Plan B si lo rechazan: quitar el servicio y dejar las actualizaciones periódicas que ya existen.

## 4. Seguridad de los datos (Data safety)
| Dato | ¿Se recoge? | ¿Se comparte? | Nota |
|---|---|---|---|
| Ubicación aproximada (ciudad escrita) | **Sí**, procesada de forma efímera (se envía a Open-Meteo para el clima) | No | No se guarda fuera del teléfono |
| Calendario (opcional) | No (solo se lee en el teléfono) | No | Permiso opcional |
| Música que suena (acceso a notificaciones, solo la sesión de música; desde la 19.6 no hay Panel) | No (solo se lee en el teléfono) | No | Para la carátula se pide la imagen a la dirección que da la app de música o a i.ytimg.com (YouTube) con el id público de la canción; ese servidor ve la IP |
| Historial de escucha (opcional) | No (solo en el teléfono) | No | Bitácora de Gira |
| Registros de errores | No (solo en el teléfono, el usuario decide compartir) | No | |
| Ubicación aproximada para conciertos (solo si la versión incluye Ticketmaster) | **Sí**, efímera | **Sí: Ticketmaster** (coordenadas de la ciudad y nombre del artista) | Declarar «Ubicación aproximada · compartida · funcionalidad de la app». Si se publica sin clave de Ticketmaster, esta fila no aplica |
| Ajustes de la app en la copia de seguridad de Android | Lo hace Android, no la app | No | Mencionarlo en la política (ya está) |
- Portapapeles: al pegar un setup compartido, la app lee el texto copiado solo para buscar un código «PRISMA:».
- Cifrado en tránsito: sí (HTTPS). Eliminar datos: desinstalar o «Borrar el informe».

## 5. Ficha
- Posicionamiento: **widgets para los que viven con música**, que no se congelan en Xiaomi. Sin «Liquid Glass» ni «iOS»
  en la ficha (son nombres de Apple): usar «Líquido», «vidrio» o «glass».
- Título (30 caracteres):
  - es: «Prisma: Widgets y Fondos Música»
  - en: «Prisma: Music Widgets & Glass»
  - pt: «Prisma: Widgets e Fundos Música»
- Descripción corta (80 caracteres):
  - es: «Widgets con estilo y fondos animados que combinan. Tu pantalla lista en 1 toque.»
  - en: «Stylish widgets and matching live wallpapers. Your screen ready in one tap.»
  - pt: «Widgets com estilo e fundos animados que combinam. Sua tela pronta num toque.»
- Descripción larga (es; traducir igual):
  > Prisma junta widgets, estilo y fondo animado en escenarios listos: tocas uno y tu pantalla queda como en la foto. Si no te convence, «Deshacer».
  >
  > • 15 widgets: Completo, Hora y clima, Reproductor, Apps, Agenda, Mi semana, Píxel, Titular y más.
  > • 8 estilos, entre ellos Líquido: vidrio sobre ondas de luz, también en teléfonos de gama media.
  > • Música: la canción que suena en cualquier app, con sus botones; el fondo y los colores reaccionan a lo que escuchas.
  > • Tu semana de música en un afiche para compartir, sin cuentas y sin subir nada.
  > • Siempre activa con esfera de cristal y botones para el panel de control.
  > • Hecho para Xiaomi y HyperOS: funciona sobre tu launcher (no pierdes gestos) y cuida que la hora no se congele.
  > • Sin anuncios, sin cuentas, sin analítica. Nada sale del teléfono.
- Palabras clave (para el texto, no como lista):
  - es: widgets para xiaomi, widget reloj, widget música, reproductor widget, fondo animado, widget transparente, pantalla siempre activa, reloj con profundidad, hyperos, redmi, poco, personalizar celular, widget clima.
  - en: music widget, glass widgets, transparent widget, live wallpaper video, depth clock wallpaper, always on display clock, now playing widget, aesthetic widgets, hyperos widgets.
  - pt: widget de música, widgets xiaomi, papel de parede animado, relógio com profundidade, widget transparente, tela sempre ligada.
- Capturas (en este orden): 1) antes y después en un Redmi; 2) Líquido sobre ondas; 3) hora detrás del sujeto (Profundidad);
  4) reproductor vinilo con la escena con música; 5) afiche de tu semana; 6) Cartel del próximo show; 7) siempre activa con la esfera;
  8) «Sin anuncios · sin cuentas · no se congela». Video vertical de 20–30 s: aplicar un escenario, que suene una canción y que el fondo cambie solo.
- Nombre: Prisma Widgets · Categoría: Personalización.
- Política de privacidad: enlace a `PRIVACY.md` del repositorio.
- Capturas: Completo, Hora y clima, Reproductor con piel Vinilo, Escenario Vivo, Mini 1×1, entrada de concierto.
- Idiomas de la ficha: español, inglés y portugués (la app ya está traducida).

## Recursos de la ficha (listos)
- `docs/store/icon-512.png` — ícono 512×512 para la ficha.
- `docs/store/feature-1024x500.png` — gráfico de funciones 1024×500.
- `docs/privacy.html` — política de privacidad como página web. Para tener la dirección
  `https://hossa2016.github.io/redoble/privacy.html`, en GitHub: Settings › Pages ›
  «Deploy from a branch» › main › /docs › Save. Mientras tanto sirve
  `https://github.com/hossa2016/redoble/blob/main/PRIVACY.md`.
- Cada versión publica también `PrismaWidgets.aab` (el formato que pide Play).
