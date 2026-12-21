/**
 * School Bus · sitio oficial
 *
 * Sirve los archivos estáticos y expone:
 *   GET  /api/release        → metadatos de la última versión (versión, tamaño, SHA-256)
 *   GET  /api/health         → estado del servicio
 *   GET  /descargar/latest   → redirección 302 a la APK en GitHub Releases
 *   GET  /descargar/*.apk    → redirección 302 a la APK de esa versión en GitHub Releases
 *
 * La APK se publica como asset en GitHub Releases
 * (https://github.com/Pausiar/proyecto-final-school-bus/releases) y este Worker
 * solo redirige a ella: así no ocupa espacio en el sitio y la descarga es directa.
 *
 * No usa cookies, sesiones ni datos personales.
 */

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

function redirectTo(location) {
  return new Response(null, {
    status: 302,
    headers: {
      location,
      'cache-control': 'no-store',
      ...SECURITY_HEADERS
    }
  });
}

function downloadLocation(release, origin) {
  if (typeof release.downloadUrl === 'string' && /^https:\/\//.test(release.downloadUrl)) {
    return release.downloadUrl;
  }
  return new URL(`/descargar/${release.file}`, origin).toString();
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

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
        return redirectTo(downloadLocation(release, url.origin));
      } catch (error) {
        return text('Descarga no disponible en este momento.', 503);
      }
    }

    if (url.pathname.startsWith('/descargar/') && url.pathname.endsWith('.apk')) {
      const file = decodeURIComponent(url.pathname.slice('/descargar/'.length));
      let release;
      try {
        release = await readRelease(env, url.origin);
      } catch (error) {
        return text('La descarga no está disponible en este momento.', 503);
      }

      // Solo se redirige al archivo de la versión publicada.
      if (file !== release.file) {
        return text('Esta versión ya no está disponible.', 404);
      }

      return redirectTo(downloadLocation(release, url.origin));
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
