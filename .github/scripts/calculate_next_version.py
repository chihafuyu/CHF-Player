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


def git(args):
    """Run a git command and return its stdout, raising on failure."""
    return subprocess.run(
        args, capture_output=True, text=True, check=True
    ).stdout


def last_release_tag():
    """Return (tag, (major, minor, patch)) of the newest vX.Y.Z tag, or (None, None)."""
    tags = [t.strip() for t in git(["tag", "--sort=-v:refname"]).splitlines() if t.strip()]
    pattern = re.compile(r"^v(\d+)\.(\d+)\.(\d+)$")
    for tag in tags:
        match = pattern.match(tag)
        if match:
            return tag, tuple(int(part) for part in match.groups())
    return None, None


def commit_messages(range_spec):
    """Return full commit messages in range, split on the NUL separator."""
    raw = git(["log", "--pretty=format:%B%x00", range_spec])
    return [chunk.strip() for chunk in raw.split("\x00") if chunk.strip()]


def bump_level(messages):
    """Return the bump level (0 none, 1 patch, 2 minor, 3 major) for messages."""
    subject_pattern = re.compile(r"^([A-Za-z]+)(\([^)]*\))?(!)?:\s")
    level = 0
    for message in messages:
        lines = message.splitlines()
        subject = lines[0] if lines else ""
        match = subject_pattern.match(subject)
        breaking = bool(match and match.group(3)) or any(
            line.startswith(("BREAKING CHANGE:", "BREAKING-CHANGE:")) for line in lines
        )
        if breaking:
            return 3
        if match:
            ctype = match.group(1).lower()
            if ctype in ("feat", "feature"):
                level = max(level, 2)
            elif ctype in ("fix", "perf", "revert"):
                level = max(level, 1)
    return level


def main():
    """Compute and print the next version based on commits since the last tag."""
    tag, version = last_release_tag()
    if tag is None:
        print("Tidak ada tag sebelumnya — rilis pertama: 1.0.0", file=sys.stderr)
        print("1.0.0")
        return

    messages = commit_messages(f"{tag}..HEAD")
    level = bump_level(messages)
    major, minor, patch = version
    if level == 3:
        print(f"Breaking change terdeteksi sejak {tag} — major bump", file=sys.stderr)
        print(f"{major + 1}.0.0")
    elif level == 2:
        print(f"Commit feat sejak {tag} — minor bump", file=sys.stderr)
        print(f"{major}.{minor + 1}.0")
    elif level == 1:
        print(f"Commit fix/perf sejak {tag} — patch bump", file=sys.stderr)
        print(f"{major}.{minor}.{patch + 1}")
    else:
        print(
            f"Tidak ada commit releasable sejak {tag} — fallback patch bump",
            file=sys.stderr,
        )
        print(f"{major}.{minor}.{patch + 1}")


if __name__ == "__main__":
    main()
