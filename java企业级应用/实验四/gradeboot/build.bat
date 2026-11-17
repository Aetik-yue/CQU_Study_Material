@echo off
rem ============================================================
rem  build.bat - package gradeboot into target\gradeboot.jar
rem  usage: double click or run from a command prompt
rem ============================================================
setlocal
cd /d "%~dp0"

echo [build] running: mvn -q -DskipTests package ...
call mvn -q -DskipTests package
if errorlevel 1 (
    echo [build] FAILED. See maven output above.
    endlocal
    exit /b 1
)

if not exist "target\gradeboot.jar" (
    echo [build] FAILED. target\gradeboot.jar not found.
    endlocal
    exit /b 1
)

echo [build] OK. target\gradeboot.jar generated.
endlocal
exit /b 0
