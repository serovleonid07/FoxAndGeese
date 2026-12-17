@echo off
rem Builds FoxAndGeese.jar from the sources (needs JDK 17 or newer: javac and jar in PATH).
cd /d "%~dp0"
where javac >nul 2>nul || (echo javac not found. Install JDK 17+ and add it to PATH. & pause & exit /b 1)
if exist build rmdir /s /q build
mkdir build\classes
dir /s /b src\*.java > build\sources.txt
javac --release 17 -encoding UTF-8 -d build\classes @build\sources.txt || (echo Compile error. & pause & exit /b 1)
rem Resources (the folder with pictures and sounds) are copied without naming it: everything in src except .java files.
robocopy src build\classes /E /XF *.java /XD src\backend src\frontend >nul
if errorlevel 8 (echo Copy error. & pause & exit /b 1)
jar --create --file FoxAndGeese.jar --main-class frontend.ui.Main -C build\classes . || (echo jar error. & pause & exit /b 1)
rmdir /s /q build
echo Done: FoxAndGeese.jar
