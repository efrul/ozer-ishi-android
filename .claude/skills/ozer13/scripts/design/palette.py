"""צבעי המותג (brand_*) מצבע בסיס: Material 3 TonalSpot (spec 2021), לבהיר (values) ולכהה (values-night).

הפעלה: python3 -I palette.py <seed #RRGGBB> <res dir> <lib dir>
  lib dir - תיקייה שהותקן אליה materialyoucolor==3.1.0:
            python3 -m pip install -q --target "$SCRATCH/pylib" materialyoucolor==3.1.0
הבסיס הנוכחי של עוזר: #1E6F7A (נכתב ל-brand_colors.xml). מעליו האפליקציה משתמשת בצבעים מהטפט לפי העדפה.
ברירת המחדל של הספרייה היא spec 2025 - כאן במכוון 2021, כמו בקבצים הקיימים.
"""
import sys

if len(sys.argv) < 4:
    print(__doc__)
    sys.exit(2)
seed_hex, res, lib = sys.argv[1], sys.argv[2], sys.argv[3]
sys.path.insert(0, lib)
from materialyoucolor.hct import Hct  # noqa: E402
from materialyoucolor.scheme.scheme_tonal_spot import SchemeTonalSpot  # noqa: E402
from materialyoucolor.dynamiccolor.material_dynamic_colors import MaterialDynamicColors as M  # noqa: E402

ROLES = ['primary', 'onPrimary', 'primaryContainer', 'onPrimaryContainer', 'secondary', 'onSecondary',
         'secondaryContainer', 'onSecondaryContainer', 'tertiary', 'onTertiary', 'tertiaryContainer',
         'onTertiaryContainer', 'error', 'onError', 'errorContainer', 'onErrorContainer', 'surface', 'onSurface',
         'onSurfaceVariant', 'surfaceDim', 'surfaceBright', 'surfaceContainerLowest', 'surfaceContainerLow',
         'surfaceContainer', 'surfaceContainerHigh', 'surfaceContainerHighest', 'outline', 'outlineVariant',
         'inverseSurface', 'inverseOnSurface', 'inversePrimary', 'surfaceVariant', 'primaryFixed',
         'primaryFixedDim', 'onPrimaryFixed', 'onPrimaryFixedVariant']
seed = int(seed_hex.lstrip('#'), 16) | 0xFF000000


def snake(r):
    return ''.join('_' + c.lower() if c.isupper() else c for c in r)


for dark, folder in ((False, 'values'), (True, 'values-night')):
    s = SchemeTonalSpot(Hct.from_int(seed), dark, 0.0, spec_version='2021')
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             '<!-- Material 3 color roles generated (material-color-utilities, TonalSpot 2021) from seed %s - %s -->'
             % (seed_hex, 'dark' if dark else 'light'),
             '<resources>']
    for r in ROLES:
        lines.append('    <color name="brand_%s">#%06X</color>' % (snake(r), getattr(M, r).get_argb(s) & 0xFFFFFF))
    lines.append('</resources>')
    with open('%s/%s/brand_colors.xml' % (res, folder), 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines) + '\n')
    print(folder, 'ok')
