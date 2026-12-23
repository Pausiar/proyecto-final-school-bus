# Configuración de Firebase

La app usa el proyecto de Firebase indicado en `app/app/google-services.json` (actualmente
**school-bus-d4b15**, paquete `com.example.school_bus`). Solo se necesitan tres servicios:

| Servicio | Uso |
| --- | --- |
| Authentication (Email/Password) | Registro, inicio de sesión y sesión persistente |
| Cloud Firestore | Perfiles, vinculaciones, rutas, paradas, posición del autobús y tokens |
| Cloud Messaging | Notificaciones push (opcional) |

> **Realtime Database ya no se usa.** La versión anterior mezclaba Realtime Database y Firestore;
> ahora todo el seguimiento vive en Firestore (`buses/{driverUid}`). Si la Realtime Database del
> proyecto sigue existiendo, puedes eliminarla desde la consola.

## 0. Claves y secretos

- `app/app/google-services.json` **no se sube al repositorio** (está en `.gitignore`) porque contiene
  la API key. Descárgalo de Firebase Console → Configuración del proyecto → tus apps → Android
  (`com.example.school_bus`), o copia `app/app/google-services.json.example` y pon tu clave.
- La API key de Firebase es una clave de cliente: identifica el proyecto, no autoriza por sí sola.
  Restríngela en Google Cloud Console → APIs y servicios → Credenciales → Restricciones de
  aplicación → Android (paquete `com.example.school_bus` + huella SHA-1 del certificado de firma)
  para que no se pueda usar desde otros sitios o apps.
- Nunca subas el keystore ni claves de cuenta de servicio del Admin SDK.

### Cambiar de proyecto o rotar la API key

No hace falta tocar código: la configuración sale de `app/app/google-services.json`.

1. Crea un proyecto propio en Firebase Console (o pide acceso al proyecto actual).
2. Añade una app Android con el paquete `com.example.school_bus` y la huella SHA-1 del keystore.
3. Descarga el `google-services.json` nuevo y guárdalo en `app/app/google-services.json`.
4. Habilita Authentication (Correo/contraseña) y Cloud Firestore, y despliega
   `app/firebase/firestore.rules` (ver sección 1).
5. Recompila la APK de release, publícala en GitHub Releases y reconstruye la web (ver
   `app/SIGNING.md`).
6. Solo entonces borra o restringe la API key antigua: la APK publicada con la clave antigua deja
   de funcionar hasta que se instale la nueva.

> El repositorio usó antes otro proyecto (`schoolbus-2d474`). Ya no se usa en ninguna parte y su
> clave se puede borrar sin afectar a la app.

## 1. Puesta en marcha

1. En Firebase Console, en tu proyecto (o en uno nuevo):
   - Authentication → Sign-in method → habilita **Correo electrónico/contraseña**.
   - Firestore Database → crea la base de datos en **modo producción** (región europea recomendada: `europe-west1`).
2. Despliega las reglas de seguridad incluidas en este directorio:

   ```bash
   npm install -g firebase-tools
   firebase login
   firebase use <tu-proyecto>
   firebase deploy --only firestore:rules --config firebase.json
   ```

   Crea antes un `firebase.json` en la raíz del repositorio si no existe:

   ```json
   {
     "firestore": {
       "rules": "app/firebase/firestore.rules"
     }
   }
   ```

3. Comprueba en la consola de Firestore que la colección `users` se crea al registrar un usuario
   y que `buses/{uid}` aparece al iniciar una ruta como conductor.

No hay índices compuestos obligatorios: todas las consultas filtran por un único campo
(`ownerUid`, `linkedDriverUid`, `routeId`) y Firestore los indexa automáticamente.

## 2. Modelo de datos

### `users/{uid}`

| Campo | Tipo | Notas |
| --- | --- | --- |
| `id`, `name`, `surname`, `email`, `phone` | string | Perfil |
| `role` | string | `driver`, `parent` o `student`; no se puede cambiar desde la app |
| `linkedDriverUid` | string | Conductor vinculado (familias). Vacío si no hay vínculo |
| `linkedAt` | number | Fecha de vinculación (epoch ms) |
| `acceptedPrivacy`, `privacyVersion`, `acceptedPrivacyAt` | bool/string/number | Prueba del consentimiento |
| `active`, `registrationDate` | bool/string | Metadatos del perfil |

