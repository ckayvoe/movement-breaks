# Elvinsoft Health Movement Tracker

An Android app that taps you on the shoulder every hour, inside a window you
choose, and tells you to stand up and move. Built for a Samsung Galaxy A25.

Material 3 interface with Material You dynamic colour, Elvinsoft Technologies
branding, and a two-thumb slider for the active-hours window.

- One exact alarm pending at a time; each firing arms the next hour.
- Re-arms itself after reboot, app update, clock change and app launch, so a
  missed window heals on its own.
- 15 rotating movement prompts so it does not fade into background noise.
- Notification actions: **Done** and **Snooze 10 min**.
- Pick any ringtone, notification tone or alarm tone from the system picker, or
  Silent. Vibrates on a buzz-pause-buzz pattern you can switch off. Optional
  **Use alarm volume** so the nudge follows the alarm slider and stays audible
  when the ringer is down.
- No third-party libraries, no network code, no background service. Nothing
  leaves the phone.

## Build it

The project builds in GitHub Actions. Every push to `main` produces a signed APK
and attaches it to a release tagged `latest`, so you can download it straight
onto the phone's browser.

### 1. Create an empty repository

On github.com create a new repository named `movement-breaks`. Do **not** add a
README, .gitignore or licence - it must be empty.

### 2. Add the four signing secrets

In the new repo go to **Settings -> Secrets and variables -> Actions -> New
repository secret** and add these four. The values are in `keystore.properties`
and `keystore-base64.txt` in this folder (both are gitignored and stay on your PC):

| Secret name         | Value comes from                                    |
|---------------------|-----------------------------------------------------|
| `KEYSTORE_BASE64`   | the entire contents of `keystore-base64.txt`        |
| `KEYSTORE_PASSWORD` | `storePassword` in `keystore.properties`            |
| `KEY_ALIAS`         | `keyAlias` in `keystore.properties` (`movementbreaks`) |
| `KEY_PASSWORD`      | `keyPassword` in `keystore.properties` (same as store password) |

If you skip these the build still succeeds, but the APK is debug-signed and
cannot later be upgraded in place by a release-signed one.

### 3. Push

    git push origin main

Watch the **Actions** tab. The build takes about three minutes.

### 4. Install on the A25

Permanent download link - always the newest build, no login needed:

    https://github.com/ckayvoe/movement-breaks/releases/latest/download/MovementBreaks.apk

1. Open that link in the phone browser; the APK downloads.
2. Open it. Android will ask to allow installing unknown apps from your browser -
   allow it, then confirm the install.

The release page is at
<https://github.com/ckayvoe/movement-breaks/releases/tag/latest>.

## Sound and vibration

Tap **Choose ringtone** for the system picker (ringtones, notification tones,
alarm tones and Silent are all offered). **Ring a test nudge now** plays it
immediately so you can hear the result.

One Android quirk is worth knowing, because it looks like a bug otherwise: a
notification channel's sound and vibration are fixed when the channel is
created. Calling setSound on a live channel does nothing, and deleting a channel
then recreating it under the same id makes Android restore the settings it
remembers. So every sound or vibration change here deletes the channel and
creates a new generation (movement_breaks_v0, _v1, ...). The side effect: any
tweak you made by hand under System notification settings is reset when you
change the sound in the app.
## Make the reminders actually stick on a Samsung

One UI is aggressive about putting apps to sleep, and a sleeping app's alarms do
not fire. After installing, open the app and:

1. Allow notifications when prompted.
2. Tap **Allow in background (battery)** and choose *Allow*.
3. Tap **Alarm & reminder permission** and make sure alarms are permitted.
4. Then, outside the app: **Settings -> Battery -> Background usage limits** and
   confirm *Elvinsoft Health Movement Tracker* is **not** listed under *Sleeping apps* or
   *Deep sleeping apps*. Add it to *Never sleeping apps* if that list exists.

The app's own screen shows a warning for each of these that is still outstanding,
and tells you the exact time of the next nudge.

## Keystore

`movement-breaks-release.p12` is a self-signed 4096-bit RSA key valid until 2051.
Keep it. If you lose it you can still build and install, but only after
uninstalling the existing app, because Android refuses an update signed by a
different key.

## Layout

    app/src/main/java/com/movementbreaks/
      MainActivity.java   settings UI, permission prompts, status
      Scheduler.java      next-hour maths and all AlarmManager calls
      AlarmReceiver.java  fires the nudge, arms the next one, snooze/dismiss
      BootReceiver.java   re-arms after reboot / update / clock change
      Notifier.java       notification channel and the notification itself
      Moves.java          the pool of movement prompts
      Prefs.java          SharedPreferences wrapper

## Naming

The launcher name is **Elvinsoft Health Movement Tracker**. The Android
`applicationId` stays `com.movementbreaks`, and the git repository is still
`movement-breaks`: changing the application id would make Android treat the app
as a different one, so the new version could not update an installed copy in
place. The id is never shown to the user.
