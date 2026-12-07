@echo off
chcp 65001 >nul
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -d out src\com\netchat\protocol\*.java src\com\netchat\server\*.java src\com\netchat\client\*.java src\com\netchat\*.java
if %ERRORLEVEL% NEQ 0 (
    echo Build failed!
    pause
    exit /b 1
)
echo Build succeeded: out\
