# Revisión de legalidad · School Bus

Este documento resume el cumplimiento implementado en la app y en el sitio web, y **lo que solo
puede completar la persona titular del proyecto** antes de un uso real o comercial. No es
asesoramiento jurídico: es una lista de verificación técnica.

Última revisión: octubre de 2026.

---

## 1. Normativa considerada

- **RGPD (UE) 2016/679**: principios, bases jurídicas, derechos, información y encargados.
- **LOPDGDD (LO 3/2018)**: desarrollo español del RGPD, datos de menores (14 años).
- **LSSI-CE (Ley 34/2002)**, art. 10 (información del prestador) y art. 22.2 (cookies).
- **Directrices AEPD** sobre cookies y sobre protección de datos en el ámbito educativo.
- **Políticas de Google Play** (seguridad de datos, apps para niños/familias, ubicación en segundo plano), aplicables si se publica en la tienda.
- **Licencias de terceros**: ODbL de OpenStreetMap, Apache 2.0 de las librerías.

---

## 2. Cumplimiento implementado

### 2.1 Información y transparencia
- [x] Política de privacidad en la app, sin conexión, accesible antes de registrarse y desde Ajustes/Acerca de.
- [x] Términos de uso y licencias/créditos también dentro de la app.
- [x] Mismas políticas publicadas en el sitio web (`/privacidad`, `/terminos`, `/aviso-legal`, `/cookies`, `/licencias`, `/seguridad`).
- [x] Identificación del responsable, finalidades, bases jurídicas, destinatarios, transferencias internacionales, plazos y derechos.
- [x] Aviso legal con canal de contacto y naturaleza académica del proyecto.
- [x] Información de los permisos (ubicación, notificaciones, internet) dentro de la política.

### 2.2 Bases jurídicas y consentimiento
- [x] Consentimiento **explícito y separado** al registrarse: casilla obligatoria que enlaza privacidad y términos; se guarda versión y fecha (`acceptedPrivacy`, `privacyVersion`, `acceptedPrivacyAt`).
- [x] Consentimiento específico antes de compartir ubicación: diálogo explicativo con enlace a la política; se guarda en el dispositivo (`tracking_consent`).
- [x] Consentimiento revocable: botón «Detener ruta», cierre de sesión y permiso del sistema.
- [x] Permiso de notificaciones solicitado con explicación previa (no al arrancar la app).
- [x] La web **no usa cookies** ni analítica, por lo que no requiere banner (LSSI art. 22.2).

### 2.3 Minimización y exactitud
- [x] Solo se recoge la ubicación **del autobús**, nunca la de padres o estudiantes.
- [x] La ubicación se escribe solo mientras el conductor activa la ruta, con notificación permanente del servicio en primer plano.
- [x] El servicio **no se reinicia al arrancar el dispositivo** (se eliminó el receptor de arranque) y usa `START_NOT_STICKY`.
- [x] Se sobrescribe la posición anterior en cada actualización; no se guarda un historial de trayectos.
- [x] Solo se piden nombre, apellidos, email, teléfono opcional y rol.
- [x] No se usan datos para publicidad, perfilado ni cesión comercial.

### 2.4 Derechos de las personas
- [x] **Acceso y rectificación**: perfil editable en la app.
- [x] **Supresión**: «Eliminar mi cuenta» borra perfil, token, ubicación, rutas y paradas, y la cuenta de Authentication.
- [x] **Retirada del consentimiento**: detener ruta / revocar permiso / cerrar sesión.
- [x] **Oposición, limitación y portabilidad**: canal de contacto indicado en la política.
- [x] Información sobre reclamación ante la AEPD.

### 2.5 Seguridad y confidencialidad
- [x] HTTPS/TLS en toda la app (`usesCleartextTraffic=false`) y en la web (HSTS).
- [x] Reglas de Firestore: escritura solo del propietario; lectura del autobús limitada a la cuenta vinculada; colecciones privadas; escritura de avisos solo desde servidor.
- [x] Contraseñas gestionadas por Firebase Authentication (no se almacenan en la app).
- [x] Sesión en `SharedPreferences` privadas; `allowBackup=false`.
- [x] Tokens de notificaciones por usuario, borrados al cerrar sesión y al eliminar la cuenta.
- [x] APK firmada (v2/v3) con SHA-256 publicado; cabeceras de seguridad y CSP en la web.
- [x] Sin secretos ni claves privadas en el repositorio (el keystore está ignorado).

