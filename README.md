# KP TV – Smart TV Launcher

**KP TV – Smart TV Launcher** is an ads-free, 16:9 neon glassmorphic Smart TV home screen and native Android Studio project engineered for the **Iconic Smart TV (32-inch, Cloud TV OS / AOSP)** and compatible Android TV devices.

## Direct APK Download (Pre-Built & Verified — v3.2.0, Build 12)

The compiled and v1+v2+v3 signed Android Debug APK (`0.87 MB` / `907,100` bytes, `minSdk 19`, `targetSdk 28`, SHA-256: `f2983164db4f1ef712441563ce297f628ef4a8739d3c1ccbfa2429d85c77343d`) is committed directly in this repository for immediate download on your Iconic TV or PC:

- **[Download `kp-tv-launcher-debug.apk` (Repository Root — v3.2.0)](./kp-tv-launcher-debug.apk)**
- **[Download `releases/kp-tv-launcher-debug.apk` (Releases Folder — v3.2.0)](./releases/kp-tv-launcher-debug.apk)**
- **[Download `public/kp-tv-launcher-debug.apk` (Web Public Folder — v3.2.0)](./public/kp-tv-launcher-debug.apk)**
- **Automated GitHub Releases**: `.github/workflows/android-apk-release.yml` automatically builds and publishes `kp-tv-launcher-debug.apk` (`v3.2.0`) to GitHub Actions Artifacts and GitHub Releases.

---

## Key Features (v3.2.0 — 100% Native Android UI Engine)

1. **Engineered for Iconic Smart TV (`Android 9.0`, `512MB RAM`, `552MB/4GB Storage`, `4Core`, `Mali-G31MP2`, `Cloud TV OS`)**:
   - **100% Native Android Hardware-Accelerated UI (`NativeTvLauncherView.kt`)**: Renders the Hanuman Mountain Sunrise layout natively using Android hardware-accelerated Views in `< 50ms` using `< 10 MB RAM` with zero WebView blank-screen issues.
   - **Direct Device Settings & Direct Network Settings**:
     - **Settings Button**: Directly opens the TV's native Device Settings (`Settings.ACTION_SETTINGS` / `com.android.tv.settings.MainSettings`).
     - **Wi-Fi / Network Button**: Directly opens the TV's native Network / Wi-Fi Settings (`Settings.ACTION_WIFI_SETTINGS` / `ACTION_WIRELESS_SETTINGS`) and displays **4 distinct vector icons** depending on live connection state (`Wi-Fi Connected`, `Weak Signal`, `LAN Connected`, and `No Network`).
   - **First-Time Default Home Launcher Prompt**: Prompts on first run to set KP TV as the Default Home Launcher via `RoleManager` (`ROLE_HOME`), `Settings.ACTION_HOME_SETTINGS`, or explicit `CATEGORY_HOME` chooser.
   - **Visible Default & Installed App Icons**: Real `PackageManager` icons plus custom Canvas-drawn brand icons (`YouTube`, `Net Mirror TV`, `Hotstar`, `Prime Video`, `Airtel TV`).
   - **Smooth D-Pad App Drawer Scrolling**: Pre-focus viewport bounds check (`scrollView.smoothScrollTo`) ensures partially hidden app cards scroll smoothly into view when navigating with TV remote D-pad keys.
   - **Built-In Quick Tools**:
     - **Link Player** (Only Link Player Remains): Full-screen native `VideoView` & external player support for direct M3U8 / MP4 / HTTP links, plus Phone QR Remote URL input (`http://<tv-ip>:8765/iptv`).
     - **Setopbox**: 1-tap direct HDMI 1 / HDMI 2 / AV source switching via `TvContract.buildChannelUriForPassthroughInput` and MStar/Cloud TV player intents.
2. **Complete TV Remote D-Pad Navigation**:
   - Supports `KEYCODE_DPAD_UP`, `KEYCODE_DPAD_DOWN`, `KEYCODE_DPAD_LEFT`, `KEYCODE_DPAD_RIGHT`, `KEYCODE_DPAD_CENTER`, `KEYCODE_ENTER`, and `KEYCODE_BACK` with repeat-key protection against accidental double activation.
3. **100% Ads-Free & Non-Destructive**:
   - Contains zero advertising SDKs, zero promotional banners, and zero telemetry.
   - Never disables the stock TV launcher or modifies system firmware.

---

## Repository Structure

- `/server.ts` — Express backend proxy (`/api/cricket/matches`, `/api/cricket/config`, `/api/apk-info`) that serves the pre-built APK with `application/vnd.android.package-archive`.
- `/src/` — React 19 + TypeScript + Tailwind CSS + Vite interactive TV launcher preview & Android Studio ZIP generator (`src/utils/androidProjectGenerator.ts`).
- `/android/` — Complete, standalone Android Studio project (`minSdk = 19`, `targetSdk = 28`, `versionCode = 12`, `versionName = "3.2.0"`, Gradle 8.4 Wrapper, 100% Native Android UI in `NativeTvLauncherView.kt` & `MainActivity.kt`).
- `WINDOWS_BUILD_GUIDE.md` — Step-by-step instructions to build the Debug and Release APKs on Windows or Linux.
- `TV_INSTALLATION_GUIDE.md` — Instructions for installing KP TV on the Iconic 32-inch Smart TV via USB drive or ADB over Wi-Fi.
- `TROUBLESHOOTING.md` — Solutions for Cloud TV OS quirks, remote focus, package visibility, and HDMI switching.
- `STOCK_LAUNCHER_RECOVERY_GUIDE.md` — Safe rollback commands to restore the factory stock launcher at any time.

---

## Web Project Commands

```bash
npm install
npm run typecheck
npm run lint
npm test
npm run build
npm run dev
```

## Android Project Build Commands

```bash
cd android
./gradlew assembleDebug
```
Output APK: `android/app/build/outputs/apk/debug/app-debug.apk`

## Live Cricket Score Configuration (Server-Side Proxy Security)

Private API keys are **never** exposed in `VITE_*` frontend variables or bundled into client JavaScript:
- Copy `.env.example` to `.env` (or `.env.local`) and set server-only `CRICKET_API_URL` and `CRICKET_API_KEY="your_cricapi_key"`, **or**
- Click the **Live Cricket Score** card inside the launcher and enter a custom endpoint/key in the **Configure API** panel (forwarded securely via `/api/cricket/matches`).
- When no API is configured, the card honestly displays: `"Live score service not configured."`

