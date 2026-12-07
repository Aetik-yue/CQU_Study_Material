@echo off
rem ============================================================
rem  Build webgrade.war and copy it to Tomcat webapps.
rem  Pure ASCII + CRLF required (encoding pitfalls on Windows).
rem ============================================================
setlocal
set "BASE=%~dp0"
set "TOMCAT_HOME=%BASE%..\..\tools\apache-tomcat-10.1.61"
set "JAVA_HOME=C:\Program Files\Zulu\zulu-21"

cd /d "%BASE%"
echo [INFO] mvn package ...
call mvn -q -DskipTests package
if errorlevel 1 (
    echo [FAIL] maven build failed.
    exit /b 1
)

if not exist "%TOMCAT_HOME%\webapps" mkdir "%TOMCAT_HOME%\webapps"
copy /y "%BASE%target\webgrade.war" "%TOMCAT_HOME%\webapps\" >nul
if errorlevel 1 (
    echo [FAIL] copy war failed. Check TOMCAT_HOME=%TOMCAT_HOME%
    exit /b 1
)
echo [OK] build done. war copied to Tomcat webapps.
endlocal
