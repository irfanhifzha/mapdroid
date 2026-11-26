# mapdroid

Aplikasi peta Android sederhana dan ringan, ditenagai [MapLibre](https://maplibre.org).
Dibangun dengan Kotlin, Jetpack Compose, dan satu `MapView` MapLibre.

[![Rilis terbaru](https://img.shields.io/github/v/release/irfanhifzha/mapdroid?label=rilis&sort=semver)](https://github.com/irfanhifzha/mapdroid/releases/latest)
[![Unduh APK](https://img.shields.io/badge/unduh-APK-1e88e5)](https://github.com/irfanhifzha/mapdroid/releases/latest/download/mapdroid.apk)
[![Landing page](https://img.shields.io/badge/landing-page-1e88e5)](https://irfanhifzha.github.io/mapdroid/)

## Fitur

- Peta vektor MapLibre dengan gestur geser, cubit untuk zoom, dan rotasi.
- Tombol lokasi saya yang meminta izin hanya saat ditekan, lalu menampilkan titik biru.
- Kontrol zoom, reset utara, dan daftar tempat tersimpan.
- Tekan lama peta untuk menjatuhkan pin, melihat koordinat, menyalinnya, atau menyimpannya.
- Tempat tersimpan disimpan lokal di perangkat dan bisa dibuka lagi kapan saja.
- Banner offline saat perangkat tidak memiliki koneksi internet.
- Tema Material 3 mengikuti mode terang/gelap sistem.
- Gaya peta dapat diganti saat build lewat properti `mapStyleUrl`.

## Unduh

APK ditandatangani dan dipublikasikan otomatis ke
[GitHub Releases](https://github.com/irfanhifzha/mapdroid/releases/latest).
Tautan tetap untuk versi terbaru:

```
https://github.com/irfanhifzha/mapdroid/releases/latest/download/mapdroid.apk
```

Syarat: Android 7.0 (API 24) atau lebih baru, perangkat ARM (`arm64-v8a` atau `armeabi-v7a`).
Karena APK dipasang di luar Play Store, Android akan meminta izin "instal aplikasi tidak dikenal".

## Bangun dari sumber

Prasyarat: JDK 17 dan Android SDK (platform 36). Gradle wrapper sudah disertakan.

```bash
git clone https://github.com/irfanhifzha/mapdroid.git
cd mapdroid
./gradlew assembleDebug
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`.

Build rilis dengan versi dan gaya peta tertentu:

```bash
./gradlew assembleRelease \
  -PversionName=0.1.0 \
  -PversionCode=100 \
  -PmapStyleUrl="https://demotiles.maplibre.org/style.json"
```

Tanpa `mapStyleUrl`, aplikasi memakai `https://demotiles.maplibre.org/style.json`.
Build rilis mengaktifkan R8, resource shrinking, dan hanya menyertakan ABI ponsel
(`arm64-v8a`, `armeabi-v7a`).

## Signing

Build rilis dibaca dari environment variable berikut, dan hanya aktif jika
`KEYSTORE_PATH` diisi:

| Variabel | Isi |
| --- | --- |
| `KEYSTORE_PATH` | Path ke file keystore (`.jks`) |
| `KEYSTORE_PASSWORD` | Kata sandi keystore |
| `KEY_ALIAS` | Alias kunci |
| `KEY_PASSWORD` | Kata sandi kunci |

Jika tidak ada keystore, build tetap berjalan dengan signing debug agar APK bisa dipasang
untuk pengujian — tetapi tidak bisa dipakai sebagai pembaruan rilis resmi.

Di CI, `KEYSTORE_BASE64` (isi keystore yang di-encode base64) didekode ke `$RUNNER_TEMP`
dan variabel `KEYSTORE_PATH` diisi otomatis. Secret yang dipakai workflow:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Untuk build lokal, isi `keystore/keystore.properties` (tidak di-commit) lalu ekspor
variabelnya sebelum menjalankan Gradle.

> Simpan file keystore dan kata sandinya di tempat aman. Kunci yang hilang berarti
> pembaruan tidak bisa dipasang di atas versi sebelumnya.

## Workflow rilis

`.github/workflows/android-release.yml` berjalan pada setiap push ke `main`:

1. Menghitung versi dari tag terakhir dan pesan commit (Conventional Commits):
   `feat:` menaikkan minor, `fix:`/lainnya menaikkan patch, dan `!` atau
   `BREAKING CHANGE:` menaikkan major.
   `versionCode = major * 10000 + minor * 100 + patch`.
2. Berhenti jika commit terakhir sudah bertag.
3. Build APK rilis dengan JDK 17, lalu menyalinnya menjadi `mapdroid-v<versi>.apk`
   (misalnya `mapdroid-v0.3.0.apk`) agar versi mudah dikenali, plus alias `mapdroid.apk`
   untuk tautan unduhan versi terbaru.
4. Membuat tag `v<versi>` dan GitHub Release berisi kedua file APK tersebut.

Workflow juga bisa dijalankan manual lewat **Actions → Release APK → Run workflow**.

## Landing page

`.github/workflows/pages.yml` men-deploy folder `site/` ke GitHub Pages setiap kali
ada perubahan di `site/`. Halaman memakai [CrootJS](https://github.com/crootjs/lib) 0.0.42
yang dimuat dari jsDelivr dengan Subresource Integrity, dan mengambil info rilis terbaru
dari GitHub API. Tombol unduh tetap berfungsi tanpa JavaScript karena mengarah langsung
ke aset `mapdroid.apk`.

Struktur:

```
site/
├── index.html
├── 404.html
├── styles.css
├── robots.txt
├── sitemap.xml
├── assets/        # ikon dan gambar pratinjau sosial
└── js/            # import map (SRI) + logika halaman
```

## Struktur proyek

```
app/src/main/java/com/example/mapdroid/
├── MainActivity.kt              # host Compose + penerusan lifecycle ke MapView
├── MainViewModel.kt             # state UI tunggal
├── data/SavedPlaces.kt          # model pin + penyimpanan SharedPreferences
├── map/MapController.kt         # pembuatan, kontrol, layer, dan pin MapView
├── location/LocationProvider.kt # Fused Location + pembaruan titik biru
├── util/NetworkMonitor.kt       # deteksi offline lewat ConnectivityManager
└── ui/
    ├── MapScreen.kt             # layar Compose, sheet, dan kontrol overlay
    ├── MapUiState.kt            # model state
    └── theme/Theme.kt           # tema Material 3
```

## Lisensi

[GPL-3.0](LICENSE). Peta dan gaya default disediakan oleh MapLibre demotiles;
untuk produksi, gunakan penyedia gaya/tile Anda sendiri dan patuhi ketentuan layanannya.
