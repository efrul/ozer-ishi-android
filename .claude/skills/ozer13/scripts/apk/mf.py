import sys, re
from xml.etree import ElementTree as ET
A = "{http://schemas.android.com/apk/res/android}"
root = ET.parse(sys.argv[1]).getroot()
pats = [re.compile(p, re.I) for p in sys.argv[2:]] or [re.compile(".")]
app = root.find("application")
for kind in ("activity", "activity-alias", "service", "receiver", "provider"):
    for c in app.findall(kind):
        name = c.get(A + "name", "")
        acts = [x.get(A + "name", "") for f in c.findall("intent-filter") for x in f.findall("action")]
        cats = [x.get(A + "name", "") for f in c.findall("intent-filter") for x in f.findall("category")]
        datas = [" ".join("%s=%s" % (k.replace(A, ""), v) for k, v in x.attrib.items()) for f in c.findall("intent-filter") for x in f.findall("data")]
        metas = [(x.get(A + "name", ""), x.get(A + "resource", x.get(A + "value", ""))) for x in c.findall("meta-data")]
        blob = " ".join([name] + acts + cats + datas + [m[0] for m in metas])
        if not any(p.search(blob) for p in pats):
            continue
        attrs = {k.replace(A, ""): v for k, v in c.attrib.items() if k.replace(A, "") in ("exported", "permission", "theme", "launchMode", "taskAffinity", "excludeFromRecents", "showWhenLocked", "turnScreenOn", "foregroundServiceType", "targetActivity", "label", "process", "enabled", "resizeableActivity", "documentLaunchMode", "windowSoftInputMode", "screenOrientation")}
        print("[%s] %s %s" % (kind, name, attrs))
        for x in sorted(set(acts)): print("    action:", x)
        for x in sorted(set(cats)): print("    category:", x)
        for x in sorted(set(datas))[:8]: print("    data:", x)
        for m in metas: print("    meta:", m[0], "=", m[1])
