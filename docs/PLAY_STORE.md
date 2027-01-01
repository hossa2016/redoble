# Glassbloom · Paquete para publicar en Google Play

Lista de lo que hay que hacer en la consola de Google Play (no se puede hacer desde el código).

## 1. Clave de firma (antes de todo)
Desde la 19.7 el APK usa **rotación de clave v3** con una clave nueva cifrada en el repo. Pasos y
lo que falta hacer (guardar la clave, agregar el secreto `PRISMA_KEY_PASSPHRASE`, Play App Signing
con la clave nueva): `docs/FIRMA.md`.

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
- Grabar un video corto: abrir Glassbloom → Ajustes → Batería → Hora y batería en vivo → encenderla → ver la notificación fija y el widget actualizándose.
- Plan B si lo rechazan: quitar el servicio y dejar las actualizaciones periódicas que ya existen.

## 4. Seguridad de los datos (Data safety)
| Dato | ¿Se recoge? | ¿Se comparte? | Nota |
|---|---|---|---|
| Ubicación aproximada (ciudad escrita o «Usar mi ubicación», permiso ACCESS_COARSE_LOCATION solo en primer plano) | **Sí**, procesada de forma efímera (se envía a Open-Meteo para el clima) | No | No se guarda fuera del teléfono |
| Calendario (opcional) | No (solo se lee en el teléfono) | No | Permiso opcional |
| Avisos en los íconos (acceso a notificaciones; opcional y apagado de fábrica: cuenta cuántas tiene cada app, sin leer título ni texto) | No (solo en memoria, en el teléfono) | No | Explicarlo en la declaración del permiso y mostrarlo en el video |
| Música que suena (acceso a notificaciones, la sesión de música; desde la 19.6 no hay Panel) | No (solo se lee en el teléfono) | No | Para la carátula se pide la imagen a la dirección que da la app de música o a i.ytimg.com (YouTube) con el id público de la canción; ese servidor ve la IP |
| Historial de escucha (opcional) | No (solo en el teléfono) | No | Bitácora de Gira |
| Registros de errores | No (solo en el teléfono, el usuario decide compartir) | No | |
| Ubicación aproximada para conciertos (solo si la versión incluye Ticketmaster) | **Sí**, efímera | **Sí: Ticketmaster** (coordenadas de la ciudad y nombre del artista) | Declarar «Ubicación aproximada · compartida · funcionalidad de la app». Si se publica sin clave de Ticketmaster, esta fila no aplica |
| Compras (Glassbloom Plus) | **Sí**: historial de compras, cuando se encienda el cobro | No (Google Play procesa el pago; la app solo guarda en el teléfono si Plus está comprado) | Declarar «Historial de compras · recogido · funcionalidad de la app» al encender `PLUS_PAYWALL` |
| Ajustes de la app en la copia de seguridad de Android | Lo hace Android, no la app | No | Mencionarlo en la política (ya está) |
- Portapapeles: al pegar un setup compartido, la app lee el texto copiado solo para buscar un código «GLASSBLOOM:».
- Cifrado en tránsito: sí (HTTPS). Eliminar datos: desinstalar o «Borrar el informe».

## 5. Ficha
- Posicionamiento: **widgets para los que viven con música**, que no se congelan en Xiaomi. Sin «Liquid Glass» ni «iOS»
  en la ficha (son nombres de Apple): usar «Líquido», «vidrio» o «glass».
- Título (30 caracteres):
  - es: «Glassbloom: widgets y fondos» (28)
  - en: «Glassbloom: Glass Widgets» (25)
  - pt: «Glassbloom: widgets e fundos» (28)
- Descripción corta (80 caracteres):
  - es: «Widgets de música y fondos que cambian con tu canción. Vidrio, sin anuncios.» (76)
  - en: «Music widgets & live wallpapers that change with your song. Glass, no ads.» (74)
  - pt: «Widgets de música e fundos que mudam com sua canção. Vidro, sem anúncios.» (73)
