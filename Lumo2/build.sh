#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
: "${BT:=$ANDROID_HOME/build-tools/35.0.0}" "${JAR:=$ANDROID_HOME/platforms/android-35/android.jar}"
rm -rf out
mkdir -p out/classes
"$BT/aapt2" compile --dir res -o out/res.zip
"$BT/aapt2" link --manifest AndroidManifest.xml -I "$JAR" --min-sdk-version 26 --target-sdk-version 35 -A assets -o out/base.apk out/res.zip
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" -d out/classes $(find src -name '*.java')
"$BT/d8" --lib "$JAR" --min-api 26 --output out $(find out/classes -name '*.class')
(cd out && zip -q base.apk classes.dex)
"$BT/zipalign" -f -p 4 out/base.apk out/aligned.apk
: "${LUMO_KEY:=$HOME/.android/lumo-test.p12}"
mkdir -p "$(dirname "$LUMO_KEY")"
if [ ! -f "$LUMO_KEY" ]; then
 keytool -genkeypair -keystore "$LUMO_KEY" -storepass android -keypass android -alias lumo -dname "CN=Lumo Studio Development" -keyalg RSA -keysize 3072 -validity 10000
fi
"$BT/apksigner" sign --ks "$LUMO_KEY" --ks-pass pass:android --out out/LUMO-Studio-2.0.apk out/aligned.apk
"$BT/apksigner" verify --verbose out/LUMO-Studio-2.0.apk
