# Ciúnas for Android

Kotlin and Jetpack Compose. Separate from the iPhone app; nothing is shared at build time.

**How it blocks.** While blocking is on, `BlockService` checks several times a second which app is open (Android's usage access) and puts `BlockedActivity` over it if it is a chosen one. The open app is held in memory only. The app has no internet permission.

**In this version:** setup, choosing apps, pairing, start and stop, 3 emergency unblocks a month.

**Not yet:** paid unblocks, timers, breaks, schedules, reminders, stamps, widget.

**Limits of Android**

- Ciúnas can be uninstalled, force-stopped or have its permissions switched off during a block. Home says so if a permission is off.
- Uninstalling clears everything, including the count of emergency unblocks.
- A video already playing in a small floating window is not covered.

**Builds.** GitHub Actions (`.github/workflows/android.yml`) makes the test app and runs `testing/emulator_check.py` on virtual phones. They have no NFC, so scanning has to be tried on a real phone. Test builds install as a separate app from the Play Store one and are signed with `test-signing.keystore`, which is not secret. The Play Store key must never be committed.
