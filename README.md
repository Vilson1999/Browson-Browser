<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_launcher_son_moon.webp" alt="Browson Browser logo" width="140" />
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

## What's New

- **Smarter Cache Cleaner:** Separate **Smart Clean** and **Deep Clean** actions with a 40 MB global LRU cap, 7-day TTL, shader cache threshold, stale snapshot removal, orphaned tab-preview cleanup, and optional clean-on-exit.
- **Improved Tab Positioning & Centering:** New tabs open to the right of the active tab, links opened in a new tab open to the left, and the tab switcher and tablet strip automatically center the active tab on open, selection, and reorder.
- **Incognito Purple Theme & Distinct Color Presets:** Opening an Incognito tab switches the app chrome accents to purple and automatically restores your normal theme when switching back. All 20 Appearance color presets and tier palettes are now visually distinct.
- **Persistent Home Wallpaper & Startup Control:** Selected Home screen wallpapers stay steady without flashing default themes, and Startup & Session Restore now includes **Always open new tab** (preserving open tabs without duplicating an existing Home tab).
- **Optimized Data Saving Mode:** Animated images and GIFs now load reliably as lightweight plain/low-quality images instead of failing in Data Saving mode.
- **Manual Website Dark/Light Mode:** Websites keep their native theme unless you manually enable Force Dark or Force Light.
- **Compact & Lean Builds:** Optimized WebP assets, stripped unused resources/metadata, adaptive-only launcher icons (API 28+), and R8 shrinking/obfuscation with separate `armeabi-v7a`, `arm64-v8a`, and `universal` release APKs.

## Features

### Home Screen & Navigation
- **Speed Dial, Bookmarks & Recent:** Toggleable home sections with custom folders, favicons, and drag-and-drop reordering.
- **Persistent Wallpaper:** Set a local photo behind fullscreen translucent Home bars without flashing on app launch or new tab.
- **Smart Address & Search Bar:** Live search suggestions, recent search history, voice input, and built-in QR code scanner.
- **Search Engines:** Preset search engines plus custom search URL templates.
- **Auto-Hide Bars:** Independently toggle hiding the address bar and bottom toolbar while scrolling.

### Tabs & Smart Tab Control
- **Visual Tab Switcher & Tablet Strip:** Preview cards with centered active tab tracking, drag-to-reorder, tab grouping, quick close, undo recently closed tabs, and toolbar swipe switching.
- **Smart Placement:** New tab button opens to the right; long-press/open-link-in-new-tab opens to the left.
- **Incognito Browsing:** Isolated private tabs with a purple accent theme, no saved history or persistent cookies, and optional biometric lock.
- **Freeze & Tab Limits:** Cap concurrent active WebViews and auto-freeze idle background tabs to save memory.

### Privacy Dashboard & Content Blocking
- **Diamond Shield:** Built-in Ad, Tracker, Pop-up, Malware, and Adult Content blockers with **Lite**, **Normal**, and **High** tiers plus custom filter list import.
- **YouTube Ad Filtering:** In-place response and player cleanup for smoother mobile YouTube playback.
- **Per-Site Shield Controls:** Inspect site TLS/SSL certificate status and override blocking, JavaScript, third-party cookies, or desktop mode per domain.

### DNS & Security
- **Encrypted DNS (DoH):** Cloudflare, Google, Quad9, or custom DoH servers with live reachability checks.
- **Safety Guards:** HTTPS-Only mode (with localhost exemptions), Safe Browsing, and suspicious link inspection.
- **Biometric & App Lock:** Protect app launch, Incognito tabs, or Saved Logins with device biometrics.

### Saved Logins, Autofill & Backup
- **Password Autofill:** Save sign-in credentials and autofill saved accounts on login pages.
- **Encrypted Backup:** Export/import saved logins with a passphrase and perform full browser backup and restore.

### Media, Downloads & Offline Reading
- **Page Media Grabber:** Sniffs videos, audio, and HLS/DASH streams with per-domain wishlist and blacklist rules.
- **Background Playback & PiP:** Keep web video/audio playing in the background with media notification controls, fullscreen orientation support, and Picture-in-Picture.
- **Multi-Thread Download Manager:** Concurrent downloads, Wi-Fi-only option, custom folder / SD storage picker, and live progress/speed/ETA pills.
- **Offline Archives & PDF:** Save webpages for offline reading (MHT) or export any page as PDF.

### Page Controls & Smart Cache
- **Page Element Zapper:** Interactively select, expand, and permanently hide unwanted DOM elements per domain.
- **Zoom & View Modes:** Instant Desktop (PC) mode, manual Force Dark/Light per user choice, Find in Page, and 70%–150% page/text zoom with 5% steps.
- **Smart Cache:** Pre-cache speed management with Smart Clean, Deep Clean, and on-exit cleanup.

### Appearance & Customization
- **Material 3 Expressive UI:** Switch between Default Compose UI and Material 3 Expressive cards, typography, and floating bars.
- **Themes & 20 Distinct Color Palettes:** System, Light, Dark, and AMOLED Pure Black modes with distinct Solid and Dual-Tone accents, Incognito purple mode, and dynamic site-colored top bars.
- **Custom Tool Menu & Toolbar:** Customize the 3x3 Quick Tool Menu, bottom navigation bar, and animation speed/motion mode (Lite / Normal).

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
