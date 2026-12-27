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

if [ -z "${ANDROID_JAR:-}" ]; then
    for candidate in \
        "${ANDROID_SDK_ROOT:-}/platforms/android-35/android.jar" \
        "${ANDROID_HOME:-}/platforms/android-35/android.jar" \
        "${HOME:-}/android-sdk/platforms/android-35/android.jar" \
        "/data/user/0/com.agy/files/android-sdk/platforms/android-35/android.jar"; do
        if [ -f "$candidate" ]; then
            ANDROID_JAR="$candidate"
            break
        fi
    done
fi

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MAIN_DIR="$PROJECT_DIR/app/src/main"
MANIFEST="$MAIN_DIR/AndroidManifest.xml"
RES_DIR="$MAIN_DIR/res"
JAVA_DIR="$MAIN_DIR/java"

CACHE_BASE="${XDG_CACHE_HOME:-${HOME:-/tmp}/.cache}"
CACHE_DIR="${RIGCORE_BUILD_CACHE:-$CACHE_BASE/rigcore-build}"
KEYSTORE="${RIGCORE_KEYSTORE:-$CACHE_DIR/debug.keystore}"
WORK_DIR="$CACHE_DIR/work"
DIST_DIR="$PROJECT_DIR/dist"
DIST_APK="$DIST_DIR/RigCore-0.1-beta.apk"

if [ -z "${ANDROID_JAR:-}" ] || [ ! -f "$ANDROID_JAR" ]; then
    echo "ERROR: ANDROID_JAR not found. Set ANDROID_JAR or ANDROID_SDK_ROOT (android-35)." >&2
    exit 1
fi

rm -rf "$WORK_DIR"
mkdir -p "$WORK_DIR/gen" "$WORK_DIR/classes" "$WORK_DIR/dex" "$DIST_DIR"

echo "[1/6] Compiling resources with aapt2..."
aapt2 compile --dir "$RES_DIR" -o "$WORK_DIR/res.zip"

echo "[2/6] Linking APK and generating R.java..."
aapt2 link \
    -I "$ANDROID_JAR" \
    --manifest "$MANIFEST" \
    --java "$WORK_DIR/gen" \
    --min-sdk-version 28 \
    --target-sdk-version 35 \
    --version-code 250 \
    --version-name "0.1-beta" \
    -o "$WORK_DIR/base.apk" \
    "$WORK_DIR/res.zip"

echo "[3/6] Compiling Java sources (--release 17)..."
python3 - "$JAVA_DIR" "$WORK_DIR/gen" "$WORK_DIR/sources.txt" <<'PY'
import os
import sys

java_dir, gen_dir, out_file = sys.argv[1:4]
sources = []
for base in (java_dir, gen_dir):
    if not os.path.isdir(base):
        continue
    for root, _, files in os.walk(base):
        for name in sorted(files):
            if name.endswith(".java"):
                sources.append(os.path.join(root, name))
sources.sort()
with open(out_file, "w", encoding="utf-8") as fh:
    for src in sources:
        escaped = src.replace("\\", "\\\\").replace('"', '\\"')
        fh.write(f'"{escaped}"\n')
PY

javac --release 17 -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$WORK_DIR/classes" "@$WORK_DIR/sources.txt"

echo "[4/6] Converting bytecode to DEX (d8 --min-api 28)..."
mapfile -d '' CLASS_FILES < <(find "$WORK_DIR/classes" -type f -name '*.class' -print0 | sort -z)
if [ "${#CLASS_FILES[@]}" -eq 0 ]; then
    echo "ERROR: No compiled .class files found." >&2
    exit 1
fi
d8 --min-api 28 --lib "$ANDROID_JAR" --output "$WORK_DIR/dex" "${CLASS_FILES[@]}"

echo "[5/6] Packaging and aligning APK..."
cp "$WORK_DIR/base.apk" "$WORK_DIR/unsigned.apk"
python3 - "$WORK_DIR/unsigned.apk" "$WORK_DIR/dex" <<'PY'
import os
import sys
import zipfile

apk_path, dex_dir = sys.argv[1:3]
dex_files = sorted(f for f in os.listdir(dex_dir) if f.endswith(".dex"))
if not dex_files:
    raise SystemExit("No .dex files produced by d8")
with zipfile.ZipFile(apk_path, "a", compression=zipfile.ZIP_DEFLATED) as zf:
    for dex in dex_files:
        zf.write(os.path.join(dex_dir, dex), arcname=dex)
PY

zipalign -f -p 4 "$WORK_DIR/unsigned.apk" "$WORK_DIR/aligned.apk"

echo "[6/6] Signing APK..."
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair \
        -keystore "$KEYSTORE" \
        -storepass android \
        -keypass android \
        -alias androiddebugkey \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -dname "CN=RigCore Debug,O=RigCore,C=RU"
fi

rm -f "$DIST_APK" "$DIST_APK.idsig"
apksigner sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias androiddebugkey \
    --out "$DIST_APK" \
    "$WORK_DIR/aligned.apk"

apksigner verify --verbose "$DIST_APK"
APK_BYTES=$(wc -c < "$DIST_APK")
if [ "$APK_BYTES" -ge 5242880 ]; then
    echo "ERROR: APK size $APK_BYTES bytes exceeds 5 MB limit!" >&2
    exit 1
fi

if [ -n "${RIGCORE_EXPORT_DIR:-}" ] && [ -d "$RIGCORE_EXPORT_DIR" ]; then
    cp -f "$DIST_APK" "$RIGCORE_EXPORT_DIR/RigCore-0.1-beta.apk"
elif [ -d "/storage/emulated/0/Documents" ]; then
    cp -f "$DIST_APK" "/storage/emulated/0/Documents/RigCore-0.1-beta.apk"
fi

ls -lh "$DIST_APK"
echo "Build complete: $DIST_APK ($APK_BYTES bytes)"
