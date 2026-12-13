# Contributing

Terima kasih sudah tertarik berkontribusi! CHF Player adalah proyek
open-source (GPLv3) — kontribusi code, laporan bug, dan terjemahan sangat
dihargai.

## Setup lokal

Lihat bagian **Cara build** di [README.md](README.md). Singkatnya:
JDK 17+, Android SDK platform 37.1, lalu `./gradlew assembleDebug`.

## Konvensi commit (WAJIB untuk rilis otomatis)

Versi rilis ditentukan otomatis dari pesan commit mengikuti
[Semantic Versioning](https://semver.org) lewat *semantic-release*.
Gunakan format **Conventional Commits**:

```
<type>(<scope opsional>): <deskripsi singkat>

feat(player): tambah tombol lanjutkan di detail
fix(search): paging berhenti di halaman terakhir
```

| Awalan commit | Efek ke versi | Contoh |
|---|---|---|
| `feat:` | minor (`1.1.0`) | fitur baru |
| `fix:` / `perf:` | patch (`1.0.1`) | perbaikan bug / peningkatan performa |
| `feat!:` atau body `BREAKING CHANGE:` | mayor (`2.0.0`) | perubahan tidak kompatibel |
| `docs:`, `chore:`, `ci:`, `style:`, `test:`, `refactor:`, `build:` | tidak rilis | hanya perubahan non-fungsional |

Alur: push commit konvensional ke `main` → semantic-release membuat tag
`vX.Y.Z` + GitHub Release draft (belum terbit). APK hanya dibangun saat workflow
**Release** dijalankan manual dari tab Actions (lihat README) — push ke
`main`/`dev` tidak pernah membangun aplikasi.

## Pedoman kontribusi

- Satu PR/commit sebisa mungkin fokus pada satu perubahan.
- Sertakan tangkapan layar untuk perubahan UI.
- Pastikan `./gradlew testDebugUnitTest assembleDebug` hijau sebelum push.
- Jangan commit file kunci signing (`.jks`, `keystore.properties`) — sudah
  di-ignore di `.gitignore`, pastikan tetap begitu.
- Dengan berkontribusi, kamu menyetujui kodemu dilisensikan di bawah GPLv3
  yang sama dengan proyek ini.
