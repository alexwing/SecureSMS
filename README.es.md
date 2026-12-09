# SecureSMS

*[Read in English](README.md)*

App de SMS para Android pensada para sustituir a Google Mensajes y a la app de mensajes del fabricante con menos superficie de ataque.

- **Enlaces en un sandbox sin JavaScript.** Los enlaces de un SMS nunca se abren en el navegador. Al tocar uno ves el dominio real resaltado, el enlace completo y los avisos: http sin cifrar, dominios con caracteres no latinos (punycode), IP en lugar de dominio, acortadores, `usuario@dominio`, puertos raros, TLD habituales en estafas. Después puedes abrirlo en un visor aislado:
  - corre en otro proceso (`:sandbox`) con su propio directorio de WebView. Es un proceso aparte, pero con el mismo usuario de Linux y los mismos permisos que la app; la protección fuerte la da el sandbox del renderizador de WebView, que es el estándar de Chrome;
  - JavaScript, cookies, DOM storage, acceso a ficheros y a `content://`, descargas, ventanas emergentes y contenido mixto están desactivados;
  - las imágenes no se cargan (se puede cambiar en Ajustes) y los certificados inválidos se rechazan;
  - solo navega por `http(s)`: `intent:`, `market:`, `tel:`, `javascript:`, `data:` y similares se bloquean;
  - al cerrarse intenta borrar caché, historial y cookies y termina su proceso; al abrirse de nuevo borra antes cualquier resto de la sesión anterior.
- **Códigos de verificación cómodos.** Si un SMS trae un código (4–8 dígitos junto a palabras como «código», «code», «OTP», «PIN»… en seis idiomas, descartando importes, fechas, teléfonos y URLs):
  - la notificación lleva un botón **Copiar código**;
  - en la lista y en el hilo aparece un chip que lo copia con un toque;
  - en Ajustes puedes activar que se copie solo en cuanto llega el SMS;
  - el portapapeles se marca como sensible, así que Android 13+ no lo muestra en la vista previa;
  - la notificación de un código desaparece sola a los 15 minutos.
- **La verificación automática de otras apps debería seguir funcionando** (pendiente de probar en el móvil). Por diseño no hace falta nada en esta app: el sistema entrega cada SMS a Play Services (SMS Retriever y User Consent API) y a las apps con permiso `RECEIVE_SMS` por su cuenta, aunque la app por defecto sea SecureSMS.
- **Contactos.** Los hilos muestran el nombre del contacto. En «Nuevo» se ve la agenda dentro de la propia app y se filtra por nombre o número mientras escribes. No se usa el selector de contactos del sistema, porque en Xiaomi lo puede atender cualquier app, incluido el explorador de archivos.
- **Privacidad.**
  - En la pantalla de bloqueo solo se ve «Mensaje nuevo».
  - No hay copia de seguridad en la nube (`allowBackup=false` y reglas de extracción vacías).
  - No hay ningún servidor. El permiso `INTERNET` existe solo para el visor de enlaces; el código del proceso principal no hace peticiones de red.
- **Los MMS no se descargan.** Es un formato que trae contenido remoto y ha servido para ataques sin interacción. Cuando llega uno solo se avisa.

Los SMS se guardan en el proveedor de SMS del sistema (`content://sms`), el mismo que usan las otras apps. Así tu historial aparece entero y no se pierde nada si un día vuelves a otra app.

## Idiomas

Inglés (idioma de respaldo), español, francés, italiano, alemán y portugués. La app sigue el idioma del sistema; en Android 13+ puedes elegir otro solo para ella en *Ajustes → Idioma*. AGP genera `locales_config.xml` a partir de las carpetas `values-xx` (`generateLocaleConfig` y `res/resources.properties`), así que añadir un idioma solo requiere una carpeta nueva.

## Requisitos y compilación

Android 10 (API 29) o superior, JDK 17+, SDK de Android con la plataforma 36.

```powershell
./gradlew :app:testDebugUnitTest
```

```powershell
./gradlew :app:assembleDebug
```

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

En Xiaomi/HyperOS, `adb install` necesita activar en *Opciones de desarrollador* **Instalar vía USB** y **Depuración USB (ajustes de seguridad)**, y aceptar el aviso en el móvil.

## Que solo SecureSMS reciba los SMS

### 1. Hacerla la app de SMS por defecto

Abre SecureSMS y pulsa **Usar como app de SMS**. También puedes ir a *Ajustes → Apps → Apps predeterminadas → App de SMS*.