- Descripción larga (es; traducir igual):
  > Glassbloom junta widgets, estilo y fondo animado en escenarios listos: tocas uno y tu pantalla queda como en la foto. Si no te convence, «Deshacer».
  >
  > • 35 widgets: Completo, Hora y clima, Reproductor, Apps, Agenda, Mi semana, Píxel, Titular y más.
  > • 8 estilos, entre ellos Líquido: vidrio sobre ondas de luz, también en teléfonos de gama media.
  > • Batería cuidada: eliges Ligero, Equilibrado o Máximo. De fábrica, el fondo no usa sensores; en Ligero se queda quieto. «Lo que gasta batería ahora» te muestra qué está encendido. (Confirmar en la prueba cerrada antes de prometer que no hace falta quitar la optimización de batería a todo el teléfono.)
  > • Música: la canción que suena en cualquier app, con sus botones; el fondo reacciona a lo que escuchas y, en Android 12+ con colores dinámicos, los colores de tu teléfono siguen la canción.
  > • Tu semana de música en un afiche para compartir, sin cuentas y sin subir nada.
  > • Reloj de esfera de vidrio para la pantalla en reposo (se abre desde el centro de control) y botones para el centro de control.
  > • Pensado para Xiaomi, Redmi y POCO con HyperOS: funciona sobre tu launcher (no pierdes gestos) y vigila que la hora no se congele. También funciona en otros Android 9 o superior.
  > • Sin anuncios, sin cuentas, sin analítica. Tu historial de música nunca sale del teléfono.
- Las marcas (Xiaomi, Redmi, POCO, HyperOS) solo como compatibilidad dentro de la descripción; nunca en el título, el ícono ni como lista suelta.
- Palabras clave (para el texto, no como lista):
  - es: widget de música, reproductor en pantalla de inicio, carátula, estadísticas de música, fondo de pantalla con música, widgets para xiaomi, widget reloj, reproductor widget, fondo animado, widget transparente, reloj con profundidad, hyperos, redmi, poco, personalizar celular, widget clima.
  - en: music widget, glass widgets, transparent widget, live wallpaper video, depth clock wallpaper, standby clock, now playing widget, aesthetic widgets, hyperos widgets.
  - pt: widget de música, widgets xiaomi, papel de parede animado, relógio com profundidade, widget transparente.
- Capturas (la única lista; cada una con un titular de 3 a 5 palabras sobre una pantalla real con el widget):
  1) «Tu música, tu pantalla»: antes y después en un Redmi Note con un escenario; 2) «Vidrio Líquido en tu Redmi»;
  3) «Tu teléfono cambia de color»: la misma pantalla con dos carátulas, con íconos, ajustes rápidos y teclado tiñéndose (comprobar antes en un Redmi Note 14 con HyperOS 4); 4) «Tu semana en música»: afiche de la semana;
  5) «Tu próximo concierto»: Cartel y entrada (solo si la versión de Play incluye la clave de Ticketmaster; si no, «Tu banda del día» con el widget Mi semana); 6) «La hora detrás de ti»: Profundidad; 7) «Bonita y liviana»: la página Batería en Equilibrado;
  8) «Sin anuncios · sin cuentas» sobre la pantalla de escenarios. Video vertical de 20–30 s: tocar un escenario, que suene
  una canción, que cambie el fondo y mostrar el afiche.
- Nombre: Glassbloom · Categoría: Personalización.
- Política de privacidad: enlace a `PRIVACY.md` del repositorio.
- Idiomas de la ficha: español, inglés y portugués (la app ya está traducida).

## Recursos de la ficha (listos)
- `docs/store/icon-512.png` — ícono 512×512 para la ficha.
- `docs/store/feature-1024x500.png` — gráfico de funciones 1024×500.
- `docs/privacy.html` — política de privacidad como página web. Para tener la dirección
  `https://hossa2016.github.io/redoble/privacy.html`, en GitHub: Settings › Pages ›
  «Deploy from a branch» › main › /docs › Save. Mientras tanto sirve
  `https://github.com/hossa2016/redoble/blob/main/PRIVACY.md`.
- Cada versión publica también `Glassbloom.aab` (el formato que pide Play).

## 6. Plan de lanzamiento

1. **Club de la Banda (prueba cerrada, unas 4 semanas).** 20–25 personas (para que queden al menos 12 activas los 14 días seguidos; Play rechaza las pruebas con poca participación real) que escuchen mucha música y usen Xiaomi/HyperOS, Samsung y Pixel. Un grupo (Telegram o WhatsApp) con una pregunta por semana: ¿qué escenario dejaste puesto?, ¿se quedó quieto algún widget?, ¿qué te falta? Play exige 12 probadores activos durante 14 días antes de la producción en cuentas personales nuevas.
2. **«Completa tu HyperOS 4».** Campaña en comunidades de Xiaomi (Reddit r/Xiaomi y r/HyperOS, foros de Mi Community, grupos locales) con el escenario Líquido: video de 15 s de la pantalla de inicio, reloj en reposo y widgets a juego. En la app, la tarjeta «Completa tu HyperOS» de Inicio lleva al mismo escenario.
3. **Melómanos.** Afiche de la semana compartible (marca discreta de Glassbloom) y escenarios musicales (Garaje, Estadio, Lluvia, Neón Pixel) como ganchos en TikTok/Reels.
4. **Galería web.** Activar GitHub Pages (Settings → Pages → rama `main`, carpeta `/docs`) para que `docs/index.html` y `docs/galeria.html` sirvan de landing y de enlaces «Abrir en Glassbloom». Esto lo hace el dueño del repositorio.
5. **Producción.** Con las notas del Club corregidas, lanzamiento escalonado (20 % → 50 % → 100 %) vigilando ANR y fallos en Play Console.

