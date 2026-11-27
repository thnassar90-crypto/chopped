#!/bin/sh
# تشغيل البرنامج على Linux / macOS
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac -encoding UTF-8 -d out src/pos/*.java && java -Dfile.encoding=UTF-8 -cp out pos.PosApp
