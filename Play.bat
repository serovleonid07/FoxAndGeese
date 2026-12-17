@echo off
rem Builds the game if the JAR is missing, then starts it.
cd /d "%~dp0"
where javaw >nul 2>nul || (echo Java is not installed. Install JDK 17+ and try again. & pause & exit /b 1)
if not exist FoxAndGeese.jar (
    echo Game file not found. Building the game...
    call build.bat
    if errorlevel 1 exit /b 1
)
start "" javaw -jar FoxAndGeese.jar
