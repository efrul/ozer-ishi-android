import sys, os, re, time
sys.path.insert(0, sys.argv[1])
from loguru import logger
logger.remove()
from androguard.core.apk import APK
apk_path, out_dir = sys.argv[2], sys.argv[3]
locales = sys.argv[4].split(",") if len(sys.argv) > 4 else ["\x00\x00", "iw"]
t = time.time()
a = APK(apk_path)
print("parsed apk", round(time.time() - t, 1), "s")
r = a.get_android_resources()
pkgs = r.get_packages_names()
print("packages:", pkgs)
pkg = a.get_package()
locs = r.get_locales(pkg)
print("locales:", len(locs), sorted(l for l in locs if l)[:200])
os.makedirs(out_dir, exist_ok=True)
for loc in locales:
    t = time.time()
    try:
        xml = r.get_string_resources(pkg, loc)
    except Exception as e:
        print("strings error", loc, e); continue
    name = "default" if loc.strip("\x00") == "" else loc
    open(os.path.join(out_dir, "strings-%s.xml" % name), "wb").write(xml)
    print("strings", name, len(xml), "bytes", round(time.time() - t, 1), "s")
