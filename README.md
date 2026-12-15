# Deen — an Islamic tool for the Light Phone III

A quiet, offline companion built on the official [Light SDK](https://github.com/lightphone/light-sdk), in the LightOS look.

- **Qibla** — live compass needle with true-north correction and a click when you face the Kaaba. On a phone without a compass sensor it falls back to directions from the sun.
- **Prayer times** — calculated on the phone from your GPS (or your Light dashboard default location), 12 calculation methods (chosen automatically by country), Hanafi/standard Asr, per-prayer minute adjustments.
- **Prayer alerts** — uses LightOS 6.10 tool alerts: at each prayer you switch on, LightOS wakes the screen and brings Deen forward with a full-screen alert (prayer name in Arabic and English, vibration, optional chime) until you tap it. Optional early reminder and morning/evening azkar reminders. Alerts survive a reboot.
- **Quran** — the complete Uthmani text in the Amiri Quran typeface, with Black, Light or Cream backgrounds, adjustable size, surah and juz index, and it remembers where you stopped.
- **Azkar** — morning and evening adhkar from Hisn al-Muslim, one at a time with a tap counter, optional English, and sources.

Everything works offline. The tool never uses the network, and your location stays on the phone.

## Install on your Light Phone III

1. Download the latest `Deen-x.y.z.apk` from this repo's **Releases** page.
2. Sideload it. Either:
   - **ADB**: enable Developer Options and USB debugging on the phone, connect it, then run
     `adb install -r Deen-x.y.z.apk` (or run `Install-Deen.bat`).
3. **LightOS 6.10 and later:** LightOS now checks every tool. Deen is signed with the SDK's development key, not Light's, so set the phone's
   **Allowed Tools** setting to **All Tools** (or add the development key fingerprint below as a developer key). Without that, LightOS refuses Deen's access to location and alerts.
   - **Tool Manager** (once Light rolls it out): turn on developer mode on the [Light dashboard](https://dashboard.thelightphone.com), open the Tool Manager, upload a text file containing the SDK development key fingerprint
     `B9C33E29B0CCAD2BFF11ACAB55F65A3C517EF4BC92CD9C77785366FA353D5F28` under *Developer Keys*, then upload the APK under *Upload Tools*. See `docs/sideloading`.
4. Open **Deen**, allow location, and allow notifications in *Settings → Prayer alerts*. *Send a test alert*, then lock the phone: it should wake with the alert.

## Two versions

- **`main` — the Tool Library version.** Light SDK 0.4.4, unmodified; only `tool/` is Deen's code, which is all Light's builder compiles. Light SDK tools can't read the compass sensor yet, so the Qibla screen gives the bearing and finds it from the sun.
- **`personal` — live compass.** The same tool plus one small, clearly marked SDK add-on (`sdk/client/.../device/LightCompass.kt`) for a live Qibla needle. Builds from this branch are published as releases and are what `Install-Deen.bat` installs. They're signed with the SDK development key, so they need **Allowed Tools → All Tools** on LightOS 6.10.

When Light adds a compass API, `main` will switch to it and the two versions can merge.

## Build it yourself

Pushing to `personal` builds the APK with GitHub Actions and publishes a release; pushing to `main` builds and tests the library version (debug and an unsigned, minified release build, as Light's builder makes it). Locally: `./gradlew :tool:assembleDebug -DlightSdk.toolOnly=true` (JDK 17, Android SDK 36). Prayer-time tests: `./gradlew :tool:testDebugUnitTest -DlightSdk.toolOnly=true`.

## Credits

- Prayer time astronomy ported from [adhan-js](https://github.com/batoulapps/adhan-js) (MIT), after Meeus, *Astronomical Algorithms*.
- Quran text: King Fahd Glorious Quran Printing Complex Uthmani script, via [quranenc.com](https://quranenc.com) / [quran-json](https://github.com/risan/quran-json) (CC BY 4.0).
- Font: [Amiri Quran](https://github.com/aliftype/amiri) by Khaled Hosny (SIL OFL 1.1, see `tool/FONT_LICENSE_OFL.txt`).
- Azkar and city list: [muslim-data](https://github.com/my-prayers/muslim-data-flutter) (Apache 2.0).
- Light SDK © The Light Phone (MIT), see `LICENSE` and `docs/LIGHT_SDK_README.md`.
