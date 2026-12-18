# LinguaHook

An open-source Android LSPosed module and companion app that translates installed apps at runtime into English without modifying or re-signing APKs.

## Features

- **In-Memory LSPosed Hooks (API 82–102+ / LSPosed 1.9.x – 2.2.2+):** Hooks `TextView`, hints, menus, dialogs, and Android string resources at runtime while keeping installed APKs and developer signatures untouched.
- **Hybrid Translation Engine:** Combines on-device Google ML Kit language identification & offline models with Google Translate web fallback and automatic placeholder protection (`%s`, `%1$d`, `{0}`).
- **Local Room Cache & Dictionary:** Caches translated strings per package in Room SQLite, supports pinning and manual overrides, and provides JSON export/import.
- **Per-App Scope & Safe Mode:** Configure hook layers per app, enable Safe Mode (view-only guard), and pause translation globally at any time.
- **Live Translation Sandbox:** Test auto-detection and translation output directly inside the companion app before scoping apps.

## Requirements

- Rooted Android device (Android 7.0 / API 24+)
- LSPosed (`1.9.x` – `2.2.2+`)

## LSPosed Setup

1. Install **LinguaHook** (`com.linguahook.app`).
2. Open **LSPosed Manager**, go to **Modules**, and enable **LinguaHook**.
3. Under **Scope**, keep **LinguaHook** checked and select any target apps you want translated (leave **System Framework** unchecked).
4. Force-stop and reopen the target app—checked apps translate automatically into English.

## Building from Source

### Local Gradle Build

```bash
./gradlew assembleDebug
```

For a minified release APK filtered by ABI (e.g. `arm64-v8a`):

```bash
./gradlew assembleRelease -PabiFilter=arm64-v8a
```

### GitHub Actions

Trigger the **Build & Release APK** workflow manually (`workflow_dispatch`) from the **Actions** tab to build and publish a signed `release` or `debug` APK.

- Optional repository secrets for release signing: `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` (falls back to an ephemeral CI keystore if omitted).

## License

Licensed under the [MIT License](LICENSE).
