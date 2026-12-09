import sys, os, re, zipfile
sys.path.insert(0, sys.argv[1])
from loguru import logger
logger.remove()
from androguard.core.apk import APK
from androguard.core.axml import AXMLPrinter
apk_path, names_txt, out_dir = sys.argv[2], sys.argv[3], sys.argv[4]
wanted = sys.argv[5:]
ids = {}
for line in open(names_txt):
    k, v = line.split()
    ids[int(v, 16)] = k
byname = {v: k for k, v in ids.items()}
a = APK(apk_path)
r = a.get_android_resources()
pkg = a.get_package()
z = zipfile.ZipFile(apk_path)
os.makedirs(out_dir, exist_ok=True)
def fix(s):
    s = re.sub(r'@([0-9A-F]{8})', lambda m: '@' + ids.get(int(m.group(1), 16), m.group(1)), s)
    s = re.sub(r'\?([0-9A-F]{8})', lambda m: '?' + ids.get(int(m.group(1), 16), m.group(1)), s)
    return s
for w in wanted:
    key = w if '/' in w else 'layout/' + w
    rid = byname.get(key)
    if rid is None:
        print("missing", key); continue
    try:
        cfgs = r.get_resolved_res_configs(rid)
    except Exception as e:
        print("cfg error", key, e); continue
    for cfg, val in cfgs:
        if not isinstance(val, str) or not val.startswith('res/'):
            print(key, cfg.get_qualifier() if hasattr(cfg, 'get_qualifier') else cfg, '=', val); continue
        try:
            xml = AXMLPrinter(z.read(val)).get_xml().decode('utf-8')
        except Exception as e:
            print("decode error", key, val, e); continue
        q = cfg.get_qualifier() if hasattr(cfg, 'get_qualifier') else ''
        fn = key.replace('/', '_') + (('-' + q) if q else '') + '.xml'
        open(os.path.join(out_dir, fn), 'w').write(fix(xml))
        print("wrote", fn, len(xml))
