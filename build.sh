#!/usr/bin/env bash
set -euo pipefail

# Override these with JAVA_HOME / ANDROID_HOME (or ANDROID_SDK_ROOT).
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" ]]; then
  echo "ERROR: Set ANDROID_HOME to your Android SDK directory." >&2
  exit 2
fi
BT_VERSION="${ANDROID_BUILD_TOOLS_VERSION:-34.0.0}"
BT="$SDK/build-tools/$BT_VERSION"
PLAT="$SDK/platforms/android-34/android.jar"
for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$PLAT"; do
  [[ -e "$f" ]] || { echo "ERROR: Missing Android build input: $f" >&2; exit 2; }
done
command -v javac >/dev/null || { echo "ERROR: JDK 17+ is required." >&2; exit 2; }
command -v python3 >/dev/null || { echo "ERROR: python3 is required." >&2; exit 2; }

ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT="$ROOT/build"
rm -rf "$OUT" && mkdir -p "$OUT/res" "$OUT/classes" "$OUT/dex" "$OUT/gen" "$OUT/flat"
cd "$ROOT"

"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
unzip -q -o "$OUT/res.zip" -d "$OUT/flat"
"$BT/aapt2" link -o "$OUT/app.unsigned.apk" -I "$PLAT" --manifest AndroidManifest.xml --java "$OUT/gen" --min-sdk-version 24 --target-sdk-version 34 $(find "$OUT/flat" -name '*.flat')
javac -encoding UTF-8 -source 11 -target 11 -classpath "$PLAT" -d "$OUT/classes" $(find src "$OUT/gen" -name '*.java')
"$BT/d8" --lib "$PLAT" --min-api 24 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/app.unsigned.apk" "$OUT/app.apk"
(cd "$OUT" && zip -q app.apk dex/classes.dex)
python3 - "$ROOT" "$OUT/app.apk" <<'PY'
import sys, zipfile
root, apk = sys.argv[1:]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    for name in ('assets/pairs.jsonl.gz', 'assets/stations.jsonl.gz', 'assets/timetable.jsonl.gz'):
        z.write(f'{root}/{name}', name)
print('Assets added.')
PY
"$BT/zipalign" -f 4 "$OUT/app.apk" "$OUT/app.aligned.apk"

# Signing is optional for local compilation. Set KEYSTORE and passwords to produce an installable APK.
if [[ -n "${KEYSTORE:-}" ]]; then
  [[ -f "$KEYSTORE" ]] || { echo "ERROR: KEYSTORE not found: $KEYSTORE" >&2; exit 2; }
  command -v "$BT/apksigner" >/dev/null 2>&1 || { echo "ERROR: apksigner is missing." >&2; exit 2; }
  : "${KEY_ALIAS:?Set KEY_ALIAS when KEYSTORE is provided}"
  : "${KEYSTORE_PASSWORD:?Set KEYSTORE_PASSWORD when KEYSTORE is provided}"
  : "${KEY_PASSWORD:=$KEYSTORE_PASSWORD}"
  "$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEY_PASSWORD" --out "$OUT/egypt-trains.apk" "$OUT/app.aligned.apk"
  "$BT/apksigner" verify "$OUT/egypt-trains.apk"
  echo "Signed APK: $OUT/egypt-trains.apk"
else
  cp "$OUT/app.aligned.apk" "$OUT/egypt-trains-unsigned.apk"
  echo "Unsigned APK: $OUT/egypt-trains-unsigned.apk (sign it before installing)"
fi
