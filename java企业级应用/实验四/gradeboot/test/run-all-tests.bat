@echo off
rem ============================================================
rem  run-all-tests.bat - gradeboot one-key regression (M8)
rem  exit code: 0 = all green, 1 = some script failed
rem  runs the 7 smoke scripts sequentially + mvn test.
rem  Each smoke script is self-contained (starts MySQL check,
rem  creates db, kills old jar, launches jar, polls ping,
rem  waits for seed backfill, runs its checks, cleans up),
rem  so this wrapper only sequences them and stops at the
rem  first failure (fail-fast: later scripts would build on
rem  a broken state anyway).
rem  Time budget: smoke-auth sleeps ~65s (TTL=1 silent-renewal
rem  check) and smoke-m7/import poll async jobs; the whole
rem  run needs roughly 10-15 minutes.
rem  usage: run from gradeboot\test\ (or double click)
rem  pure ASCII + CRLF (appendix A pitfall 1)
rem  NOTE: FAILED is deliberately NOT pre-set with an empty
rem  value - `if defined` treats an empty variable as defined,
rem  which would send the success path down the failure branch
rem  (pitfall 24 family: special chars in echo text inside
rem  parenthesised blocks - hence no parens in summary echoes)
rem ============================================================
setlocal
cd /d "%~dp0.."

set "SCRIPTS=smoke-backend smoke-auth smoke-rbac smoke-biz smoke-score smoke-import smoke-m7"
set "PASSED=0"

echo ============================================================
echo  [run-all-tests] gradeboot one-key regression starting ...
echo  [run-all-tests] 7 smoke scripts + mvn test
echo ============================================================

for %%S in (%SCRIPTS%) do (
    echo.
    echo ------------------------------------------------------------
    echo [run-all-tests] RUNNING test\%%S.bat ...
    echo ------------------------------------------------------------
    call "test\%%S.bat"
    if errorlevel 1 (
        echo.
        echo [run-all-tests] FAILED: %%S.bat returned errorlevel 1
        set "FAILED=%%S"
        goto summary
    )
    echo [run-all-tests] PASSED: %%S.bat
    set /a PASSED+=1
)

echo.
echo ------------------------------------------------------------
echo [run-all-tests] RUNNING mvn test - 55 unit/integration cases ...
echo ------------------------------------------------------------
call mvn test
if errorlevel 1 (
    echo.
    echo [run-all-tests] FAILED: mvn test returned errorlevel 1
    set "FAILED=mvn-test"
    goto summary
)
echo [run-all-tests] PASSED: mvn test
set /a PASSED+=1

:summary
echo.
echo ============================================================
if defined FAILED goto failed_summary
echo [run-all-tests] RESULT: ALL GREEN - 8 of 8 passed
echo [run-all-tests] 7 smoke scripts + mvn test all exit code 0
echo ============================================================
endlocal
exit /b 0

:failed_summary
echo [run-all-tests] RESULT: FAILED at %FAILED% - passed %PASSED% of 8
echo ============================================================
endlocal
exit /b 1
