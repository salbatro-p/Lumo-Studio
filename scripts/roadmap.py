#!/usr/bin/env python3
"""Validate work items and generate the Arabic GitHub view. No external packages."""
import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "docs/planning/roadmap.json"
RENDERED = ROOT / "docs/ROADMAP.md"
REPO = "https://github.com/salbatro-p/Lumo-Studio"
STATUS = {
    "planned": "مخطط", "ready": "جاهز للبدء", "active": "قيد التنفيذ",
    "blocked": "متوقف", "review": "قيد التحقق", "done": "مقبول",
}
BASE_COUNTS = {"2.1": 7, "2.5": 12, "3.0": 12, "3.5": 13, "4.0": 10, "5.0": 10}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def validate(data):
    require(data["schema"] == 1, "Unknown roadmap format")
    phases = data["phases"]
    versions = [p["version"] for p in phases]
    require(len(versions) == len(set(versions)), "Duplicate phase")
    require(set(BASE_COUNTS) <= set(versions), "Original phase missing")
    require(len({p["issue"] for p in phases}) == len(phases), "Issue used twice")
    for p in phases:
        require(all(p[k].strip() for k in ("title", "goal", "exit")), p["version"])
        require(isinstance(p["issue"], int) and p["issue"] > 0, "Invalid tracker")
    items = data["items"]
    by_id = {t["id"]: t for t in items}
    require(len(by_id) == len(items), "Duplicate work item")
    original = [v for v, n in BASE_COUNTS.items() for _ in range(n)]
    for n, version in enumerate(original, 1):
        key = f"LM-{n:03d}"
        require(key in by_id and by_id[key]["version"] == version, "Lost baseline " + key)
    for key, t in by_id.items():
        require(re.fullmatch(r"LM-[0-9]{3,}", key), "Invalid ID " + key)
        require(t["version"] in versions and t["status"] in STATUS, key)
        require(all(t[k].strip() for k in ("title", "area", "outcome", "acceptance",
                                          "environment", "effort")), "Incomplete " + key)
        deps = t["depends_on"]
        require(isinstance(deps, list) and len(set(deps)) == len(deps), "Invalid dependencies " + key)
        require(all(d in by_id for d in deps), "Unknown dependency " + key)
        require(isinstance(t["evidence"], list), "Invalid evidence " + key)
        if t["status"] == "done":
            require(t["evidence"], "No evidence for " + key)
            require(all(by_id[d]["status"] == "done" for d in deps), "Open prerequisite " + key)
        for proof in t["evidence"]:
            if proof.startswith(REPO + "/"):
                continue
            file = (ROOT / proof).resolve()
            require(not Path(proof).is_absolute() and file.is_relative_to(ROOT)
                    and file.is_file() and file.stat().st_size > 0, "Missing proof " + key)
    seen = set()

    def walk(key, path):
        require(key not in path, "Dependency cycle at " + key)
        if key not in seen:
            for d in by_id[key]["depends_on"]:
                walk(d, path | {key})
            seen.add(key)

    for key in by_id:
        walk(key, set())


def render(data):
    items = data["items"]
    phases = data["phases"]
    lines = [
        "# خطة تطوير LUMO Studio", "",
        "[حالة المشروع](../STATUS.md) · [أسلوب العمل](../CONTRIBUTING.md) · "
        "[مصدر البيانات](planning/roadmap.json) · [النسخة التفاعلية الأصلية](planning/original/LUMO-Ideas-AR.html)", "",
        "تغطي الخطة 64 فكرة أصلية. أرقام الإصدارات أهداف تخطيطية. "
        "القبول يحتاج دليلاً، وقد توجد أجزاء من الفكرة في 2.0 قبل اكتمالها.", "",
        "الجهد نسبي. «تجربة» تعني أن الجدوى تحتاج قياساً و«تكامل» يتطلب اختبار الطرف الآخر. "
        "يمكن تطوير البنود المستقلة بالتوازي، وتدل التبعيات على ما يلزم للقبول.", "",
        "| الإصدار | المحور | التتبّع | المقبول |", "|---|---|---|---|",
    ]

    def phase_items(p):
        return [i for i in items if i["version"] == p["version"]]

    for p in phases:
        tasks = phase_items(p)
        number = p["issue"]
        count = sum(t["status"] == "done" for t in tasks)
        lines.append(f'| {p["version"]} | [{p["title"]}](#{tasks[0]["id"].lower()}) '
                     f'| [#{number}]({REPO}/issues/{number}) | {count} / {len(tasks)} |')
    for p in phases:
        lines.extend(["", f'## {p["version"]} · {p["title"]}', "", p["goal"], "",
                      "**شرط الانتقال**　" + p["exit"], ""])
        for t in phase_items(p):
            deps = " · ".join(f"[{d}](#{d.lower()})" for d in t["depends_on"]) or "مستقل"
            lines.extend(["### " + t["id"], "", "**" + t["title"] + "**　·　" + STATUS[t["status"]],
                          "", t["outcome"], "", "**اختبار القبول**　" + t["acceptance"], "",
                          f'{t["area"]} · {t["environment"]} · جهد {t["effort"]} · التبعيات {deps}', ""])
            for i, proof in enumerate(t["evidence"], 1):
                url = proof if proof.startswith("https://") else "../" + proof
                lines.extend([f"[دليل {i}]({url})", ""])
    return "\n".join(lines).rstrip() + "\n"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--write", action="store_true", help="Refresh the Markdown file")
    args = parser.parse_args()
    data = json.loads(SOURCE.read_text(encoding="utf-8"))
    validate(data)
    content = render(data)
    if args.write:
        RENDERED.write_text(content, encoding="utf-8")
    require(RENDERED.read_text(encoding="utf-8") == content,
            "Stale roadmap. Run python3 scripts/roadmap.py --write")
    print(f'Roadmap OK · {len(data["phases"])} phases · {len(data["items"])} items')


if __name__ == "__main__":
    try:
        main()
    except (KeyError, ValueError, OSError) as e:
        sys.exit(str(e))