## 6b. Decisiones para la primera versión en Play

- **Sin clave de Ticketmaster** en la primera versión: menos permisos que declarar y sin dudas sobre las condiciones comerciales. Captura 5 = «Tu banda del día».
- **Colores que siguen la canción:** se anuncia como «Android 12+ con colores dinámicos». Si en la prueba cerrada HyperOS no recalcula la paleta desde el fondo animado en algún modelo, se nombra la lista de modelos probados.
- **Marca:** antes de producción, decidir entre mantener «Glassbloom: Widgets de Música» o pasar a «Glassbloom: Música y Vidrio». El nombre de la app no debe cambiar después de tener reseñas.
- **Verificación:** registrar en Play Console también el paquete del APK de GitHub (hay usuarios en Brasil, donde ya se exige).

## 6c. Metas de los 90 días

- **Días 1–28, prueba cerrada:** ≥12 probadores activos los 14 días; 0 ANR del servicio de la hora; wakelocks excesivos en 0 % (Android vitals, regla de batería de Play desde marzo de 2026); colores que siguen la canción comprobados en ≥3 modelos con HyperOS 4.
- **Días 29–45, producción 20 → 50 → 100 %:** ANR < 0,47 % y fallos < 1,09 %; 500 instalaciones; ≥4,4★ con 30 reseñas.
- **Días 46–60, cobro con 30 % de descuento:** conversión a Plus ≥3 %; ≥40 % de usuarios en Equilibrado o Ligero.
- **Días 61–90:** 3.000 instalaciones, ≥4,4★, conversión ≥4 %, retención a 30 días ≥25 %; medir ingresos por instalación (no solo conversión) en la prueba de COP 7.900 frente a 9.900.
- **La batería no va detrás del pago:** los tres modos son de todos.

## 7. Modelo de cobro (decidido; integrado y apagado desde la 19.11.18)

El código está en `Plus.kt`: producto integrado `glassbloom_plus` (pago único, crearlo con ese id en Play Console), prueba de 3 días que lleva la app y lista de funciones en `Plus.Feature`. El muro se enciende con `PLUS_PAYWALL = true` en `app/build.gradle.kts` cuando se cumplan las señales acordadas (nota de 4,3 o más, pocos cierres y retención a 30 días).

Recomendación de las auditorías de producto y mercado (19.8):

- **Gratis, sin anuncios:** estilo Líquido, escenario «Completa tu HyperOS» con los colores que siguen la canción (la función insignia se prueba gratis), unos 6 widgets y la revisión. El gancho de adquisición nunca va detrás del pago.
- **Glassbloom Plus, pago único:** COP 9.900 · MXN 49 · BRL 12,90 · US$3,99. Desbloquea todos los escenarios, el fondo que sigue la música y los colores que siguen la canción con cualquier escenario, Profundidad, el afiche anual, el reloj en reposo con más esferas y los estilos de íconos.
- **Prueba:** 3 días de Plus completo con un contador dentro de la app (los pagos únicos no admiten periodo de prueba en Play).
- **Lanzamiento:** 30 % menos las dos primeras semanas y código de agradecimiento para el Club de la Banda y los usuarios del APK. Probar COP 7.900 frente a 9.900 en la semana 8.
- **Extras:** paquetes de escenarios (COP 3.900–4.900) y «propina a la banda».
- **Antes de cobrar:** cuenta de comerciante en Play Console (confirmar Colombia), pedir la tarifa del 15 %, revisar las condiciones comerciales de la API de Ticketmaster y conservar a los usuarios del APK de GitHub (código de agradecimiento).
- **Requisitos de Play:** verificación de identidad del desarrollador (obligatoria en todo el mundo en 2027, también para APK fuera de Play) y Play App Signing con **la misma clave rotada** (docs/FIRMA.md), para que quien tiene el APK de GitHub actualice desde Play sin desinstalar.

## Clasificación por edades

Desde la 20.12.0 hay un grupo de fondos «Terror» (figuras en sombra, máscara rota, monstruo del mar; sin sangre ni violencia). En el cuestionario de contenido hay que responder que la app incluye imágenes que pueden asustar. No usar estos fondos en las capturas ni en el video de la tienda.
