# Nox Store — Update engine fix (Dec 2026)

## 1. Beta app bar bar download hoar bug — FIXED
**Karon:** GitHub tag `v1.0.12` theke versionCode `12` dhora hoto, kintu APK-er asol versionCode alada (jemon 1).
Install-er poro store bhabto "1 < 12 → update ache", ar auto-updater ekই APK bar bar download + install korto.

**Fix:**
- Tag theke ar versionCode banano hoy na (app + backend `api/apps.js` dui jaygay).
- Download-er por APK theke **asol versionCode / versionName / minSdk** pora hoy (`ReleaseTracker`), ar ei release-er jonno mone rakha hoy.
- **Loop guard:** APK-er code installed version-er shoman ba kom hole install skip kore "Up to date" dekhay.
- Version name compare `-beta2`, `-rc1` suffix ignore kore.
- Beta app GitHub **pre-release** theke-o APK paay (`/releases/latest` pre-release dekhay na).
- Ekই release 3 bar fail korle auto-update ar retry kore na (manual update kora jay).
- Beta warning dialog shudhu prothombar install-e ashe, update-e na.

## 2. Auto-update — sob Android version
| Android | Ki hoy |
|---|---|
| 12 – 16 | Background-e silent install (Nox Store theke install kora app-e) |
| 8 – 11 | Background-e download, tarpor "Tap to install" notification |
| minSdk-er niche | App/update skip, "Needs Android X" dekhay |

- Boro download-er jonno worker foreground-e chole (Android 14+ `dataSync` type manifest-e add kora).
- Network fail hole retry + exponential backoff.
- Nox Store nijeke **shobar sheshe** update kore (nijer update-e process restart hoy).
- Pull-to-refresh ekhon GitHub release-o sync kore.
- "Auto-update Beta apps" switch (Settings → Auto update).

## 3. Developer options (Settings → Developer options)
- Device / Android version / silent install support / install permission status
- Last auto-check time + result
- **Run update check now**, **Refresh catalog**, **Clear APK cache**, **Reset update detection**
- Installed apps diagnostics: installed code, asol APK code, **installer of record** (Nox Store ✓ hole silent update hobe), status, fail count
- Event log (last 80 event: check, install, skip, fail)
- "Show technical details": app page-e release track, real APK code, download URL, SHA-256

## 4. Security
- `InstallStatusReceiver` ekhon `exported="false"` (onno app fake install result pathate parbe na).
- CI ar notun signing key generate + commit korbe na (KEYSTORE_BASE64 secret use kore).

## 5. UI
- App page: sothik "Minimum Android" / "Target Android" label, "This device: Compatible / Not compatible", auto-update mode.
- Incompatible app install korte gele toast dekhay; Updates list-e incompatible update dekhay na.

## 6. Google Play style UI (round 2)
- **Bottom bar:** Games · Apps · Search · Updates (Material 3 NavigationBar, Play-er moto)
- **Top bar:** "Search for apps & games" pill + account avatar
- **Avatar → account card:** Manage apps & device, Downloads, Developer Studio, Settings
- **Tabs:** For you · Top charts · New · Categories
- **For you:** Featured cards, Recommended for you, New & updated, "Popular in <category>" row, Suggested for you
- **Top charts:** Top free / Trending / Top rated, number shoho list
- **Categories:** Google Play-er puro list — Apps-e 32ta, Games-e 17ta. Category-te click korle oi category-r app list
- **Search:** recent searches, "Browse apps / Browse games" category grid, typo-tolerant search
- **Theme:** Google Play palette (green #01875F, white/neutral light, #131314 dark, AMOLED black)
- Purono category naam (Development, Utilities...) automatically Play category-te map hoy (`PlayCategories.kt`)
- Game hishebe dekhate chaile app-er category Play game category dao (Action, Puzzle, Racing...) ba "Game Puzzle"
