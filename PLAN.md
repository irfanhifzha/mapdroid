# mapdroid — Overview & Direction

mapdroid is a small, focused Android map app built on [MapLibre](https://maplibre.org).
It shows one map, finds your position, and lets you keep places you care about — without
accounts, ads, analytics, or paid services. Around it sit a static landing page on GitHub
Pages and a CI pipeline that tags, builds, and publishes the APK automatically.

This document is no longer a step-by-step implementation plan. It describes what the app
can do today, the constraints that shape it, and where it could reasonably go next.

---

## 1. Idea

Most map apps are either heavy platforms (accounts, ads, social layers, routing suites) or
thin demos. mapdroid aims at the space between: a fast single-screen map that opens
instantly, respects battery and privacy, and works without a login.

**One sentence:** a pocket map that is small, native, and yours.

---

## 2. What it does today

| Capability | Detail |
|---|---|
| Full-screen vector map | MapLibre Native, pan / pinch-zoom / rotate / tilt |
| My location | Runtime permission only when requested, blue dot, follow mode that cancels on pan |
| Map controls | Zoom in/out, reset north, saved-places list |
| Long-press pins | Drop a temporary pin, see coordinates, copy them, or save the place |
| Saved places | Stored locally in `SharedPreferences`, listed in a sheet, tap to fly there, delete |
| Offline awareness | A banner appears when the device has no validated internet connection |
| Theme | Material 3 chrome follows the system light/dark setting |
| Distribution | GitHub Actions builds a signed release APK and publishes it with the landing page |

Deliberately **not** in the app: accounts, ads, analytics, telemetry, a second screen,
routing, place search, or a backend of any kind.

---

## 3. Constraints & principles

1. **MapLibre Native only.** The map engine is not replaceable; features are built on its
   APIs or on platform APIs.
2. **No paid services.** Free, keyless options only. A provider that requires a billing
   account is out of scope, even when it has a free tier.
3. **No new backend.** Anything that needs a server is either self-hosted by the user or
   skipped.
4. **Local-first state.** Saved places live on the device. No sync, no account.
5. **One screen.** Add a new screen only when the feature genuinely cannot live in the
   map or a bottom sheet.
6. **Small and fast.** No DI framework, no navigation library, no Room unless the data
   outgrows a simple list, no analytics SDK.

These constraints are what keep the APK small and the privacy story simple. They also
rule some features out — see §4.

---

## 4. Where it could go

### 4.1 Free and self-contained (no new service)

| Direction | What it adds | Effort |
|---|---|---|
| Measure distance / area | Tap points on the map, show the running distance or polygon area | Small |
| Share a place | Copy a `geo:` link or share coordinates through the Android share sheet | Small |
| Coordinate readout / scale bar | Show the map scale and the center coordinates | Small |
| Saved-place export / import | Write and read a small JSON file through the Storage Access Framework | Small–medium |
| Accuracy circle / heading | Draw the location accuracy radius and device heading | Small |
| Saved-place folders or tags | Group places locally; still no backend | Medium |
| Compass / scale improvements | Richer map chrome on top of MapLibre's UI settings | Small |

### 4.2 Free, but depends on a third-party map service

The only way to get more detail than the MapLibre demo style is to load a real style.
The free, keyless option that fits MapLibre is **OpenFreeMap** (`tiles.openfreemap.org`):
Liberty, Bright, Positron and Dark styles, no registration, no API key, no published
request cap. Caveats: donation-funded with no SLA, attribution required, data zoom around
z=14, and offline use limited to 3,000 tiles / 50 MB per download.

| Direction | Notes |
|---|---|
| Richer default basemap | Point `mapStyleUrl` at OpenFreeMap Liberty; no app code beyond config |
| Dark map that follows the system theme | Second style URL (`/styles/dark`) and a `setStyle()` on theme change |
| Style switcher | Light / dark / bright choices from the same free provider |

These are third-party services even when free, so they are opt-in decisions, not defaults.

### 4.3 Free only in name

| Direction | Why it is hard |
|---|---|
| Place search / geocoding | Public Nominatim/Photon are fair-use only (User-Agent, ~1 req/s, no heavy use); the honest free path is self-hosting a server |
| Turn-by-turn routing | Public OSRM/Valhalla demo servers are not for production; real routing is paid or self-hosted |
| Large offline regions | Tile storage and download UX grow quickly; provider terms cap mobile downloads |

These are listed so the trade-off is explicit. None of them fit the current constraints
without accepting operational work or a paid dependency.

---

## 5. Architecture snapshot

Single Android module, MVVM-ish, unidirectional data flow.

```
app/src/main/java/com/example/mapdroid/
├── MainActivity.kt              # Compose host + MapView lifecycle forwarding
├── MainViewModel.kt             # single UI state, intents, persistence glue
├── data/SavedPlaces.kt          # MapPin + SharedPreferences store
├── map/MapController.kt         # MapLibre lifecycle, camera, layers, pin hit-testing
├── location/LocationProvider.kt # Fused Location + permission checks
├── util/NetworkMonitor.kt       # ConnectivityManager-based offline state
└── ui/
    ├── MapScreen.kt             # map screen, sheets, overlay controls
    ├── MapUiState.kt            # immutable screen state
    └── theme/Theme.kt           # Material 3 light/dark scheme
```

- **State:** one `MapUiState` collected once with `collectAsStateWithLifecycle()`.
- **Pins:** drawn as MapLibre circle layers; taps are resolved with
  `queryRenderedFeatures` against the pin layers.
- **Persistence:** saved places are a JSON array in `SharedPreferences`, read once at
  startup. If the list ever needs queries, folders, or ordering, move to Room then.
- **Map view lifecycle:** Compose owns the `MapView`; `MainActivity` forwards every
  lifecycle callback. Map state that must survive rotation lives in the ViewModel.

---

## 6. Release & delivery

- **Versioning:** Conventional Commits drive the next semantic version from the last tag.
  `feat:` bumps minor, `fix:` bumps patch, `!` / `BREAKING CHANGE` bumps major.
  `versionCode = major * 10000 + minor * 100 + patch`.
- **Release assets:** each release carries `mapdroid-v<version>.apk` for version tracking
  plus a stable `mapdroid.apk` alias used by the site's
  `/releases/latest/download/mapdroid.apk` link.
- **Landing page:** plain HTML/CSS/JS in `site/`, deployed to GitHub Pages on changes.
  The download link works without JavaScript via the stable alias; JS only enriches the
  page with release metadata.
- **Signing:** release builds are signed from CI secrets; without them, a locally built
  release falls back to debug signing.

---

## 7. Open questions

1. Is the MapLibre demo style good enough, or should the app adopt OpenFreeMap (or another
   free, keyless style) as the default?
2. Should a dark map style follow the system theme, or is dark chrome enough?
3. Are saved places expected to sync across devices? If yes, the no-backend constraint
   needs revisiting; if no, export/import is the natural next step.
4. Is sharing a location a core use case, or a nice extra?
5. Would a second screen (saved places, settings, about) earn its keep, or do bottom
   sheets remain sufficient?
