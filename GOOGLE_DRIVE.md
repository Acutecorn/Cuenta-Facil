# Google Drive automatic backups (experimental)

No Firebase, backend, API key or embedded client secret is required. The Android OAuth client must be registered before authorization works.

1. Create a project in https://console.cloud.google.com/.
2. Enable Google Drive API.
3. In Google Auth Platform configure Branding, Audience (External for personal Google accounts), and Data Access: https://www.googleapis.com/auth/drive.appdata. Add test users if using Testing.
4. Create an OAuth client of type Android, package com.cuentafacil, SHA-1 of the actual APK signing certificate. Use the same Cloud project and stable signing certificate for future installations. To find SHA-1 use Android SDK build-tools apksigner verify --print-certs app-debug.apk. Do not commit signing keys.
5. Install that APK, open Respaldo, Connect Google Drive, authorize, check for existing backups, then explicitly enable automatic backup.
6. For public distribution review Google's OAuth publishing and verification requirements.

Cloud snapshots use Drive appDataFolder (not visible in My Drive). Manual export remains available for ordinary visible JSON files. The app does not merge multiple devices' data. Do not treat this as live synchronization. Existing cloud snapshots are never deleted automatically in this experimental version. A successful backup is verified by downloading and decoding the snapshot. WorkManager retries network failures. Reauthorization may be required if Google revokes the grant. Local backups remain independent.

Important: GitHub Actions debug signing can differ between runners. Use a persistent signing key before depending on OAuth or in-place updates. Cloud credentials and signing setup have not been provisioned by this commit. Test with fictional records before using real customer data.
