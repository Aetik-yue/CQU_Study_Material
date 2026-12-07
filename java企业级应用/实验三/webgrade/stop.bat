@echo off
rem ============================================================
rem  Stop the Tomcat running webgrade (graceful shutdown).
rem ============================================================
setlocal
set "TOMCAT_HOME=%~dp0..\..\tools\apache-tomcat-10.1.61"
set "JAVA_HOME=C:\Program Files\Zulu\zulu-21"

call "%TOMCAT_HOME%\bin\catalina.bat" stop
ping -n 6 127.0.0.1 >nul

netstat -ano | findstr /r /c:":8080 .*LISTENING" >nul
if not errorlevel 1 (
    echo [WARN] port 8080 still in use. Run: taskkill /F /PID ^(netstat -ano ^| findstr 8080^)
    exit /b 1
)
echo [OK] Tomcat stopped.
endlocal
