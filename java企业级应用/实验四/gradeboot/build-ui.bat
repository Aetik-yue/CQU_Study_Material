@echo off
rem ============================================================
rem  build-ui.bat - build the Vue UI and copy dist into the
rem  backend static resources folder (src\main\resources\static).
rem  usage: run build.bat AFTER this script, so the jar picks up
rem  the fresh UI build output.
rem  steps:
rem    a) npm install (npmmirror first, fallback default registry)
rem    b) npm run build
rem    c) clean old UI build output from static
rem       (rmdir stale folder first: old hash chunks must not leak
rem       into the new jar, see implement.md pitfall 19; a rmdir
rem       failure only warns - it must not block the build)
rem    d) xcopy dist -> src\main\resources\static
rem ============================================================
setlocal
rem enter the UI project directory (quoted: path contains non-ASCII chars)
cd /d "%~dp0..\gradeboot-ui"

echo [ui] step a) npm install (npmmirror registry first) ...
call npm install --registry=https://registry.npmmirror.com
if errorlevel 1 (
    echo [ui] npmmirror install failed, fallback to default registry ...
    call npm install
)
if errorlevel 1 (
    echo [ui] FAILED. npm install error.
    endlocal
    exit /b 1
)

echo [ui] step b) npm run build ...
call npm run build
if errorlevel 1 (
    echo [ui] FAILED. npm run build error.
    endlocal
    exit /b 1
)

echo [ui] step c) clean old UI build output in backend static ...
rem remove the whole folder so stale hashed chunks (index-XXXX.js)
rem from a previous build are never packed into the jar;
rem skip the warn entirely when static does not exist yet (fresh clone)
if not exist "%~dp0src\main\resources\static\" goto static_clean_done
rmdir /S /Q "%~dp0src\main\resources\static" 2>nul
if errorlevel 1 echo [ui] WARN: rmdir failed (dir locked?), old chunks may remain
:static_clean_done

echo [ui] step d) copy dist into backend static ...
xcopy /E /I /Y dist "%~dp0src\main\resources\static\"
if errorlevel 1 (
    echo [ui] FAILED. xcopy error.
    endlocal
    exit /b 1
)
echo [ui] OK. UI build and copy done.
endlocal
exit /b 0
