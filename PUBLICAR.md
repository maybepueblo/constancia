# Publicar Constancia en GitHub e instalarla en el móvil

GitHub compila y firma el APK automáticamente cada vez que publicas una versión. En el móvil, **Obtainium**
la instala y te avisa de cada actualización. Todo es gratis.

> **Sobre la firma y tu privacidad.** La firma del APK no incluye ningún correo: el certificado solo dice
> `CN=Constancia`. Lo único visible es la cuenta de GitHub que publica. Si no quieres que sea la personal,
> crea una cuenta u **organización** de GitHub solo para la app (las organizaciones son gratis y pueden
> tener nombre propio, p. ej. `constancia-app`).

---

## 1. Crear el repositorio (una vez)

1. Entra en GitHub con la cuenta u organización que quieras usar y crea un repositorio nuevo, p. ej. `constancia`.
   - **Público**: cualquiera puede descargar el APK y ver el código. No hay datos personales en el código.
   - **Privado**: solo tú. Obtainium necesitará un token de acceso (paso 6).
2. Sube el proyecto. Desde la carpeta `constancia`:
   ```bash
   git init
   git add .
   git commit -m "Constancia 1.0"
   git branch -M main
   git remote add origin https://github.com/TU_CUENTA/constancia.git
   git push -u origin main
   ```
   El `.gitignore` ya excluye las claves de firma.

## 2. Crear la clave de firma (una vez, y guardarla para siempre)

⚠️ **Es la pieza más importante.** Android solo acepta una actualización si está firmada con la misma clave.
Si la pierdes, tendrás que desinstalar la app (y perderás los datos que no tengas en una copia de seguridad).
Guarda el archivo `.jks` y sus contraseñas en un gestor de contraseñas o en un lugar seguro fuera del ordenador.

`keytool` viene con Android Studio (en `Android Studio/jbr/bin/`):

```bash
keytool -genkeypair -v \
  -keystore constancia.jks \
  -alias constancia \
  -keyalg RSA -keysize 4096 -validity 36500 \
  -dname "CN=Constancia"
```

Te pedirá una contraseña. Usa la misma para el almacén y para la clave (es lo más sencillo).
`-dname "CN=Constancia"` hace que el certificado no contenga tu nombre ni tu correo.

## 3. Dar la clave a GitHub como secreto (una vez)

1. Convierte el archivo a texto (Base64):
   - **macOS**: `base64 -i constancia.jks | pbcopy` (queda copiado)
   - **Linux**: `base64 -w0 constancia.jks`
   - **Windows (PowerShell)**: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("constancia.jks")) | Set-Clipboard`
2. En GitHub: **Settings → Secrets and variables → Actions → New repository secret** y crea:

   | Nombre | Valor |
   |---|---|
   | `KEYSTORE_BASE64` | el texto Base64 del paso anterior |
   | `KEYSTORE_PASSWORD` | la contraseña del almacén |
   | `KEY_ALIAS` | `constancia` |
   | `KEY_PASSWORD` | la contraseña de la clave |

Los secretos no son visibles para nadie (tampoco en un repositorio público) y el workflow borra la clave al terminar.

## 4. Publicar una versión

Cada versión es una etiqueta `vX.Y.Z`:

```bash
git tag v1.0.0
git push origin v1.0.0
```

O desde la web: **Releases → Draft a new release → Choose a tag → `v1.0.0` → Publish**.

En unos 5–8 minutos, la pestaña **Actions** compila, ejecuta los tests y crea la Release con
`constancia-1.0.0.apk` adjunto. Para la siguiente versión: `v1.0.1`, `v1.1.0`…

> ¿Solo quieres probar sin publicar? **Actions → Publicar APK → Run workflow**: el APK queda como
> artefacto descargable de esa ejecución.

## 5. Instalar en el móvil (primera vez)

1. Instala **Obtainium** desde F-Droid o desde su página de GitHub (`ImranR98/Obtainium`, sección Releases).
2. Ábrelo → **Añadir app** → pega la URL de tu repositorio (`https://github.com/TU_CUENTA/constancia`) → Añadir.
3. Pulsa **Instalar**. La primera vez Android te pedirá permitir a Obtainium "instalar apps desconocidas".

Alternativa sin Obtainium: abre la página de Releases en el navegador del móvil y descarga el APK.

## 6. Repositorio privado

Obtainium necesita un token para leer releases privadas:
GitHub → **Settings (de tu cuenta) → Developer settings → Personal access tokens → Fine-grained tokens**
→ acceso de solo lectura a **Contents** del repositorio `constancia`. Pégalo en Obtainium
(**Ajustes → GitHub → Token de acceso personal**).

## 7. Actualizaciones

Publica una etiqueta nueva y Obtainium te avisará (o actualizará solo, según lo configures).
Los datos se conservan porque la firma es la misma.

**Consejo:** antes de actualizar, haz una copia desde **Ajustes → Copia de seguridad**. Es rápido y te protege
ante cualquier imprevisto.

## 8. Compilar en local (opcional)

Para generar el APK firmado desde Android Studio sin GitHub, crea `keystore.properties` en la raíz
(no se sube a git):

```properties
storeFile=/ruta/a/constancia.jks
storePassword=TU_CONTRASEÑA
keyAlias=constancia
keyPassword=TU_CONTRASEÑA
```

y ejecuta **Build → Generate App Bundles or APKs → Generate APKs** (variante `release`).

## 9. Pendiente: verificación de desarrolladores de Google (2027)

Google aplicará en 2027 la verificación de desarrolladores para instalar apps fuera de Play Store. Las apps sin
verificar se podrán seguir instalando, pero con un proceso más lento la primera vez. La cuenta gratuita de
"distribución limitada" (uso personal, hasta 50 dispositivos) lo evita. Lo vemos cuando quieras.
