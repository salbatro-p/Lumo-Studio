"""Replay the Android predictions, without audio or model dependencies."""
import json
from pathlib import Path
root = Path(__file__).resolve().parent
total = hits = 0
for code in ('ar','en','tr','fr','es'):
    trace = (root / (code + '.txt')).read_text(encoding='utf-8')
    reference = json.loads((root / (code + '.json')).read_text())
    last = .5
    matched = 0
    for label,end in reference:
        frame = int(500*(last+end))//10
        matched += trace[frame] == '·AEIOUMFSTL'[label]
        last = end
    pads = trace[:43] + trace[-43:]
    print(code, matched, '/',len(reference), 'non-rest in quiet pads', sum(c!='·' for c in pads))
    total += len(reference)
    hits += matched
print('combined',hits,'/',total)
