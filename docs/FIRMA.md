# Firma de Prisma: rotación de clave (desde la 19.7)

## Qué pasó y qué se hizo

La clave vieja (`app/redoble.keystore`, contraseña `redoble123`) estuvo pública en el
repositorio, así que se da por comprometida. Desde la 19.7 el APK se firma con **rotación de
clave (APK Signature Scheme v3)**:

- **Android 9 o superior:** manda la **clave nueva** (`prisma`, guardada cifrada en
  `app/signing/prisma-v2.jks.enc`). La actualización se instala **encima, sin desinstalar**, y
  a partir de ahí Android **rechaza** cualquier APK firmado solo con la clave vieja.
- **Android 8 (8.0 y 8.1):** Android no entiende la rotación y sigue usando la clave vieja.
  Esos teléfonos siguen expuestos; no hay forma de cambiarlo sin desinstalar.

El CI (`.github/workflows/build.yml`, paso «Firmar con la clave nueva») descifra la clave
nueva con el secreto `PRISMA_KEY_PASSPHRASE`, crea la prueba de rotación con `apksigner rotate`
y vuelve a firmar el APK con las dos claves (`--rotation-min-sdk-version 28`). El `.aab` para
Play queda firmado solo con la clave nueva (será la clave de subida).

Sin el secreto, el APK sale firmado solo con la clave vieja (con un aviso en el CI) y la
compilación para Play falla a propósito.

## Lo que tiene que hacer el dueño (una sola vez)

1. **Guardar la clave nueva y su contraseña** en un lugar seguro (gestor de contraseñas o una
   nube privada): el archivo `prisma-v2.jks` y la contraseña de 32 caracteres. **Si se pierden,
   no se podrá actualizar la app fuera de Play.**
2. **Agregar el secreto en GitHub** (se puede desde el celular):
   repositorio › Settings › Secrets and variables › Actions › **New repository secret**
   - Name: `PRISMA_KEY_PASSPHRASE`
   - Secret: la contraseña de 32 caracteres
3. Volver a ejecutar la última compilación (Actions › Compilar APK › Re-run) o subir un cambio.
   En el registro del paso «Firmar con la clave nueva» debe verse «Verified using v3 scheme» y
   dos firmantes.

## Google Play (cuando se publique)

- En Play Console, al configurar **Play App Signing**, elegir **usar tu propia clave** y subir
  la clave nueva (`prisma-v2.jks`) con la herramienta PEPK que indica la consola. Así Play firma
  con la misma clave que las versiones de GitHub y se puede pasar de GitHub a Play sin
  desinstalar.
- La verificación de desarrolladores de Android registra el nombre del paquete con la clave:
  registrarlo con la **clave nueva**.

## Más adelante

- Borrar la clave vieja del historial (`git filter-repo --path app/redoble.keystore --invert-paths`
  y `git push --force`) solo cuando ya no haga falta para Android 8 (si algún día se sube
  `minSdk` a 28). Mientras tanto se necesita para firmar la parte de Android 8.
- No volver a usar la clave vieja para nada más.
