@echo off
rem ============================================================
rem  smoke-backend.bat - gradeboot backend smoke test
rem  exit code: 0 = pass, 1 = fail
rem  steps:
rem    a) kill any old gradeboot.jar java process (by command line
rem       match = primary; port 8080 listening = fallback)
rem    b) ensure MySQL is running (tools\mysql-start.bat, idempotent)
rem    c) create database gradeboot_db
rem    d) launch target\gradeboot.jar minimized with captcha disabled
rem       (admin login below needs the switch off: captcha check would
rem       401 without cid/code, same automation switch as smoke-auth)
rem    e) poll GET /api/ping until body contains "code":0 (max 120s,
rem       first run also builds tables + seeds + backfills passwords)
rem    f) check /v3/api-docs authorization (review fix A4):
rem       f1) no token  -> HTTP 401 (docs now behind JWT chain)
rem       f2) login admin/Admin@123 -> extract Bearer token
rem       f3) GET /v3/api-docs with admin Bearer -> HTTP 200
rem    g) verify seed data counts in gradeboot_db:
rem       sys_user at least 3, biz_student at least 30,
rem       biz_score(status=1) at least 80, biz_class at least 6 AND 6 rows
rem       with term='2024-2025-1' and capacity between 20 and 200 (guards
rem       against column-order drift);
rem       plus RBAC guard: STUDENT role must hold 0 rank:view bindings
rem       (plan 5.1 maps /api/rank/class/{id} to TEACHER/ADMIN only)
rem    h) cleanup: always kill by cmdline + by port before exit
rem ============================================================
setlocal
rem switch cwd from test\ up to the gradeboot project root
cd /d "%~dp0.."

rem ---- resolve mysql.exe from MYSQL_HOME, fallback to default portable path ----
rem (avoid hard-coded absolute path: it breaks on any other machine)
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [ERROR] mysql.exe not found: %MYSQL_EXE%
    echo [ERROR] Set MYSQL_HOME or install portable MySQL.
    exit /b 1
)

set "TOOLS_BAT=%~dp0..\..\..\tools\mysql-start.bat"
set "SMOKE_RC=1"

echo [smoke] step a) kill any old gradeboot.jar process ...
call :kill_jar_by_cmdline
call :kill_by_port

echo [smoke] step b) ensure MySQL is running ...
call "%TOOLS_BAT%"
if errorlevel 1 (
    echo [smoke] FAILED. tools\mysql-start.bat returned errorlevel 1.
    goto cleanup
)
rem mysql-start.bat waits internally; re-check 3306 up to 10s as a guard
set /a TRIES=10
:mysqlwait
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if not errorlevel 1 goto mysqlready
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke] FAILED. MySQL port 3306 is not listening.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto mysqlwait
:mysqlready

echo [smoke] step c) create database gradeboot_db ...
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [smoke] FAILED. could not create database gradeboot_db.
    goto cleanup
)

echo [smoke] step d) launch gradeboot.jar minimized with captcha disabled ...
set "JVM_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JVM_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JVM_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JVM_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JVM_EXE set "JVM_EXE=java"
start "gradeboot-smoke" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -jar target\gradeboot.jar

echo [smoke] step e) polling GET /api/ping (max 120s, first run seeds DB) ...
set "PING_FILE=%TEMP%\gradeboot_ping.txt"
set /a TRIES=120
:pingwait
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke] FAILED. /api/ping did not return code 0 within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait
:pingok
echo [smoke] ping OK, body:
type "%PING_FILE%"
echo.

echo [smoke] step f) check /v3/api-docs authorization (review fix A4) ...

rem ---- f1) no token -> HTTP 401 (docs are behind the JWT chain now) ----
set "HTTP_CODE=000"
for /f %%R in ('curl -s -o nul -w "%%{http_code}" http://localhost:8080/v3/api-docs') do set "HTTP_CODE=%%R"
if not "%HTTP_CODE%"=="401" (
    echo [smoke] FAILED. /v3/api-docs without token: HTTP %HTTP_CODE% - expected 401.
    goto cleanup
)
echo [smoke] api-docs without token HTTP %HTTP_CODE% OK.

rem ---- f2) login admin/Admin@123, extract Bearer token ----
set "RESP_FILE=%TEMP%\gradeboot_admin_login.json"
curl -s -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login > "%RESP_FILE%" 2>nul
call :extract "%RESP_FILE%" "accessToken" ADMIN_TOKEN
if "%ADMIN_TOKEN%"=="" (
    echo [smoke] FAILED. admin login failed, response:
    type "%RESP_FILE%"
    echo.
    goto cleanup
)
echo [smoke] admin login OK, bearer token extracted.

