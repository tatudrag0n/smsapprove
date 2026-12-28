#!/bin/bash
# Manual signed build (aapt2 + javac + d8 + apksigner), no Gradle daemon.
# Signing key: ../signing/ (persistent, gitignored). Refuses to build without it.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_SDK:-$HOME/workspace/android-build/android-sdk}
BT=$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)
export PATH="$BT:$PATH"
SDK_JAR="$SDK/platforms/android-36/android.jar"
KEYSTORE="$PWD/../signing/keystore.jks"
[ -f "$KEYSTORE" ] && [ -f "$PWD/../signing/password.txt" ] || { echo "signing key missing" >&2; exit 1; }
OUT=build; rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/dex"
sed 's|<manifest |<manifest package="app.otponly" |' app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
mkdir -p "$OUT/res" "$OUT/gen"
aapt2 compile --dir app/src/main/res -o "$OUT/res/res.zip"
aapt2 link -I "$SDK_JAR" --manifest "$OUT/AndroidManifest.xml" \
  --min-sdk-version 26 --target-sdk-version 36 \
  --version-code 12 --version-name 0.1.11 --java "$OUT/gen" \
  -o "$OUT/base.apk" "$OUT/res/res.zip"
javac --release 17 -classpath "$SDK_JAR" -encoding UTF-8 -d "$OUT/classes" \
  $(find app/src/main/java -name '*.java') $(find "$OUT/gen" -name '*.java')
d8 --release --min-api 26 --lib "$SDK_JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cp "$OUT/base.apk" "$OUT/unaligned.apk"
python3 - "$OUT/unaligned.apk" "$OUT/dex/classes.dex" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1], "a", zipfile.ZIP_DEFLATED) as z:
    z.write(sys.argv[2], "classes.dex")
PY
zipalign -f 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"
apksigner sign --ks "$KEYSTORE" --ks-key-alias otponly \
  --ks-pass "file:$PWD/../signing/password.txt" \
  --out "$OUT/smsapprove-0.1.11.apk" "$OUT/aligned.apk"
apksigner verify --print-certs "$OUT/smsapprove-0.1.11.apk" | head -3
ls -l "$OUT/smsapprove-0.1.11.apk"
