"""Combine the changelogs from the two validated release commits."""

import os
import re
import subprocess
from pathlib import Path


def release_sections(commit, version):
    changelog = subprocess.check_output(
        ["git", "show", f"{commit}:CHANGELOG.md"], encoding="utf-8"
    )
    heading = rf"^## \[{re.escape(version)}\] - [^\n]+\n"
    release = re.search(heading, changelog, re.MULTILINE)
    if release is None:
        raise SystemExit(f"CHANGELOG.md at {commit} has no {version} release section")

    body = re.split(r"^## ", changelog[release.end():], maxsplit=1, flags=re.MULTILINE)[0]
    sections = re.split(r"^### (.+)$", body, flags=re.MULTILINE)
    for title, content in zip(["", *sections[1::2]], sections[::2]):
        entries = re.split(r"(?=^[-*] )", content, flags=re.MULTILINE)
        yield title, [entry.strip() for entry in entries if entry.strip()]


def main():
    primary = os.environ["PRIMARY_SHA"]
    legacy = os.environ["LEGACY_SHA"]
    version = os.environ["RELEASE_VERSION"]
    sections = {}
    seen = set()
    for commit in (primary, legacy):
        for title, entries in release_sections(commit, version):
            for entry in entries:
                key = re.sub(r"^[-*] ", "", entry)
                if key not in seen:
                    seen.add(key)
                    sections.setdefault(title, []).append(entry)

    notes = [
        "Minecraft 1.21.1: Fabric and NeoForge",
        "Minecraft 1.20.1: Fabric and Forge",
        f"1.21 source: {primary}",
        f"1.20 source: {legacy}",
    ]
    for title, entries in sections.items():
        notes.append("")
        if title:
            notes.extend((f"### {title}", ""))
        notes.extend(entries)
    Path("release-notes.md").write_text("\n".join(notes) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
