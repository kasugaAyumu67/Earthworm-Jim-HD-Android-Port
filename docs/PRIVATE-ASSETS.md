# default.xex desde una URL secreta

El workflow descarga **solo `default.xex`** (26,7 MB, el ejecutable del juego) desde la URL del secreto
`EWJ_XEX_URL`. Ni el archivo ni su URL están en git.

**Una URL de descarga directa es, en la práctica, una credencial:** quien la tenga puede bajarse el
archivo. Por eso debe ser privada (con un token que no se pueda adivinar y, idealmente, caducar), y no un
enlace público de Google Drive, Dropbox o similar.

## 1. Sacar default.xex del paquete LIVE (en tu PC, una vez)

En PowerShell, desde la raíz de este repositorio:

```powershell
.\tools\extract_stfs.ps1 -Package "C:\ruta\8510D3A10187458FD69203D1E4067E736923865658" -OutDir game
Get-FileHash .\game\default.xex -Algorithm SHA1
```

Debe coincidir:

- Tamaño: **26.726.400 bytes**
- SHA-1: **62D9D28A3BCE42843607C26AB4B200E91CB31203**

Si no coincide, no es la versión 1.0.0.11 y el port no funcionará con ese archivo.

## 2. Alojarlo con una URL privada

Opción recomendada: **Cloudflare R2** (almacenamiento de objetos; el plan gratuito incluye 10 GB y la salida
de datos no tiene coste). Crea un bucket **privado** (sin acceso público) y sube `default.xex`. Genera una URL
firmada de lectura con AWS CLI (R2 es compatible con la API de S3):

```bash
aws s3 cp default.xex s3://<bucket>/default.xex --endpoint-url https://<cuenta>.r2.cloudflarestorage.com
aws s3 presign s3://<bucket>/default.xex --expires-in 604800 \
  --endpoint-url https://<cuenta>.r2.cloudflarestorage.com
```

Límites a tener en cuenta:

- Una URL firmada de S3/R2 **caduca como máximo a los 7 días** (604800 s). Cuando caduca, el workflow
  falla con un mensaje claro: genera otra URL y actualiza el secreto.
- Credenciales de R2: usa un token con permiso solo de lectura sobre ese bucket.

Alternativa sin caducidad: un servidor propio con una ruta que contenga un token largo y aleatorio
(`https://tu-servidor/xex/<token-aleatorio>`), rotado si se filtra.

## 3. Configurar el repositorio del port

**Settings > Secrets and variables > Actions > Secrets**:

| Nombre | Valor |
|---|---|
| `EWJ_XEX_URL` | la URL firmada (o la URL con token) |
| `EWJ_XEX_TOKEN` | opcional: solo si la URL exige una cabecera `Authorization: Bearer` |

La variable `EWJ_XEX_NAME` y el secreto `EWJ_ASSETS_TOKEN` de versiones anteriores ya no se usan.

Los secretos de firma (`EWJ_KEYSTORE_B64` y compañía) siguen siendo opcionales.

## 4. Cuota y descargas

- Cada descarga son 26,7 MB. El workflow solo descarga cuando la caché del codegen no existe (la clave usa el
  SHA-1 fijo del archivo), así que repetir compilaciones con el mismo `default.xex` no vuelve a descargarlo.
- La caché se invalida si cambia el manifiesto o los ficheros que alteran el codegen.

## Problemas frecuentes

- **"La descarga de default.xex falló"**: la URL caducó (renuévala), se copió mal o el token no sirve.
- **"Tamaño de default.xex incorrecto" / "SHA-1 ... distinto"**: el archivo no es la versión 1.0.0.11, o
  la descarga fue incompleta.
- **"Falta el secreto EWJ_XEX_URL"**: no está configurado en el repositorio del port.

## Uso del archivo

Es tu copia del juego. No la compartas ni la publiques, y no pongas la URL en ningún sitio que no sea el
secreto de GitHub.
