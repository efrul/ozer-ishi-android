import sys
sys.path.insert(0, sys.argv[1])
from loguru import logger
logger.remove()
from androguard.core.apk import APK
apk_path, out_dir = sys.argv[2], sys.argv[3]
a = APK(apk_path)
print("package:", a.get_package(), "| version:", a.get_androidversion_name(), a.get_androidversion_code())
print("min/target sdk:", a.get_min_sdk_version(), a.get_target_sdk_version())
print("app label:", a.get_app_name())
try:
    certs = a.get_certificates()
    for c in certs:
        print("cert:", c.subject.human_friendly, "| sha256:", c.sha256_fingerprint.replace(" ", "")[:64])
except Exception as e:
    print("cert error", e)
xml = a.get_android_manifest_axml().get_xml()
open(out_dir + "/AndroidManifest.xml", "wb").write(xml)
print("manifest bytes:", len(xml))
print("permissions:", len(a.get_permissions()))
print("activities:", len(a.get_activities()), "services:", len(a.get_services()), "receivers:", len(a.get_receivers()), "providers:", len(a.get_providers()))
