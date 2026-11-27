@echo off
REM تشغيل البرنامج على Windows
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
javac -encoding UTF-8 -d out src\pos\*.java
if errorlevel 1 pause & exit /b
java -Dfile.encoding=UTF-8 -cp out pos.PosApp