Solo la app por defecto recibe el aviso de SMS entrante (`SMS_DELIVER`) y puede escribir en el almacén de SMS. Las demás apps de mensajería dejan de guardar y de notificar los SMS nuevos.

Antes de seguir, comprueba que funciona: pide que te manden un SMS normal y otro con un código (por ejemplo, el de inicio de sesión de cualquier servicio) y mira que llegan los dos.

**HyperOS/MIUI:** en *Ajustes → Apps → Permisos → SecureSMS* revisa que estén permitidos **SMS** y el permiso propio de Xiaomi **«SMS de servicio»** o **«Notificaciones de SMS»**. Sin ese permiso, los SMS de remitentes cortos (bancos, códigos) pueden no llegar.

### 2. Desactivar las otras apps

**Antes de desactivar Google Mensajes, apaga RCS («Funciones de chat»)** en *Mensajes → Ajustes → Funciones de chat* y espera a que diga «Desconectado». Si no lo haces, otros móviles te siguen enviando por RCS y esos mensajes no llegan a ningún sitio. Para darte de baja de RCS también existe la página oficial de Google para desactivar RCS por número.

Con el móvil conectado por USB:

```powershell
adb shell pm disable-user --user 0 com.google.android.apps.messaging
```

```powershell
adb shell pm disable-user --user 0 com.android.mms
```

En HyperOS (probado en Xiaomi con Android 16) los dos fallan con `SecurityException: Cannot disable system packages`. Usa entonces esta alternativa reversible: quita la app solo para tu usuario y conserva en el sistema el APK y sus datos.

```powershell
adb shell pm uninstall -k --user 0 com.google.android.apps.messaging
```

```powershell
adb shell pm uninstall -k --user 0 com.android.mms
```

**No toques** `com.android.mms.service` (servicio del sistema para enviar y recibir) ni `com.google.android.overlay.gmsconfig.comms`.

Comprobación:

```powershell
adb shell cmd role get-role-holders android.app.role.SMS
```

Debe devolver `com.icaria.securesms`.

### Vuelta atrás

```powershell
adb shell pm enable com.google.android.apps.messaging
```

```powershell
adb shell pm enable com.android.mms
```

Si usaste `uninstall -k`:

```powershell
adb shell cmd package install-existing com.google.android.apps.messaging
```

```powershell
adb shell cmd package install-existing com.android.mms
```

Después vuelve a elegir la app por defecto en *Ajustes → Apps → Apps predeterminadas → App de SMS*.

## Limitaciones conocidas

- **MMS:** no se reciben ni se envían (fotos, audios, chats de grupo por MMS). Con las otras apps desactivadas, ese contenido se pierde; solo verás el aviso «MMS recibido».
- **RCS:** no hay soporte. Solo SMS.
- La lista de conversaciones se calcula recorriendo los SMS; con muchísimo historial (decenas de miles) puede tardar en abrir.
- No hay búsqueda, archivado, bloqueo, grupos ni respuestas rápidas desde la notificación. El bloqueo de números del sistema sí se respeta: Android filtra esos SMS antes de entregarlos.
- El detector de códigos es heurístico. Un identificador en mayúsculas con dígitos cerca de la palabra «código» puede tomarse por código, y una fecha escrita con el nombre del mes no se descarta.

## Estructura

```
app/src/main/java/com/icaria/securesms/
  SecureSmsApp.kt            canales de notificación; directorio aparte para WebView en :sandbox
  data/SmsRepository.kt      lectura/escritura en content://sms, observación de cambios
  data/Contacts.kt, Prefs.kt
  sms/SmsDeliverReceiver.kt  SMS entrantes: guardar → detectar código → notificar
  sms/SmsSender.kt           envío (multiparte, doble SIM) y SmsSentReceiver
  sms/MmsWapPushReceiver.kt  MMS: solo aviso
  sms/HeadlessSmsSendService.kt  "responder con mensaje" al rechazar llamadas
  otp/OtpExtractor.kt        detección de códigos (Kotlin puro, con tests)
  otp/CopyCodeActivity.kt    botón "Copiar código" de la notificación
  links/LinkSafety.kt        análisis del enlace (Kotlin puro, con tests)
  links/LinkViewerActivity.kt  visor sin JavaScript en proceso aislado
  ui/                        Compose: lista, hilo, nuevo mensaje, ajustes
```
