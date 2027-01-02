# Ciúnas for Android

Kotlin and Jetpack Compose. A copy of the iPhone app, in its own project. The stamp list, discount codes, fonts and schedule video come straight from `Ciunas/Resources`, so both apps always match. After changing a stamp drawing, run `python3 android/tools/make_stamps.py`.

**How it blocks.** While blocking is on, `BlockService` checks several times a second which app is open (Android's usage access) and puts `BlockedActivity` over it if it is a chosen one. The open app is held in memory only.

**Where it differs from iPhone**

| iPhone | Android |
| --- | --- |
| Apps can't be deleted during a block | A one-minute wait first (`DeletePauseActivity`). Google Play bans apps that stop themselves being deleted |
| iOS counts the time for reminders | Ciúnas adds up today's time on the chosen apps from Android's own record, and forgets it. Only if reminders are on |
| iOS starts schedules | An exact alarm, which the user has to allow when setting a schedule |
| Apps, groups and websites can be chosen | Apps only |
| Four buttons on a reminder | Three. Tapping the reminder opens Ciúnas |
| The count of free unblocks survives deleting the app | It doesn't. There is nowhere on the phone to keep it |

**Privacy.** No internet permission: Google's payment library would add one, and its own statistics reporting, so the manifest removes both. The Play Store app takes the payment. `emulator_check.py` fails if either comes back.

**Limits of Android**

- Ciúnas can be force-stopped or have its permissions switched off during a block. Home says so if a permission is off.
- Apps deleted from inside the Play Store skip the one-minute wait.
- A video already playing in a small floating window is not covered.

**Checks.** `.github/workflows/android.yml` runs the unit tests, then `testing/emulator_check.py` on Android 11, 15 and 16. Virtual phones have no NFC and no Play Store, so scanning and buying have to be tried on a real phone. Test builds install as a separate app and are signed with `test-signing.keystore`, which is not secret.

**Publishing.** Run the "Android for Google Play" workflow and upload the file it makes. It needs the secrets `ANDROID_UPLOAD_KEYSTORE` and `ANDROID_UPLOAD_PASSWORD`. That key must never be committed.
