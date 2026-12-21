#!/usr/bin/env python3
"""Write one project handoff per conversation. The latest note generates STATUS.md."""
import argparse
import datetime as dt
import json
import re
import sys
from pathlib import Path
from zoneinfo import ZoneInfo

ROOT = Path(__file__).resolve().parents[1]
HISTORY = ROOT / "docs/sessions"
STATUS = ROOT / "STATUS.md"
FIELDS = {
    "scope": "النطاق",
    "summary": "النتيجة",
    "decisions": "القرارات",
    "tests": "التحقق",
    "limits": "الحدود والعوائق",
    "next": "الخطوة القادمة",
}


def entries():
    return sorted(HISTORY.glob("????-??-??-???.md"))


def format_note(key, record):
    parts = [f"# LUMO Studio · {key}", ""]
    for arg, label in FIELDS.items():
        parts.extend(["## " + label, "", record[arg].strip(), ""])
    return "\n".join(parts)


def read_note(path):
    text = path.read_text(encoding="utf-8")
    parts = text.split("\n## ")
    if len(parts) != len(FIELDS) + 1:
        raise ValueError("Unexpected sections in " + path.name)
    record = {}
    for i, (field, label) in enumerate(FIELDS.items(), 1):
        title, _, value = parts[i].partition("\n")
        if title != label or not value.strip():
            raise ValueError("Missing field " + field + " in " + path.name)
        record[field] = value.strip()
    if text != format_note(path.stem, record):
        raise ValueError("Check session formatting in " + path.name)
    return record


def dashboard(notes):
    latest = notes[-1]
    record = read_note(latest)
    data = json.loads((ROOT / "docs/planning/roadmap.json").read_text(encoding="utf-8"))
    counts = {k: sum(i["status"] == k for i in data["items"])
              for k in ["done", "active", "review", "blocked"]}
    total = len(data["items"])
    lines = [
        "# أين وصلنا؟", "",
        "[الخطة](docs/ROADMAP.md) · [كل الجلسات](docs/sessions) · "
        "[نتائج 2.0](docs/quality/BASELINE.md) · [قواعد المتابعة](AGENTS.md)", "",
        f'المقبول {counts["done"]} من {total} · قيد التنفيذ {counts["active"]} · '
        f'تحت المراجعة {counts["review"]} · متوقف {counts["blocked"]}', "",
        "## آخر جلسة", "", f"[{latest.stem}](docs/sessions/{latest.name})", "",
    ]
    for key in ("scope", "summary", "next", "tests", "limits"):
        lines.extend(["**" + FIELDS[key] + "**", "", record[key], ""])
    if len(notes) > 1:
        lines.extend(["## الجلسات السابقة", ""])
        lines.extend(f"- [{p.stem}](docs/sessions/{p.name})" for p in reversed(notes[-11:-1]))
    return "\n".join(lines).rstrip() + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    add = sub.add_parser("add")
    add.add_argument("--date", default=dt.datetime.now(ZoneInfo("Europe/Istanbul")).date().isoformat())
    for field in FIELDS:
        add.add_argument("--" + field, required=True)
    sub.add_parser("refresh")
    sub.add_parser("check")
    args = parser.parse_args()
    HISTORY.mkdir(parents=True, exist_ok=True)
    notes = entries()
    if args.command == "add":
        date = dt.date.fromisoformat(args.date).isoformat()
        seq = 1
        if notes:
            last = notes[-1].stem
            if date < last[:10]:
                raise ValueError("Use current date or append a correction to today's history")
            if last[:10] == date:
                seq = int(last[-3:]) + 1
        if seq > 999:
            raise ValueError("Daily limit reached")
        if not all(getattr(args, k).strip() and not re.search(r"(?m)^## ", getattr(args, k))
                   for k in FIELDS):
            raise ValueError("All six fields require text without level-two headings")
        key = f"{date}-{seq:03d}"
        file = HISTORY / (key + ".md")
        with file.open("x", encoding="utf-8") as out:
            out.write(format_note(key, vars(args)))
        print("Created", file.relative_to(ROOT))
        notes.append(file)
    if not notes:
        raise ValueError("No session note")
    for note in notes:
        read_note(note)
    content = dashboard(notes)
    if args.command != "check":
        STATUS.write_text(content, encoding="utf-8")
    if STATUS.read_text(encoding="utf-8") != content:
        raise ValueError("Run python3 scripts/session.py refresh")
    print(f"Session log OK · {len(notes)} · {notes[-1].stem}")


if __name__ == "__main__":
    try:
        main()
    except (KeyError, ValueError, OSError) as e:
        sys.exit(str(e))
