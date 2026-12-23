# School Bus · Seguimiento del autobús escolar

Aplicación Android nativa (Java) para que **los conductores compartan la posición del autobús** y
**las familias vinculadas la consulten en tiempo real**, junto con el sitio web oficial desde el
que se descarga la APK firmada.

Proyecto final del ciclo **2DAM** (curso 2025/2026): Pau Silvestre Arnandis, Mario Alexandru Mincu y Khadija.

---

## Estructura del repositorio

```
.
├── app/            # Aplicación Android (Gradle + Java)
│   ├── app/src/main/java/com/example/school_bus/
│   │   ├── activities/             # Login, registro, dashboard, mapas, rutas, paradas, ajustes, legal
│   │   ├── firebase/               # Autenticación, perfiles, ubicación del autobús
│   │   ├── services/               # Servicio de ubicación y mensajería FCM
│   │   ├── models/  utils/  session/  adapters/  database/
│   │   └── MainActivity.java
│   ├── app/src/main/res/           # Layouts, textos, temas y menús
│   ├── app/src/main/assets/legal/  # Privacidad, términos y licencias (offline)
│   ├── firebase/firestore.rules    # Reglas de seguridad
│   ├── firebase/README.md          # Modelo de datos y configuración
│   └── SIGNING.md                  # Firma, keystore y publicación
├── investigacion/  # Trabajo de investigación, informes y prototipos
│   ├── informes/                   # Memoria (MD/HTML), propuesta, presupuesto, análisis de riesgos, PDF
│   ├── prototipos/                 # Mokups, diseño alternativo y wireframe navegable
│   ├── diagramas/                  # Gantt, ER y arquitectura
│   └── datos/                      # data.sql
├── web/            # Sitio oficial (estático + Worker de Cloudflare)
├── LEGAL.md        # Revisión de legalidad y tareas pendientes
└── README.md
```

## Qué hace

| Rol | Puede |
| --- | --- |
| **Conductor** | Crear rutas y paradas, elegir la ruta del servicio, generar un código de vinculación, iniciar/detener la compartición de ubicación y ver las familias vinculadas. |
| **Padre / tutor** | Vincularse con un código, ver el autobús en el mapa, su ruta y la antigüedad de la última posición. |
| **Estudiante** | Igual que la familia, con su propia cuenta. |

- Seguimiento en Firestore: `buses/{driverUid}` con `lat`, `lng`, `actualizado`, `activo`, `ruta`.
- Mapa vectorial **MapLibre Native + OpenFreeMap** sobre datos de OpenStreetMap, con atribución visible (sin claves ni registro; las teselas clásicas de OpenStreetMap bloquean las apps).
- Servicio en primer plano con notificación permanente y frecuencia configurable (5–120 s; 15 s por defecto).
- Vinculación mediante código de un solo uso, no enumerable, rotado al generar uno nuevo.
- Paradas en el mapa de la familia, parada propia seleccionable, distancia y hora estimada de llegada, y aviso local cuando el autobús está a menos de 300 m.
- Recuperación de contraseña por correo y aviso de «sin conexión» con la última posición conocida.
- Avisos, notificaciones push, configuración de notificaciones y frecuencia.
- **Legal**: consentimiento al registrarse, consentimiento específico de ubicación, textos legales dentro
  de la app, eliminación de cuenta con borrado de datos (RGPD art. 17).
- APK de release firmada (v2/v3), publicada en GitHub Releases con su SHA-256.

## Requisitos

- Android Studio (Ladybug o superior) o JDK 17 + Android SDK 36 + Gradle 8.13 (wrapper incluido).
- Cuenta/proyecto Firebase propio: descarga `google-services.json` de la consola de Firebase y guárdalo como `app/app/google-services.json` (no está en el repositorio).
- Node 18+ solo para reconstruir el sitio web.

## Compilar y ejecutar

```bash
cd app
./gradlew :app:assembleDebug        # APK de desarrollo
./gradlew :app:testDebugUnitTest    # pruebas unitarias
./gradlew :app:assembleRelease      # APK firmada (requiere keystore, ver SIGNING.md)
```

