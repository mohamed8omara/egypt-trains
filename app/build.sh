#!/bin/bash
set -e
: "${JAVA_HOME:=/usr/lib/jvm/java-17-openjdk-amd64}"
export JAVA_HOME
export PATH=$JAVA_HOME/bin:$PATH
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT=$SDK/build-tools/34.0.0
PLAT=$SDK/platforms/android-34/android.jar
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/res build/classes build/dex build/gen
$BT/aapt2 compile --dir res -o build/res.zip
mkdir -p build/flat
unzip -q -o build/res.zip -d build/flat
$BT/aapt2 link -o build/app.unsigned.apk -I $PLAT --manifest AndroidManifest.xml --java build/gen --min-sdk-version 24 --target-sdk-version 34 $(find build/flat -name "*.flat")
javac -encoding UTF-8 -source 11 -target 11 -classpath $PLAT -d build/classes $(find src build/gen -name '*.java')
$BT/d8 --lib $PLAT --min-api 24 --output build/dex $(find build/classes -name '*.class')
cd build
cp app.unsigned.apk app.apk
zip -q app.apk -j dex/classes.dex
cd ..
python3 - <<'PY'
import zipfile,shutil,os
src='build/app.apk'; tmp='build/app2.apk'
shutil.copy(src,tmp)
z=zipfile.ZipFile(tmp,'a',zipfile.ZIP_DEFLATED)
for f in ['assets/fonts/khebrat-regular.ttf','assets/fonts/khebrat-bold.ttf','assets/pairs.jsonl.gz','assets/stations.jsonl.gz','assets/timetable.jsonl.gz']:
    z.write(f,f)
z.close()
shutil.move(tmp,src)
print("assets added")
PY
$BT/zipalign -f 4 build/app.apk build/app.aligned.apk
mkdir -p dist
if [ -n "${KS_PASS_FILE:-}" ]; then
  KS_PASS_ARG="file:$KS_PASS_FILE"
else
  KS_PASS_ARG="pass:${KS_PASS:?set KS_PASS_FILE or KS_PASS to the keystore password}"
fi
if [ -n "${KEY_PASS_FILE:-}" ]; then
  KEY_PASS_ARG="file:$KEY_PASS_FILE"
elif [ -n "${KEY_PASS:-}" ]; then
  KEY_PASS_ARG="pass:$KEY_PASS"
else
  KEY_PASS_ARG="$KS_PASS_ARG"
fi
$BT/apksigner sign --ks "${KEYSTORE:?set KEYSTORE to your release keystore}" --ks-pass "$KS_PASS_ARG" --key-pass "$KEY_PASS_ARG" --out dist/egypt-trains-2.4-24.apk build/app.aligned.apk
$BT/apksigner verify --print-certs dist/egypt-trains-2.4-24.apk | head -5
ls -la dist/egypt-trains-2.4-24.apk
