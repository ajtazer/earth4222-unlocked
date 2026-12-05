#!/bin/bash
# Build tvarm.apk with the Android SDK command-line tools (no Gradle). Install: see ../router/tv-arm.sh notes / README.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-34/android.jar
rm -rf build; mkdir -p build/classes
javac --release 8 -classpath "$JAR" -Xlint:-options -d build/classes src/com/tazer/tvarm/*.java
"$BT/d8" --min-api 21 --lib "$JAR" --output build $(find build/classes -name '*.class')
"$BT/aapt2" link -o build/base.apk --manifest AndroidManifest.xml -I "$JAR"
(cd build && zip -q base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
# self-signed key, kept beside the source (git-ignored): updates must be signed with the same one
[ -f tvarm.keystore ] || keytool -genkeypair -keystore tvarm.keystore -storepass tvarmtv -keypass tvarmtv -alias tvarm \
  -keyalg RSA -keysize 2048 -validity 10000 -dname CN=tvarm >/dev/null 2>&1
"$BT/apksigner" sign --ks tvarm.keystore --ks-pass pass:tvarmtv --out tvarm.apk build/aligned.apk
echo "built $(pwd)/tvarm.apk"
