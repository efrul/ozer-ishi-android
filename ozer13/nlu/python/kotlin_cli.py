"""Calls the Kotlin runtime through the command line tool in cli/ (cli/build/libs/nlu-cli.jar), so that Python trains
and evaluates on exactly the text normalisation, slot extraction and inference code that runs on the phone: the tool
compiles the app's own nlu package (app/src/main/java/il/ozer/assistant/nlu). The jar is rebuilt whenever one of its
sources is newer.

Building the jar is a plain JVM build of this tool (Gradle + a JDK 17 or newer), not a build of the app: the app is
built only in CI."""
from __future__ import annotations
import json
import shutil
import subprocess
from pathlib import Path

from common import APP_NLU_SRC, ROOT

CLI = ROOT / "cli"
JAR = CLI / "build" / "libs" / "nlu-cli.jar"


def _sources():
    yield from APP_NLU_SRC.glob("*.kt")
    yield from (CLI / "src").rglob("*.kt")
    yield CLI / "build.gradle.kts"


def build_jar() -> None:
    gradle = shutil.which("gradle") or "/opt/gradle/bin/gradle"
    subprocess.run([gradle, "--no-daemon", "-q", "cliJar"], cwd=CLI, check=True)


def ensure_jar() -> None:
    if not JAR.exists() or max(p.stat().st_mtime for p in _sources()) > JAR.stat().st_mtime:
        build_jar()


def run(args: list[str], lines: list[str]) -> list[dict]:
    ensure_jar()
    for s in lines:
        if "\n" in s:
            raise ValueError("texts must be single lines")
    p = subprocess.run(["java", "-jar", str(JAR), *args], input="\n".join(lines) + "\n",
                       capture_output=True, text=True, encoding="utf-8")
    if p.returncode != 0:
        raise RuntimeError(p.stderr)
    out = [json.loads(l) for l in p.stdout.splitlines() if l.strip()]
    if len(out) != len(lines):
        raise RuntimeError(f"expected {len(lines)} outputs, got {len(out)}: {p.stderr[-2000:]}")
    return out


def normalize(texts: list[str]) -> list[dict]:
    """Every classifier normalisation variant (keys nw1md1, nw1md0, nw0md1, nw0md0) per text."""
    return run(["normalize"], texts)


def predict(model: Path, texts: list[str]) -> list[dict]:
    return run(["predict", str(model)], texts)
