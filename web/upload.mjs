#!/usr/bin/env node
/**
 * Publica la APK firmada en el bucket R2 del sitio (a través del Worker).
 *
 * El APK no cabe entre los archivos estáticos, así que se sube una sola vez por
 * versión a /api/admin/apk, protegido por el secreto UPLOAD_TOKEN.
 *
 * Requisitos:
 *   - El sitio ya desplegado y el secreto UPLOAD_TOKEN configurado.
 *   - El token en la variable UPLOAD_TOKEN o en ./web/.upload-token (no versionado).
 *
 * Uso:
 *   SITE_URL=https://... node upload.mjs
 *   APK_PATH=... SITE_URL=https://... node upload.mjs
 */

import { createHash } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '..');

const siteUrl = (process.env.SITE_URL || '').replace(/\/+$/, '');
if (!siteUrl) {
  throw new Error('Define SITE_URL con la URL pública del sitio.');
}

const tokenFile = path.join(here, '.upload-token');
const token = process.env.UPLOAD_TOKEN ||
  (fs.existsSync(tokenFile) ? fs.readFileSync(tokenFile, 'utf8').trim() : '');
if (!token) {
  throw new Error('Falta el token de publicación (UPLOAD_TOKEN o web/.upload-token).');
}

const releasePath = path.join(here, 'dist', 'release.json');
if (!fs.existsSync(releasePath)) {
  throw new Error('No existe dist/release.json. Ejecuta antes: node build.mjs');
}
const release = JSON.parse(fs.readFileSync(releasePath, 'utf8'));

const apkPath = process.env.APK_PATH ||
  path.join(root, 'schoolbus', 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk');
if (!fs.existsSync(apkPath)) {
  throw new Error(`No se encontró la APK en ${apkPath}.`);
}

const apk = fs.readFileSync(apkPath);
const sha256 = createHash('sha256').update(apk).digest('hex');

if (apk.length !== release.sizeBytes || sha256 !== release.sha256) {
  throw new Error('La APK no coincide con dist/release.json. Vuelve a ejecutar node build.mjs.');
}

console.log(`Publicando ${release.file} (${(apk.length / (1024 * 1024)).toFixed(1)} MB) en ${siteUrl} …`);

const response = await fetch(`${siteUrl}/api/admin/apk?file=${encodeURIComponent(release.file)}`, {
  method: 'POST',
  headers: {
    authorization: `Bearer ${token}`,
    'content-type': 'application/vnd.android.package-archive',
    'content-length': String(apk.length)
  },
  body: apk
});

const body = await response.text();
if (!response.ok) {
  throw new Error(`La publicación falló (${response.status}): ${body}`);
}

console.log(body);
