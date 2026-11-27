#!/bin/sh
# بناء ملف JAR قابل للتشغيل: dist/POS-Chopped.jar
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir -p out dist
javac -encoding UTF-8 --release 17 -d out src/pos/*.java
printf 'Main-Class: pos.PosApp\n' > out/MANIFEST.MF
jar cfm dist/POS-Chopped.jar out/MANIFEST.MF -C out pos
echo "تم: dist/POS-Chopped.jar"
