# CHF Player

Aplikasi streaming Android native (Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer)
untuk katalog frameXTV — **Android 10 (API 29) sampai Android 17 (API 37)**.

Just the player: beranda, pencarian, detail dengan pemilih season/episode,
streaming HLS dengan ganti server, subtitle multi-bahasa, PiP, riwayat tontonan
(resume otomatis), dan favorit. Semua data lokal, tanpa akun.

## Cara build

### Lewat GitHub Releases (resmi)

Jalankan workflow **Release** manual dari tab Actions (Run workflow) — ini
satu-satunya cara APK dibuat; push ke `main`/`dev` tidak membangun aplikasi.
Kolom versi boleh dikosongkan (otomatis dihitung dari commit sejak tag
terakhir, dengan aturan yang sama seperti semantic-release):

```bash
git tag v1.0.0
git push origin v1.0.0
```

Workflow `release.yml` membuat **satu GitHub Release per versi** (tag
`v1.0.0`) yang berisi kedua varian APK:

| Varian | File |
|---|---|
| Release (publik) | `CHFPlayer_1.0.0_release_universal.apk` — signed bila secret signing dikonfigurasi |
| Debug (uji coba) | `CHFPlayer_1.0.0_debug_universal.apk` |

Format nama: `<Aplikasi>_<versi>_<debug|release>_<arch>.apk`. `<arch>` selalu
**universal** karena tidak ada ABI split — satu APK berisi native lib
`arm64-v8a`, `armeabi-v7a`, `x86`, dan `x86_64`, jadi jalan di semua perangkat
Android 10–17.

Setiap halaman rilis berisi changelog yang digenerate dari riwayat commit sejak
tag sebelumnya (dikelompokkan: Fitur Baru, Perbaikan, Dokumentasi, Build & CI),
tabel unduhan, dan file `SHA256SUMS.txt`.

#### Signing key (wajib agar APK release bisa di-install)

Buat sekali keystore lalu simpan sebagai GitHub Secrets repo
(Settings → Secrets and variables → Actions). **Jangan pernah commit file keystore**:

```bash
keytool -genkeypair -v -keystore chf-player-release.jks -alias chfplayer \
  -keyalg RSA -keysize 2048 -validity 9125
```

| Secret | Isi |
|---|---|
| `KEYSTORE_BASE64` | Base64 dari file `.jks` |
| `KEYSTORE_PASSWORD` | Password keystore |
| `KEY_ALIAS` | Alias kunci (mis. `chfplayer`) |
| `KEY_PASSWORD` | Password kunci |

Encode ke base64 di PowerShell (langsung ke clipboard):
`[Convert]::ToBase64String([IO.File]::ReadAllBytes("chf-player-release.jks")) | Set-Clipboard`

Paste seluruh isinya ke secret `KEYSTORE_BASE64` tanpa tambahan quotes/baris
lain. File yang di-encode harus file `.jks` biner aslinya (~beberapa KB;
kalau dibuka akan terlihat karakter acak) — bukan file teks/sertifikat hasil
export. Secret yang terpotong/duplikat akan gagal validasi keystore di CI
dengan pesan yang jelas.

Tanpa secret ini APK release tetap dibuat tapi **unsigned** (tidak bisa
di-install) dan workflow akan memberi warning. Workflow CI biasa
(`android.yml`) hanya menjalankan unit test + build check — APK tidak lagi
disimpan sebagai artifact.

### Lokal

Syarat: **JDK 17+** dan **Android SDK platform 37.1** (`platforms;android-37.1`,
`build-tools;37.0.0`).

```bash
./gradlew ktlintCheck testDebugUnitTest assembleDebug
./gradlew ktlintFormat   # auto-format kode Kotlin
yamllint .github         # lint YAML workflow (butuh: pip install yamllint)
pylint .github/scripts   # lint Python (butuh: pip install pylint)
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
| ktlint (plugin) | 15.0.1 | Lint & format Kotlin (`ktlintCheck` / `ktlintFormat`) |
| yamllint | 1.38.0 (CI) | Lint YAML di `.github` |
| pylint | 4.1.2 (CI) | Lint Python di `.github/scripts` |
| Python (scripts CI) | 3.15 | `.github/scripts` + tooling lokal; versi dipin di `.python-version` |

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

## Disclaimer, Kredit & Hak Cipta

CHF Player adalah client open-source untuk API pihak ketiga (frameXTV).
Repositori ini **tidak meng-host konten media apa pun** — tidak ada film,
episode, poster, atau subtitle yang disimpan di repo. Seluruh metadata dan
stream diambil aplikasi pada saat runtime dari layanan yang berada di luar
kendali maintainer.

Pernyataan non-afiliasi lengkap (termasuk TMDB), tanggung jawab pengguna,
dan proses pemberitahuan penghapusan DMCA untuk pemilik hak cipta ada di
[DISCLAIMER.md](DISCLAIMER.md). Kredit dependensi open-source dan atribusi
pihak ketiga ada di [CREDITS.md](CREDITS.md).

> This product uses the TMDB API but is not endorsed or certified by TMDB.

## Rilis otomatis (Semantic Release)

Versi ditentukan otomatis dari pesan commit (Conventional Commits) setiap
push ke `main` oleh semantic-release:

| Commit | Versi berikutnya | Contoh |
|---|---|---|
| `feat:` | minor | `1.1.0` |
| `fix:` / `perf:` | patch | `1.0.1` |
| `feat!:` / `BREAKING CHANGE:` | mayor | `2.0.0` |
| `docs:` / `chore:` / `ci:` / dll | tidak rilis | — |

Setelah tag + GitHub Release **draft** dibuat semantic-release, APK-nya
dibangun hanya saat workflow **Release** dijalankan manual (draft langsung
terbit begitu APK ter-upload) — push ke `main`/`dev` tidak pernah merakit
aplikasi. Format commit lengkap ada di [CONTRIBUTING.md](CONTRIBUTING.md).

> **Catatan setup:** workflow Semantic Release membutuhkan secret
> `SEMANTIC_RELEASE_TOKEN` — PAT dengan scope `repo` + `workflow`
> (token bawaan `GITHUB_TOKEN` ditolak GitHub saat push tag yang menyentuh
> file workflow). Buat di Settings → Developer settings → Personal access
> tokens, lalu simpan sebagai repository secret dengan nama tersebut.
