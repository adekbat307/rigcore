#!/usr/bin/env bash
set -euo pipefail

if [ -z "${JAVA_HOME:-}" ] && [ -d "/data/user/0/com.agy/files/usr/lib/jvm/java-21-openjdk" ]; then
    export JAVA_HOME="/data/user/0/com.agy/files/usr/lib/jvm/java-21-openjdk"
fi
if [ -n "${JAVA_HOME:-}" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
if [ -d "/data/user/0/com.agy/files/usr/bin" ]; then
    export PATH="/data/user/0/com.agy/files/usr/bin:$PATH"
fi

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MAIN_JAVA_DIR="$PROJECT_DIR/app/src/main/java"
TEST_JAVA_DIR="$PROJECT_DIR/tests/java"
CACHE_BASE="${XDG_CACHE_HOME:-${HOME:-/tmp}/.cache}"
TEST_CACHE_DIR="${RIGCORE_TEST_CACHE:-$CACHE_BASE/rigcore-tests}"
CLASSES_DIR="$TEST_CACHE_DIR/classes"
SOURCES_FILE="$TEST_CACHE_DIR/sources.txt"
CLASSES_LIST_FILE="$TEST_CACHE_DIR/test_classes.txt"

rm -rf "$TEST_CACHE_DIR"
mkdir -p "$CLASSES_DIR"

python3 - "$MAIN_JAVA_DIR" "$TEST_JAVA_DIR" "$SOURCES_FILE" "$CLASSES_LIST_FILE" <<'PY'
import os
import re
import sys

main_dir, test_dir, sources_out, classes_out = sys.argv[1:5]
android_import_re = re.compile(r'^\s*import\s+(?:static\s+)?android\.', re.MULTILINE)
sources = []
test_classes = []

if os.path.isdir(main_dir):
    for root, _, files in os.walk(main_dir):
        for name in sorted(files):
            if not name.endswith(".java"):
                continue
            path = os.path.join(root, name)
            with open(path, "r", encoding="utf-8") as fh:
                content = fh.read()
            if android_import_re.search(content):
                continue
            sources.append(path)

if os.path.isdir(test_dir):
    for root, _, files in os.walk(test_dir):
        for name in sorted(files):
            if not name.endswith(".java"):
                continue
            path = os.path.join(root, name)
            sources.append(path)
            if name.endswith("Test.java"):
                rel = os.path.relpath(path, test_dir)
                fqcn = rel[:-5].replace(os.sep, ".")
                test_classes.append(fqcn)

sources.sort()
test_classes.sort()

with open(sources_out, "w", encoding="utf-8") as fh:
    for src in sources:
        escaped = src.replace("\\", "\\\\").replace('"', '\\"')
        fh.write(f'"{escaped}"\n')

with open(classes_out, "w", encoding="utf-8") as fh:
    for cls in test_classes:
        fh.write(cls + "\n")
PY

if [ ! -s "$SOURCES_FILE" ]; then
    echo "ERROR: No Java sources found to compile." >&2
    exit 1
fi

if [ ! -s "$CLASSES_LIST_FILE" ]; then
    echo "ERROR: No *Test.java classes found under $TEST_JAVA_DIR." >&2
    exit 1
fi

mapfile -t TEST_CLASSES < "$CLASSES_LIST_FILE"

echo "Compiling pure-JVM sources and tests..."
javac --release 17 -encoding UTF-8 -Xlint:all -d "$CLASSES_DIR" "@$SOURCES_FILE"

echo "Running ${#TEST_CLASSES[@]} test class(es)..."
java "-Drigcore.project.root=$PROJECT_DIR" -cp "$CLASSES_DIR" io.github.adekbat307.rigcore.TestRunner "${TEST_CLASSES[@]}"
