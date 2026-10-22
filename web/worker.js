/**
 * School Bus · sitio oficial
 *
 * Sirve los archivos estáticos y expone:
 *   GET  /api/release        → metadatos de la última versión (versión, tamaño, SHA-256)
 *   GET  /api/health         → estado del servicio
 *   GET  /descargar/latest   → redirección 302 al APK versionado
 *   GET  /descargar/*.apk    → APK servido desde R2 con cabeceras de descarga
 *   POST /api/admin/apk      → publicación del APK en R2 (requiere el secreto UPLOAD_TOKEN)
 *
 * El APK vive en el bucket R2 (binding FILES) y no entre los archivos estáticos:
 * así el sitio se mantiene pequeño y la descarga siempre pasa por el Worker.
 *
 * No usa cookies, sesiones ni datos personales.
 */

const APK_CONTENT_TYPE = 'application/vnd.android.package-archive';
const APK_CACHE = 'public, max-age=31536000, immutable';

const SECURITY_HEADERS = {
  'strict-transport-security': 'max-age=31536000; includeSubDomains',
  'x-content-type-options': 'nosniff',
  'x-frame-options': 'DENY',
  'referrer-policy': 'strict-origin-when-cross-origin',
  'permissions-policy': 'geolocation=(), camera=(), microphone=(), payment=(), usb=()',
  'cross-origin-opener-policy': 'same-origin',
  'x-permitted-cross-domain-policies': 'none',
  'content-security-policy': [
    "default-src 'none'",
    "style-src 'self'",
    "script-src 'self'",
    "img-src 'self' data:",
    "font-src 'self'",
    "connect-src 'self'",
    "base-uri 'none'",
    "form-action 'none'",
    "frame-ancestors 'none'"
  ].join('; ')
};

function json(data, status = 200, cache = 'no-store') {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      'content-type': 'application/json; charset=utf-8',
      'cache-control': cache,
      ...SECURITY_HEADERS
    }
  });
}

function text(body, status = 200) {
  return new Response(body, {
    status,
    headers: { 'content-type': 'text/plain; charset=utf-8', 'cache-control': 'no-store', ...SECURITY_HEADERS }
  });
}

function withSecurityHeaders(response) {
  const headers = new Headers(response.headers);
  for (const [key, value] of Object.entries(SECURITY_HEADERS)) {
    headers.set(key, value);
  }
  return new Response(response.body, {
    status: response.status,
    statusText: response.statusText,
    headers
  });
}

async function readRelease(env, origin) {
  const response = await env.ASSETS.fetch(new Request(new URL('/release.json', origin), {
    headers: { accept: 'application/json' }
  }));

  if (!response.ok) {
    throw new Error('release.json no disponible: ' + response.status);
  }

  return response.json();
}

function tokenMatches(provided, expected) {
  if (!expected || !provided || provided.length !== expected.length) return false;
  let diff = 0;
  for (let i = 0; i < expected.length; i += 1) {
    diff |= expected.charCodeAt(i) ^ provided.charCodeAt(i);
  }
  return diff === 0;
}

async function uploadApk(request, env, url) {
  const provided = (request.headers.get('authorization') || '').replace(/^Bearer\s+/i, '').trim();
  if (!tokenMatches(provided, env.UPLOAD_TOKEN)) {
    return json({ error: 'unauthorized' }, 401);
  }

  const file = url.searchParams.get('file') || '';
  if (!/^schoolbus-[0-9A-Za-z._-]+\.apk$/.test(file)) {
    return json({ error: 'invalid-file-name' }, 400);
  }

  let release;
  try {
    release = await readRelease(env, url.origin);
  } catch (error) {
    return json({ error: 'release-unavailable' }, 503);
  }

  if (file !== release.file) {
    return json({ error: 'version-mismatch', expected: release.file }, 409);
  }

  const declaredLength = Number(request.headers.get('content-length') || 0);
  if (declaredLength && declaredLength !== release.sizeBytes) {
    return json({ error: 'size-mismatch', expected: release.sizeBytes }, 400);
  }

  if (!request.body) {
    return json({ error: 'empty-body' }, 400);
  }

  const stored = await env.FILES.put(`apk/${file}`, request.body, {
    httpMetadata: {
      contentType: APK_CONTENT_TYPE,
      cacheControl: APK_CACHE,
      contentDisposition: `attachment; filename="${file}"`
    },
    customMetadata: { sha256: release.sha256, version: release.version }
  });

  return json({
    ok: true,
    file,
    size: stored.size,
    sha256: release.sha256
  });
}

