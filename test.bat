@echo off
rem Runs the dependency-free regression tests (needs JDK 17 or newer).
cd /d "%~dp0"
if not exist build mkdir build
if exist build\test-classes rmdir /s /q build\test-classes
mkdir build\test-classes
findstr /s /n /c:"import frontend." /c:"import java.awt." /c:"import javax.swing." src\backend\*.java >nul
if not errorlevel 1 (
    echo Backend packages must not depend on frontend or desktop UI classes.
    exit /b 1
)
dir /s /b src\*.java tests\*.java > build\test-sources.txt
javac --release 17 -encoding UTF-8 -d build\test-classes @build\test-sources.txt
if errorlevel 1 exit /b 1
java -ea -cp build\test-classes RegressionTests
