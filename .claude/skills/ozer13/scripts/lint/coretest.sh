#!/usr/bin/env bash
# בדיקות core, nlu ו-dicta (המודל הזעיר) של ozer13 ב-JVM מקומי: javac + מהדר Kotlin (kotlin-compiler-embeddable) + JUnit 4,
# בלי Gradle, בלי SDK ובלי אמולטור. core, zim ו-nlu הם Java/Kotlin טהור (org.json - מ-Maven, כמו
# ב-testImplementation), ולכן אפשר להריץ כאן את אותן בדיקות שרצות ב-CI (job test), חוץ מבדיקות voice.
#
#   coretest.sh                       # כל הבדיקות של core ו-nlu
#   coretest.sh ExamplesTest BrainTest NluTest
#   coretest.sh --write-vocab         # כותב מחדש את Vocab.java מתוך הכללים (אחרי שינוי כלל)
#   TAIL=200 coretest.sh ExamplesTest # יותר שורות פלט (למשל שיעור שגיאות ההקלדה)
#   EXTRA=/path/Probe.java coretest.sh Probe   # מחלקת בדיקה זמנית מחוץ למאגר (בחבילה il.ozer.assistant.core)
#
# הספריות (JUnit, hamcrest, פענוח ZIM, org.json - אותן גרסאות כמו ב-app/build.gradle - ומהדר Kotlin בגרסה
# שב-ozer13/build.gradle) יורדות פעם אחת מ-Maven Central לתיקיית מטמון. קודם kotlinc מקמפל את קובצי ה-Kotlin
# (ורואה את קובצי ה-Java), ואז javac את ה-Java מול הפלט שלו - כמו ב-Gradle. טקסט עברי לבדיקה - מקובץ, לא דרך -D (נשבש).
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
CP=$CP:$(jar org/json/json/20240303 json-20240303.jar)
# המודל הזעיר (il.ozer.assistant.dicta): ONNX Runtime ל-JVM, כמו ב-testImplementation
CP=$CP:$(jar com/microsoft/onnxruntime/onnxruntime/1.22.0 onnxruntime-1.22.0.jar)

JAVA_SRC=("$R"/main/java/il/ozer/assistant/core/*.java "$R"/main/java/il/ozer/assistant/zim/*.java "$R"/test/java/il/ozer/assistant/core/*.java)
shopt -s nullglob
KT_SRC=("$R"/main/java/il/ozer/assistant/core/*.kt "$R"/main/java/il/ozer/assistant/nlu/*.kt
        "$R"/main/java/il/ozer/assistant/dicta/*.kt "$R"/test/java/il/ozer/assistant/dicta/*.kt
        "$R"/test/java/il/ozer/assistant/core/*.kt "$R"/test/java/il/ozer/assistant/nlu/*.kt)
shopt -u nullglob

rm -rf "$OUT" && mkdir -p "$OUT"
if [ ${#KT_SRC[@]} -gt 0 ]; then
    KV=$(sed -n "s/.*org\.jetbrains\.kotlin\.android' version '\([0-9.]*\)'.*/\1/p" "$ROOT/ozer13/build.gradle" | head -1)
    KV=${KV:-2.3.21}
    STD=$(jar org/jetbrains/kotlin/kotlin-stdlib/$KV kotlin-stdlib-$KV.jar)
    STD=$STD:$(jar org/jetbrains/annotations/13.0 annotations-13.0.jar)
    KC=$(jar org/jetbrains/kotlin/kotlin-compiler-embeddable/$KV kotlin-compiler-embeddable-$KV.jar)
    KC=$KC:$(jar org/jetbrains/kotlin/kotlin-script-runtime/$KV kotlin-script-runtime-$KV.jar)
    KC=$KC:$(jar org/jetbrains/kotlin/kotlin-daemon-embeddable/$KV kotlin-daemon-embeddable-$KV.jar)
    KC=$KC:$(jar org/jetbrains/kotlin/kotlin-reflect/1.6.10 kotlin-reflect-1.6.10.jar)
    KC=$KC:$(jar org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.8.0 kotlinx-coroutines-core-jvm-1.8.0.jar)
    CP=$CP:$STD
    # קובצי ה-Java ניתנים למהדר רק כדי שיכיר אותם (Brain קורא ל-TransitSkills, FakeEnv ל-FakeMoovidos ולהפך)
    java -Xmx2g -cp "$KC:$STD" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 \
        -nowarn -d "$OUT" -cp "$CP" "${KT_SRC[@]}" "${JAVA_SRC[@]}" 2>&1 | grep -v -e 'Picked up' || true
    [ -f "$OUT/il/ozer/assistant/nlu/Nlu.class" ] || { echo "הקומפילציה של Kotlin נכשלה"; exit 1; }
fi
# shellcheck disable=SC2086
javac -nowarn -encoding UTF-8 -d "$OUT" -cp "$OUT:$CP" "${JAVA_SRC[@]}" ${EXTRA:-} 2>&1 | grep -v -e 'Picked up' -e '^Note:' || true
[ -f "$OUT/il/ozer/assistant/core/Brain.class" ] || { echo "הקומפילציה נכשלה"; exit 1; }

props=()
if [ "${1:-}" = "--write-vocab" ]; then props=(-Dvocab.write=true); shift; set -- VocabTest "$@"; fi
classes=("$@")
if [ ${#classes[@]} -eq 0 ]; then
    for f in "$R"/test/java/il/ozer/assistant/core/*Test.java "$R"/test/java/il/ozer/assistant/core/*Test.kt \
             "$R"/test/java/il/ozer/assistant/nlu/*Test.kt "$R"/test/java/il/ozer/assistant/dicta/*Test.kt; do
        [ -f "$f" ] && classes+=("$(basename "${f%.*}")")
    done
fi
args=()
for c in "${classes[@]}"; do
    if [ -f "$OUT/il/ozer/assistant/nlu/$c.class" ]; then args+=("il.ozer.assistant.nlu.$c")
    elif [ -f "$OUT/il/ozer/assistant/dicta/$c.class" ]; then args+=("il.ozer.assistant.dicta.$c")
    else args+=("il.ozer.assistant.core.$c"); fi
done
cd "$R/.."
# shellcheck disable=SC2086
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 ${JOPTS:-} "${props[@]}" \
    -cp "$OUT:$R/main/resources:$R/test/resources:$CP" org.junit.runner.JUnitCore "${args[@]}" 2>&1 \
    | grep -v -e 'Picked up' -e '^\s*at org.junit' -e '^\s*at java.base' -e '^\s*at jdk.internal' | tail -"${TAIL:-40}"
