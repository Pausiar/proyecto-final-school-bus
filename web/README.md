# Sitio web oficial de School Bus

Sitio estático + Worker de Cloudflare que explica la app y sirve la APK firmada.

- URL publicada (preview de Sites): <https://site-e5af1ebfda424da7898620238625d6cb.freebuff.page>
- Sin cookies, sin analítica, sin fuentes ni scripts de terceros.
- HTML, CSS y JavaScript propios (sin framework ni dependencias npm).

## Estructura

```
web/
├── public/                 # Fuente del sitio (se copia a dist/)
│   ├── index.html          # Landing: cómo funciona, funciones, privacidad, descarga, FAQ
│   ├── privacidad.html
│   ├── aviso-legal.html
│   ├── terminos.html
│   ├── cookies.html
│   ├── licencias.html
│   ├── seguridad.html      # Huellas de la APK y del certificado
│   ├── 404.html
│   ├── _headers            # Cabeceras de seguridad y caché (Cloudflare Assets)
│   └── assets/             # styles.css, main.js, favicon.svg, og.svg
├── build.mjs               # Empaqueta el sitio y release.json (sin la APK)
├── upload.mjs              # Publica la APK en el bucket R2 del sitio
├── worker.js               # Rutas /api/*, /descargar/*
├── deploy.json             # Manifiesto de despliegue de Sites
└── dist/                   # Salida generada (no se versiona)
```

## Construir

Requisitos: Node 18+ y la APK de release compilada.

```bash
cd schoolbus && ./gradlew :app:assembleRelease
cd ../web
SITE_URL=https://tu-dominio node build.mjs
```

El script:

1. Lee `versionName` y `versionCode` de `app/build.gradle.kts`.
2. Calcula tamaño, SHA-256 y huella del certificado (`apksigner`).
3. Sustituye las plantillas `{{VERSION}}`, `{{SIZE}}`, `{{SHA256}}`, `{{CERT_SHA256}}` y `{{DATE}}` en HTML/SVG.
4. Genera `dist/release.json` y, si defines `SITE_URL`, `robots.txt` y `sitemap.xml`.

La APK **no** forma parte de los archivos estáticos: con el motor de mapas supera el límite de
tamaño del despliegue. Vive en el bucket R2 (binding `FILES`) y se publica aparte con `upload.mjs`.

Variables: `APK_PATH` (otra APK), `APKSIGNER` (ruta al binario), `CERT_SHA256` (si no hay apksigner), `SITE_URL`.

## Sistema de descarga

| Ruta | Comportamiento |
| --- | --- |
| `GET /api/release` | JSON con versión, tamaño, SHA-256, fecha y URL (`max-age=60`) |
| `GET /descargar/latest` | `302` a la versión actual, sin caché |
| `GET /descargar/schoolbus-<v>.apk` | APK desde R2 con `application/vnd.android.package-archive`, `Content-Disposition: attachment` y caché inmutable |
| `POST /api/admin/apk?file=<archivo>` | Publica el APK en R2; requiere `Authorization: Bearer $UPLOAD_TOKEN` |
| `GET /api/health` | Comprobación de disponibilidad |

Garantías de fiabilidad:

- **Un único archivo por versión** con nombre inmutable: los enlaces no cambian de contenido.
- **SHA-256 publicado** junto al botón y en `/seguridad`; el visitante puede verificarlo localmente.
- **Solo la versión vigente** se sirve: las antiguas devuelven 404.
- **Cabeceras correctas** para que Android reconozca el paquete al descargar.
- **`/descargar/latest`** evita enlaces rotos en la documentación y en la app.
- La APK se guarda en R2 (nunca entre los archivos estáticos) y siempre se entrega a través del Worker.
- La publicación exige un token secreto (`UPLOAD_TOKEN`) y comprueba tamaño y versión antes de aceptar el archivo.

## Verificar en local (workerd)

```bash
cd web
cat > wrangler.local.jsonc <<'EOF'
{
  "name": "schoolbus-web-local",
  "main": "worker.js",
  "compatibility_date": "2026-10-22",
  "assets": { "directory": "./dist", "binding": "ASSETS" },
  "r2_buckets": [{ "binding": "FILES", "bucket_name": "schoolbus-local" }],
  "vars": { "UPLOAD_TOKEN": "local-dev-token" }
}
EOF
npx wrangler@4 dev --config wrangler.local.jsonc --port 8788 --ip 0.0.0.0
```

Comprobaciones:

```bash
curl -sI http://127.0.0.1:8788/ | grep -i content-security-policy
curl -s http://127.0.0.1:8788/api/release | head
curl -sIL http://127.0.0.1:8788/descargar/latest | grep -Ei 'HTTP|content-type|content-disposition'
# Sin token debe devolver 401
curl -s -o /dev/null -w '%{http_code}\n' -X POST "http://127.0.0.1:8788/api/admin/apk?file=schoolbus-1.3.0.apk"
# Con el token local, sube y compara la huella
curl -s -X POST -H 'Authorization: Bearer local-dev-token' \
  --data-binary @../schoolbus/app/build/outputs/apk/release/app-release.apk \
  "http://127.0.0.1:8788/api/admin/apk?file=schoolbus-1.3.0.apk"
curl -sL http://127.0.0.1:8788/descargar/latest -o /tmp/dl.apk && sha256sum /tmp/dl.apk
```

## Desplegar

Con las herramientas de Sites de Freebuff:

```text
sites_deploy(siteId, environment, requestId, manifestPath="web/deploy.json")
```

`deploy.json` declara `worker.js` como módulo ESM y `./dist` como assets. No requiere credenciales
de Cloudflare. Después del despliegue, comprueba `published` con `sites_inspect` y verifica el sitio
por HTTP.

La primera vez hay que crear el bucket R2 (`sites_add_storage`, binding `FILES`) antes de desplegar
para que el binding quede adjunto, y guardar el secreto de publicación:

```text
sites_set_secret(siteId, environment, requestId, name="UPLOAD_TOKEN", valueFile="web/.upload-token")
```

Después de cada despliegue, publica la APK:

```bash
cd web
SITE_URL=https://tu-dominio node upload.mjs
```

`upload.mjs` lee el token de `UPLOAD_TOKEN` o de `web/.upload-token` (no versionado) y comprueba que
el archivo coincide con el tamaño y el SHA-256 de `dist/release.json`.

## Actualizar la versión

1. Compila la APK nueva (subiendo `versionCode` y `versionName`).
2. Reconstruye con `SITE_URL`, despliega y ejecuta `node upload.mjs`.
3. Verifica `GET /api/release` y descarga el APK comparando el SHA-256.

No borres versiones antiguas del repositorio Git: el sitio solo publica la actual, pero el historial
sirve para auditoría.

## Notas legales de la web

- No usa cookies ni almacenamiento local (ver `/cookies`).
- CSP sin `unsafe-inline`, HSTS, `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy` y `frame-ancestors 'none'`.
- Los textos legales de la web y de la app deben mantenerse sincronizados (ver `LEGAL.md` en la raíz).
