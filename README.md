# CHF Player

Aplikasi streaming Android native (Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer)
untuk katalog frameXTV — **Android 10 (API 29) sampai Android 17 (API 37)**.

Just the player: beranda, pencarian, detail dengan pemilih season/episode,
streaming HLS dengan ganti server, subtitle multi-bahasa, PiP, riwayat tontonan
(resume otomatis), dan favorit. Semua data lokal, tanpa akun.

## Cara build

### Lewat GitHub Actions (disarankan)

1. Push repo ini ke GitHub (branch `main`).
2. Buka tab **Actions** → workflow **Build APK** akan jalan otomatis
   (unit test + `assembleDebug`).
3. Unduh artifact **`CHF-Player-debug-apk`** — isinya APK debug yang langsung
   bisa di-install di Android 10–17.

Workflow memakai action terbaru: `actions/checkout@v7`, `actions/setup-java@v6`,
`android-actions/setup-android@v4`, `actions/upload-artifact@v7`.

### Lokal

Syarat: **JDK 17+** dan **Android SDK platform 37.1** (`platforms;android-37.1`,
`build-tools;37.0.0`).

```bash
./gradlew testDebugUnitTest assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

> Build lokal di Windows: pastikan `local.properties` berisi `sdk.dir=<path SDK>`
> (file ini di-gitignore) atau set `ANDROID_HOME`/`ANDROID_SDK_ROOT`.

## Stack

| Komponen | Versi | Catatan |
|---|---|---|
| Gradle | 9.9.4 (wrapper) | |
| Android Gradle Plugin | 9.5.3 | Built-in Kotlin (plugin `kotlin-android` **tidak** dipakai) |
| Kotlin | 2.5.0 | Compose compiler + serialization plugin |
| Jetpack Compose BOM | 2026.12.00 | Material 3 |
| Media3 (ExoPlayer) | 1.11.1 | HLS + PlayerView |
| Coil 3 | 3.7.0 | Poster/backdrop |
| OkHttp | 5.5.1 | Networking + failover mirror |
| DataStore | 1.3.0 | Favorit & riwayat |

`minSdk = 29` (Android 10), `targetSdk = compileSdk = 37` (Android 17).

## API yang dipakai (frameXTV, tanpa API key)

Base movie/TV: `https://api.framextv.tech` — mirror lain: `.fun`, `.xyz`, `.pro`, `.cc`.
Base anime: `{base}/anime`. Client otomatis failover antar-mirror (persis webnya).

```
GET /api/home
GET /api/details?id={tmdbId}&type=movie|tv
GET /api/search?q={q}&type=movie|tv&page={n}
GET /api/stream?id={tmdbId}&type=movie|tv[&season=&episode=&provider=]
GET /anime/api/search?q={q}&page={n}&per_page=20
GET /anime/api/details?id={anilistId}
GET /anime/api/stream?id={anilistId}&episode={n}   -> headers {Referer, Origin} diteruskan ke player
```

Response stream: `{ provider, sources[] (HLS .m3u8), subtitles[], alternates[] }`.
Kalau provider default kosong, aplikasi otomatis mencoba `alternates` satu per satu.

## Struktur

```
app/src/main/java/com/chfplayer/app/
├── MainActivity.kt            # + PiP handling
├── CHFPlayerApplication.kt    # AppContainer (DI manual)
├── data/
│   ├── remote/                # DTOs + OkHttp client (failover mirror)
│   ├── repository/            # mapping DTO -> UI models, cache home
│   └── local/                 # DataStore: favorit + riwayat/resume
└── ui/
    ├── theme/  components/    # Material 3 dark theme, kartu poster, state UI
    ├── home/                  # hero carousel + rails + grid kategori
    ├── search/                # debounce search + paging (Film/Series/Anime)
    ├── detail/                # cast, season/episode picker, favorit, resume
    ├── player/                # ExoPlayer, ganti server/provider, PiP, fullscreen
    ├── library/               # Riwayat + Favorit
    └── navigation/            # NavHost + bottom bar
```

## Catatan

- API bersifat publik/tidak resmi dan bisa berubah; DTO dibuat lenient
  (semua field nullable, unknown key diabaikan) supaya perubahan kecil tidak crash.
- APK debug = untuk sideload/pengujian. Rilis Play Store bukan target
  (konten berlisensi pihak ketiga).
- Subtitle mengikuti yang tersedia dari API — untuk banyak judul movie,
  subtitle Bahasa Indonesia memang tidak selalu ada.

## Lisensi

[GNU GPL v3](LICENSE) — lihat file `LICENSE` untuk teks lengkapnya.
