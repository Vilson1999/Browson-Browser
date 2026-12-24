<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_launcher_tricolor.webp" alt="Browson Browser logo" width="140" />
</p>

<h1 align="center">Browson Browser</h1>

<p align="center">
  A fast, privacy-focused, and deeply customizable native Android browser built with Kotlin, Jetpack Compose, and Material 3 Expressive.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-1.1.0-blue" alt="Version 1.1.0" />
  <img src="https://img.shields.io/badge/platform-Android%209%2B-green" alt="Android 9+" />
  <img src="https://img.shields.io/badge/language-Kotlin-purple" alt="Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%26%20M3%20Expressive-4285F4" alt="Jetpack Compose and Material 3 Expressive" />
</p>

## Screenshots

<table align="center">
  <tr>
    <td align="center" width="33%">
      <img src="screenshots/home-screen.png" alt="Home Screen with Wallpaper and Speed Dial" width="220" /><br />
      <sub><strong>Home Screen</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/tabs-switcher.png" alt="Tab Switcher with Previews" width="220" /><br />
      <sub><strong>Tabs &amp; Previews</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/tool-menu.png" alt="Quick Tool Menu and Blocker Stats" width="220" /><br />
      <sub><strong>Quick Tool Menu</strong></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="screenshots/scan-media.png" alt="Scan Media Sheet with Stream Detection" width="220" /><br />
      <sub><strong>Scan Media</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/stream-grabber.png" alt="Blob Stream Grabber Action Sheet" width="220" /><br />
      <sub><strong>Stream Grabber</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/settings.png" alt="Settings with Device Sync and General Controls" width="220" /><br />
      <sub><strong>Settings</strong></sub>
    </td>
  </tr>
</table>

## What's New

- **Scroll-Stable Site Color Bars:** Webpage color picking now uses document-relative header detection, semi-transparent background compositing, and CSS 8-digit hex (`#RRGGBBAA`) support so top and bottom bars pick accurate header colors and no longer flicker mid-scroll on SPA URL updates.
- **Two-Stage Tab Preview Snapshots:** Captures an initial preview near completion (98–99%) and replaces it with a crisp final snapshot 1 second after reaching 100% load.
- **Refreshed Tool Menu Stat Pills:** The top **Ads**, **Tracker**, **Popups**, and **Privacy** stat pills now render at balanced **50% opacity** across red, orange, blue, and green with automatic contrast text.
- **YouTube Home & Playback Improvements:** Shows Shorts in a compact 2-row horizontal grid on YouTube Home, fixes stale route detection, hardens ad-skipping bounds/cooldowns, and improves Audio Mode seek handling.
- **Reliable Settings Persistence:** Ad blocker, search suggestions, custom DNS, and browser preferences commit cleanly on stop/exit so changes survive app restarts.
- **Auto-Scroll Fixes:** Eliminated unintended scroll jumps on reload, scroll-to-top, view restore, autofill focus, and resize echoes.
- **Device Sync & Smarter Cache:** Built-in QR-friendly Device Sync alongside **Smart Clean** and **Deep Clean** cache maintenance with a 40 MB global LRU cap, 7-day TTL, and optional clean-on-exit.
- **Compact & Lean Builds:** Optimized WebP assets, adaptive-only launcher icons (API 28+), and R8 shrinking/obfuscation with separate `armeabi-v7a`, `arm64-v8a`, and `universal` release APKs.

## Features

### Home Screen & Navigation
- **Speed Dial, Bookmarks & Recent:** Toggleable home sections with custom folders, favicons, and drag-and-drop reordering.
- **Persistent Wallpaper:** Set a local photo behind fullscreen translucent Home bars without flashing on app launch or new tab.
- **Smart Address & Search Bar:** Live search suggestions, recent search history, voice input, and built-in QR code scanner.
- **Search Engines:** Preset search engines plus custom search URL templates.
- **Auto-Hide Bars:** Independently toggle hiding the address bar and bottom toolbar while scrolling.

### Tabs & Smart Tab Control
- **Visual Tab Switcher & Tablet Strip:** Two-stage live preview cards with centered active tab tracking, drag-to-reorder, tab grouping, quick close, undo recently closed tabs, and toolbar swipe switching.
- **Smart Placement:** New tab button opens to the right; long-press/open-link-in-new-tab opens to the left.
- **Incognito Browsing:** Isolated private tabs with a purple accent theme, no saved history or persistent cookies, and optional biometric lock.
- **Freeze & Tab Limits:** Tier-aligned tab pool limits (Smooth through High) that cap concurrent active WebViews and auto-freeze idle background tabs to save memory.

