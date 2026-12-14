#!/bin/bash
# Sade'yi Gradle olmadan derler: aapt2 → javac → d8 → zipalign → apksigner. Kullanım: bash derle.sh
# Gerekenler: JDK 17, Android SDK (build-tools ve bir platform). ANDROID_HOME tanımlı olmalı.
set -e
cd "$(dirname "$0")"
[ -f "$HOME/Android/ortam.sh" ] && source "$HOME/Android/ortam.sh"
if [ -z "$ANDROID_HOME" ] && [ -d "$HOME/Library/Android/sdk" ]; then export ANDROID_HOME="$HOME/Library/Android/sdk"; fi
[ -z "$ANDROID_HOME" ] && { echo "Android SDK bulunamadı (ANDROID_HOME)."; exit 1; }
BT="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)"
JAR="$(ls "$ANDROID_HOME"/platforms/*/android.jar | sort -V | tail -1)"

rm -rf out; mkdir -p out/gen out/classes out/dex
"${BT}aapt2" compile --dir res -o out/res.zip
"${BT}aapt2" link -o out/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml --java out/gen out/res.zip \
  --min-sdk-version 21 --target-sdk-version 30
find src out/gen -name '*.java' > out/kaynaklar.txt
javac -encoding UTF-8 --release 8 -classpath "$JAR" -d out/classes -Xlint:-options @out/kaynaklar.txt
find out/classes -name '*.class' > out/siniflar.txt
"${BT}d8" --release --min-api 21 --lib "$JAR" --output out/dex @out/siniflar.txt
(cd out/dex && zip -q ../unsigned.apk classes.dex)
"${BT}zipalign" -f 4 out/unsigned.apk out/aligned.apk

# İmza bilgileri keystore.properties dosyasından okunur (depoya girmez).
# Dosya yoksa bu klasörde bir deneme anahtarı oluşturulup onunla imzalanır.
oku() { grep "^$1=" keystore.properties | cut -d= -f2-; }
if [ -f keystore.properties ]; then
  KS="$(oku storeFile)"; SP="$(oku storePassword)"; AD="$(oku keyAlias)"; KP="$(oku keyPassword)"
else
  KS=deneme.keystore; SP=android; AD=deneme; KP=android
  [ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -alias "$AD" -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$SP" -keypass "$KP" -dname "CN=Sade Deneme"
fi
SP="$SP" KP="$KP" "${BT}apksigner" sign --ks "$KS" --ks-key-alias "$AD" --ks-pass env:SP --key-pass env:KP \
  --out out/Sade.apk out/aligned.apk
echo "TAMAM: $(pwd)/out/Sade.apk"
