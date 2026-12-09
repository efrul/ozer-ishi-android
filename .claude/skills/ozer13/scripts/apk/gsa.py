import sys, os, time
sys.path.insert(0, sys.argv[1])
from loguru import logger
logger.remove()
from androguard.core.apk import APK
apk_path, out_dir = sys.argv[2], sys.argv[3]
os.makedirs(out_dir, exist_ok=True)
t = time.time()
a = APK(apk_path)
print("apk", a.get_package(), a.get_androidversion_name(), a.get_androidversion_code(), "sdk", a.get_min_sdk_version(), a.get_target_sdk_version(), round(time.time() - t, 1), "s")
open(os.path.join(out_dir, "AndroidManifest.xml"), "wb").write(a.get_android_manifest_axml().get_xml())
for c in a.get_certificates():
    print("cert:", c.subject.human_friendly, "| sha1:", c.sha1_fingerprint, "| sha256:", c.sha256_fingerprint)
print("signed v1/v2/v3:", a.is_signed_v1(), a.is_signed_v2(), a.is_signed_v3())
t = time.time()
r = a.get_android_resources()
pkg = a.get_package()
print("arsc", round(time.time() - t, 1), "s", r.get_packages_names())
for loc, name in (("\x00\x00", "default"), ("iw", "iw")):
    for kind, fn in (("strings", r.get_string_resources), ("dimens", r.get_dimen_resources), ("colors", r.get_color_resources)):
        if kind != "strings" and name != "default":
            continue
        try:
            open(os.path.join(out_dir, "%s-%s.xml" % (kind, name)), "wb").write(fn(pkg, loc))
        except Exception as e:
            print("err", kind, name, e)
with open(os.path.join(out_dir, "names.txt"), "w") as f:
    for typ, d in r.resource_keys[pkg].items():
        for k, v in d.items():
            f.write("%s/%s 0x%08x\n" % (typ, k, v))
print("done", round(time.time() - t, 1), "s")
