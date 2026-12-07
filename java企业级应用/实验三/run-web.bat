@echo off
rem ============================================================
rem  WebGrade one-click launcher
rem    1. start portable MySQL (if not running)
rem    2. reuse Tomcat if already up, otherwise build/deploy/start
rem    3. wait until the app answers, then open the browser
rem  Pure ASCII + CRLF (Windows cmd encoding safety).
rem ============================================================
setlocal enabledelayedexpansion
title WebGrade One-Click Launcher
color 0A

set "BASE=%~dp0"
set "TOMCAT_HOME=%BASE%..\tools\apache-tomcat-10.1.61"
set "WEBGRADE=%BASE%webgrade"
set "JAVA_HOME=C:\Program Files\Zulu\zulu-21"
set "CATALINA_HOME=%TOMCAT_HOME%"
set "URL=http://localhost:8080/webgrade/"
for %%i in ("%BASE%..\tools") do set "TOOLS=%%~fi"
set "MYSQL_BAT=%TOOLS%\mysql-start.bat"
set "MYSQL_STOP=%TOOLS%\mysql-stop.bat"
set "WAR=%TOMCAT_HOME%\webapps\webgrade.war"

echo.
echo  ============================================================
echo    WebGrade - RBAC Student Score Management (Java Web)
echo  ============================================================
echo.

rem ---------------- [1/5] MySQL ----------------
echo [1/5] Checking MySQL on port 3306 ...
call :port_open 3306
if not errorlevel 1 goto mysql_already
echo       Starting portable MySQL ...
if not exist "%MYSQL_BAT%" goto mysql_missing
call "%MYSQL_BAT%" >nul 2>&1
call :wait_port 3306 13
if errorlevel 1 goto mysql_timeout
echo       MySQL started.
goto tomcat_check

:mysql_already
echo       MySQL is already running.
goto tomcat_check

:mysql_missing
echo [ERROR] Not found: %MYSQL_BAT%
goto fail

:mysql_timeout
echo [ERROR] MySQL did not start within ~40s.
echo         Try running it manually: %MYSQL_BAT%
goto fail

rem ---------------- [2/5] Tomcat already running? ----------------
:tomcat_check
echo [2/5] Checking Tomcat on port 8080 ...
call :port_open 8080
if errorlevel 1 goto war_check
curl -s -f -o NUL "%URL%login" >nul 2>&1
if errorlevel 1 goto port_busy
echo       WebGrade is already running - skip build/start.
goto open_browser

:port_busy
echo [ERROR] Port 8080 is used by another program (not responding as WebGrade).
echo         Close that program, then run this script again.
goto fail

rem ---------------- [3/5] WAR present? ----------------
:war_check
echo [3/5] Checking deployed WAR ...
if exist "%WAR%" goto war_ok
echo       WAR not found - building with Maven, please wait ...
pushd "%WEBGRADE%"
call mvn -q -DskipTests package
if errorlevel 1 goto build_failed
popd
copy /y "%WEBGRADE%\target\webgrade.war" "%TOMCAT_HOME%\webapps\" >nul
if errorlevel 1 goto copy_failed
echo       Build done.
goto start_tomcat

:war_ok
echo       WAR found. Starting directly (no rebuild).
echo       NOTE: after changing source code use: rebuild.bat
goto start_tomcat

:build_failed
popd
echo [ERROR] Maven build failed. See messages above.
goto fail

:copy_failed
echo [ERROR] Failed to copy war into Tomcat webapps.
goto fail

rem ---------------- [4/5] Start Tomcat ----------------
:start_tomcat
echo [4/5] Starting Tomcat (minimized window) ...
start "Tomcat webgrade" /min "%TOMCAT_HOME%\bin\catalina.bat" start
echo       Tomcat launch requested.

rem ---------------- [5/5] Wait for HTTP ----------------
echo [5/5] Waiting for the application (up to ~3 min) ...
call :wait_http 180
if errorlevel 1 goto http_timeout
echo       Application is up.
goto open_browser

:http_timeout
echo [WARN] No HTTP 200 within 180s. Opening the browser anyway.
echo        Check log: %TOMCAT_HOME%\logs\catalina.out
echo        Then refresh the page once Tomcat finishes deploying.

rem ---------------- open browser ----------------
:open_browser
start "" "%URL%"
echo.
echo  ============================================================
echo    URL      : %URL%
echo    Accounts : admin/Admin@123   t001/Teacher@123   s001/Student@123
echo    Stop all : %WEBGRADE%\stop.bat
echo               %MYSQL_STOP%
echo  ============================================================
echo.
echo  This window closes itself in 8 seconds.
ping -n 9 127.0.0.1 >nul
exit /b 0

:fail
echo.
echo [FAILED] Nothing was started. Read the messages above.
pause
exit /b 1

rem ==================== subroutines ====================

:port_open
rem %1 = port. errorlevel 0 when LISTENING.
netstat -ano | findstr ":%1 " | findstr "LISTENING" >nul
exit /b %errorlevel%

:wait_port
rem %1 = port, %2 = max tries (about 3s each)
set /a _n=0
:wait_port_loop
call :port_open %1
if not errorlevel 1 exit /b 0
set /a _n+=1
if !_n! geq %2 exit /b 1
ping -n 3 127.0.0.1 >nul
goto wait_port_loop

:wait_http
rem %1 = max seconds (checked every ~3s)
set /a _n=0
:wait_http_loop
curl -s -f -o NUL "%URL%login" >nul 2>&1
if not errorlevel 1 exit /b 0
set /a _n+=3
if !_n! geq %1 exit /b 1
ping -n 3 127.0.0.1 >nul
goto wait_http_loop
