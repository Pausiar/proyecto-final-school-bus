# Sitio web oficial de School Bus

Sitio estático que explica la app y enlaza a la descarga de la APK firmada publicada en GitHub Releases.
Se publica en GitHub Pages con GitHub Actions (`.github/workflows/pages.yml`).
Incluye un Worker de Cloudflare opcional (`worker.js`) para servirlo con redirecciones y cabeceras propias.

- URL publicada (GitHub Pages): <https://pausiar.github.io/proyecto-final-school-bus/>
- Descarga: <https://github.com/Pausiar/proyecto-final-school-bus/releases>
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
│   ├── _headers            # Cabeceras de seguridad y caché (solo Cloudflare)
│   └── assets/             # styles.css, main.js, favicon.svg, og.svg
├── build.mjs               # Empaqueta el sitio y release.json a partir de la APK
├── worker.js               # Opcional: rutas /api/* y /descargar/* (Cloudflare)
├── deploy.json             # Manifiesto de despliegue de Sites (alternativa)
└── dist/                   # Salida generada (no se versiona)
```

## Construir

Requisitos: Node 18+ y la APK de release (compilada o descargada desde GitHub Releases).

```bash
cd app && ./gradlew :app:assembleRelease
cd ../web
APK_PATH=/ruta/a/schoolbus-1.4.0.apk SITE_URL=https://tu-dominio node build.mjs
```

El script:

1. Lee `versionName` y `versionCode` de `app/app/build.gradle.kts`.
2. Calcula tamaño, SHA-256 y huella del certificado (`apksigner`).
3. Sustituye las plantillas `{{VERSION}}`, `{{SIZE}}`, `{{SHA256}}`, `{{CERT_SHA256}}`, `{{DATE}}`,
   `{{DOWNLOAD_URL}}`, `{{RELEASE_URL}}` y `{{BASE}}` en HTML/JS/SVG.
4. Adapta los enlaces internos a la ruta base de `SITE_URL` (por ejemplo `/proyecto-final-school-bus`
   en GitHub Pages), les añade `.html` y pone la URL de la APK directamente en los botones.
5. Genera `dist/release.json`, `dist/.nojekyll` y, si defines `SITE_URL`, `robots.txt` y `sitemap.xml`.

Variables: `APK_PATH`, `APKSIGNER`, `CERT_SHA256`, `RELEASE_DATE`, `SITE_URL`.

## Descarga

La APK se publica como asset en GitHub Releases:

```
https://github.com/Pausiar/proyecto-final-school-bus/releases/download/v<versión>/schoolbus-<versión>.apk
```

En GitHub Pages no hay servidor: los botones de descarga enlazan directamente a esa URL
y el JavaScript lee `release.json` (archivo estático) para mostrar versión y huella.

El Worker opcional mantiene estas rutas:

| Ruta | Comportamiento |
| --- | --- |
| `GET /api/release` | JSON con versión, tamaño, SHA-256, fecha y URL de descarga (`max-age=60`) |
| `GET /descargar/latest` | `302` al asset de la versión vigente en GitHub Releases, sin caché |
| `GET /descargar/schoolbus-<v>.apk` | `302` al asset de esa versión si es la vigente; `404` si no |
| `GET /api/health` | Comprobación de disponibilidad |

- Un único archivo por versión con nombre inmutable.
- SHA-256 publicado junto al botón y en `seguridad.html`.
- Solo se enlaza a la versión vigente.
- La descarga la sirve GitHub; el sitio no guarda la APK.

## Verificar en local

```bash
cd web
npx wrangler@4 dev --config wrangler.local.jsonc --port 8788
# wrangler.local.jsonc: { "name": "schoolbus-local", "main": "worker.js",
#   "compatibility_date": "2026-10-22",
#   "assets": { "directory": "./dist", "binding": "ASSETS" } }

curl -sI http://127.0.0.1:8788/ | grep -i content-security-policy
curl -s http://127.0.0.1:8788/api/release | head
curl -sI http://127.0.0.1:8788/descargar/latest | grep -Ei 'HTTP|location'
```

## Desplegar

### GitHub Pages (principal)

El flujo `.github/workflows/pages.yml` se ejecuta al subir cambios a `main` que toquen `web/`
o `app/app/build.gradle.kts`, o a mano (`workflow_dispatch`).

1. Descarga la APK de la release `v<versión>` publicada en GitHub Releases.
2. Ejecuta `node web/build.mjs` con `SITE_URL=https://pausiar.github.io/proyecto-final-school-bus`.
3. Sube `web/dist` como artefacto y lo publica con `actions/deploy-pages`.

En el repositorio: Settings → Pages → Build and deployment → Source: **GitHub Actions**.

### Sites de Freebuff / Cloudflare (alternativa)

`deploy.json` declara `worker.js` como módulo ESM y `./dist` como assets.
Con las herramientas de Sites de Freebuff: `sites_deploy` con `manifestPath="web/deploy.json"`
y, en preview, `sites` → `set_published`.

## Actualizar la versión

1. Sube `versionCode` y `versionName` en `app/app/build.gradle.kts`.
2. Compila la APK de release.
3. Crea la release en GitHub con la etiqueta `v<versión>` y sube el asset `schoolbus-<versión>.apk`.
4. Sube los cambios a `main`: el flujo de Pages reconstruye y publica el sitio con la versión nueva.
   Si el flujo falla, ejecútalo a mano con `gh workflow run pages.yml`.

## Notas legales de la web

- No usa cookies ni almacenamiento local (ver `/cookies`).
- CSP sin `unsafe-inline`, HSTS, `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy` y `frame-ancestors 'none'`.
- Los textos legales de la web y de la app deben mantenerse sincronizados (ver `LEGAL.md` en la raíz).
