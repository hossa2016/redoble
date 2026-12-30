# Catálogo de escenas

`scenes.json` agrega escenas al fondo animado sin publicar una versión nueva de la app.

- El CI lo firma con la clave de la app (RSA 4096, SHA-256) y lo publica en la versión
  `catalogo` de GitHub (`scenes.json` + `scenes.json.sig`). La app solo acepta un catálogo cuya
  firma coincide con la clave pública guardada en `Catalog.kt`.
- Cada miniatura y cada video nuevo se piden fijados a un commit (`pin`) y se comprueban con su
  SHA-256 antes de usarlos. Primero se suben los archivos (`videos/` y `videos/thumbs/`), después
  se escribe su commit en `pin`.
- `videos`: solo los videos que no trae la app (`name`, `sha256`, `mb`, `pin`).
- `minVersionCode`: versiones más viejas ignoran el catálogo.
- Categorías válidas: fuego, lluvia, musica, animales, lugares, naturaleza, luz.
