@echo off
rem ============================================================
rem  stop.bat - kill the process listening on port 8080
rem  per-pid result is echoed (KILLED / NOT-KILLED) from the
rem  taskkill errorlevel - failures are never swallowed.
rem  exit code: 0 = nothing to stop (no listener, goal already met)
rem                or at least one taskkill succeeded,
rem             1 = a listener existed but every kill attempt failed
rem ============================================================
setlocal
set "KILLED=0"
set "FOUND=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    set "FOUND=1"
    echo [stop] killing pid %%P ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [stop] NOT-KILLED pid %%P.
    ) else (
        echo [stop] KILLED pid %%P.
        set "KILLED=1"
    )
)
if "%KILLED%"=="1" (
    rem at least one successful kill - the port holder is gone
    endlocal
    exit /b 0
)
rem nothing was listening: goal already met, count as success
if "%FOUND%"=="1" goto all_failed
echo [stop] no listener on port 8080. nothing to stop.
endlocal
exit /b 0
:all_failed
echo [stop] listener found but every kill attempt failed.
endlocal
exit /b 1
