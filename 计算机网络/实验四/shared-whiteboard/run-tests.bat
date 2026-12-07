@echo off
cd /d "%~dp0"
call build.bat || exit /b 1
java -cp "target\classes;target\test-classes" com.cqu.whiteboard.IntegrationTest 18888
exit /b %errorlevel%
