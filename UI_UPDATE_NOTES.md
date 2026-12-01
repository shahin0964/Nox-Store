# Nox Store – UI/UX update (Play Store style)

## Bug fix: phone theme leaking into app icons
- `AppIcon` no longer loads icons via `PackageManager.getApplicationIcon()`.
  On Samsung/Xiaomi themes, icon packs and Android themed icons that call returns the
  phone-themed (recoloured) icon. Icons now always come from the catalog `iconUrl`,
  and Nox Store's own icon comes from its bundled `R.mipmap.ic_launcher`.
- Material You dynamic colours are now OFF by default (the app keeps its own purple
  brand palette instead of taking colours from the wallpaper). Users can still turn it
  on in Settings. Preference key moved to `dynamic_colors_v2` so it resets once.

## New design
- Refined colour palette (dark, AMOLED, light) + full Material 3 surface-container roles.
- Home: Featured carousel (banner image support via `bannerUrl`), "Recommended for you"
  row with large icon tiles, ranked "Top charts" list, better search/category results,
  friendly empty state, divider under the pinned header on scroll.
- Search bar: Play-style pill.
- Category chips: icons + smooth colour animation.
- App rows: bigger icons, verified badge, developer • category line, pill buttons
  (Install / Update / Open / progress) with tap-scale animation.
- Bottom navigation: Play-style animated pill indicator, 99+ badge.
- App detail: larger icon, brand-coloured developer, unified primary Install/Update button,
  tonal Open button, brand progress bar.

## Round 2
- Updates screen: big title + round refresh button, "Update all" pill with total size,
  expandable "What's new in vX" changelog under each update (Play style), friendly
  "You're all caught up" state. "Open" on installed apps now launches the app.
- Downloads screen: grouped into In progress / Failed / Completed, animated progress bar
  with %, Cancel / Install / Retry buttons, nicer empty state.
- Settings screen: grouped rounded cards, coloured icon badges, visual theme preview tiles,
  new "Check every 6h / 12h / 24h" picker, whole row tappable for switches.
- Bug fix: changing auto-update, Wi-Fi only or interval now re-schedules the background
  worker immediately (before, it only applied after restarting the app).
- New shared component: ui/components/ScreenHeader.kt

## Round 3
- Pull-to-refresh on Home and Updates (pull down to reload the catalog).
- Shimmer loading skeleton on Home while the catalog loads for the first time.
- APK SHA-256 verification (security):
  - New optional `sha256` field per app in `apps.json` (64-char lowercase hex).
  - For GitHub-release apps the hash is taken automatically from the release asset's
    `digest` (GitHub provides `sha256:...` for every uploaded asset).
  - After download the file is hashed; on mismatch it is deleted and NOT installed,
    and the user sees "Security check failed". Cached APKs are re-checked too.
  - Apps without a known hash keep working exactly as before.
- App detail page shows the `bannerUrl` as a Play-style feature graphic at the top.
  Screenshots gallery already appears when `screenshots` is filled in apps.json
  (or found in the repo README).

### apps.json example
```json
{
  "packageName": "com.example.app",
  "bannerUrl": "https://.../banner.jpg",
  "screenshots": ["https://.../1.png", "https://.../2.png"],
  "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
}
```
Get a hash on PC: `sha256sum app-release.apk` (Linux/Mac) or
`certutil -hashfile app-release.apk SHA256` (Windows).

## Round 4
- Wishlist: heart button on the app page; "Your wishlist" row on Home (saved on device).
- Search: recent searches list (tap search box), remove one / clear all, keyboard
  Search button, typo-tolerant search ("kibord" finds "Keyboard").
- Uninstall button on the app page (next to Open) for installed apps.
- Offline mode: last downloaded catalog is cached and shown instantly without internet.
- Download resume: Cancel now really stops the download and keeps the partial file;
  tapping Install/Retry continues from where it stopped (HTTP Range).
- Smooth screen transitions (slide/fade) and animated bottom bar show/hide.
- Tablet / landscape: Top charts & search results use 2 columns on wide screens.
- Bangla language: values-bn/strings.xml for navigation, Home, Updates, Downloads,
  Settings and the main buttons. App follows phone language; on Android 13+ there is a
  "Language" row in Settings to pick English/বাংলা just for Nox Store.
  (Developer Studio, Admin panel and parts of the app page are still English.)

## Round 5 – Ratings & reviews
- App page now has a Play-style "Ratings and reviews" block: average score, 5→1 star
  bars, "Rate this app" stars, write/edit review dialog (name + comment), review list
  with "See all".
- Works right away on-device. Fill `ReviewConfig.kt` with Supabase URL + anon key to
  make reviews online for everyone — full steps and SQL in REVIEWS_SETUP.md.

## Changed files
- ui/theme/Color.kt, Theme.kt, Type.kt
- ui/components/AppCard.kt, HeroBanner.kt, SearchBar.kt, CategoryChips.kt, SectionHeader.kt, PressScale.kt (new)
- ui/screens/HomeScreen.kt, MainScaffold.kt (bottom nav), AppDetailScreen.kt
- data/model/StoreSettings.kt, data/repository/SettingsRepository.kt
