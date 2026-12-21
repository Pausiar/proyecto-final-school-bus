#!/usr/bin/env node
/**
 * Construye el sitio en ./dist a partir de ./public y de la APK firmada.
 *
 *   APK_PATH=/ruta/a/schoolbus-1.4.0.apk node build.mjs
 *
 * La APK se publica en GitHub Releases y el sitio solo enlaza a ella.
 * Si no existe la APK compilada, se puede indicar su ruta con APK_PATH.
 *
 * Variables opcionales:
 *   APK_PATH    ruta a la APK (por defecto la de assembleRelease)
 *   APKSIGNER   ruta a apksigner (si no, se busca en ANDROID_HOME)
 *   CERT_SHA256 huella del certificado si no hay apksigner
 *   RELEASE_DATE fecha de publicación (YYYY-MM-DD); por defecto, hoy
 *   SITE_URL    URL pública, para el sitemap
 */

import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const GITHUB_REPO = 'Pausiar/proyecto-final-school-bus';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '..');
const publicDir = path.join(here, 'public');
const distDir = path.join(here, 'dist');

const gradleFile = path.join(root, 'app', 'app', 'build.gradle.kts');
const gradle = fs.readFileSync(gradleFile, 'utf8');
const version = (gradle.match(/versionName\s*=\s*"([^"]+)"/) || [])[1];
const versionCode = (gradle.match(/versionCode\s*=\s*(\d+)/) || [])[1];

if (!version || !versionCode) {
  throw new Error('No se pudo leer versionName/versionCode de app/app/build.gradle.kts');
}

const apkPath = process.env.APK_PATH ||
  path.join(root, 'app', 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk');

if (!fs.existsSync(apkPath)) {
  throw new Error(`No se encontró la APK en ${apkPath}. Compila la release o indica APK_PATH.`);
}

const apk = fs.readFileSync(apkPath);
const sha256 = createHash('sha256').update(apk).digest('hex');
const sizeBytes = apk.length;

function certificateFingerprint() {
  const candidates = [];
  if (process.env.APKSIGNER) candidates.push(process.env.APKSIGNER);
  if (process.env.ANDROID_HOME) {
    const buildTools = path.join(process.env.ANDROID_HOME, 'build-tools');
    if (fs.existsSync(buildTools)) {
      const versions = fs.readdirSync(buildTools).sort().reverse();
      for (const v of versions) candidates.push(path.join(buildTools, v, 'apksigner'));
    }
  }

  for (const apksigner of candidates) {
    if (!fs.existsSync(apksigner)) continue;
    try {
      const output = execFileSync(apksigner, ['verify', '--print-certs', apkPath], {
        encoding: 'utf8',
        env: { ...process.env, PATH: `${process.env.JAVA_HOME || ''}/bin:${process.env.PATH}` }
      });
      const match = output.match(/certificate SHA-256 digest:\s*([a-f0-9]+)/i);
      if (match) return match[1];
    } catch (error) {
      console.warn('Aviso: no se pudo leer el certificado con apksigner:', error.message.split('\n')[0]);
    }
  }

  return process.env.CERT_SHA256 || 'no-disponible';
}

const certSha256 = certificateFingerprint();
const publishedAt = process.env.RELEASE_DATE || new Date().toISOString().slice(0, 10);
const siteUrl = (process.env.SITE_URL || '').replace(/\/$/, '');
const basePath = (() => {
  if (!siteUrl) return '';
  try {
    const p = new URL(siteUrl).pathname.replace(/\/+$/, '');
    return p === '' ? '' : p;
  } catch {
    return '';
  }
})();
const fileName = `schoolbus-${version}.apk`;
const sizeLabel = `${(sizeBytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`;
const releaseTag = `v${version}`;
const downloadUrl = `https://github.com/${GITHUB_REPO}/releases/download/${releaseTag}/${fileName}`;
const releaseNotesUrl = `https://github.com/${GITHUB_REPO}/releases/tag/${releaseTag}`;

console.log(`Versión ${version} (${versionCode}) · ${sizeLabel} · sha256 ${sha256.slice(0, 16)}…`);

fs.rmSync(distDir, { recursive: true, force: true });
fs.cpSync(publicDir, distDir, { recursive: true });

const release = {
  name: 'School Bus',
  packageName: 'com.example.school_bus',
  version,
  versionCode: Number(versionCode),
  minSdk: 24,
  sizeBytes,
  sha256,
  certificateSha256: certSha256,
  fileName,
  file: fileName,
  publishedAt,
  downloadUrl,
  releaseNotesUrl,
  changelog: [
    'Aviso de llegada a tu parada, con distancia y hora estimada.',
    'Recuperación de contraseña desde el inicio de sesión.',
    'Paradas en el mapa familiar y estado sin conexión.',
    'Mapa vectorial nuevo con MapLibre y OpenFreeMap: soluciona las teselas bloqueadas de OpenStreetMap.',
    'Seguimiento unificado del autobús con estado y última actualización.',
    'Mapa para familias con atribución de OpenStreetMap.',
    'Rutas y paradas privadas de cada conductor.',
    'Consentimiento de privacidad, pantallas legales y eliminación de cuenta.',
    'Servicio de ubicación detenible, con frecuencia configurable.',
    'APK firmada con clave de publicación propia.'
  ]
};

fs.writeFileSync(path.join(distDir, 'release.json'), JSON.stringify(release, null, 2));

const replacements = {
  '{{VERSION}}': version,
  '{{VERSION_CODE}}': String(versionCode),
  '{{SIZE}}': sizeLabel,
  '{{SHA256}}': sha256,
  '{{CERT_SHA256}}': certSha256,
  '{{DATE}}': publishedAt,
  '{{DOWNLOAD_URL}}': downloadUrl,
  '{{RELEASE_URL}}': releaseNotesUrl,
  '{{BASE}}': basePath
};

function replaceTokensInFile(file) {
  if (!/\.(html|xml|txt|json|js|css|svg|webmanifest)$/.test(file)) return;
  let content = fs.readFileSync(file, 'utf8');
  let changed = false;
  for (const [token, value] of Object.entries(replacements)) {
    if (content.includes(token)) {
      content = content.split(token).join(value);
      changed = true;
    }
  }
  if (changed) fs.writeFileSync(file, content);
}

function walk(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full);
    else replaceTokensInFile(full);
  }
}

