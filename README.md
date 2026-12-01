# ⚡ Nox Store

**An autonomous, open-source Android App Store built with Kotlin, Jetpack Compose & Material 3.**

[![Download Latest APK](https://img.shields.io/badge/Download-Latest%20APK-7C5CFC?style=for-the-badge&logo=android)](https://github.com/shahin0964/Nox-Store/releases/latest/download/NoxStore-latest.apk)
[![Official Website](https://img.shields.io/badge/Website-nox--store--api.vercel.app-10B981?style=for-the-badge&logo=vercel)](https://nox-store-api.vercel.app)

---

## ✨ Features

- **Play Store–Style Experience:** Floating pill navigation, Featured & New Releases carousel (5-day spotlight), `NEW` corner badges, category filters, and typo-tolerant search with recent history.
- **F-Droid-Style Installation & Auto-Updates:** Uses Android `PackageInstaller` sessions with `PACKAGE_SOURCE_STORE`, `USER_ACTION_NOT_REQUIRED`, and `setRequestUpdateOwnership(true)` on Android 12–15 for seamless background updates.
- **Security & Reliability:** Automatic SHA-256 APK digest verification, HTTP Range download resume, live notification bar progress, and offline catalog caching.
- **Built-in Developer Studio:** Sign in with GitHub, inspect your repositories & README screenshots, customize your Developer Profile in **Settings → Developer**, and submit apps for store review.
- **Owner Admin Command Center:** Approve/reject community app submissions, manage registered developers (Verify, Badge Rank, Trusted Auto-Approve, Ban/Unban), moderate live apps, and broadcast Store Notice banners.
- **Theming & Localization:** System, Light, Dark, and pitch-black **AMOLED** themes, optional Material You dynamic colors, plus **English** & **বাংলা** (`values-bn`) support.

---

## 📥 Download & Install

1. Download the latest release APK: **[NoxStore-latest.apk](https://github.com/shahin0964/Nox-Store/releases/latest/download/NoxStore-latest.apk)** (or visit [nox-store-api.vercel.app](https://nox-store-api.vercel.app)).
2. Enable **Install unknown apps** when prompted.
3. Minimum Android version: **Android 8.0 (API 26)** • Target SDK: **Android 15 (API 35)**.

---

## 🏗️ Architecture

| Layer | Technology |
| :--- | :--- |
| **Android Client** | Kotlin, Jetpack Compose, Material 3, WorkManager, Coil, OkHttp |
| **Serverless API** | Vercel Serverless Functions (`backend/api/*`) |
| **Registry Storage** | GitHub-hosted JSON (`apps.json`, `pending_apps.json`, `developers.json`) |
| **Reviews (Optional)** | Local device storage by default, or Supabase ([`REVIEWS_SETUP.md`](REVIEWS_SETUP.md)) |

---

## 👨‍💻 Publishing Your App on Nox Store

1. Open **Nox Store** → tap the profile button (`N`) to open **Developer Studio**.
2. Sign in with your **GitHub** account.
3. Select a repository with a **GitHub Release** containing a `.apk` asset and tap **Inspect → Publish**.
4. Your submission enters the store review queue (`pending_apps.json`) and goes live for all users as soon as it is approved!

---

## 🛠️ Building from Source

```bash
git clone https://github.com/shahin0964/Nox-Store.git
cd Nox-Store
./gradlew :app:assembleRelease
```
