"""בודק שכל קישור שמצוטט בדוח מחקר מופיע ברשימות המחקר (כדי שלא ייכנס קישור שאף חוקר לא ראה).
הפעלה: python3 -I urlcheck.py <report.md> <notes dir>
"""
import re, glob, sys
report = sys.argv[1]
notes_dir = sys.argv[2]
txt = open(report, encoding='utf-8').read()
notes = ''
for f in glob.glob(notes_dir + '/*.md'):
    notes += open(f, encoding='utf-8').read() + '\n'
urls = re.findall(r'\]\((https?://[^)\s]+)\)', txt)
print('total citations:', len(urls), 'unique:', len(set(urls)))
missing = [u for u in sorted(set(urls)) if u not in notes]
print('missing from notes:', len(missing))
for u in missing:
    print('  ', u)
