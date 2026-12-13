# Credits

CHF Player adalah proyek open-source komunitas yang dibuat di atas
pencapaian banyak proyek lain. Terima kasih kepada semua kontributor dan
maintainer proyek-proyek di bawah ini.

- **Maintainer:** CHF Player contributors (`@chihafuyu`)
- **Kontributor:** semua orang yang pernah berkontribusi code, laporan bug,
  dan saran fitur — lihat tab *Contributors* di GitHub.

## Dependensi runtime

Semua dependensi runtime di bawah berlisensi **Apache License 2.0** kecuali
disebutkan lain.

| Komponen | Lisensi | Sumber |
|---|---|---|
| Kotlin & Kotlinx Serialization | Apache-2.0 | https://github.com/JetBrains/kotlin — https://github.com/Kotlin/kotlinx.serialization |
| Kotlinx Coroutines | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines |
| AndroidX (Jetpack Compose, Material 3, Navigation, Lifecycle, DataStore, dsb.) | Apache-2.0 | https://github.com/androidx/androidx |
| Material Icons | Apache-2.0 | https://github.com/google/material-design-icons |
| AndroidX Media3 (ExoPlayer) | Apache-2.0 | https://github.com/androidx/media |
| Coil 3 (image loading) | Apache-2.0 | https://github.com/coil-kt/coil |
| OkHttp | Apache-2.0 | https://github.com/square/okhttp |

Toolchain build-time (tidak didistribusikan ulang di dalam APK):
Gradle, Android Gradle Plugin, dan Kotlin Gradle Plugin — Apache-2.0.

## Data & layanan pihak ketiga

- **TMDB** — metadata film/series dan gambar poster berasal dari TMDB API
  (melalui API pihak ketiga). <br>
  *“This product uses the TMDB API but is not endorsed or certified by TMDB.”* <br>
  Gambar poster adalah © milik pemiliknya masing-masing dan diambil oleh
  aplikasi pada saat runtime; tidak ada gambar yang disimpan di repositori ini.
- **frameXTV API** (`api.framextv.*`) — API pihak ketiga tidak resmi yang
  tidak berafiliasi dengan proyek ini. Ketersediaan dan isi layanannya berada
  di luar kendali maintainer.
- **Android / Google** — merek Android dan Google adalah milik Google LLC.
  Proyek ini tidak didukung atau disponsori oleh Google.

## Lisensi proyek

Kode sumber CHF Player dilisensikan di bawah **GNU General Public License
v3.0** — lihat [LICENSE](LICENSE) untuk teks lengkap dan
[DISCLAIMER.md](DISCLAIMER.md) untuk kebijakan hak cipta proyek.
