#!/usr/bin/env python3
"""Repository checks for operators and CI. Run from any directory."""
import argparse
import os
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parents[1]
os.chdir(ROOT)


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", help="Require a fresh session note since this commit")
    args = parser.parse_args()
    for cmd in (["scripts/roadmap.py"], ["scripts/session.py", "check"]):
        subprocess.run([sys.executable, *cmd], check=True)
    files = set(git("ls-files", "--cached", "--others", "--exclude-standard").splitlines())
    errors = []
    for name in sorted(files):
        path = Path(name)
        if not path.is_file():
            errors.append("Missing file " + name)
            continue
        if (path.suffix.lower() in {".p12", ".pfx", ".jks", ".pem", ".key", ".keystore",
                                   ".apk", ".aab", ".idsig", ".dex", ".class", ".mp3", ".wav"}
                or path.name in {".env", "local.properties", "keystore.properties"}
                or name.startswith(("lab/", "sdk/", "Lumo2/out/", "private/"))
                or (path.suffix.lower() == ".pcm" and name != "Lumo2/assets/burak.pcm")):
            errors.append("Private or generated file " + name)
        if path.suffix != ".md":
            continue
        text = path.read_text(encoding="utf-8")
        for href in re.findall(r"\]\(([^)\s]+)\)", text):
            if href.startswith(("http://", "https://", "mailto:")):
                continue
            target, _, section = href.partition("#")
            dest = (path.parent / unquote(target)).resolve() if target else path.resolve()
            if not dest.is_relative_to(ROOT) or not dest.exists():
                errors.append(f"{name} links to missing {href}")
            elif section.startswith("lm-") and dest.name == "ROADMAP.md":
                if ("### " + section.upper() + "\n") not in dest.read_text(encoding="utf-8"):
                    errors.append(f"{name} links to unknown {section}")
    if args.base:
        if not re.fullmatch("[a-f0-9]{40}", args.base):
            sys.exit("Expected a full base commit SHA")
        diff = git("diff", "--name-status", "--no-renames", args.base, "HEAD", "--", "docs/sessions")
        if not any(re.fullmatch(r"A\s+docs/sessions/\d{4}-\d{2}-\d{2}-\d{3}\.md", s)
                   for s in diff.splitlines()):
            errors.append("No new project session since " + args.base)
        if any(s.startswith(("M\t", "D\t")) for s in diff.splitlines()):
            errors.append("Keep earlier session notes intact and append a correction")
    if errors:
        sys.exit("\n".join(errors))
    print(f"Repository OK · {len(files)} files")


if __name__ == "__main__":
    main()
