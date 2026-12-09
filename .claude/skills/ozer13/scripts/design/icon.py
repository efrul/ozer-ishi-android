"""אייקון Material Symbols Rounded -> vector drawable, באותו פורמט של האייקונים הקיימים ב-ozer13.

הפעלה:
  python3 -I icon.py <res/drawable> שם:סמל[:fill][:mirror] [...] [--force]
  שם    - שם המשאב (ic_xxx)
  סמל   - השם ב-Material Symbols (למשל content_copy, navigation)
  fill  - הגרסה המלאה (fill1) במקום הרגילה
  mirror - autoMirrored: אייקון של כיוון (חץ, שליחה) שמתהפך ב-RTL
קובץ קיים לא נדרס בלי --force. הרישיון (Apache 2.0) נכתב בהערה בקובץ.
דוגמה: python3 -I icon.py ozer13/app/src/main/res/drawable ic_taxi:local_taxi
"""
import os
import re
import sys
import time
import urllib.request

URL = "https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsrounded/%s/%s/24px.svg"
TEMPLATE = '''<?xml version="1.0" encoding="utf-8"?>
<!-- Material Symbols Rounded "%s" (Apache License 2.0) -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"%s
    android:tint="?attr/colorControlNormal"
    android:viewportWidth="%g"
    android:viewportHeight="%g">
    <group android:translateX="%g" android:translateY="%g">
%s
    </group>
</vector>
'''


def fetch(url):
    for attempt in range(3):
        try:
            return urllib.request.urlopen(url, timeout=20).read().decode()
        except Exception as e:
            print("retry", url, e)
            time.sleep(2 * (attempt + 1))
    return None


def main(argv):
    force = "--force" in argv
    argv = [a for a in argv if a != "--force"]
    if len(argv) < 2:
        print(__doc__)
        return 2
    out, specs = argv[0], argv[1:]
    for spec in specs:
        parts = spec.split(":")
        name, sym, flags = parts[0], parts[1], parts[2:]
        path = os.path.join(out, name + ".xml")
        if os.path.exists(path) and not force:
            print("exists, skipped:", path)
            continue
        svg = fetch(URL % (sym, "fill1" if "fill" in flags else "default"))
        if svg is None:
            print("FAILED", spec)
            continue
        minx, miny, w, h = [float(x) for x in re.search(r'viewBox="([^"]+)"', svg).group(1).split()]
        paths = re.findall(r'<path d="([^"]+)"', svg)
        if not paths:
            print("no paths in", sym)
            continue
        body = "\n".join('        <path\n            android:fillColor="@android:color/white"\n'
                         '            android:pathData="%s" />' % p for p in paths)
        mirror = '\n    android:autoMirrored="true"' if "mirror" in flags else ""
        with open(path, "w", encoding="utf-8") as f:
            f.write(TEMPLATE % (sym, mirror, w, h, -minx, -miny, body))
        print("wrote", path)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
