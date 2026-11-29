#!/bin/bash
# Manual build for OPlus Wear Tool (no Gradle environment)
set -e
SDK=/home/user/Doubao/chats/38446915198626562/oplusweartool/.toolchain
JDK=$SDK/jdk/bin
BT=$SDK/sdk/android-14
ANDROID_JAR=$SDK/platform/android-34/android.jar
PROJ=/home/user/Doubao/chats/38446915198626562/oplusweartool
SRC=$PROJ/app/src/main
OUT=$PROJ/build
mkdir -p $OUT/classes $OUT/gen $OUT/dex $OUT/stubs

echo "[1/7] compile xposed stubs (compile-time only)"
find $SDK/stubs_src -name '*.java' > $OUT/stubs_src.txt
$JDK/javac -d $OUT/stubs -source 11 -target 11 -cp $ANDROID_JAR @$OUT/stubs_src.txt

echo "[2/7] aapt2 compile resources"
$BT/aapt2 compile --dir $SRC/res -o $OUT/res.zip

echo "[3/7] aapt2 link (manifest + resources -> base.apk, gen R.java)"
$BT/aapt2 link -o $OUT/base.apk -I $ANDROID_JAR \
    --manifest $SRC/AndroidManifest.xml \
    -A $SRC/assets \
    --java $OUT/gen \
    --min-sdk-version 30 --target-sdk-version 34 \
    --version-code 69 --version-name 2.58 \
    $OUT/res.zip

echo "[4/7] javac app + module classes"
$JDK/javac -d $OUT/classes -source 11 -target 11 \
    -cp $ANDROID_JAR:$OUT/stubs \
    $(find $OUT/gen -name 'R.java')
find $SRC/java -name '*.java' > $OUT/src.txt
$JDK/javac -d $OUT/classes -source 11 -target 11 \
    -cp $ANDROID_JAR:$OUT/stubs:$OUT/classes \
    -sourcepath $SRC/java \
    @$OUT/src.txt

echo "[5/7] d8 dex"
find $OUT/classes -name '*.class' > $OUT/classes.txt
$BT/d8 --release --lib $ANDROID_JAR --min-api 28 --output $OUT/dex @$OUT/classes.txt

echo "[6/7] package dex into apk"
cd $OUT/dex && zip -q -j $OUT/base.apk classes.dex

echo "[7/7] zipalign + sign"
$BT/zipalign -f 4 $OUT/base.apk $OUT/unaligned.apk
if [ ! -f $SDK/debug.keystore ]; then
    $JDK/keytool -genkeypair -keystore $SDK/debug.keystore -alias debug \
        -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=OPlusWearTool, OU=dev, O=dev, L=dev, S=dev, C=CN"
fi
$BT/apksigner sign --ks $SDK/debug.keystore --ks-pass pass:android --key-pass pass:android \
    --out $PROJ/OPlusWearTool.apk $OUT/unaligned.apk

echo "DONE -> $PROJ/OPlusWearTool.apk"
$BT/apksigner verify --verbose $PROJ/OPlusWearTool.apk | head -5
ls -la $PROJ/OPlusWearTool.apk
