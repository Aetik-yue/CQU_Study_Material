@echo off
rem ============================================================
rem  WebGrade: stop -> rebuild war -> clean redeploy -> start
rem  Use this after changing Java / JSP / CSS / JS source code.
rem  Pure ASCII + CRLF.
rem ============================================================
setlocal enabledelayedexpansion
title WebGrade Rebuild and Start
color 0E

set "BASE=%~dp0"
set "TOMCAT_HOME=%BASE%..\tools\apache-tomcat-10.1.61"
set "WEBGRADE=%BASE%webgrade"
set "JAVA_HOME=C:\Program Files\Zulu\zulu-21"
set "CATALINA_HOME=%TOMCAT_HOME%"

echo.
echo  ============================================================
echo    WebGrade - rebuild and redeploy
echo  ============================================================
echo.

echo [1/3] Stopping Tomcat (if running) ...
call :port_open 3306
if errorlevel 1 (
    echo [WARN] MySQL is not running - start it first: %BASE%..\tools\mysql-start.bat
    pause
    exit /b 1
)
for /f "tokens=5" %%p in ('netstat -ano ^| findstr ":8080 " ^| findstr "LISTENING"') do (
    echo       killing PID %%p
    taskkill /F /PID %%p >nul 2>&1
)
ping -n 4 127.0.0.1 >nul

echo [2/3] Maven package ...
pushd "%WEBGRADE%"
call mvn -q -DskipTests package
if errorlevel 1 goto build_failed
popd

echo       Removing old exploded webapp and copying new war ...
rd /s /q "%TOMCAT_HOME%\webapps\webgrade" 2>nul
copy /y "%WEBGRADE%\target\webgrade.war" "%TOMCAT_HOME%\webapps\" >nul
if errorlevel 1 goto copy_failed
rd /s /q "%TOMCAT_HOME%\work\Catalina\localhost\webgrade" 2>nul
echo       Deploy done.

echo [3/3] Starting ...
call "%BASE%run-web.bat"
exit /b 0

:build_failed
popd
echo [ERROR] Maven build failed. See messages above.
pause
exit /b 1

:copy_failed
echo [ERROR] Failed to copy war into Tomcat webapps.
pause
exit /b 1

:port_open
netstat -ano | findstr ":%1 " | findstr "LISTENING" >nul
exit /b %errorlevel%
