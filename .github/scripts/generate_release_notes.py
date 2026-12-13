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
    """Run a git command and return its stdout (empty string on failure)."""
    return subprocess.run(
        args, capture_output=True, text=True, check=False
    ).stdout


def size_mb(path):
    """Return the file size formatted in MB with one decimal."""
    return f"{os.path.getsize(path) / 1024 / 1024:.1f} MB"


def load_hashes():
    """Parse dist/SHA256SUMS.txt into a {filename: sha256} dict."""
    hashes = {}
    with open("dist/SHA256SUMS.txt", encoding="utf-8") as fh:
        for line in fh:
            parts = line.split()
            if len(parts) >= 2:
                hashes[parts[1].lstrip("*")] = parts[0]
    return hashes


def find_prev_tag(current_tag):
    """Return the newest vX.Y.Z tag other than current_tag, or ''."""
    tags = [t.strip() for t in git(["tag", "--sort=-creatordate"]).splitlines() if t.strip()]
    pattern = re.compile(r"^v\d+\.\d+\.\d+$")
    return next((t for t in tags if t != current_tag and pattern.match(t)), "")


def collect_subjects(prev_tag):
    """Return commit subjects since prev_tag (last 20 commits as fallback)."""
    log_range = f"{prev_tag}..HEAD" if prev_tag else "HEAD"
    subjects = git(["log", "--no-merges", "--pretty=format:%s", log_range]).splitlines()
    if not any(s.strip() for s in subjects):
        subjects = git(["log", "--no-merges", "-20", "--pretty=format:%s"]).splitlines()
    return subjects


def group_subjects(subjects):
    """Group commit subjects by conventional-commit prefix."""
    groups = {
        "Fitur Baru": [],
        "Perbaikan": [],
        "Dokumentasi": [],
        "Build & CI": [],
        "Lainnya": [],
    }
    for subject in subjects:
        text = subject.strip()
        if not text:
            continue
        low = text.lower()
        if low.startswith(("feat", "feature")):
            groups["Fitur Baru"].append(text)
        elif low.startswith("fix"):
            groups["Perbaikan"].append(text)
        elif low.startswith("docs"):
            groups["Dokumentasi"].append(text)
        elif low.startswith(("ci", "build")):
            groups["Build & CI"].append(text)
        else:
            groups["Lainnya"].append(text)
    return groups


def build_changelog(groups, version):
    """Render the grouped changelog markdown section."""
    icons = {
        "Fitur Baru": "✨",
        "Perbaikan": "🐛",
        "Dokumentasi": "📚",
        "Build & CI": "🔧",
        "Lainnya": "🧩",
    }
    parts = []
    for name in ["Fitur Baru", "Perbaikan", "Dokumentasi", "Build & CI", "Lainnya"]:
        items = groups[name]
        if items:
            parts.append(f"### {icons[name]} {name}\n")
            parts.extend(f"- {item}" for item in items)
            parts.append("")
    if not parts:
        parts = [f"- Rilis CHF Player v{version}.\n"]
    return "\n".join(parts)


def build_context(version, tag, debug_tag):
    """Assemble every value needed to render the release notes."""
    repo = os.environ["GITHUB_REPOSITORY"]
    server = os.environ.get("GITHUB_SERVER_URL", "https://github.com")
    signed = os.environ.get("SIGNING_CONFIGURED", "false") == "true"
    release_apk = f"CHFPlayer_{version}_release_universal.apk"
    debug_apk = f"CHFPlayer_{version}_debug_universal.apk"
    prev_tag = find_prev_tag(tag)
    changelog = build_changelog(group_subjects(collect_subjects(prev_tag)), version)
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
    return {
        "version": version,
        "release_apk": release_apk,
        "debug_apk": debug_apk,
        "release_url": f"{server}/{repo}/releases/tag/{tag}",
        "debug_url": f"{server}/{repo}/releases/tag/{debug_tag}",
        "hashes": load_hashes(),
        "changelog": changelog,
        "compare_url": compare_url,
        "signing_note": signing_note,
    }


def render_release_notes(ctx):
    """Render the public (latest) release notes markdown."""
    return f"""# CHF Player v{ctx['version']}

Aplikasi streaming Android untuk katalog frameXTV — Android 10–17.

## 📥 Unduh

| Varian | File | Ukuran | SHA-256 |
|---|---|---|---|
| **Release (publik)** | `{ctx['release_apk']}` | {size_mb('dist/' + ctx['release_apk'])} | `{ctx['hashes'].get(ctx['release_apk'], '-')}` |
| Debug (uji coba) | `{ctx['debug_apk']}` | {size_mb('dist/' + ctx['debug_apk'])} | `{ctx['hashes'].get(ctx['debug_apk'], '-')}` |

👉 Halaman rilis debug: {ctx['debug_url']}

## 📝 Changelog

{ctx['changelog']}
## ℹ️ Catatan

- Varian **release** {ctx['signing_note']}. Ini build yang direkomendasikan untuk penggunaan harian.
- Varian **debug** hanya untuk pengujian: logging aktif, tidak dioptimalkan, signature debug berbeda (uninstall dulu sebelum pindah ke varian release).
- Arsitektur: **universal** (satu APK untuk semua perangkat Android 10–17).
- File `SHA256SUMS.txt` berisi checksum semua APK di rilis ini.

🔗 **Full Changelog:** {ctx['compare_url']}
"""


def render_debug_notes(ctx):
    """Render the debug (prerelease) release notes markdown."""
    return f"""# CHF Player v{ctx['version']} (Debug)

Build debug untuk pengujian — logging aktif, tidak dioptimalkan.

## 📥 Unduh

| Varian | File | Ukuran | SHA-256 |
|---|---|---|---|
| **Debug (uji coba)** | `{ctx['debug_apk']}` | {size_mb('dist/' + ctx['debug_apk'])} | `{ctx['hashes'].get(ctx['debug_apk'], '-')}` |
| Release (publik) | `{ctx['release_apk']}` | {size_mb('dist/' + ctx['release_apk'])} | `{ctx['hashes'].get(ctx['release_apk'], '-')}` |

👉 Halaman rilis publik: {ctx['release_url']}

## 📝 Changelog

{ctx['changelog']}
## ℹ️ Catatan

- Signature debug berbeda dari varian release — uninstall dulu sebelum berganti varian.
- Arsitektur: **universal** (satu APK untuk semua perangkat Android 10–17).

🔗 **Full Changelog:** {ctx['compare_url']}
"""


def main():
    """Render both release notes files from the workflow environment."""
    ctx = build_context(os.environ["VERSION"], os.environ["TAG"], os.environ["DEBUG_TAG"])
    with open("notes-release.md", "w", encoding="utf-8") as fh:
        fh.write(render_release_notes(ctx))
    with open("notes-debug.md", "w", encoding="utf-8") as fh:
        fh.write(render_debug_notes(ctx))
    print("Release notes generated.")


if __name__ == "__main__":
    main()