function apkNotFound(message, status = 404) {
  return text(message, status);
}

async function serveApk(request, env, url, file) {
  // Solo se sirve el archivo exacto publicado (sin rutas arbitrarias ni versiones antiguas).
  if (!/^schoolbus-[0-9A-Za-z._-]+\.apk$/.test(file)) {
    return apkNotFound('Archivo no encontrado.');
  }

  let release;
  try {
    release = await readRelease(env, url.origin);
  } catch (error) {
    return apkNotFound('La descarga no está disponible en este momento.', 503);
  }

  if (file !== release.file) {
    return apkNotFound('Esta versión ya no está disponible.');
  }

  if (!env.FILES) {
    return apkNotFound('La descarga no está disponible en este momento.', 503);
  }

  const key = `apk/${file}`;

  if (request.method === 'HEAD') {
    const head = await env.FILES.head(key);
    if (!head) return apkNotFound('El archivo de instalación todavía no se ha publicado.', 503);
    return new Response(null, {
      status: 200,
      headers: {
        'content-type': APK_CONTENT_TYPE,
        'content-length': String(head.size),
        'content-disposition': `attachment; filename="${file}"`,
        'cache-control': APK_CACHE,
        'accept-ranges': 'none',
        'x-robots-tag': 'noindex',
        'x-apk-sha256': release.sha256 || '',
        ...SECURITY_HEADERS
      }
    });
  }

  const object = await env.FILES.get(key);
  if (!object) {
    return apkNotFound('El archivo de instalación todavía no se ha publicado.', 503);
  }

  return new Response(object.body, {
    status: 200,
    headers: {
      'content-type': APK_CONTENT_TYPE,
      'content-length': String(object.size),
      'content-disposition': `attachment; filename="${file}"`,
      'cache-control': APK_CACHE,
      'accept-ranges': 'none',
      'x-robots-tag': 'noindex',
      'x-apk-sha256': release.sha256 || '',
      ...SECURITY_HEADERS
    }
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === 'POST' && url.pathname === '/api/admin/apk') {
      return uploadApk(request, env, url);
    }

    if (request.method !== 'GET' && request.method !== 'HEAD') {
      return new Response('Method Not Allowed', {
        status: 405,
        headers: { allow: 'GET, HEAD', ...SECURITY_HEADERS }
      });
    }

    if (url.pathname === '/api/health') {
      return json({ status: 'ok', service: 'school-bus-web' }, 200, 'no-store');
    }

    if (url.pathname === '/api/release') {
      try {
        const release = await readRelease(env, url.origin);
        return json(release, 200, 'public, max-age=60');
      } catch (error) {
        return json({
          error: 'release-unavailable',
          message: 'No se pudieron leer los metadatos de la versión.'
        }, 503);
      }
    }

    if (url.pathname === '/descargar/latest' || url.pathname === '/descargar') {
      try {
        const release = await readRelease(env, url.origin);
        const target = new URL(release.downloadUrl || `/descargar/${release.file}`, url.origin);
        return new Response(null, {
          status: 302,
          headers: {
            location: target.pathname,
            'cache-control': 'no-store',
            ...SECURITY_HEADERS
          }
        });
      } catch (error) {
        return text('Descarga no disponible en este momento.', 503);
      }
    }

    if (url.pathname.startsWith('/descargar/') && url.pathname.endsWith('.apk')) {
      const file = decodeURIComponent(url.pathname.slice('/descargar/'.length));
      return serveApk(request, env, url, file);
    }

    const assetResponse = await env.ASSETS.fetch(request);

    if (assetResponse.status === 404) {
      const notFound = await env.ASSETS.fetch(new Request(new URL('/404.html', url.origin)));
      if (notFound.ok) {
        return withSecurityHeaders(new Response(notFound.body, {
          status: 404,
          headers: { 'content-type': 'text/html; charset=utf-8' }
        }));
      }
    }

    return withSecurityHeaders(assetResponse);
  }
};
