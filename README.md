<p align="center">
  <img src="https://raw.githubusercontent.com/Vilson1999/Browson-Browser/main/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Browson Browser logo" width="180" />
</p>

<h1 align="center">Browson Browser</h1>

<p align="center">
  A fast, lightweight, privacy-focused, and customizable native browser for Android.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-1.1.0-blue" alt="Version 1.1.0" />
  <img src="https://img.shields.io/badge/platform-Android%209%2B-green" alt="Android 9+" />
  <img src="https://img.shields.io/badge/language-Kotlin-purple" alt="Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%26%20M3%20Expressive-4285F4" alt="Jetpack Compose and Material 3 Expressive" />
</p>

## About

Browson is a native Android web browser developed by **Vilson Sonkar**. It combines everyday browsing tools, built-in ad blocking, DNS-over-HTTPS privacy controls, and smooth mobile video playback with a full **Jetpack Compose** interface and an optional **Material 3 Expressive** UI mode.

## App Details

| Detail | Value |
| --- | --- |
| App name | Browson |
| Application ID | `com.browson.vilson` |
| Version | 1.1.0 (version code 2) |
| Developer | Vilson Sonkar |
| Platform | Android 9.0 (API 28) – Android 16 (API 36) |
| Language | Kotlin |
| UI | Jetpack Compose & Material 3 (Expressive UI toggle) |
| Engine | Android System WebView |

## What's New in v1.1.0

- **New Package ID:** Updated application ID to `com.browson.vilson`.
- **Material 3 Expressive UI Toggle:** Switch between the default Jetpack Compose UI and Material 3 Expressive styling (expressive rounded shapes, bold typography, tonal cards, larger icon badges, dynamic colors, and a floating pill bottom toolbar) directly in **Settings → Appearance**.
- **Frosted-Glass App Icon:** Refined adaptive launcher icon with a frosted glass sheen, soft blur, smaller center chakra, and 20% tighter scaling across all densities.
- **Dynamic Address Bar & Loading Bar:** Address bar automatically matches website header/topbar (or logo/poster) colors, falling back to clean white/black. Includes a persistent 3dp loading bar with an animated multicolor glow while pages load.
- **Improved YouTube Experience:** Cleaner native mobile YouTube layout (edge-to-edge thumbnails, 2-column Shorts grid on Home, clean watch player layering) and faster video startup by optimizing ad-payload filtering in place.
- **Upgraded DNS Controls:** Streamlined **DNS** section with an On/Off toggle, built-in DoH providers, and support for multiple **Custom DNS** servers with a 3-dot Edit/Delete menu and live status indicators (loading spinner, green checkmark, or red X).
- **Webpage Zoom & Text Scaling:** Added 5% snap dots from **70% to 150%** (default **100%**) across Webpage Zoom, Text Font Size, and the quick in-browser Page Zoom bar.
- **Refined Tab Switcher & Menus:** Larger tab preview cards, top-right 3-dot tab menu, long-press drag-to-reorder and drag-to-group support, cleaner 3-dot browser menu, and matching bottom toolbar icon colors.
- **Download Manager Updates:** Cleaner Download Preferences showing your chosen folder location right above **Choose Folder**, plus reordered summary bar with file size before remaining time.
- **Smaller App Footprint:** Removed unused icon assets and compressed drawables, with R8 minification, resource shrinking, PNG crunching, and ABI splits enabled for release builds.

## Features

### Browsing & Tabs
- Fast tabbed browsing with back/forward navigation, pull-to-refresh, Find in Page, Page Zoom, and Incognito mode.
- Drag-to-reorder tabs, drag-to-group tabs, tab previews, and customizable toolbar tools.
- Reader mode, QR code scanner, and desktop site toggle.
- Dynamic site-colored address bar and clean reload behavior while editing URLs.

### Privacy, Security & Blocking
- Built-in ad, tracker, popup, and malware blocker.
- Dedicated YouTube ad blocker with fast in-place response filtering and media host preconnect hints.
- DNS-over-HTTPS (DoH) with On/Off toggle, built-in providers (Cloudflare, Google, Quad9), and multiple custom DNS servers with live reachability checks.
- Saved logins, optional biometric app lock, and private browsing cookie/storage isolation.

### Home Screen & Speed Dials
- Customizable speed dials and folders with drag-and-drop organization.
- Home screen wallpaper options, recent history, and quick bookmark access.

### Bookmarks, Downloads & History
- Save, edit, organize, import, and export bookmarks (JSON / HTML) with folder support.
- Download manager with Wi-Fi-only option, custom folder picker, pause/resume, delete, and live speed/size/ETA summary bar.
- Full browsing history management stored locally with Room.

### Appearance & Customization
- **Material Design UI** toggle in Settings to switch between **Default Compose UI** and **Material 3 Expressive**.
- System, Light, Dark, and AMOLED theme modes with custom colors and UI gradients.
- Custom search engines, animation controls, and toolbar customization.

## Build

Build the debug APK with the included Gradle wrapper:

```bash
./gradlew assembleDebug
```

Build compressed release APKs (`armeabi-v7a`, `arm64-v8a`, and `universal`):

```bash
./gradlew assembleRelease
```

Run unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Generated APKs are located under `app/build/outputs/apk/`.

## Project

- **Repository:** [Vilson1999/Browson-Browser](https://github.com/Vilson1999/Browson-Browser)
- **Application ID:** `com.browson.vilson`
