#!/usr/bin/env python3
"""Generate GitHub Release notes (public + debug) with a grouped changelog.

Reads VERSION, TAG, DEBUG_TAG, SIGNING_CONFIGURED, GITHUB_REPOSITORY and
GITHUB_SERVER_URL from the environment, reads dist/SHA256SUMS.txt and the
dist/*.apk assets, and writes notes-release.md and notes-debug.md.

Changelog entries come from `git log` since the previous vX.Y.Z tag and are
grouped by conventional-commit-style prefixes (feat/fix/docs/ci/build/...).
"""
import os
import re
import subprocess


def git(args):
    return subprocess.run(["git"] + args, capture_output=True, text=True).stdout


def size_mb(path):
    return f"{os.path.getsize(path) / 1024 / 1024:.1f} MB"


def main():
    version = os.environ["VERSION"]
    tag = os.environ["TAG"]
    debug_tag = os.environ["DEBUG_TAG"]
    repo = os.environ["GITHUB_REPOSITORY"]
    server = os.environ.get("GITHUB_SERVER_URL", "https://github.com")
    signed = os.environ.get("SIGNING_CONFIGURED", "false") == "true"
    release_apk = f"CHFPlayer_{version}_release_universal.apk"
    debug_apk = f"CHFPlayer_{version}_debug_universal.apk"
    release_url = f"{server}/{repo}/releases/tag/{tag}"
    debug_url = f"{server}/{repo}/releases/tag/{debug_tag}"

    hashes = {}
    with open("dist/SHA256SUMS.txt", encoding="utf-8") as fh:
        for line in fh:
            parts = line.split()
            if len(parts) >= 2:
                hashes[parts[1].lstrip("*")] = parts[0]

    all_tags = [t.strip() for t in git(["tag", "--sort=-creatordate"]).splitlines() if t.strip()]
    pattern = re.compile(r"^v\d+\.\d+\.\d+$")
    prev_tag = next((t for t in all_tags if t != tag and pattern.match(t)), "")

    log_range = f"{prev_tag}..HEAD" if prev_tag else "HEAD"
    subjects = git(["log", "--no-merges", "--pretty=format:%s", log_range]).splitlines()
    if not any(s.strip() for s in subjects):
        subjects = git(["log", "--no-merges", "-20", "--pretty=format:%s"]).splitlines()

    groups = {
        "Fitur Baru": [],
        "Perbaikan": [],
        "Dokumentasi": [],
        "Build & CI": [],
        "Lainnya": [],
    }
    for subject in subjects:
        s = subject.strip()
        if not s:
            continue
        low = s.lower()
        if low.startswith(("feat", "feature")):
            groups["Fitur Baru"].append(s)
        elif low.startswith("fix"):
            groups["Perbaikan"].append(s)
        elif low.startswith("docs"):
            groups["Dokumentasi"].append(s)
        elif low.startswith(("ci", "build")):
            groups["Build & CI"].append(s)
        else:
            groups["Lainnya"].append(s)

    icons = {
        "Fitur Baru": "✨",
        "Perbaikan": "🐛",
        "Dokumentasi": "📚",
        "Build & CI": "🔧",
        "Lainnya": "🧩",
    }
    changelog_parts = []
    for name in ["Fitur Baru", "Perbaikan", "Dokumentasi", "Build & CI", "Lainnya"]:
        items = groups[name]
        if items:
            changelog_parts.append(f"### {icons[name]} {name}\n")
            changelog_parts.extend(f"- {item}" for item in items)
            changelog_parts.append("")
    if not changelog_parts:
        changelog_parts = [f"- Rilis CHF Player v{version}.\n"]
    changelog = "\n".join(changelog_parts)

    compare_url = (
        f"{server}/{repo}/compare/{prev_tag}...{tag}"
        if prev_tag
        else f"{server}/{repo}/commits/{tag}"
    )
    signing_note = (
        "ditandatangani dengan kunci rilis resmi (R8 minified + resource shrink)"
        if signed
        else "⚠️ **UNSIGNED** — secret signing belum dikonfigurasi di repo, "
             "APK ini TIDAK bisa di-install. Lihat README (bagian Rilis)"
    )

    release_notes = f"""# CHF Player v{version}

Aplikasi streaming Android untuk katalog frameXTV — Android 10–17.

## 📥 Unduh

| Varian | File | Ukuran | SHA-256 |
|---|---|---|---|
| **Release (publik)** | `{release_apk}` | {size_mb('dist/' + release_apk)} | `{hashes.get(release_apk, '-')}` |
| Debug (uji coba) | `{debug_apk}` | {size_mb('dist/' + debug_apk)} | `{hashes.get(debug_apk, '-')}` |

👉 Halaman rilis debug: {debug_url}

## 📝 Changelog

{changelog}
## ℹ️ Catatan

- Varian **release** {signing_note}. Ini build yang direkomendasikan untuk penggunaan harian.
- Varian **debug** hanya untuk pengujian: logging aktif, tidak dioptimalkan, signature debug berbeda (uninstall dulu sebelum pindah ke varian release).
- Arsitektur: **universal** (satu APK untuk semua perangkat Android 10–17).
- File `SHA256SUMS.txt` berisi checksum semua APK di rilis ini.

🔗 **Full Changelog:** {compare_url}
"""
    debug_notes = f"""# CHF Player v{version} (Debug)

Build debug untuk pengujian — logging aktif, tidak dioptimalkan.

## 📥 Unduh

| Varian | File | Ukuran | SHA-256 |
|---|---|---|---|
| **Debug (uji coba)** | `{debug_apk}` | {size_mb('dist/' + debug_apk)} | `{hashes.get(debug_apk, '-')}` |
| Release (publik) | `{release_apk}` | {size_mb('dist/' + release_apk)} | `{hashes.get(release_apk, '-')}` |

👉 Halaman rilis publik: {release_url}

## 📝 Changelog

{changelog}
## ℹ️ Catatan

- Signature debug berbeda dari varian release — uninstall dulu sebelum berganti varian.
- Arsitektur: **universal** (satu APK untuk semua perangkat Android 10–17).

🔗 **Full Changelog:** {compare_url}
"""
    with open("notes-release.md", "w", encoding="utf-8") as fh:
        fh.write(release_notes)
    with open("notes-debug.md", "w", encoding="utf-8") as fh:
        fh.write(debug_notes)
    print("Release notes generated.")


if __name__ == "__main__":
    main()
