@echo off
REM بناء ملف JAR قابل للتشغيل: dist\POS-Chopped.jar
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
if not exist dist mkdir dist
javac -encoding UTF-8 --release 17 -d out src\pos\*.java
if errorlevel 1 pause & exit /b
echo Main-Class: pos.PosApp> out\MANIFEST.MF
jar cfm dist\POS-Chopped.jar out\MANIFEST.MF -C out pos
echo Done: dist\POS-Chopped.jar
pause