### Privacy Dashboard & Content Blocking
- **Diamond Shield:** Built-in Ad, Tracker, Pop-up, Malware, and Adult Content blockers with **Lite**, **Normal**, and **High** tiers plus custom filter list import.
- **YouTube Ad Filtering:** In-place response and player cleanup with a 2-row Shorts grid and safer mobile YouTube playback.
- **Per-Site Shield Controls:** Inspect site TLS/SSL certificate status and override blocking, JavaScript, third-party cookies, or desktop mode per domain.

### DNS & Security
- **Encrypted DNS (DoH):** Cloudflare, Google, Quad9, or custom DoH servers with live reachability checks.
- **Safety Guards:** HTTPS-Only mode (with localhost exemptions), Safe Browsing, and suspicious link inspection.
- **Biometric & App Lock:** Protect app launch, Incognito tabs, or Saved Logins with device biometrics.

### Device Sync, Saved Logins & Backup
- **Device Sync:** Sync browser data directly from Settings.
- **Password Autofill:** Save sign-in credentials and autofill saved accounts on login pages without unwanted scroll jumps.
- **Encrypted Backup:** Export/import saved logins with a passphrase and perform full browser backup and restore.

### Media, Downloads & Offline Reading
- **Scan Media & Stream Grabber:** Sniffs videos, audio, and HLS/DASH/blob streams with **All / Stream / Video / Audio** filters, resolution/size badges, copyable stream links, one-tap play/download, and per-domain Wish list / Black list rules.
- **Background Playback & PiP:** Keep web video/audio playing in the background with media notification controls, fullscreen orientation support, and Picture-in-Picture.
- **Multi-Thread Download Manager:** Concurrent downloads, Wi-Fi-only option, custom folder / SD storage picker, and live progress/speed/ETA pills.
- **Offline Archives & PDF:** Save webpages for offline reading (MHT) or export any page as PDF.

### Page Controls & Smart Cache
- **Page Element Zapper:** Interactively select, expand, and permanently hide unwanted DOM elements per domain.
- **Zoom & View Modes:** Instant Desktop (PC) mode, manual Force Dark/Light per user choice, Find in Page, and 70%–150% page/text zoom with 5% steps.
- **Smart Cache:** Pre-cache speed management with Smart Clean, Deep Clean, and on-exit cleanup.

### Appearance & Customization
- **Material 3 Expressive UI:** Switch between Default Compose UI and Material 3 Expressive cards, typography, and floating Pill UI bars.
- **Themes & 20 Distinct Color Palettes:** System, Light, Dark, and AMOLED Pure Black modes with distinct Solid and Dual-Tone accents, Incognito purple mode, and scroll-stable dynamic site-colored top and bottom bars.
- **Custom Tool Menu & Toolbar:** Customize the Quick Tool Menu (with 50% opacity red/orange/blue/green blocker stat pills), bottom navigation bar, and animation speed/motion mode (Lite / Normal).

## Downloads & Releases

Signed release APKs are published automatically via GitHub Actions on the [Releases](https://github.com/Vilson1999/Browson-Browser/releases) page:

- **ARM64 (`arm64-v8a`)** — Recommended for modern Android phones
- **ARMv7 (`armeabi-v7a`)** — For older 32-bit ARM devices
- **Universal** — Works on all supported ABIs
- **`checksums.txt`** — SHA-256 checksums for verification

## Building Locally

Requirements: **JDK 21**, **Android SDK 36.1** (`compileSdk 36.1`, `targetSdk 36`, `minSdk 28`).

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Run Android Lint
./gradlew :app:lintDebug

# Build debug APK
./gradlew :app:assembleDebug

# Build ABI-split compressed release APKs (requires signing env vars)
./gradlew :app:assembleRelease -PenableAbiSplits=true
```

GitHub Actions release builds require these repository secrets: `KEYSTORE_BASE64`, `KEY_STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.

## Project

- **Repository:** [Vilson1999/Browson-Browser](https://github.com/Vilson1999/Browson-Browser)
- **License:** See [LICENSE](LICENSE)