### `buses/{driverUid}`

| Campo | Tipo | Notas |
| --- | --- | --- |
| `lat`, `lng` | number | Última posición publicada por el conductor |
| `actualizado` | number | Epoch ms de la última actualización |
| `activo` | bool | `true` mientras el conductor comparte la ruta |
| `conductor` | string | Nombre visible del conductor |
| `rutaId`, `rutaNombre` | string | Ruta seleccionada para el servicio |

El documento solo se lee si el usuario es el propio conductor o una cuenta cuyo
`linkedDriverUid` coincide. La colección no se puede listar.

### `routes/{routeId}` y `stops/{stopId}`

Rutas y paradas privadas del conductor (`ownerUid`). Las rutas guardan `name`, `description`,
`startTime`, `endTime`, `active`, `stopCount` y `createdAt`; las paradas, `name`, `routeId` y `createdAt`.

### `codigos_vinculacion/{codigo}`

Código alfanumérico de 6 caracteres: `driverUid`, `usado`, `creado`, `usado_en`, `usadoPor`.
Se puede consultar un código concreto (`get`) pero no listar la colección. Al usarse, se marca
como usado en la misma transacción por lotes que actualiza el perfil de la familia.

### `device_tokens/{uid}`

Token de Cloud Messaging del usuario (`uid`, `token`, `actualizado`). Se borra al cerrar sesión
y al eliminar la cuenta.

### `notifications/{id}`

Avisos mostrados en la app (`title`, `message`, `date`). Se publican desde la consola de Firebase
o con el Admin SDK; la app solo los lee y las reglas bloquean la escritura desde el cliente.

## 3. Notificaciones push

`device_tokens/{uid}` guarda el token del dispositivo. Para enviar un aviso:

- **Consola de Firebase → Cloud Messaging → Nueva notificación** y elige como destino el token
  del usuario, o
- usa el Admin SDK en un backend propio con la clave de servicio (nunca en la app).

La app respeta el interruptor de «Configuración → Notificaciones». No se incluye ninguna clave
privada de FCM en el repositorio.

## 4. Reglas y limitaciones conocidas

- **El rol de conductor se elige al registrarse.** En producción conviene aprobar altas de
  conductores desde un backoffice; hoy cualquier cuenta puede generar códigos, pero solo sus
  propias familias verán su autobús.
- Los códigos tienen 6 caracteres (~2 100 millones de combinaciones) y no se pueden listar,
  pero no hay límite de intentos del lado del servidor. Para un despliegue real se recomienda
  **App Check** y una Cloud Function con límite de intentos por usuario/IP.
- Las reglas comprueban la propiedad de las escrituras, no el contenido. Un conductor propietario
  de su documento `buses/{uid}` puede publicar coordenadas arbitrarias: el riesgo se limita a
  engañar a sus propias familias.
- Añadir **App Check** (Play Integrity) antes de un uso real evita llamadas desde clientes no oficiales.
- No hay verificación de correo electrónico activada. Actívala en Authentication → Templates si
  quieres exigir emails reales.

## 5. Pruebas manuales recomendadas

1. Registro de un conductor y de una familia (dos cuentas distintas).
2. El conductor genera un código y lo comparte; la familia lo introduce → `linkedDriverUid` cambia.
3. El conductor inicia ruta → `buses/{uid}` se actualiza cada 15 s; la familia lo ve en el mapa.
4. El conductor detiene la ruta → la familia ve «Servicio inactivo» y deja de actualizarse.
5. Cerrar sesión como conductor detiene el servicio; como familia deja de recibir datos.
6. Eliminar la cuenta de la familia borra `users/{uid}` y `device_tokens/{uid}`.
7. Desde otra cuenta sin vínculo, comprobar que `buses/{uid}` no se puede leer (permiso denegado).
