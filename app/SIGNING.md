# Firma y publicación de School Bus

La APK de publicación debe estar firmada con una **clave de release** (nunca con la clave de debug).
Firmar correctamente evita errores de tipo «APK no válida / no firmada» y permite actualizar la app
sin desinstalarla. No elimina el aviso de Android al instalar apps de origen desconocido: ese aviso
lo muestra el sistema para cualquier APK que no venga de Google Play.

## 1. Claves implicadas

| Archivo | Contenido | ¿Se sube al repositorio? |
| --- | --- | --- |
| `keystore/release.keystore` | Clave privada RSA 4096 y certificado | **No** (ignorado por `.gitignore`) |
| `keystore.properties` | Ruta, alias y contraseñas | **No** (ignorado por `.gitignore`) |

> **Haz una copia de seguridad de ambos archivos en un lugar seguro (gestor de contraseñas o almacenamiento cifrado).**
> Si pierdes la clave, no podrás publicar actualizaciones de la app con el mismo identificador: Android
> rechazará las APK firmadas con otra clave y los usuarios tendrán que desinstalar y reinstalar.

## 2. Generar un keystore nuevo

```bash
cd app
mkdir -p keystore

keytool -genkeypair -v \
  -keystore keystore/release.keystore \
  -alias schoolbus \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=School Bus, OU=2DAM, O=School Bus Project, L=Valencia, ST=Valencia, C=ES"
```

Crea después `app/keystore.properties`:

```properties
storeFile=keystore/release.keystore
storePassword=TU_CONTRASEÑA
keyAlias=schoolbus
keyPassword=TU_CONTRASEÑA
```

`app/build.gradle.kts` lee ese archivo automáticamente. Si no existe, la compilación de release
falla al firmar (es intencionado: nunca se publica una APK sin firma).

## 3. Compilar la versión de publicación

```bash
cd app
./gradlew :app:assembleRelease      # APK
./gradlew :app:bundleRelease       # AAB para Google Play
```

Salidas:

- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/bundle/release/app-release.aab`

## 4. Verificar la firma

```bash
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

Debe indicar `Verified using v2 scheme: true` y `v3 scheme: true`. Huellas de la clave actual:

```
Certificado (SHA-256): 3e4a458d34928ed4ee5888ec126d7cfc416b61f32676eb9af55c7e7c2b6eff78
DN: CN=School Bus, OU=2DAM, O=School Bus Project, L=Valencia, ST=Valencia, C=ES
Algoritmo: RSA 4096 · SHA384withRSA
```

`sha256sum app/build/outputs/apk/release/app-release.apk` da la huella del archivo que se publica en el sitio web.

## 5. Publicar una versión nueva

1. Sube `versionCode` (+1) y `versionName` en `app/build.gradle.kts`. **El `versionCode` debe crecer siempre**; Android rechaza actualizaciones con un `versionCode` menor o igual.
2. Compila la APK de release y verifica la firma.
3. Publica la APK en GitHub Releases con la etiqueta `v<versión>` y el asset
   `schoolbus-<versión>.apk`:

   ```bash
   gh release create v1.4.0 app/app/build/outputs/apk/release/app-release.apk      --title "School Bus 1.4.0" --notes "Notas de la versión"
   ```

4. Reconstruye el sitio para actualizar las huellas y el enlace de descarga:

   ```bash
   cd web
   APK_PATH=../app/app/build/outputs/apk/release/app-release.apk    SITE_URL=https://tu-dominio node build.mjs
   ```

5. Sube los cambios a `main`: el flujo `.github/workflows/pages.yml` reconstruye el sitio
   y lo publica en GitHub Pages con la versión nueva.
6. Comprueba `https://pausiar.github.io/proyecto-final-school-bus/release.json` y descarga el
   archivo desde la release para confirmar que el SHA-256 coincide con el publicado.
   Si usas el Worker opcional: `GET /api/release` y `/descargar/latest`.

## 6. Google Play (opcional)

Si en el futuro se publica en Play Store, se sube el `.aab` firmado y se activa **Play App Signing**.
Google Play es la única vía para que Android deje de mostrar avisos de instalación de origen
desconocido. Conserva el keystore: será la clave de carga de la cuenta de desarrollador.

## 7. Buenas prácticas aplicadas

- La clave de release **no** está en el repositorio ni en el historial de Git.
- El build de debug no comparte identificador de aplicación con el de release (no se puede
  instalar una sobre otra por accidente: usa el mismo `applicationId` pero otra firma, así que
  Android rechaza mezclarlas).
- R8/ProGuard activos en release, con reglas que preservan los modelos usados por Firestore.
- Firma v1 desactivada en la práctica por `minSdk 24`; v2 y v3 activas (verificadas).
- `android:allowBackup="false"` y `usesCleartextTraffic="false"` en el manifiesto.