rem ---- f3) GET /v3/api-docs with admin Bearer -> HTTP 200 ----
set "HTTP_CODE=000"
for /f %%R in ('curl -s -o nul -w "%%{http_code}" -H "Authorization: Bearer %ADMIN_TOKEN%" http://localhost:8080/v3/api-docs') do set "HTTP_CODE=%%R"
if not "%HTTP_CODE%"=="200" (
    echo [smoke] FAILED. /v3/api-docs with admin bearer: HTTP %HTTP_CODE% - expected 200.
    goto cleanup
)
echo [smoke] api-docs with admin bearer HTTP %HTTP_CODE% OK.

echo [smoke] step g) verify seed data counts in gradeboot_db ...
set "CNT_FILE=%TEMP%\gradeboot_cnt.txt"

rem ---- check sys_user count (min 3: admin/t001/s001) ----
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_user" > "%CNT_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke] FAILED. query sys_user count returned error.
    goto cleanup
)
set "CNT_USER=0"
for /f "usebackq delims=" %%C in ("%CNT_FILE%") do set "CNT_USER=%%C"
echo [smoke] sys_user count = %CNT_USER% (expect at least 3)
if %CNT_USER% LSS 3 (
    echo [smoke] FAILED. sys_user count %CNT_USER% is less than 3.
    goto cleanup
)

rem ---- check biz_student count (min 30: 30 seeded students) ----
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.biz_student" > "%CNT_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke] FAILED. query biz_student count returned error.
    goto cleanup
)
set "CNT_STU=0"
for /f "usebackq delims=" %%C in ("%CNT_FILE%") do set "CNT_STU=%%C"
echo [smoke] biz_student count = %CNT_STU% (expect at least 30)
if %CNT_STU% LSS 30 (
    echo [smoke] FAILED. biz_student count %CNT_STU% is less than 30.
    goto cleanup
)

rem ---- check published biz_score count (min 80; 90 seeded, 85 published) ----
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.biz_score WHERE status=1" > "%CNT_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke] FAILED. query biz_score published count returned error.
    goto cleanup
)
set "CNT_SCORE=0"
for /f "usebackq delims=" %%C in ("%CNT_FILE%") do set "CNT_SCORE=%%C"
echo [smoke] biz_score published count = %CNT_SCORE% (expect at least 80)
if %CNT_SCORE% LSS 80 (
    echo [smoke] FAILED. biz_score published count %CNT_SCORE% is less than 80.
    goto cleanup
)
rem ---- check biz_class count (min 6: 6 seeded classes) ----
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.biz_class" > "%CNT_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke] FAILED. query biz_class count returned error.
    goto cleanup
)
set "CNT_CLASS=0"
for /f "usebackq delims=" %%C in ("%CNT_FILE%") do set "CNT_CLASS=%%C"
echo [smoke] biz_class count = %CNT_CLASS% (expect at least 6)
if %CNT_CLASS% LSS 6 (
    echo [smoke] FAILED. biz_class count %CNT_CLASS% is less than 6.
    goto cleanup
)

rem ---- check biz_class column alignment: all 6 rows must have term='2024-2025-1'
rem ---- and capacity in 20..200. Guard against the column-order bug where the
rem ---- capacity number landed in the term column and the term string landed
rem ---- in the capacity column (INSERT IGNORE never self-heals bad rows).
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.biz_class WHERE term='2024-2025-1' AND capacity BETWEEN 20 AND 200" > "%CNT_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke] FAILED. query biz_class term/capacity alignment returned error.
    goto cleanup
)
set "CNT_ALIGN=0"
for /f "usebackq delims=" %%C in ("%CNT_FILE%") do set "CNT_ALIGN=%%C"
echo [smoke] biz_class aligned rows = %CNT_ALIGN% (expect 6)
if not "%CNT_ALIGN%"=="6" (
    echo [smoke] FAILED. biz_class term/capacity aligned rows %CNT_ALIGN% - expected 6.
    goto cleanup
)

