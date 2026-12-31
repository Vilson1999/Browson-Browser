<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="Browson Browser logo" width="140" />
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
      <img src="screenshots/tabs-switcher.png" alt="Tabs and Previews" width="220" /><br />
      <sub><strong>Tabs &amp; Previews</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/scan-media.png" alt="Scan Media" width="220" /><br />
      <sub><strong>Scan Media</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/stream-grabber.png" alt="Stream Grabber" width="220" /><br />
      <sub><strong>Stream Grabber</strong></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="screenshots/download-prompt.png" alt="Download Prompt" width="220" /><br />
      <sub><strong>Download Prompt</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/youtube-browsing.png" alt="YouTube Browsing" width="220" /><br />
      <sub><strong>YouTube Browsing</strong></sub>
    </td>
    <td align="center" width="33%">
      <img src="screenshots/sync-settings.png" alt="Sync Settings" width="220" /><br />
      <sub><strong>Account &amp; Sync</strong></sub>
    </td>
  </tr>
</table>

## What's New

- **YouTube Search Posters & Autoplay-Next:** Search result posters default to **100% full width** with a toggleable compact (65%) option under **Settings → Video/Media Grabber → YouTube Playback & Layout**, alongside smart autoplay-next media on watch pages (with ad, loop, Shorts, and background-transition guards).
- **3:2 Tool Menu & Toolbar Tiles:** Resized customizable tool grid tiles to a cleaner **3:2 aspect ratio** with accessible `48dp` touch targets and descriptive TalkBack labels for the add/remove badges.
- **RAM, CPU & GPU Optimizations:** Wallpaper bitmap caches now trim automatically on system memory pressure with accurate byte tracking, opaque built-in gradient wallpapers render in dithered `RGB_565` (50% less bitmap RAM), the Home pill blur backdrop respects the theme blur setting (skipping GPU blur in Lite/low-RAM modes), and unused screenshot/helper code has been removed.
- **Hardened Backup & WebView Bridge Security:** Switched Android backup and device-transfer rules to strict explicit allowlists (omitting credentials, site settings, sync, proxy, and WebView stores), added consistent trusted-origin checks across fallback WebView JavaScript bridges, and added safe debug-only exception logging.
- **Scroll-Stable Site Color Bars:** Webpage color picking uses document-relative header detection, semi-transparent background compositing, and CSS 8-digit hex (`#RRGGBBAA`) support so top and bottom bars stay stable during scroll.
- **Two-Stage Tab Preview Snapshots:** Captures an initial preview near completion (98–99%) and replaces it with a crisp final snapshot 1 second after reaching 100% load.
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
- **YouTube Filtering & Controls:** In-place response and player cleanup with a 2-row Shorts grid, configurable 100% full-width or compact search posters, optional autoplay-next media on watch pages, and safer mobile YouTube playback.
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
- **Custom Tool Menu & Toolbar:** Customize the Quick Tool Menu (3:2 tiles, accessible add/remove badges, and 50% opacity red/orange/blue/green blocker stat pills), bottom navigation bar, and animation speed/motion mode (Lite / Normal).

## Downloads & Releases

Signed release APKs are published automatically via GitHub Actions on the [Releases](https://github.com/vilSONkar/Browson-Browser/releases) page:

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

GitHub Actions release builds require these repository secrets: `KEYSTORE_BASE64`, `KEY_STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`. Version tags (`v*`) trigger signed multi-ABI releases automatically; pushes to `main`/`master` auto-bump the patch version and publish a release with `checksums.txt`.

## Project

- **Repository:** [vilSONkar/Browson-Browser](https://github.com/vilSONkar/Browson-Browser)
- **License:** See [LICENSE](LICENSE)
