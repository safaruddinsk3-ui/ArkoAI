# Arko AI (অর্ক) — Bilingual Bengali & English Android Voice Assistant

A native Android voice-powered AI assistant built with **Kotlin**, **Jetpack Compose (Material 3)**, **Clean MVVM**, **Room Database**, **Foreground Microphone Service + Floating HUD Overlay**, and **Android AccessibilityService**, powered by the **Gemini Live API (`BidiGenerateContent`)**.

## Setup

1. Copy `local.properties.example` to `local.properties` (never commit `local.properties`):
   ```properties
   sdk.dir=/path/to/Android/Sdk
   GEMINI_API_KEY=your_google_ai_studio_api_key
   ```
   > **Security note:** Keeping `GEMINI_API_KEY` in `local.properties` (`BuildConfig`) is intended for local development and personal builds. For public Play Store distribution, proxy sessions through a backend minting short-lived ephemeral tokens (`BidiGenerateContentConstrained?access_token=...`) or use Firebase AI Logic with App Check.

2. Open `/home/antigravity/ArkoAI` in Android Studio (or run `./gradlew assembleDebug` / `gradle assembleDebug` on a machine with Maven Central & Google Maven access).

3. Grant permissions on the **Arko AI Permissions** onboarding screen:
   - **Microphone** (`RECORD_AUDIO`)
   - **Floating HUD Overlay** (`SYSTEM_ALERT_WINDOW`)
   - **Accessibility Service** (`Arko AI Device Control`) — on Android 13+ sideloaded builds, open App Info -> `Allow restricted settings` if the toggle is greyed out.
   - **Notifications** (`POST_NOTIFICATIONS` on Android 13+)

## Voice Tools (Bengali `bn-BD` / `bn-IN` & English)

- `open_app(app_name)`: Fuzzy launcher supporting Bengali & English names (`"ফেসবুক খোলো"`, `"Open Play Store"`, `"হোয়াটসঅ্যাপ ওপেন করো"`).
- `go_home()`: Navigates back to Android Home (`GLOBAL_ACTION_HOME`).
- `take_screenshot()`: Captures a device screenshot (`GLOBAL_ACTION_TAKE_SCREENSHOT`).
- `open_maps_directions(origin, destination)`: Opens Google Maps driving directions and speaks a summary.
- `send_whatsapp_message(contact_name, message)`: Automated WhatsApp (`com.whatsapp` / `com.whatsapp.w4b`) Accessibility workflow with node-matching fallbacks, clipboard paste fallback, and bounded timeouts.
- `get_briefing()` (+ `add_task` / `complete_task`): Summarizes pending tasks & memory notes from local Room DB alongside Today's Headlines.
