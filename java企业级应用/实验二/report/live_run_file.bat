@echo off
chcp 65001 >nul
cd /d "%~dp0..\rbac-cli"
title RBAC Permission Management System
if exist test\live_tasks.tsv del /q test\live_tasks.tsv
java -Dstdin.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dui.forceInteractive=true -Dstorage.task=file -Dstorage.task.file=test\live_tasks.tsv -jar target\rbac-cli.jar < "%1"
echo.
pause
