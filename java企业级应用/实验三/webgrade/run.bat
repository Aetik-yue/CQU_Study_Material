@echo off
rem ============================================================
rem  Build + deploy + start Tomcat, then open the app.
rem  Usage: run.bat   (port 8080, context /webgrade)
rem ============================================================
setlocal
set "BASE=%~dp0"
set "TOMCAT_HOME=%BASE%..\..\tools\apache-tomcat-10.1.61"
set "JAVA_HOME=C:\Program Files\Zulu\zulu-21"

call "%BASE%build.bat"
if errorlevel 1 exit /b 1

rem -- remove old exploded webapp so the fresh war is deployed
if exist "%TOMCAT_HOME%\webapps\webgrade" rd /s /q "%TOMCAT_HOME%\webapps\webgrade"

rem -- if port 8080 is occupied, try graceful stop first
netstat -ano | findstr /r /c:":8080 .*LISTENING" >nul
if not errorlevel 1 (
    echo [INFO] port 8080 busy, stopping Tomcat first ...
    call "%TOMCAT_HOME%\bin\catalina.bat" stop >nul 2>&1
    ping -n 5 127.0.0.1 >nul
)

echo [INFO] starting Tomcat ...
start "Tomcat webgrade" /min "%TOMCAT_HOME%\bin\catalina.bat" start

echo [INFO] waiting for http://localhost:8080/webgrade/ ...
set /a WAIT=0
:wait_loop
ping -n 3 127.0.0.1 >nul
powershell -NoProfile -Command "try { $r=Invoke-WebRequest -UseBasicParsing -Uri 'http://localhost:8080/webgrade/' -TimeoutSec 2; exit 0 } catch { exit 1 }" >nul 2>&1
if not errorlevel 1 goto ready
set /a WAIT+=1
if %WAIT% lss 30 goto wait_loop
echo [FAIL] Tomcat did not start in time. See %TOMCAT_HOME%\logs\catalina.out
exit /b 1

:ready
echo [OK] app running at http://localhost:8080/webgrade/
start http://localhost:8080/webgrade/
endlocal
