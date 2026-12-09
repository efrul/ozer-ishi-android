import sys, re
from xml.etree import ElementTree as ET
iw = {e.get('name'): ''.join(e.itertext()) for e in ET.parse(sys.argv[1]).getroot().findall('string')}
en = {e.get('name'): ''.join(e.itertext()) for e in ET.parse(sys.argv[2]).getroot().findall('string')}
pat = re.compile(sys.argv[3])
excl = re.compile(sys.argv[4]) if len(sys.argv) > 4 and sys.argv[4] else None
n = 0
for k in sorted(en):
    if pat.search(k) and not (excl and excl.search(k)):
        print(k, '|', en[k].replace('\n', ' ')[:160], '|', iw.get(k, '-').replace('\n', ' ')[:160])
        n += 1
print(n, 'strings')
