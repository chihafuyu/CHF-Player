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
from collections.abc import Iterable, Mapping
from dataclasses import dataclass
from pathlib import Path

DIST_DIR = Path("dist")
HASHES_FILE = DIST_DIR / "SHA256SUMS.txt"
GROUP_ORDER = ("Fitur Baru", "Perbaikan", "Dokumentasi", "Build & CI", "Lainnya")
GROUP_ICONS = {
    "Fitur Baru": "✨",
    "Perbaikan": "🐛",
    "Dokumentasi": "📚",
    "Build & CI": "🔧",
    "Lainnya": "🧩",
}


@dataclass(frozen=True, slots=True)
class ReleaseContext:
    """All values needed to render the release notes."""

    version: str
    release_apk: str
    debug_apk: str
    release_url: str
    debug_url: str
    hashes: Mapping[str, str]
    changelog: str
    compare_url: str
    signing_note: str

    @property
    def release_apk_path(self) -> Path:
        """Path of the public release APK inside dist/."""
        return DIST_DIR / self.release_apk

    @property
    def debug_apk_path(self) -> Path:
        """Path of the debug APK inside dist/."""
        return DIST_DIR / self.debug_apk


def git(args: list[str]) -> str:
    """Run a git command and return its stdout (empty string on failure)."""
    return subprocess.run(
        ["git", *args], capture_output=True, text=True, encoding="utf-8", check=False
    ).stdout


def size_mb(path: Path) -> str:
    """Return the file size formatted in MB with one decimal."""
    return f"{path.stat().st_size / 1024 / 1024:.1f} MB"


def load_hashes() -> dict[str, str]:
    """Parse dist/SHA256SUMS.txt into a {filename: sha256} dict."""
    hashes: dict[str, str] = {}
    for line in HASHES_FILE.read_text(encoding="utf-8").splitlines():
        parts = line.split()
        if len(parts) >= 2:
            hashes[parts[1].lstrip("*")] = parts[0]
    return hashes


def find_prev_tag(current_tag: str) -> str:
    """Return the newest vX.Y.Z tag other than current_tag, or ''."""
    tags = [t.strip() for t in git(["tag", "--sort=-creatordate"]).splitlines() if t.strip()]
    pattern = re.compile(r"^v\d+\.\d+\.\d+$")
    return next((t for t in tags if t != current_tag and pattern.match(t)), "")


def collect_subjects(prev_tag: str) -> list[str]:
    """Return commit subjects since prev_tag (last 20 commits as fallback)."""
    log_range = f"{prev_tag}..HEAD" if prev_tag else "HEAD"
    subjects = git(["log", "--no-merges", "--pretty=format:%s", log_range]).splitlines()
    if not any(s.strip() for s in subjects):
        subjects = git(["log", "--no-merges", "-20", "--pretty=format:%s"]).splitlines()
    return subjects


def group_subjects(subjects: Iterable[str]) -> dict[str, list[str]]:
    """Group commit subjects by conventional-commit prefix."""
    groups: dict[str, list[str]] = {name: [] for name in GROUP_ORDER}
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


def build_changelog(groups: dict[str, list[str]], version: str) -> str:
    """Render the grouped changelog markdown section."""
    parts: list[str] = []
    for name in GROUP_ORDER:
        items = groups[name]
        if items:
            parts.append(f"### {GROUP_ICONS[name]} {name}\n")
            parts.extend(f"- {item}" for item in items)
            parts.append("")
    if not parts:
        parts = [f"- Rilis CHF Player v{version}.\n"]
    return "\n".join(parts)


def build_context(version: str, tag: str, debug_tag: str) -> ReleaseContext:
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
    return ReleaseContext(
        version=version,
        release_apk=release_apk,
        debug_apk=debug_apk,
        release_url=f"{server}/{repo}/releases/tag/{tag}",
        debug_url=f"{server}/{repo}/releases/tag/{debug_tag}",
        hashes=load_hashes(),
        changelog=changelog,
        compare_url=compare_url,
        signing_note=signing_note,
    )


def render_release_notes(ctx: ReleaseContext) -> str:
    """Render the public (latest) release notes markdown."""
    return f"""# CHF Player v{ctx.version}

Aplikasi streaming Android untuk katalog frameXTV — Android 10–17.

## 📥 Unduh

| Varian | File | Ukuran | SHA-256 |
|---|---|---|---|
| **Release (publik)** | `{ctx.release_apk}` | {size_mb(ctx.release_apk_path)} | `{ctx.hashes.get(ctx.release_apk, '-')}` |
| Debug (uji coba) | `{ctx.debug_apk}` | {size_mb(ctx.debug_apk_path)} | `{ctx.hashes.get(ctx.debug_apk, '-')}` |

👉 Halaman rilis debug: {ctx.debug_url}

## 📝 Changelog

{ctx.changelog}
## ℹ️ Catatan

- Varian **release** {ctx.signing_note}. Ini build yang direkomendasikan untuk penggunaan harian.
- Varian **debug** hanya untuk pengujian: logging aktif, tidak dioptimalkan, signature debug berbeda (uninstall dulu sebelum pindah ke varian release).
- Arsitektur: **universal** (satu APK untuk semua perangkat Android 10–17).
- File `SHA256SUMS.txt` berisi checksum semua APK di rilis ini.

🔗 **Full Changelog:** {ctx.compare_url}
"""


def render_debug_notes(ctx: ReleaseContext) -> str:
    """Render the debug (prerelease) release notes markdown."""
    return f"""# CHF Player v{ctx.version} (Debug)

Build debug untuk pengujian — logging aktif, tidak dioptimalkan.

## 📥 Unduh

| Varian | File | Ukuran | SHA-256 |
|---|---|---|---|
| **Debug (uji coba)** | `{ctx.debug_apk}` | {size_mb(ctx.debug_apk_path)} | `{ctx.hashes.get(ctx.debug_apk, '-')}` |
| Release (publik) | `{ctx.release_apk}` | {size_mb(ctx.release_apk_path)} | `{ctx.hashes.get(ctx.release_apk, '-')}` |

👉 Halaman rilis publik: {ctx.release_url}

## 📝 Changelog

{ctx.changelog}
## ℹ️ Catatan

- Signature debug berbeda dari varian release — uninstall dulu sebelum berganti varian.
- Arsitektur: **universal** (satu APK untuk semua perangkat Android 10–17).

🔗 **Full Changelog:** {ctx.compare_url}
"""


def main() -> None:
    """Render both release notes files from the workflow environment."""
    ctx = build_context(os.environ["VERSION"], os.environ["TAG"], os.environ["DEBUG_TAG"])
    Path("notes-release.md").write_text(render_release_notes(ctx), encoding="utf-8")
    Path("notes-debug.md").write_text(render_debug_notes(ctx), encoding="utf-8")
    print("Release notes generated.")


if __name__ == "__main__":
    main()