### 2.6 Menores y ámbito educativo
- [x] La app se dirige a personas adultas responsables; se declara la edad mínima de 14 años y la necesidad de autorización del tutor.
- [x] No se recogen datos del alumnado más allá de la cuenta que cree la familia.
- [x] Aviso de que la app no es un sistema de seguridad ni de emergencias (términos y web).
- [x] Recomendación explícita de que el centro informe a las familias.

### 2.7 Propiedad intelectual y atribuciones
- [x] Atribución de OpenStreetMap dentro del mapa (texto enlazado al copyright) y en la app/web, con crédito a OpenFreeMap y OpenMapTiles.
- [x] Créditos y licencias de librerías y servicios.
- [x] Uso de recursos del sistema para iconografía.

---

## 3. Pendiente: solo puede hacerlo la persona titular

Estos puntos **no se pueden resolver desde el código** y son necesarios para un uso real:

1. **Datos identificativos completos del prestador** (LSSI art. 10): nombre y apellidos o razón social, NIF, domicilio, correo electrónico de contacto y, si procede, datos registrales. Hoy el aviso legal identifica al equipo y usa GitHub como canal; es suficiente para un proyecto académico, **no para una explotación comercial**.
2. **Correo electrónico dedicado** (por ejemplo, `privacidad@tudominio.com`) y buzón para derechos. Sustituye el enlace de GitHub en las políticas.
3. **Contratos de encargado del tratamiento** con Google (Firebase), GitHub (Pages) y Cloudflare (si se usa el Worker): aceptar/descargar los DPA y el anexo de transferencias internacionales.
4. **Registro de actividades de tratamiento** (RGPD art. 30) y, si el tratamiento es a gran escala en centros educativos, **evaluación de impacto** (art. 35).
5. **Autorizaciones de las familias** y del centro educativo si se implanta en un colegio, y coordinación con su delegado de protección de datos si lo tiene.
6. **Verificación de identidad de conductores**: en un uso real, el alta de conductores debe aprobarla el centro o la empresa (hoy el rol se elige al registrarse).
7. **Verificación de correo electrónico** y, opcionalmente, doble factor.
8. **Política de conservación y copias de seguridad** documentada en Firebase/GitHub/Cloudflare.
9. **Procedimiento de brechas de seguridad** (RGPD arts. 33-34) y canal de reporte.
10. **Si se publica en Google Play**: formulario de Seguridad de los datos, política de privacidad publicada en URL, clasificación de contenido y declaración de permisos de ubicación en segundo plano.
11. **Dominio propio** para el sitio y el correo, con certificado y renovación.
12. **Accesibilidad**: revisar con lector de pantalla real (TalkBack) y auditar contraste; la web usa HTML semántico, foco visible y `prefers-reduced-motion`, pero no se ha certificado WCAG 2.1 AA.
13. **Revisión por asesoría legal** antes de comercializar el servicio.

---

## 4. Riesgos residuales conocidos

| Riesgo | Mitigación actual | Recomendación |
| --- | --- | --- |
| Fuerza bruta de códigos de vinculación (6 caracteres) | No se pueden listar; un código es de un solo uso; solo hay un código activo por conductor | Añadir App Check y límite de intentos en Cloud Functions |
| Conductor publica coordenadas falsas | Solo afecta a sus propias familias | Validar coordenadas en servidor y verificar conductores |
| Alta libre de rol «conductor» | Visible solo para familias con su código | Aprobación de altas por el centro |
| Sin verificación de email | Cuentas con correos inexistentes | Activar verificación en Firebase |
| Sin historial de auditoría | Firestore guarda metadatos de operaciones | Activar auditoría/backups gestionados |
| Datos alojados fuera de la UE | Región de Firestore configurable | Elegir `europe-west1` y documentar la transferencia |

---

## 5. Dónde está cada texto legal

| Documento | En la app | En la web |
| --- | --- | --- |
| Política de privacidad | `app/src/main/assets/legal/privacidad.html` (Ajustes → Privacidad) | `/privacidad` (`web/public/privacidad.html`) |
| Términos de uso | `assets/legal/terminos.html` | `/terminos` |
| Licencias y créditos | `assets/legal/licencias.html` | `/licencias` |
| Aviso legal | — | `/aviso-legal` |
| Cookies | — | `/cookies` |
| Seguridad y firma | Ajustes → Licencias (referencia) | `/seguridad` |

Al cambiar cualquier texto, actualiza también la fecha y, si afecta al consentimiento, la constante
`PRIVACY_VERSION` en `FirebaseUserRepository` para que quede registrada la nueva versión.
