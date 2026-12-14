#!/usr/bin/env bash
# בדיקות core של ozer13 ב-JVM מקומי: javac + JUnit 4, בלי Gradle, בלי SDK ובלי אמולטור.
# core ו-zim הם Java טהור, ולכן אפשר להריץ כאן את אותן בדיקות שרצות ב-CI (job test), חוץ מבדיקות voice.
#
#   coretest.sh                       # כל בדיקות core
#   coretest.sh ExamplesTest BrainTest
#   coretest.sh --write-vocab         # כותב מחדש את Vocab.java מתוך הכללים (אחרי שינוי כלל)
#   TAIL=200 coretest.sh ExamplesTest # יותר שורות פלט (למשל שיעור שגיאות ההקלדה)
#   EXTRA=/path/Probe.java coretest.sh Probe   # מחלקת בדיקה זמנית מחוץ למאגר (בחבילה il.ozer.assistant.core)
#
# הספריות (JUnit, hamcrest, ופענוח ZIM - אותן גרסאות כמו ב-app/build.gradle) יורדות פעם אחת מ-Maven Central
# לתיקיית מטמון. טקסט עברי לבדיקה - מקובץ, לא דרך -D (נשבש).
set -euo pipefail
ROOT=$(git -C "$(dirname "$0")" rev-parse --show-toplevel)
R=$ROOT/ozer13/app/src
CACHE=${CORETEST_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/ozer13-coretest}
L=$CACHE/lib
OUT=$CACHE/out
mkdir -p "$L"

M=https://repo1.maven.org/maven2
jar() {   # jar <נתיב ב-Maven> <שם קובץ>
    [ -s "$L/$2" ] || curl -fsSL --retry 3 -o "$L/$2" "$M/$1/$2" || { echo "הורדה נכשלה: $2" >&2; exit 1; }
    printf '%s' "$L/$2"
}
CP=$(jar junit/junit/4.13.2 junit-4.13.2.jar)
CP=$CP:$(jar org/hamcrest/hamcrest-core/1.3 hamcrest-core-1.3.jar)
CP=$CP:$(jar com/github/luben/zstd-jni/1.5.5-6 zstd-jni-1.5.5-6.jar)
CP=$CP:$(jar io/airlift/aircompressor/0.27 aircompressor-0.27.jar)
CP=$CP:$(jar org/tukaani/xz/1.9 xz-1.9.jar)

rm -rf "$OUT" && mkdir -p "$OUT"
# shellcheck disable=SC2086
javac -nowarn -encoding UTF-8 -d "$OUT" -cp "$CP" "$R"/main/java/il/ozer/assistant/core/*.java "$R"/main/java/il/ozer/assistant/zim/*.java \
    "$R"/test/java/il/ozer/assistant/core/*.java ${EXTRA:-} 2>&1 | grep -v -e 'Picked up' -e '^Note:' || true
[ -f "$OUT/il/ozer/assistant/core/Brain.class" ] || { echo "הקומפילציה נכשלה"; exit 1; }

props=()
if [ "${1:-}" = "--write-vocab" ]; then props=(-Dvocab.write=true); shift; set -- VocabTest "$@"; fi
classes=("$@")
if [ ${#classes[@]} -eq 0 ]; then
    for f in "$R"/test/java/il/ozer/assistant/core/*Test.java; do classes+=("$(basename "$f" .java)"); done
fi
args=(); for c in "${classes[@]}"; do args+=("il.ozer.assistant.core.$c"); done
cd "$R/.."
# shellcheck disable=SC2086
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 ${JOPTS:-} "${props[@]}" -cp "$OUT:$CP" org.junit.runner.JUnitCore "${args[@]}" 2>&1 \
    | grep -v -e 'Picked up' -e '^\s*at org.junit' -e '^\s*at java.base' -e '^\s*at jdk.internal' | tail -"${TAIL:-40}"
