#!/usr/bin/env python3
"""Calculate the next semantic version from conventional commits.

Finds the latest vX.Y.Z tag, inspects commit messages since that tag and
applies the usual bump rules (same philosophy as semantic-release):
  BREAKING CHANGE / feat!:  -> major
  feat:                     -> minor
  fix: / perf: / revert:    -> patch
If no tag exists yet, prints 1.0.0 (first release). If a tag exists but no
releasable commits are found, falls back to a patch bump (the workflow was
run manually on purpose, so a new release is expected).

Only the version string is printed to stdout; diagnostics go to stderr.
"""
import re
import subprocess
import sys
from collections.abc import Iterable
from dataclasses import dataclass
from enum import IntEnum


class BumpLevel(IntEnum):
    """Semantic version bump severity derived from commit messages."""

    NONE = 0
    PATCH = 1
    MINOR = 2
    MAJOR = 3


@dataclass(frozen=True, slots=True)
class SemVer:
    """An immutable semantic version (major.minor.patch)."""

    major: int
    minor: int
    patch: int

    @classmethod
    def parse(cls, tag: str) -> SemVer | None:
        """Parse a vX.Y.Z tag into a SemVer, or None if it does not match."""
        match = re.fullmatch(r"v(\d+)\.(\d+)\.(\d+)", tag)
        if match is None:
            return None
        return cls(*(int(part) for part in match.groups()))

    def bumped(self, level: BumpLevel) -> SemVer:
        """Return the next version after applying the given bump level."""
        if level >= BumpLevel.MAJOR:
            return SemVer(self.major + 1, 0, 0)
        if level >= BumpLevel.MINOR:
            return SemVer(self.major, self.minor + 1, 0)
        return SemVer(self.major, self.minor, self.patch + 1)

    def __str__(self) -> str:
        """Return the version formatted as major.minor.patch."""
        return f"{self.major}.{self.minor}.{self.patch}"


def git(args: list[str]) -> str:
    """Run a git command and return its stdout, raising on failure."""
    return subprocess.run(
        ["git", *args], capture_output=True, text=True, encoding="utf-8", check=True
    ).stdout


def release_is_draft(tag: str) -> bool:
    """Return True when the GitHub release for tag exists as a draft."""
    try:
        result = subprocess.run(
            ["gh", "release", "view", tag, "--json", "isDraft", "--jq", ".isDraft"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            check=False,
        )
    except OSError:
        return False
    return result.returncode == 0 and result.stdout.strip() == "true"


def last_release_tag() -> tuple[str, SemVer] | None:
    """Return (tag, version) of the newest vX.Y.Z tag, or None if there is none."""
    for raw_tag in git(["tag", "--sort=-v:refname"]).splitlines():
        tag = raw_tag.strip()
        parsed = SemVer.parse(tag)
        if parsed is not None:
            return tag, parsed
    return None


def commit_messages(range_spec: str) -> list[str]:
    """Return full commit messages in range, split on the NUL separator."""
    raw = git(["log", "--pretty=format:%B%x00", range_spec])
    return [chunk.strip() for chunk in raw.split("\x00") if chunk.strip()]


def bump_level(messages: Iterable[str]) -> BumpLevel:
    """Return the bump level (NONE/PATCH/MINOR/MAJOR) for commit messages."""
    subject_pattern = re.compile(r"^([A-Za-z]+)(\([^)]*\))?(!)?:\s")
    level = BumpLevel.NONE
    for message in messages:
        lines = message.splitlines()
        subject = lines[0] if lines else ""
        match = subject_pattern.match(subject)
        breaking = bool(match and match.group(3)) or any(
            line.startswith(("BREAKING CHANGE:", "BREAKING-CHANGE:")) for line in lines
        )
        if breaking:
            return BumpLevel.MAJOR
        if match:
            ctype = match.group(1).lower()
            if ctype in ("feat", "feature"):
                level = max(level, BumpLevel.MINOR)
            elif ctype in ("fix", "perf", "revert"):
                level = max(level, BumpLevel.PATCH)
    return level


def main() -> None:
    """Compute and print the next version based on commits since the last tag."""
    found = last_release_tag()
    if found is None:
        print("Tidak ada tag sebelumnya — rilis pertama: 1.0.0", file=sys.stderr)
        print("1.0.0")
        return

    tag, version = found
    if release_is_draft(tag):
        print(f"Rilis {tag} masih draft — versi itu dipakai ulang untuk build APK manual", file=sys.stderr)
        print(version)
        return

    level = bump_level(commit_messages(f"{tag}..HEAD"))
    if level == BumpLevel.NONE:
        print(f"Tidak ada commit releasable sejak {tag} — fallback patch bump", file=sys.stderr)
        level = BumpLevel.PATCH
    else:
        print(f"Level bump {level.name} sejak {tag}", file=sys.stderr)
    print(version.bumped(level))


if __name__ == "__main__":
    main()
