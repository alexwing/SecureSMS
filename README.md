# SecureSMS

*[Leer en español](README.es.md)*

An Android SMS app meant to replace Google Messages and the phone maker's messaging app, with a smaller attack surface. It's built with Kotlin, Jetpack Compose and Material 3, on the same stack as [CallRules](https://github.com/alexwing/CallRules).

- **Links in a sandbox without JavaScript.** Links in an SMS never open in the browser. When you tap one, you see the real domain highlighted, the full link and any warnings: plain http, domains with non-Latin characters (punycode), an IP instead of a domain, URL shorteners, `user@domain`, unusual ports, TLDs common in scams. You can then open it in an isolated viewer:
  - it runs in a separate process (`:sandbox`) with its own WebView data directory. That process has the same Linux user and permissions as the app; the strong isolation comes from WebView's renderer sandbox, the same one Chrome uses;
  - JavaScript, cookies, DOM storage, file and `content://` access, downloads, pop-ups and mixed content are disabled;
  - images aren't loaded (you can change this in Settings) and invalid certificates are rejected;
  - it only navigates over `http(s)`: `intent:`, `market:`, `tel:`, `javascript:`, `data:` and the like are blocked;
  - when closed, it tries to clear cache, history and cookies and ends its process; when opened again, it first wipes anything left from the previous session.
- **Verification codes made easy.** When an SMS carries a code (4–8 digits next to words like "code", "código", "OTP", "PIN"… in six languages, ignoring amounts, dates, phone numbers and URLs):
  - the notification has a **Copy code** button;
  - the conversation list and the thread show a chip that copies it with one tap;
  - in Settings you can have it copied automatically as soon as the SMS arrives;
  - the clipboard entry is marked as sensitive, so Android 13+ hides it from the preview;
  - a code notification removes itself after 15 minutes.
- **Other apps' automatic verification should keep working** (not yet confirmed on a device). By design this app needs to do nothing: Android delivers every SMS to Play Services (SMS Retriever and User Consent API) and to apps holding `RECEIVE_SMS` on its own, even when SecureSMS is the default app.
- **Contacts.** Threads show the contact name. In "New", the address book is listed inside the app and filtered by name or number as you type. The system contact picker isn't used, because on Xiaomi any app can answer it, file manager included.
- **Privacy.**
  - The lock screen only shows "New message".
  - No cloud backup (`allowBackup=false` and empty data extraction rules).
  - No server at all. The `INTERNET` permission exists only for the link viewer; the main process makes no network requests.
- **MMS are not downloaded.** The format pulls in remote content and has been used for zero-click attacks. When one arrives, you only get a notice.

Messages are stored in the system SMS provider (`content://sms`), the same one the other apps use. Your full history shows up, and nothing is lost if you go back to another app one day.

## Languages

English (fallback language), Spanish, French, Italian, German and Portuguese. The app follows the system language; on Android 13+ you can pick a different one just for this app in *Settings → Language*. AGP generates `locales_config.xml` from the `values-xx` folders (`generateLocaleConfig` + `res/resources.properties`), so adding a language only takes a new folder.

## Requirements and build

Android 10 (API 29) or later. To build: JDK 17+ and the Android SDK with platform 36.

```powershell
./gradlew :app:testDebugUnitTest
```

```powershell
./gradlew :app:assembleDebug
```

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Xiaomi/HyperOS, `adb install` needs **Install via USB** and **USB debugging (Security settings)** enabled in *Developer options*, and you have to accept the prompt on the phone. Enabling "Install via USB" requires being signed in to a Xiaomi account and having a network connection.

## Making SecureSMS the only app that receives SMS

### 1. Make it the default SMS app

Open SecureSMS and tap **Use as SMS app**, or go to *Settings → Apps → Default apps → SMS app*.

Only the default app gets the incoming SMS broadcast (`SMS_DELIVER`) and can write to the SMS store. Other messaging apps stop saving and notifying new SMS.

Before going on, check that it works: get someone to send you a regular SMS and one with a code (for example, a sign-in code from any service), and make sure both arrive.

**HyperOS/MIUI:** in *Settings → Apps → Permissions → SecureSMS*, make sure **SMS** and Xiaomi's own **"Service SMS"** or **"SMS notifications"** permission are allowed. Without it, SMS from short senders (banks, codes) may not arrive.

### 2. Turn off the other apps

**Before turning off Google Messages, switch off RCS ("Chat features")** in *Messages → Settings → Chat features* and wait until it says "Disconnected". Otherwise other phones keep sending you RCS messages that end up nowhere. Google also has an official page to deregister a number from RCS.

With the phone connected over USB:

```powershell
adb shell pm disable-user --user 0 com.google.android.apps.messaging
```

```powershell
adb shell pm disable-user --user 0 com.android.mms
```

On HyperOS (tested on a Xiaomi with Android 16) both fail with `SecurityException: Cannot disable system packages`. Use this reversible alternative instead: it removes the app for your user only and keeps the APK and its data on the system.

```powershell
adb shell pm uninstall -k --user 0 com.google.android.apps.messaging
```

```powershell
adb shell pm uninstall -k --user 0 com.android.mms
```

**Don't touch** `com.android.mms.service` (the system service that sends and receives) or `com.google.android.overlay.gmsconfig.comms`.

Check:

```powershell
adb shell cmd role get-role-holders android.app.role.SMS
```

It must return `com.icaria.securesms`.

### Going back

```powershell
adb shell pm enable com.google.android.apps.messaging
```

```powershell
adb shell pm enable com.android.mms
```

If you used `uninstall -k`:

```powershell
adb shell cmd package install-existing com.google.android.apps.messaging
```

```powershell
adb shell cmd package install-existing com.android.mms
```

Then choose the default app again in *Settings → Apps → Default apps → SMS app*.

## Known limitations

- **MMS:** not received or sent (photos, voice notes, MMS group chats). With the other apps turned off that content is lost; you only see the "MMS received" notice.
- **RCS:** not supported. SMS only.
- The conversation list is built by scanning all SMS; with a huge history (tens of thousands) it may be slow to open.
- No search, archive, blocking, groups or quick reply from the notification. The system's blocked numbers are respected: Android filters those SMS before delivering them.
- The code detector is heuristic. An upper-case ID with digits next to the word "code" may be taken as a code, and a date written with the month name isn't excluded.

## Project layout

```
app/src/main/java/com/icaria/securesms/
  SecureSmsApp.kt              notification channels; separate WebView directory for :sandbox
  data/SmsRepository.kt        read/write content://sms, change observation
  data/Contacts.kt, Prefs.kt
  sms/SmsDeliverReceiver.kt    incoming SMS: save → detect code → notify
  sms/SmsSender.kt             sending (multipart, dual SIM) and SmsSentReceiver
  sms/MmsWapPushReceiver.kt    MMS: notice only
  sms/HeadlessSmsSendService.kt  "respond via message" when rejecting calls
  otp/OtpExtractor.kt          code detection (pure Kotlin, unit tested)
  otp/CopyCodeActivity.kt      "Copy code" notification button
  links/LinkSafety.kt          link analysis (pure Kotlin, unit tested)
  links/LinkViewerActivity.kt  JavaScript-free viewer in its own process
  ui/                          Compose: list, thread, new message, settings
```
