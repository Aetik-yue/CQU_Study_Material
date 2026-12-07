@echo off
setlocal
cd /d "%~dp0"
if not exist target\classes mkdir target\classes
if not exist target\test-classes mkdir target\test-classes
javac -encoding UTF-8 -d target\classes src\main\java\com\cqu\whiteboard\*.java || exit /b 1
javac -encoding UTF-8 -cp target\classes -d target\test-classes src\test\java\com\cqu\whiteboard\*.java || exit /b 1
echo Build OK
exit /b 0
