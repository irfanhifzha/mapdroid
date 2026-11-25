# mapdroid — Implementation Plan

Android map app built on [MapLibre](https://maplibre.org), plus a static landing page hosted on GitHub Pages and a CI pipeline that tags, builds, and releases the APK automatically.

This plan is deliberately scoped to a **small, fast, single-module app**. No multi-module architecture, no DI framework, no navigation library unless a second screen is actually added.

---

## 1. Goals & Scope

### MVP features (v1.0.0)

| # | Feature | Notes |
|---|---------|-------|
| 1 | Full-screen vector map | MapLibre Native SDK, online style (no API key required for the demo style; user-supplied key for production styles) |
| 2 | Pan / zoom / rotate / tilt gestures | Provided by SDK, no custom code |
| 3 | "My location" button | Runtime permission flow + one-shot/follow location |
| 4 | Zoom in / out + reset-north controls | Compose overlay, no third-party UI libs |
| 5 | Attribution & logo compliance | Required by MapLibre/OSM |
| 6 | Loading + error state for tiles | Simple overlay |

### Explicitly out of scope for v1

Offline map packs, search/geocoding, routing, markers/favorites, user accounts, multiple screens, tablet-specific layouts, localization beyond `en` + `id`.

These are listed in §11 as v2 candidates so the architecture leaves room for them without paying for them now.

---

## 2. Architecture

### Style: single-module MVVM + unidirectional data flow

```
app/
└── com.example.mapdroid
    ├── MainActivity.kt            # single activity, edge-to-edge, hosts Compose
    ├── ui/
    │   ├── MapScreen.kt           # MapView via AndroidView, controls overlay
    │   ├── MapUiState.kt          # immutable state exposed to Compose
    │   └── theme/                 # Material3 theme, colors, type
    ├── map/
    │   ├── MapController.kt       # owns MapLibreMap lifecycle + camera ops
    │   └── MapStyle.kt            # style URL constants / style selection
    ├── location/
    │   └── LocationProvider.kt    # permission check + location flow
    └── util/
        └── Extensions.kt
```

**Layer responsibilities**

| Layer | Owns | Must not |
|-------|------|----------|
| `ui` | Rendering, user intent, permission rationale UI | Touch `MapLibreMap` or `LocationManager` directly |
| `map` | MapView lifecycle (`onCreate`/`onStart`/`onResume`/`onPause`/`onStop`/`onLowMemory`/`onDestroy`), camera state, style loading callbacks | Contain Compose code |
| `location` | Permission state, last-known + updates, exposing a `Flow<LatLng?>` | Move the camera |
| `MainViewModel` | Combines location + UI intents into `MapUiState` | Hold Android `Context` beyond `AndroidViewModel` |

**Why MVVM here:** the only real state is camera + location + permission. A ViewModel lets the map state survive configuration changes without re-creating the map, and keeps `MapScreen` a pure function of state.

**Data flow**

```
User gesture ──► MapLibreMap (native, internal state)
LocationProvider ──► Flow<LatLng> ──► MainViewModel ──► MapUiState ──► MapScreen
User taps "locate" ──► MainViewModel.requestLocate() ──► ui event ──► MapController.animateTo()
```

State is a single `data class MapUiState(isLoading, isFollowingUser, hasLocationPermission, lastKnownLocation, error)`. One state object, one `collectAsStateWithLifecycle()`, no event bus.

### Lifecycle handling (the part people get wrong)

`MapView` is a native `View` holding a GL surface. Compose must not recreate it on recomposition. Rules:

1. Create `MapView` once in the ViewModel/remembered holder, not inside a composable body.
2. Wrap in `AndroidView(factory = { mapView }, ...)`.
3. Forward **all** lifecycle callbacks from `MainActivity` (or a `DefaultLifecycleObserver`) into `MapView`. Skipping `onLowMemory`/`onDestroy` leaks the GL surface and native renderer.
4. `onSaveInstanceState` for the map is optional for v1 — on config change we keep the map instance instead of restoring it.

---

## 3. Tech Stack & Libraries

Pin every version in `gradle/libs.versions.toml` (version catalog). Do not use dynamic versions (`+`).

| Concern | Choice | Why |
|---------|--------|-----|
| Language | Kotlin (latest stable supported by AGP) | Standard, concise |
| UI | **Jetpack Compose** + Material3 | Overlay controls with no XML, no extra UI lib |
| Map | `org.maplibre.gl:android-sdk` (latest stable 11.x) | The requested engine; vector tiles, gestures, Compose-hostable via `AndroidView` |
| Map style | MapLibre demo style for dev; MapTiler / Stadia / self-hosted for release | Demo style needs no key; production needs a key injected at build time |
| Architecture | `androidx.lifecycle:lifecycle-viewmodel-compose`, `lifecycle-runtime-compose` | ViewModel + `collectAsStateWithLifecycle()` |
| Async | Kotlin Coroutines + `Flow` (already pulled in by lifecycle) | No RxJava, no extra dep |
| Location | `com.google.android.gms:play-services-location` (FusedLocationProvider) **or** platform `LocationManager` | Fused is more accurate/battery-friendly; platform avoids Play Services dependency. **Default: Fused**, gated behind a `USE_PLAY_SERVICES_LOCATION` flag in case a Play-Services-free build is wanted |
| Permissions | `androidx.activity:activity-compose` (`rememberLauncherForActivityResult`) | No Permissions library needed |
| Serialization | none in v1 | Nothing to parse client-side |
| Networking | none in v1 | SDK fetches tiles |
| DI | **none** (manual construction) | Fewer than 5 objects; Hilt is not worth the build time |
| Testing | JUnit4 + `kotlinx-coroutines-test` for pure logic; Compose UI test only if a screen grows logic | Keep it small |
| Build | AGP + Gradle KTS, R8 minified release, resource shrinking | Small APK |

**Deliberately not included:** Retrofit/Ktor, Room, Hilt/Koin, Navigation-Compose, Coil, Accompanist, Firebase. Add only when a feature requires them.

### 3.1 Landing page stack

| Concern | Choice | Why |
|---------|--------|-----|
| Framework | **CrootJS** (`crootjs/lib`, pinned version via jsDelivr) | Vanilla ES6+ modules, no npm, no bundler, no build step; includes a small CSS framework and DOM/API helpers |
| Styling | `croot.css` + `site/styles.css` brand overrides | ~2 KB gzipped base, layout utilities and dark mode included |
| JS | `type="module"`, `api.js` + `element.js` (+ `toast.js`) | Follows CrootJS conventions; no dependency tree beyond the pinned modules |
| Hosting | GitHub Pages via `actions/deploy-pages` | Free, static, no server code |
| Build | none | The source folder *is* the deploy artifact |

---

## 4. Repository Layout

```
mapdroid/
├── .github/workflows/
│   ├── android-release.yml     # tag + build + release with APK
│   └── pages.yml               # deploy static landing page
├── app/
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/example/mapdroid/...
│   │   └── res/                # launcher icon, strings, themes
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── gradle/libs.versions.toml
├── site/                       # CrootJS landing page (deployed as Pages artifact)
│   ├── index.html
│   ├── styles.css              # brand overrides on croot.css
│   ├── js/
│   │   ├── app.js              # type="module", CrootJS imports
│   │   └── integrity.js        # classic script, SRI import map (optional)
│   ├── assets/                 # icon, screenshots, favicon.ico, og-image.png
│   ├── robots.txt
│   ├── sitemap.xml
│   └── 404.html
├── build.gradle.kts
├── settings.gradle.kts
├── README.md
└── PLAN.md
```

> **Landing page location:** README says "disini (index.html)". Two options — root `index.html`, or `site/`. **Recommended: `site/`** so Android sources and the web artifact never mix, and `pages.yml` uploads only `site/`. If a root `index.html` is required by an existing link, add a 3-line redirect at the root.

---

## 5. Android App — Implementation Detail

### 5.1 Manifest

```xml
<uses-permission android:name="android.permission.INTERNET"/>
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION"/>
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"/>
```

- `MainActivity`: `android:exported="true"`, single task, `configChanges` **not** used (let Compose handle rotation; map instance is retained in the ViewModel).
- `minSdk 24`, `targetSdk` = latest stable. MapLibre 11.x requires minSdk 21+; 24 is a safe, modern floor and keeps install size smaller.

### 5.2 Map setup

1. `MapView(context)` created in `MainViewModel` (via `AndroidViewModel`) — survives rotation.
2. `getMapAsync` → on ready:
   - `setStyle(styleUrl, Style.OnStyleLoaded { ... })`
   - enable `uiSettings`: rotate, tilt, zoom gestures; compass enabled; logo + attribution left **visible** (license requirement).
   - restore camera from a single `CameraPosition` field (saved in ViewModel, not disk).
3. Style URL comes from `BuildConfig.MAP_STYLE_URL`, defaulting to the MapLibre demo style:

   ```kotlin
   buildConfigField("String", "MAP_STYLE_URL", "\"${providers.gradleProperty("mapStyleUrl").orElse("https://demotiles.maplibre.org/style.json").get()}\"")
   ```

   Release builds read `MAP_STYLE_URL` from a GitHub Actions secret so no key ends up in git. If the style needs an API key in its URL, document key-restriction guidance in the README (keys in client apps are public by definition).

### 5.3 Location flow

1. Tap locate → if permission granted, `LocationProvider.getCurrentLocation()` → camera `animateTo(target, zoom 15, tilt 0)` and set `isFollowingUser = true`.
2. If not granted → show rationale, `rememberLauncherForActivityResult(RequestMultiplePermissions)`.
3. Denied permanently → snackbar with "Open settings" intent.
4. Following mode: subscribe to `LocationCallback` at `PRIORITY_BALANCED_POWER_ACCURACY`; any user pan gesture disables following (listen to `addOnCameraMoveStartedListener` with reason `REASON_API_GESTURE`).
5. Always remove location updates in `onPause` / `onCleared()`.

Use a small blue dot drawn as a `SymbolLayer`/`CircleLayer` on a GeoJson source — avoids pulling in a separate location-plugin dependency.

### 5.4 Performance & APK size

| Technique | Impact |
|-----------|--------|
| R8 + `isShrinkResources = true` | Removes unused Compose/Play Services code |
| `abiFilters` for `arm64-v8a` + `armeabi-v7a` only | MapLibre ships native libs; x86/x86_64 only needed for emulators |
| App Bundle for Play, APK for GitHub release | APK is what the landing page links to; bundle if Play is ever used |
| No baseline profile in v1 | Add later if cold start is measured > 1.5 s |
| MapLibre tile cache left at defaults | Disk cache is already efficient; do not tune blindly |
| One Compose state object, `collectAsStateWithLifecycle` | Avoids recomposition storms from separate state flows |
| No `MapView` recreation | GL surface reuse is the single biggest win |

**Measure, don't assume:** record cold-start (`adb shell am start -W`) and release APK size before/after R8 and ABI filtering; put the numbers in the PR description.

### 5.5 Signing

Release APK must be signed with a stable keystore, or existing installs cannot update.

- Generate a keystore once, base64 it, store as secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
- `app/build.gradle.kts` reads those from env vars; local builds fall back to debug signing.
- Add `*.jks`, `*.keystore`, `keystore.properties` to `.gitignore`.

---

## 6. CI/CD — Auto Tag, Build, Release

### 6.1 Versioning strategy

Use **Conventional Commits** → semantic version bump computed from commits since the last tag:

| Commit prefix | Bump |
|---------------|------|
| `fix:` | patch |
| `feat:` | minor |
| `feat!:` / `BREAKING CHANGE:` | major |
| `chore:`, `docs:`, `ci:` | no release |

This is what "auto tag and release on push" should mean — otherwise every docs commit makes a release. If literal "every push = new tag" is wanted, replace the version step with an incrementing `run_number`-based build number; note it in the workflow comment so it is a conscious choice.

`versionName` = the tag (e.g. `1.2.0`), `versionCode` = `major*10000 + minor*100 + patch` (readable, monotonic).

### 6.2 `android-release.yml`

Trigger: `push` to `main`, plus `workflow_dispatch`.

Steps:
1. Checkout with `fetch-depth: 0` (needed to see tags/commit history).
2. Set up JDK 17 + Gradle cache (`gradle/actions/setup-gradle`).
3. Compute next version from commits; if no release-worthy commit → exit gracefully (no tag, no release).
4. Decode keystore from secret into `$RUNNER_TEMP`.
5. `./gradlew assembleRelease` with `-PversionName=… -PversionCode=…` and the map style property.
6. Rename artifact deterministically: `mapdroid-<version>.apk`.
7. Create tag + GitHub Release via `softprops/action-gh-release` (or `gh release create`), attaching the APK, with generated release notes.
8. Summary step printing the APK size and download URL.

Required secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, `MAP_STYLE_URL` (optional).
Required permission: `contents: write`.

### 6.3 `pages.yml`

Trigger: `push` to `main` (paths: `site/**`) + `workflow_dispatch`.

Steps: checkout → `actions/configure-pages` → `actions/upload-pages-artifact` with `path: site` → `actions/deploy-pages`. Permissions: `pages: write`, `id-token: write`. Environment: `github-pages`.

No build step: the page is plain HTML/CSS/JS, so Pages serves static files directly. CrootJS modules come from jsDelivr at a pinned version, so CI needs no `npm install` either. If the optional scheduled CrootJS version-bump workflow is adopted, it opens a PR separately and `pages.yml` simply redeploys on merge.

---

## 7. Landing Page (`site/`)

Built with **CrootJS** ([docs](https://croot.js.org/docs/en/), `crootjs/lib`) — README's "croot.js" refers to this library. It is vanilla ES6+ modules served from jsDelivr, with no npm, no bundler, and no build step. That fits GitHub Pages exactly — the deployed artifact is the source.

### 7.1 Structure

```
site/
├── index.html      # semantic sections, meta + OG tags
├── styles.css      # brand layer on top of croot.css (CSS variables)
├── js/
│   ├── app.js      # type="module", imports CrootJS + page logic
│   └── integrity.js# classic script: import map with SRI hashes (optional)
├── assets/         # app icon, 2–3 screenshots, favicon.ico, og-image.png
├── robots.txt
├── sitemap.xml
└── 404.html
```

CrootJS's coding conventions are mandatory and also just good practice: HTML, CSS and JS in separate files; JS loaded with `type="module"`; no inline `<style>`/`<script>`; no `onclick` or `style=""` attributes. Handlers are attached in `js/app.js` (via `element.js`'s `onClick` or plain `addEventListener`).

### 7.2 CrootJS modules and import policy

| Module | Use |
|--------|-----|
| `croot.css` | Base framework (~2 KB gzipped): typography, `.container`, `.stack`, `.grid`, cards, badges, alerts, dark mode, theming via CSS variables. `styles.css` only overrides brand tokens. |
| `api.js` | `getJSON` for the GitHub "latest release" endpoint, with timeout and ETag cache. |
| `element.js` | `setInner`, `onClick`, `getValue` for the version badge, download button, and FAQ/accordion wiring. |
| `toast.js` | Non-blocking message if the release fetch fails, before falling back. |
| `map.js` + `mapcontrol.js` *(optional)* | A small live OSM demo map on the page (`createMap`, `addLocateButton`, `setBasemap`); needs no API key and demos the product. **Opt-in only** — the first thing to cut if it eats the performance budget. |

Rules from the CrootJS docs that are easy to get wrong:

1. **Pin a version** in every import, e.g. `https://cdn.jsdelivr.net/gh/crootjs/lib@0.0.42/api.min.js` — never `@main`, never a SHA. At implementation time take the latest from `https://croot.js.org/lib/version.json`.
2. **Use `.min.js` for every import on the page.** Mixing `.min.js` and `.js` for the same module loads it twice, each copy with its own state.
3. `api.min.js` imports `storage.min.js`; add `<link rel="modulepreload">` for both so the dependency downloads in parallel instead of after a round trip.
4. For SRI, put `integrity` on each `modulepreload` and install an import map with the hashes (generated by the docs' helper / `bump-pins.py`). Link `croot.css`, **not** `croot.min.css` — the minified CSS is generated by jsDelivr and has no stable hash.
5. To bump versions later, run `python3 bump-pins.py latest .` in `site/`; it rewrites versions and hashes everywhere. The optional scheduled PR workflow from the docs can be copied in only if automatic bumps are wanted.
6. All paths relative, because Pages serves the site from `https://<user>.github.io/<repo>/`.

Local dev needs a static server (ES modules do not load from `file://`): `python3 -m http.server` inside `site/`.

### 7.3 Page sections

1. **Hero** — app name, one-line pitch, primary "Download APK" button, version + size + release date, screenshot.
2. **Features** — 4–6 cards (vector map, fast/smooth, locate-me, light footprint, open source).
3. **Screenshot gallery** — 2–3 images, lazy-loaded (`loading="lazy"`, explicit `width`/`height` to prevent layout shift).
4. **Installation guide** — numbered steps: download APK → allow "install unknown apps" → open → grant location. Include the "Play Protect may warn because the app is sideloaded" note.
5. **Requirements** — Android 7.0+ (API 24), ~XX MB storage, internet for tiles.
6. **Footer** — license, GitHub repo link, MapLibre/OSM attribution.

### 7.4 Latest-release resolution (no API key, no rate-limit traps)

Two-tier strategy:

1. **Primary:** `getJSON` from `api.js` against `https://api.github.com/repos/<owner>/<repo>/releases/latest`. Unauthenticated is fine (60 requests/hour per IP). Read `tag_name`, the APK asset size, `published_at`, and the asset's `browser_download_url`; one request per page load, cached in memory.
2. **Fallback that needs no JS:** the download button is a real anchor to

   ```
   https://github.com/<owner>/<repo>/releases/latest/download/mapdroid-latest.apk
   ```

   The release workflow uploads that alias asset, so the link always resolves to the newest build even if JS fails, the API is rate-limited, or scripts are blocked. JS only enhances the button with version/size text.

**Adopt the `mapdroid-latest.apk` alias — it is the most robust detail of the page.**

### 7.5 SEO and GitHub Pages essentials

Required files, all inside `site/`:

- `robots.txt` — allow everything, point to the sitemap at the full Pages URL.
- `sitemap.xml` — one `<url>` entry for the landing page with `lastmod`; update it when page content changes.
- `favicon.ico` — committed as a real file, not only a `<link>` to a missing asset.
- `404.html` — branded, with a link back to the page and to the download. Pages has no server routing, so this is what a bad subpath shows.
- `assets/og-image.png` — 1200×630, referenced by **absolute** URL in the OG/Twitter tags (relative URLs break social previews).

In `<head>`: `<html lang="en">` (or `id` if the copy is Indonesian), charset, viewport, `title`, `meta description`, `meta keywords`, `theme-color`, and `og:title` / `og:description` / `og:image` / `og:url` / `og:type=website` plus `twitter:card=summary_large_image` and its title/description/image. WhatsApp and other link previews depend on these being absolute and the image being publicly reachable.

Also in `<head>`: the `croot.css` link, `modulepreload` for every imported CrootJS module, and `<script type="module" src="js/app.js">`. No `.nojekyll` is needed — `upload-pages-artifact` publishes the folder as-is with no Jekyll build.

### 7.6 Page performance

- No web fonts, no analytics, no icon font — the handful of icons are inline SVG in the HTML.
- `croot.css` is small; one `styles.css` on top is fine, no critical-CSS inlining.
- Images: WebP/PNG, ≤ 200 KB each, explicit `width`/`height`, `loading="lazy"` below the fold.
- Budget: `api` + `element` on the critical path (`storage` as a dependency), ≤ 120 KB JS gzipped, LCP < 2.5 s on mobile. The optional map demo is loaded with a dynamic `import()` on intersection, or dropped.
- Target: Lighthouse mobile ≥ 95 performance, 100 accessibility / best-practices / SEO. Verify once before launch.

---

## 8. Testing & Verification

Keep it proportional.

| Area | Check |
|------|-------|
| Map | Manual: gestures, rotate/tilt, attribution visible, style loads, airplane mode shows error state not a crash |
| Location | Manual: grant, deny, deny-permanently → settings path, follow-mode cancels on pan |
| Lifecycle | Rotate on map screen, background/foreground, low-memory simulation; verify no GL surface errors in logcat |
| Release APK | Install from the GitHub Release URL on a clean device/emulator; verify signing, version name, download size |
| CI | Push a docs commit (no release) and a `fix:` commit (release) to confirm the versioning rule |
| Landing page | Deployed URL loads, download button resolves to the newest APK, page works with JS disabled (fallback link), Lighthouse run |

Unit tests only for pure logic (version calculation in CI is a script, not app code). No instrumentation test suite in v1.

---

## 9. Milestones

Each milestone ends in something demonstrable.

**M1 — Skeleton app (0.1.0)**
- Gradle project, Compose, version catalog, theme, launcher icon.
- Full-screen MapLibre map with demo style, lifecycle callbacks wired.
- Verify: map renders, gestures work, rotation keeps camera.

**M2 — Controls & location (0.2.0)**
- Overlay controls (zoom in/out, compass reset, locate).
- Permission flow, location dot layer, follow mode with gesture cancel.
- Verify: manual test matrix in §8.

**M3 — Release pipeline (0.3.0)**
- R8/shrink/ABI filters, signing config, version properties.
- `android-release.yml` with conventional-commit versioning, tag, release, APK + `mapdroid-latest.apk` alias.
- Verify: end-to-end release from a real push; install the produced APK.

**M4 — Landing page (1.0.0)**
- `site/` page on pinned CrootJS modules + `croot.css`, brand styles, screenshots, install guide.
- `releases/latest/download` fallback link, robots.txt, sitemap.xml, favicon.ico, 404.html, OG/Twitter meta.
- `pages.yml` deploy.
- Verify: Pages URL, Lighthouse, download works with JS off, link preview shows the image.

**M5 — Polish (1.0.1)**
- App icon/splash, strings externalized (`en`, `id`), error/loading states, README rewritten with screenshots + download badge.

---

## 10. Risks & Decisions

| Risk | Mitigation |
|------|-----------|
| MapLibre demo style is not for production (no SLA, limited zoom/data) | Swap `MAP_STYLE_URL` via secret; document free-tier options (MapTiler, Stadia, self-hosted tiles) |
| Third-party style keys are visible in the APK | It is unavoidable client-side; use per-app key restrictions and quotas; never commit keys |
| GitHub Pages + repo subpath breaks absolute asset paths | Use relative paths everywhere; test the deployed URL, not `file://` |
| Unauthenticated GitHub API rate limit | `releases/latest/download` fallback alias |
| CrootJS pinned-version drift or mixed `.js`/`.min.js` imports | Pin one version everywhere, `.min.js` only, add `modulepreload` + SRI, bump with `bump-pins.py` |
| Release on every push creates tag noise | Conventional-commit gate (explicit decision point in §6.1) |
| Play Services location adds ~size/weight and excludes de-Googled devices | Isolated in `LocationProvider`; platform `LocationManager` fallback can be swapped in one file |
| Unsigned/rotated keystore breaks updates | Keystore secrets stored once, never regenerated; document the consequence |

**Open questions to confirm during M1:**
1. Release trigger — conventional-commit gate (assumed) or a release on literally every push?
2. Production tile style provider / API key, or ship the demo style for now?
3. Exact package name and app display name (`com.example.mapdroid` / "mapdroid" assumed).
4. Landing page copy language — English or Indonesian?
5. Include the optional CrootJS live map demo on the landing page, or keep the page JS minimal?

---

## 11. Deferred (v2 candidates)

Offline region download, place search, long-press pins with local storage (Room), share location, dark map style switch, deep link `geo:` handling, baseline profile, Play Store (AAB) track. The layering in §2 allows each to be added without restructuring.
