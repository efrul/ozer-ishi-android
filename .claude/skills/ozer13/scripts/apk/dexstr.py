import sys, zipfile, re
apk = sys.argv[1]
pats = [re.compile(p) for p in sys.argv[2:]]
z = zipfile.ZipFile(apk)
seen = set()
for n in z.namelist():
    if not (n.startswith('classes') and n.endswith('.dex')):
        continue
    data = z.read(n)
    for m in re.finditer(rb'[\x20-\x7e]{6,300}', data):
        s = m.group().decode('ascii', 'replace')
        if s in seen:
            continue
        if any(p.search(s) for p in pats):
            seen.add(s)
            print(n, '|', s)
