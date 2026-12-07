# Cambio de la clave de firma (hacerlo el día de publicar en Google Play)

Hoy la clave con la que se firma Prisma (`app/redoble.keystore`) y su contraseña están en el
repositorio, que es público. Cualquiera podría firmar un APK que se instale encima de Prisma.
Se mantiene así solo para que las versiones de prueba sigan instalándose encima de la que
tienes. El cambio se hace una sola vez, el día que Prisma salga en Play.

## 1. Crear la clave nueva (en tu computador, una sola vez)

```
keytool -genkeypair -v -keystore prisma-play.jks -alias prisma -keyalg RSA -keysize 4096 -validity 10000
```

Guarda `prisma-play.jks` y las contraseñas en un lugar seguro (por ejemplo un gestor de
contraseñas). **Si pierdes esta clave no podrás actualizar la app fuera de Play.**

## 2. Guardarla en GitHub (Settings › Secrets and variables › Actions › New repository secret)

| Secreto | Valor |
|---|---|
| `PRISMA_KEYSTORE_B64` | el archivo en base64: `base64 -w0 prisma-play.jks` |
| `PRISMA_KEYSTORE_PASSWORD` | contraseña del archivo |
| `PRISMA_KEY_ALIAS` | `prisma` |
| `PRISMA_KEY_PASSWORD` | contraseña de la clave |

Desde ese momento el CI firma con la clave nueva. Para compilar la versión de Play a mano:
Actions › Compilar APK › Run workflow › marcar «Versión para Google Play». Sin los secretos,
esa compilación falla a propósito.

## 3. Google Play App Signing

Al crear la app en Play Console, elige que **Google guarde la clave de firma de la app**
(Play App Signing) y sube el `.aab` firmado con la clave nueva como «clave de subida».

## 4. Sacar la clave vieja del repositorio

1. Borrar `app/redoble.keystore` y las contraseñas de `app/build.gradle.kts` (dejar solo las
   variables `PRISMA_*`).
2. Borrarla también del historial: `git filter-repo --path app/redoble.keystore --invert-paths`
   y subir con `git push --force` (lo debe hacer el dueño del repositorio).
3. Dar la clave vieja por comprometida: no volver a usarla.

## 5. Avisar a quien instaló desde GitHub

Con la clave nueva, Android no deja instalar encima de la versión vieja. Antes de cambiar:
1. En Prisma: Ajustes › Copias, ayuda y más › guardar una copia.
2. Desinstalar Prisma e instalar la versión nueva (de Play o de GitHub).
3. Restaurar la copia.
