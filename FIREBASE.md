# Optional cloud Gemini setup

Without Firebase configuration, the app attempts Gemini Nano when already available, then the local parser. Cloud processing requires explicit opt-in.

1. Create a Firebase project, enable Firebase AI Logic with Gemini Developer API, and register Android package com.cuentafacil.
2. Configure App Check with Play Integrity and the SHA-256 fingerprint of the permanent APK signing certificate. Configure attestation for distribution outside Google Play: https://firebase.google.com/docs/app-check/android/play-integrity-provider
3. Supply Firebase Android client configuration as app/src/main/res/values/firebase_config.xml: string resources google_app_id (mobilesdk_app_id), google_api_key (current_key), project_id and gcm_defaultSenderId (project_number) from google-services.json matching this package. These are Firebase client identifiers, not a Gemini API key. Restrict the key and set quotas. Do not publish server credentials.
4. Install a consistently signed APK and opt in to cloud processing in the batch editor. Verify model gemini-3.5-flash-lite is available.
5. Test cloud requests and fallback on quota or attestation failure.

No cloud processing is enabled in an unconfigured build. No analytics SDK is intentionally added.