rem ---- RBAC guard: the STUDENT role must hold ZERO rank:view bindings. ----
rem ---- plan 5.1 maps /api/rank/class/{id} (class rank list) to ----
rem ---- TEACHER/ADMIN only; students read their own GPA rank via my:score. ----
rem ---- data.sql must not bind rank:view to STUDENT (privilege escalation). ----
rem ---- INSERT IGNORE never removes an existing bad row, so count = 0 is the ----
rem ---- only trustworthy check (regression guard, do not remove). ----
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_role_permission rp JOIN gradeboot_db.sys_role r ON r.id=rp.role_id JOIN gradeboot_db.sys_permission p ON p.id=rp.permission_id WHERE r.code='STUDENT' AND p.code='rank:view'" > "%CNT_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke] FAILED. query STUDENT rank:view guard returned error.
    goto cleanup
)
set "CNT_GUARD=0"
for /f "usebackq delims=" %%C in ("%CNT_FILE%") do set "CNT_GUARD=%%C"
echo [smoke] STUDENT rank:view binding count = %CNT_GUARD% (expect 0)
if not "%CNT_GUARD%"=="0" (
    echo [smoke] FAILED. STUDENT role holds rank:view - privilege regression, fix sql/data.sql.
    goto cleanup
)
rem ---- RBAC guard: the TEACHER role must hold the rbac:task binding. ----
rem ---- plan section 5.1: /api/tasks is visible to TEACHER/ADMIN for own tasks; ----
rem ---- M6 import-progress polling depends on it. The B1 roster narrowing once ----
rem ---- dropped it during regeneration, so count = 1 is the regression guard. ----
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_role_permission rp JOIN gradeboot_db.sys_role r ON r.id=rp.role_id JOIN gradeboot_db.sys_permission p ON p.id=rp.permission_id WHERE r.code='TEACHER' AND p.code='rbac:task'" > "%CNT_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke] FAILED. query TEACHER rbac:task guard returned error.
    goto cleanup
)
set "CNT_TASK=0"
for /f "usebackq delims=" %%C in ("%CNT_FILE%") do set "CNT_TASK=%%C"
echo [smoke] TEACHER rbac:task binding count = %CNT_TASK% (expect 1)
if not "%CNT_TASK%"=="1" (
    echo [smoke] FAILED. TEACHER role lost rbac:task - teacher cannot poll own tasks, fix sql/data.sql.
    goto cleanup
)
echo [smoke] seed counts OK: sys_user=%CNT_USER% biz_student=%CNT_STU% biz_score_published=%CNT_SCORE% biz_class=%CNT_CLASS%

set "SMOKE_RC=0"

:cleanup
echo [smoke] step h) cleanup: kill gradeboot.jar process (cmdline primary + port fallback) ...
call :kill_jar_by_cmdline
call :kill_by_port
if "%SMOKE_RC%"=="0" (
    echo [smoke] PASSED.
) else (
    echo [smoke] FAILED.
)
endlocal & exit /b %SMOKE_RC%

rem ---- helper: extract data property from a Result JSON file ----
rem %1 = json file path, %2 = property name, %3 = output variable name
rem uses PowerShell ConvertFrom-Json (JWT values contain only dots, safe)
:extract
set "%~3="
for /f "usebackq delims=" %%V in (`powershell -NoProfile -Command "(Get-Content -Raw -LiteralPath '%~1' | ConvertFrom-Json).data.%~2"`) do set "%~3=%%V"
goto :eof

rem ---- primary cleanup: kill java/javaw whose command line references gradeboot.jar ----
rem matching the command line also works during the window before the process
rem starts listening on port 8080 (a pure port scan would miss it and leave
rem an orphan javaw holding port 8080)
:kill_jar_by_cmdline
set "PID_FILE=%TEMP%\gradeboot_jar_pids.txt"
set "FOUND_ANY=0"
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gradeboot.jar*' -and ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') } | ForEach-Object { Write-Output $_.ProcessId }" > "%PID_FILE%" 2>nul
for /f "usebackq delims=" %%P in ("%PID_FILE%") do (
    rem NOTE: no round brackets inside this block, cmd would close the block
    echo [smoke] killing gradeboot.jar pid %%P [cmdline match] ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke] NOT-KILLED pid %%P.
    ) else (
        echo [smoke] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
del "%PID_FILE%" >nul 2>&1
if "%FOUND_ANY%"=="0" echo [smoke] no gradeboot.jar java process found by cmdline scan.
goto :eof

rem ---- fallback cleanup: kill whatever is LISTENING on port 8080 ----
:kill_by_port
set "FOUND_ANY=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    echo [smoke] fallback: killing pid %%P listening on port 8080 ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke] NOT-KILLED pid %%P.
    ) else (
        echo [smoke] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
if "%FOUND_ANY%"=="0" echo [smoke] no process listening on port 8080.
goto :eof
