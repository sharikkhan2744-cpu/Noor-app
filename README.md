# Islamic Studio AI (Android)

An Android application built with Kotlin, Jetpack Compose, Material 3, Firebase, Room, and on-device video rendering.

## Automatic APK Build via GitHub Actions

This repository includes `.github/workflows/build-apk.yml`, which automatically builds an installable Android APK on every push to GitHub.

### How to get your APK after pushing to GitHub:
1. Push this project to your GitHub repository (`main` or any branch).
2. Open your repository on GitHub and click the **Actions** tab.
3. Select the latest **Build Android APK** workflow run.
4. Once it completes, scroll down to **Artifacts** and download **`Islamic-Studio-AI-Debug-APK`**.
5. Extract the ZIP to get `app-debug.apk` and install it on your Android device.

### Required if `app/google-services.json` is not in GitHub:
AI Studio's Push to GitHub may omit `app/google-services.json`. Add **either** of these in **GitHub Repository → Settings → Secrets and variables → Actions**:
- `GOOGLE_SERVICES_JSON`: Paste the raw JSON contents of `app/google-services.json` directly (easiest — no Base64 conversion needed), **or**
- `GOOGLE_SERVICES_JSON_BASE64`: Paste the Base64-encoded contents of `app/google-services.json` (or upload `app/google-services.json` into the repo).

### Optional: Signed Release APK on GitHub Actions
To also generate `Islamic-Studio-AI-Release-APK`, add these Repository Secrets under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`: Base64-encoded contents of your `.jks` release keystore
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password (alias: `upload`)

## Building Locally

1. Restore the debug keystore (first clone only):
   ```bash
   base64 -d debug.keystore.base64 > debug.keystore
   ```
2. Copy `.env.example` to `.env` and add optional API keys (such as `OPENAI_API_KEY` if desired):
   ```bash
   cp .env.example .env
   ```
3. Build the Debug APK using the included Gradle Wrapper:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK path: `app/build/outputs/apk/debug/app-debug.apk`
