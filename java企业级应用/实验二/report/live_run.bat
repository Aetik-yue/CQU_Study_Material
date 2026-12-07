@echo off
chcp 65001 >nul
cd /d "%~dp0..\rbac-cli"
title RBAC Permission Management System
java -Dstdin.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dui.forceInteractive=true -jar target\rbac-cli.jar < "%1"
echo.
pause
