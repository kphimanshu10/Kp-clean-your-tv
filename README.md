# KP TV – Smart TV Launcher

**KP TV – Smart TV Launcher** is an ads-free, 16:9 neon glassmorphic Smart TV home screen and native Android Studio project engineered for the **Iconic Smart TV (32-inch, Cloud TV OS / AOSP)** and compatible Android TV devices.

## Direct APK Download (Pre-Built & Verified — v3.3.0, Build 13)

The compiled and v1+v2+v3 signed Android Debug APK (`0.80 MB` / `837,467` bytes, `minSdk 19`, `targetSdk 28`, SHA-256: `168af74c4fdbd167fb4ba78fed9e0e35a38a1b35f907c4fe92a14dffed5e303d`) is committed directly in this repository for immediate download on your Iconic TV or PC:

- **[Download `kp-tv-launcher-debug.apk` (Repository Root — v3.3.0)](./kp-tv-launcher-debug.apk)**
- **[Download `releases/kp-tv-launcher-debug.apk` (Releases Folder — v3.3.0)](./releases/kp-tv-launcher-debug.apk)**
- **[Download `public/kp-tv-launcher-debug.apk` (Web Public Folder — v3.3.0)](./public/kp-tv-launcher-debug.apk)**
- **Automated GitHub Releases**: `.github/workflows/android-apk-release.yml` automatically builds and publishes `kp-tv-launcher-debug.apk` (`v3.3.0`) to GitHub Actions Artifacts and GitHub Releases.

---

## Key Features (v3.3.0 — Ultra-Fast Opening & Reboot, Only Installed Apps Visible)

1. **Engineered for Iconic Smart TV (`Android 9.0`, `512MB RAM`, `552MB/4GB Storage`, `4Core`, `Mali-G31MP2`, `Cloud TV OS`)**:
   - **Only Installed Apps Visible in Launcher & Dock Bar**: Strictly displays ONLY real installed apps discovered on the TV via `PackageManager` in both the bottom dock bar and the app drawer (zero uninstalled or extra synthetic apps).
   - **Home Button Removed from Dock Bar**: The bottom dock bar contains only your pinned installed apps, **More**, and **Add App**.
   - **Ultra-Fast Opening & Reboot Launch (`< 15ms`)**:
     - Enabled **Direct Boot** (`android:directBootAware="true"`) with `android:priority="1000"` on the `HOME` `<intent-filter>` so Android 9 Cloud TV OS launches KP TV immediately upon TV reboot without waiting for credential storage unlock.
     - Singleton `RGB_565` wallpaper bitmap cache (`1.0 MB` RAM) + companion-level `@Volatile` installed-apps cache + deferred background QR server initialization.
   - **Direct Device Settings & Direct Network Settings**:
     - **Settings Button**: Directly opens the TV's native Device Settings (`Settings.ACTION_SETTINGS` / `com.android.tv.settings.MainSettings`).
     - **Wi-Fi / Network Button**: Directly opens the TV's native Network / Wi-Fi Settings (`Settings.ACTION_WIFI_SETTINGS` / `ACTION_WIRELESS_SETTINGS`) and displays **4 distinct vector icons** depending on live connection state (`Wi-Fi Connected`, `Weak Signal`, `LAN Connected`, and `No Network`).
   - **First-Time Default Home Launcher Prompt**: Prompts on first run to set KP TV as the Default Home Launcher via `RoleManager` (`ROLE_HOME`), `Settings.ACTION_HOME_SETTINGS`, or explicit `CATEGORY_HOME` chooser.
   - **Smooth D-Pad App Drawer Scrolling**: Pre-focus viewport bounds check (`scrollView.smoothScrollTo`) ensures partially hidden app cards scroll smoothly into view when navigating with TV remote D-pad keys.
   - **Built-In Quick Tools**:
     - **Link Player**: Full-screen native `VideoView` & external player support for direct M3U8 / MP4 / HTTP links, plus Phone QR Remote URL input (`http://<tv-ip>:8765/iptv`).
     - **Setopbox**: 1-tap direct HDMI 1 / HDMI 2 / AV source switching via `TvContract.buildChannelUriForPassthroughInput` and MStar/Cloud TV player intents.
2. **Complete TV Remote D-Pad Navigation**:
   - Supports `KEYCODE_DPAD_UP`, `KEYCODE_DPAD_DOWN`, `KEYCODE_DPAD_LEFT`, `KEYCODE_DPAD_RIGHT`, `KEYCODE_DPAD_CENTER`, `KEYCODE_ENTER`, and `KEYCODE_BACK` with repeat-key protection against accidental double activation.
3. **100% Ads-Free & Non-Destructive**:
   - Contains zero advertising SDKs, zero promotional banners, and zero telemetry.
   - Never disables the stock TV launcher or modifies system firmware.

---

## Repository Structure

- `/server.ts` — Express backend proxy (`/api/cricket/matches`, `/api/cricket/config`, `/api/version`) that serves the pre-built APK with `application/vnd.android.package-archive`.
- `/src/` — React 19 + TypeScript + Tailwind CSS + Vite interactive TV launcher preview & Android Studio ZIP generator (`src/utils/androidProjectGenerator.ts`).
- `/android/` — Complete, standalone Android Studio project (`minSdk = 19`, `targetSdk = 28`, `versionCode = 13`, `versionName = "3.3.0"`, Gradle 8.4 Wrapper, 100% Native Android UI in `NativeTvLauncherView.kt` & `MainActivity.kt`).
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
