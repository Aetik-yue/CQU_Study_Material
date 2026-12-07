@echo off
cd /d "%~dp0"
call build.bat || exit /b 1
java -cp "target\classes;target\test-classes" com.cqu.chat.IntegrationChatTest 8899
exit /b %errorlevel%