walk(distDir);

// GitHub Pages sirve el sitio en un subdirectorio (/proyecto-final-school-bus).
// Se adaptan los enlaces absolutos a esa ruta y se enlaza la APK directamente en HTML
// para que la descarga funcione sin JavaScript.
const STATIC_PAGES = ['/privacidad', '/aviso-legal', '/terminos', '/cookies', '/licencias', '/seguridad'];

function localizeUrl(value) {
  if (!value.startsWith('/') || value.startsWith('//')) return value;
  const hashIndex = value.indexOf('#');
  let pathname = hashIndex >= 0 ? value.slice(0, hashIndex) : value;
  const hash = hashIndex >= 0 ? value.slice(hashIndex) : '';
  const queryIndex = pathname.indexOf('?');
  const query = queryIndex >= 0 ? pathname.slice(queryIndex) : '';
  if (queryIndex >= 0) pathname = pathname.slice(0, queryIndex);
  if (STATIC_PAGES.includes(pathname)) pathname += '.html';
  return `${basePath}${pathname}${query}${hash}`;
}

function localizeHtml(file) {
  let content = fs.readFileSync(file, 'utf8');
  content = content.replace(/href="\/descargar\/latest"/g, `href="${downloadUrl}"`);
  content = content.replace(/(\b(?:href|src|content)=")(\/[^"]*)(")/g, (m, pre, value, post) => pre + localizeUrl(value) + post);
  fs.writeFileSync(file, content);
}

for (const entry of fs.readdirSync(distDir, { withFileTypes: true })) {
  if (entry.isFile() && entry.name.endsWith('.html')) {
    localizeHtml(path.join(distDir, entry.name));
  }
}

// Evita que GitHub Pages procese el sitio con Jekyll.
fs.writeFileSync(path.join(distDir, '.nojekyll'), '');

if (siteUrl) {
  const pages = ['/', '/privacidad.html', '/aviso-legal.html', '/terminos.html', '/cookies.html', '/licencias.html', '/seguridad.html'];
  const sitemap = `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${
    pages.map((p) => `  <url><loc>${siteUrl}${p}</loc></url>`).join('\n')
  }\n</urlset>\n`;
  fs.writeFileSync(path.join(distDir, 'sitemap.xml'), sitemap);
  fs.writeFileSync(path.join(distDir, 'robots.txt'), `User-agent: *\nAllow: /\nSitemap: ${siteUrl}/sitemap.xml\n`);
} else {
  fs.writeFileSync(path.join(distDir, 'robots.txt'), 'User-agent: *\nAllow: /\n');
  console.warn('Aviso: SITE_URL no definido; no se genera sitemap.xml.');
}

console.log(`Listo: ${path.relative(root, distDir)}/ (${fileName})`);
console.log(`Descarga: ${downloadUrl}`);