El build de release lee `keystore.properties`. Si no existe, la firma falla: es intencionado.

Pruebas unitarias actuales (42): validaciones de formularios y rutas, fechas, distancia de paradas,
estimación de llegada, preferencias, roles y `SessionManager` con Mockito.

## Configurar Firebase

Resumen (detalle en [`app/firebase/README.md`](app/firebase/README.md)):

1. Authentication → Email/Password habilitado.
2. Cloud Firestore creado (recomendado `europe-west1`).
3. Reglas desplegadas: `firebase deploy --only firestore:rules`.
4. Opcional: Cloud Messaging para avisos push.

Realtime Database **ya no se usa**; todo el seguimiento está en Firestore.

El archivo `app/app/google-services.json` no se versiona porque contiene la API key. Descárgalo de
Firebase Console → Configuración del proyecto → tus apps → Android y guárdalo en
`app/app/google-services.json`, o copia `app/app/google-services.json.example` y pon tu clave.
Restringe la API key en Google Cloud Console a la app Android (paquete `com.example.school_bus`
y huella SHA-1 del certificado de firma).

## Sitio web y descargas

- Código en [`web/`](web/), documentación en [`web/README.md`](web/README.md).
- Publicado en GitHub Pages: <https://pausiar.github.io/proyecto-final-school-bus/> (flujo `.github/workflows/pages.yml`).
- **La APK se publica en [GitHub Releases](https://github.com/Pausiar/proyecto-final-school-bus/releases)** como asset `schoolbus-<versión>.apk`.
- La web enlaza directamente a esa descarga.
- Huellas de la APK y del certificado en `seguridad.html`, y metadatos en `release.json`.
- El Worker de Cloudflare (`web/worker.js`) es opcional; mantiene `/descargar/latest` y `/api/release`.

```bash
cd web
APK_PATH=/ruta/a/schoolbus-1.4.0.apk SITE_URL=https://tu-dominio node build.mjs
```

## Legalidad

La app y la web incorporan:

- Política de privacidad, términos de uso, aviso legal, cookies (no se usan), licencias y atribución de OpenStreetMap.
- Consentimiento explícito y versionado, minimización de datos, derechos y borrado de cuenta.
- Reglas de acceso en Firestore, HTTPS, sin publicidad ni rastreadores.

Antes de un uso real hay acciones que solo puede completar la persona titular (datos fiscales,
correo de privacidad, DPA con proveedores, autorizaciones del centro, verificación de conductores).
Están listadas en [`LEGAL.md`](LEGAL.md).

## Limitaciones conocidas

- El rol de conductor se elige al registrarse; en producción debería aprobarlo el centro.
- Los códigos no tienen límite de intentos del lado del servidor (se recomienda App Check + Cloud Functions).
- Un cliente modificado podría escribir su propio `linkedDriverUid` sin canjear un código; las reglas
  actuales no pueden validar el código en la misma escritura. La solución correcta es validar la
  vinculación en una Cloud Function y prohibir esa escritura directa.
- Las paradas solo aparecen en el mapa de la familia si se han desplegado las reglas nuevas
  (`firebase deploy --only firestore:rules`) y si el conductor guardó la parada con su ubicación.
- La posición depende de la cobertura y la batería; la app no es un sistema de emergencias.
- El identificador `com.example.school_bus` debería cambiarse antes de publicar en Google Play, junto con un nuevo `google-services.json`.

## Documentación del proyecto

- [`investigacion/informes/porpuesta-proyecto-final.md`](investigacion/informes/porpuesta-proyecto-final.md) — propuesta y objetivos SMART.
- [`investigacion/informes/memoria-school-bus.md`](investigacion/informes/memoria-school-bus.md) — memoria (también en HTML/PDF).
- [`investigacion/informes/analisis-riesgos.md`](investigacion/informes/analisis-riesgos.md), [`investigacion/informes/presupost.md`](investigacion/informes/presupost.md), [`investigacion/datos/data.sql`](investigacion/datos/data.sql) y [`investigacion/diagramas/`](investigacion/diagramas/).
- [`investigacion/prototipos/`](investigacion/prototipos/) — mokups, diseño alternativo y wireframe.
