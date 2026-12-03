# Prints "x y" of the middle of the first element of a uiautomator dump whose
# text or content description contains the label (case-insensitive).
import re, sys
import xml.etree.ElementTree as ET
# A label that starts with ^ is a regular expression (e.g. "^\\d+ tabs$").
label = sys.argv[2].lower()
rx = re.compile(label) if label.startswith('^') else None
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
best = None
for n in root.iter('node'):
    texts = [(n.get('text') or '').lower(), (n.get('content-desc') or '').lower()]
    if (rx and any(rx.search(t) for t in texts)) or (not rx and any(label in t for t in texts)):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        # The smallest matching element is the button itself, not a container.
        area = (x2 - x1) * (y2 - y1)
        if best is None or area < best[0]:
            best = (area, (x1 + x2) // 2, (y1 + y2) // 2)
if best:
    print(best[1], best[2])
