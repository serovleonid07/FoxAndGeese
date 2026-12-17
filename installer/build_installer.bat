@echo off
rem Builds the installer: installer\output\FoxAndGeese-Setup.exe
rem Needs: JDK 17+ (javac, jar, jpackage in PATH) and Inno Setup 6 (https://jrsoftware.org/isinfo.php).
rem Run by double click. It takes a few minutes (the game is packed together with Java).
cd /d "%~dp0\.."

where javac >nul 2>nul || (echo javac not found. Install JDK 17+ and add it to PATH. & goto fail)
where jpackage >nul 2>nul || (echo jpackage not found. Install JDK 17+ and add its bin folder to PATH. & goto fail)

rem Find the Inno Setup compiler.
set ISCC=
if exist "%ProgramFiles(x86)%\Inno Setup 6\ISCC.exe" set ISCC=%ProgramFiles(x86)%\Inno Setup 6\ISCC.exe
if exist "%ProgramFiles%\Inno Setup 6\ISCC.exe" set ISCC=%ProgramFiles%\Inno Setup 6\ISCC.exe
if exist "%LocalAppData%\Programs\Inno Setup 6\ISCC.exe" set ISCC=%LocalAppData%\Programs\Inno Setup 6\ISCC.exe
if "%ISCC%"=="" (echo Inno Setup 6 not found. Install it from https://jrsoftware.org/isinfo.php & goto fail)

rem 1. Compile the game and make the jar.
if exist build rmdir /s /q build
mkdir build\classes
dir /s /b src\*.java > build\sources.txt
javac --release 17 -encoding UTF-8 -d build\classes @build\sources.txt || goto fail
robocopy src build\classes /E /XF *.java /XD src\backend src\frontend >nul
if errorlevel 8 goto fail
jar --create --file FoxAndGeese.jar --main-class frontend.ui.Main -C build\classes . || goto fail
rmdir /s /q build

rem 2. Make the program folder with Java inside (exe\FoxAndGeese\FoxAndGeese.exe).
if exist dist rmdir /s /q dist
if exist exe rmdir /s /q exe
mkdir dist
copy /Y FoxAndGeese.jar dist\ >nul
jpackage --type app-image --name FoxAndGeese --input dist --main-jar FoxAndGeese.jar --main-class frontend.ui.Main --icon icon.ico --dest exe --app-version 1.0 || goto fail
rmdir /s /q dist

rem 3. Pack everything into one installer file.
"%ISCC%" installer\FoxAndGeese.iss || goto fail

echo.
echo Done: installer\output\FoxAndGeese-Setup.exe
if not defined CI pause
exit /b 0

:fail
echo.
echo Build failed.
if not defined CI pause
exit /b 1
