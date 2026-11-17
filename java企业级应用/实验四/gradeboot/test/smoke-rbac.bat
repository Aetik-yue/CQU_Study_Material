@echo off
rem ============================================================
rem  smoke-rbac.bat - gradeboot RBAC management smoke test (M3)
rem  exit code: 0 = pass, 1 = fail
rem  covers (implement.md M3 acceptance - authorization cache
rem  invalidation closed loop + plan 5.1 rbac API table):
rem    check 1) admin login -> accessToken
rem    check 2) POST /api/rbac/roles code=TEST_TMP -> code 0,
rem             role id extracted; role name posted as JSON unicode
rem             escapes (pure-ASCII bat) and verified by codepoints:
rem             0x4E34 0x65F6 0x6F14 0x793A 0x89D2 0x8272 = a temp
rem             demo role name in Chinese
rem    check 3) POST /api/rbac/users testacc bound to TEST_TMP
rem             (roleIds in create body) -> code 0, user id extracted
rem    check 4) testacc login -> accessToken
rem    check 5) GET /api/students with testacc BEFORE grant
rem             -> "code":403 (role has no student:list yet;
rem             PermissionInterceptor URL rule student:list hits)
rem    check 6) admin grants student:list to TEST_TMP:
rem             6a) GET /api/rbac/permissions?type=OP&keyword=student:list
rem                 -> extract permission id (records[0].id)
rem             6b) PUT /api/rbac/roles/{id}/permissions -> code 0
rem                 (service evicts ALL user perm caches)
rem             6c) GET /api/rbac/roles?keyword=TEST_TMP -> body contains
rem                 numeric "permCount":1 (count field stays a JSON number)
rem    check 7) GET /api/students with the SAME testacc token again
rem             -> "code":0  WITHOUT re-login (the M3 acceptance closed
rem             loop: grant -> evictAllUsers -> next request aggregates
rem             fresh snapshot)
rem    check 8) GET /api/rbac/users with testacc -> "code":403
rem             (only student:list was granted, no rbac:user)
rem    check 9) cleanup closed loop:
rem             9a) DELETE /api/rbac/users/{id} -> code 0
rem             9b) DELETE /api/rbac/roles/{id} -> code 0 (role has no
rem                 bound users now; delete would 409 otherwise)
rem             9c) GET /api/rbac/users?keyword=testacc -> body must NOT
rem                 contain "testacc" any more
rem    check 10) GET /api/rbac/audits?module=rbac -> "code":0 AND body
rem             contains "module":"rbac" records (rbac writes audited)
rem  NOTES:
rem    - captcha disabled via -Dgradeboot.login.captcha-enabled=false
rem      (same automation switch as smoke-auth).
rem    - the whole script restores seed purity: the temp role and temp
rem      user are deleted at the end, so repeated runs stay green.
rem ============================================================
setlocal
rem switch cwd from test\ up to the gradeboot project root
cd /d "%~dp0.."

rem ---- resolve mysql.exe from MYSQL_HOME, fallback to default portable path ----
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [smoke-rbac] ERROR mysql.exe not found: %MYSQL_EXE%
    echo [smoke-rbac] ERROR Set MYSQL_HOME or install portable MySQL.
    exit /b 1
)

set "TOOLS_BAT=%~dp0..\..\..\tools\mysql-start.bat"
set "RC=1"

echo [smoke-rbac] step a) kill any old gradeboot.jar process ...
call :kill_jar_by_cmdline
call :kill_by_port

echo [smoke-rbac] step b) ensure MySQL is running ...
call "%TOOLS_BAT%"
if errorlevel 1 (
    echo [smoke-rbac] FAILED. tools\mysql-start.bat returned errorlevel 1.
    goto cleanup
)
set /a TRIES=10
:mysqlwait
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if not errorlevel 1 goto mysqlready
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-rbac] FAILED. MySQL port 3306 is not listening.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto mysqlwait
:mysqlready

echo [smoke-rbac] step c) create database gradeboot_db ...
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [smoke-rbac] FAILED. could not create database gradeboot_db.
    goto cleanup
)

echo [smoke-rbac] step d) launch gradeboot.jar minimized with captcha disabled ...
set "JVM_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JVM_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JVM_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JVM_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JVM_EXE set "JVM_EXE=java"
start "gradeboot-smoke-rbac" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -jar target\gradeboot.jar

echo [smoke-rbac] step e) polling GET /api/ping (max 120s) ...
set "PING_FILE=%TEMP%\gradeboot_rbac_ping.txt"
set /a TRIES=120
:pingwait
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-rbac] FAILED. /api/ping did not return code 0 within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait
:pingok
echo [smoke-rbac] ping OK.

echo [smoke-rbac] step f) wait until PBKDF2 password backfill finished ...
set "PW_FILE=%TEMP%\gradeboot_rbac_pw.txt"
set /a TRIES=30
:pwwait
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_user WHERE password='NEED_PBKDF2_INIT'" > "%PW_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. could not query sys_user placeholder rows.
    goto cleanup
)
set "PW_PENDING=1"
for /f "usebackq delims=" %%C in ("%PW_FILE%") do set "PW_PENDING=%%C"
if "%PW_PENDING%"=="0" goto pwok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-rbac] FAILED. password backfill not finished within 30s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pwwait
:pwok
echo [smoke-rbac] password backfill done.

set "RESP=%TEMP%\gradeboot_rbac_resp.json"

rem ---- check 1: admin login ----
echo [smoke-rbac] check 1) login admin, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" ADMIN_TOKEN
if "%ADMIN_TOKEN%"=="" (
    echo [smoke-rbac] FAILED. check 1 admin login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 1 OK (admin token extracted).

rem ---- pre-cleanup: remove residue from a previous FAILED run ----
rem (role code and username are unique, so leftover rows from an aborted
rem  run would turn check 2 / check 3 into 409 conflicts)
echo [smoke-rbac] step g) pre-cleanup residue from a previous failed run ...
call :delete_if_exists "testacc" "http://localhost:8080/api/rbac/users"
call :delete_if_exists "TEST_TMP" "http://localhost:8080/api/rbac/roles"

rem ---- check 2: create temp role TEST_TMP (name as unicode escapes) ----
rem NOTE: cmd passes backslashes literally, so a single \uXXXX reaches curl
rem and is decoded by the server JSON parser into the intended Chinese char
echo [smoke-rbac] check 2) create role TEST_TMP, expect code 0 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"code\":\"TEST_TMP\",\"name\":\"\u4e34\u65f6\u6f14\u793a\u89d2\u8272\",\"dataScope\":\"NONE\",\"status\":1,\"remark\":\"smoke temp role\"}" http://localhost:8080/api/rbac/roles > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 2 role create failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.id" ROLE_ID
if "%ROLE_ID%"=="" (
    echo [smoke-rbac] FAILED. check 2 could not extract role id:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 2 OK (roleId=%ROLE_ID%).

echo [smoke-rbac] check 2b) verify role name decoded to the intended Chinese text ...
set "NAME_FILE=%TEMP%\gradeboot_rbac_rolename.txt"
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/rbac/roles?keyword=TEST_TMP" > "%RESP%" 2>nul
powershell -NoProfile -Command "$r=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%RESP%' | ConvertFrom-Json).data.records[0].name; $expected=-join (0x4E34,0x65F6,0x6F14,0x793A,0x89D2,0x8272 | ForEach-Object { [char]$_ }); Write-Output ([string]($r -ceq $expected))" > "%NAME_FILE%" 2>nul
set "NAME_OK="
for /f "usebackq delims=" %%V in ("%NAME_FILE%") do set "NAME_OK=%%V"
if not "%NAME_OK%"=="True" (
    echo [smoke-rbac] FAILED. check 2b role name mismatch, got %NAME_OK%
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 2b OK (unicode-escape name decoded correctly).

rem ---- check 3: create user testacc bound to TEST_TMP ----
echo [smoke-rbac] check 3) create user testacc with TEST_TMP role, expect code 0 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"username\":\"testacc\",\"password\":\"Test@123456\",\"realName\":\"Smoke Test Account\",\"status\":1,\"roleIds\":[%ROLE_ID%]}" http://localhost:8080/api/rbac/users > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 3 user create failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.id" USER_ID
if "%USER_ID%"=="" (
    echo [smoke-rbac] FAILED. check 3 could not extract user id:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 3 OK (userId=%USER_ID%).

rem ---- check 4: testacc login ----
echo [smoke-rbac] check 4) login testacc, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"testacc\",\"password\":\"Test@123456\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" TESTACC_TOKEN
if "%TESTACC_TOKEN%"=="" (
    echo [smoke-rbac] FAILED. check 4 testacc login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 4 OK (testacc token extracted).

rem ---- check 5: pre-grant students access must be 403 ----
echo [smoke-rbac] check 5) students with testacc before grant, expect "code":403 ...
curl -s -H "Authorization: Bearer %TESTACC_TOKEN%" http://localhost:8080/api/students > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 5 expected 403 before grant, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 5 OK (no student:list yet).

rem ---- check 6: grant student:list to TEST_TMP ----
echo [smoke-rbac] check 6a) lookup permission id of student:list ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/rbac/permissions?type=OP&keyword=student:list" > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 6a permission lookup failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.records[0].id" PERM_ID
if "%PERM_ID%"=="" (
    echo [smoke-rbac] FAILED. check 6a could not extract permission id:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 6a OK (permId=%PERM_ID%).

echo [smoke-rbac] check 6b) PUT role permissions, expect code 0 ...
curl -s -X PUT -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"permissionIds\":[%PERM_ID%]}" http://localhost:8080/api/rbac/roles/%ROLE_ID%/permissions > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 6b role grant failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 6b OK (grant accepted, all perm caches evicted).

echo [smoke-rbac] check 6c) role list shows numeric permCount 1 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/rbac/roles?keyword=TEST_TMP" > "%RESP%" 2>nul
findstr /C:"\"permCount\":1" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 6c expected numeric permCount 1 in body:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 6c OK (count field is a JSON number).

rem ---- check 7: same token now passes students (cache invalidation loop) ----
echo [smoke-rbac] check 7) students with the SAME testacc token after grant, expect "code":0 ...
curl -s -H "Authorization: Bearer %TESTACC_TOKEN%" http://localhost:8080/api/students > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 7 expected code 0 after grant WITHOUT re-login, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 7 OK (grant then evictAllUsers then fresh snapshot, no re-login).

rem ---- check 8: rbac users still denied ----
echo [smoke-rbac] check 8) rbac users with testacc, expect "code":403 ...
curl -s -H "Authorization: Bearer %TESTACC_TOKEN%" http://localhost:8080/api/rbac/users > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 8 expected 403 on rbac users, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 8 OK (only student:list was granted).

rem ---- check 9: cleanup closed loop (delete user, delete role, verify gone) ----
echo [smoke-rbac] check 9a) delete testacc, expect code 0 ...
curl -s -X DELETE -H "Authorization: Bearer %ADMIN_TOKEN%" http://localhost:8080/api/rbac/users/%USER_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 9a user delete failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 9a OK.

echo [smoke-rbac] check 9b) delete TEST_TMP role, expect code 0 ...
curl -s -X DELETE -H "Authorization: Bearer %ADMIN_TOKEN%" http://localhost:8080/api/rbac/roles/%ROLE_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 9b role delete failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 9b OK.

echo [smoke-rbac] check 9c) users list must not contain testacc any more ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/rbac/users?keyword=testacc" > "%RESP%" 2>nul
findstr /C:"testacc" "%RESP%" >nul
if not errorlevel 1 (
    echo [smoke-rbac] FAILED. check 9c testacc still present after delete:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 9c OK (cleanup verified).

rem ---- check 10: rbac audits recorded ----
echo [smoke-rbac] check 10) audits with module=rbac, expect code 0 and records ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/rbac/audits?module=rbac" > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 10 audits query failed:
    type "%RESP%"
    echo.
    goto cleanup
)
findstr /C:"\"module\":\"rbac\"" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-rbac] FAILED. check 10 no module=rbac audit records found:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-rbac] check 10 OK (rbac write operations are audited).

set "RC=0"

:cleanup
echo [smoke-rbac] cleanup: kill gradeboot.jar process (cmdline primary + port fallback) ...
call :kill_jar_by_cmdline
call :kill_by_port
if "%RC%"=="0" (
    echo [smoke-rbac] PASSED.
) else (
    echo [smoke-rbac] FAILED.
)
endlocal & exit /b %RC%

rem ---- helper: delete a leftover row found by keyword (pre-cleanup) ----
rem %1 = keyword marker to search, %2 = base URL of the list endpoint
rem (list URL becomes "%~2?keyword=%~1", delete URL becomes "%~2/{id}")
:delete_if_exists
set "RESIDUE_ID="
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "%~2?keyword=%~1" > "%RESP%" 2>nul
findstr /C:"%~1" "%RESP%" >nul
if errorlevel 1 goto :eof
call :extract_path "%RESP%" "data.records[0].id" RESIDUE_ID
if "%RESIDUE_ID%"=="" goto :eof
echo [smoke-rbac] pre-cleanup deleting residue %~1 (id %RESIDUE_ID%) ...
curl -s -X DELETE -H "Authorization: Bearer %ADMIN_TOKEN%" "%~2/%RESIDUE_ID%" >nul 2>&1
goto :eof

rem ---- helper: extract data property from a Result JSON file ----
rem %1 = json file path, %2 = property name, %3 = output variable name
rem uses PowerShell ConvertFrom-Json (JWT values contain only dots, safe)
:extract
set "%~3="
for /f "usebackq delims=" %%V in (`powershell -NoProfile -Command "(Get-Content -Raw -LiteralPath '%~1' | ConvertFrom-Json).data.%~2"`) do set "%~3=%%V"
goto :eof

rem ---- helper: extract a nested property path from a Result JSON file ----
rem %1 = json file path, %2 = PS property path after the Result root
rem (e.g. data.id or data.records[0].id), %3 = output variable name
:extract_path
set "%~3="
for /f "usebackq delims=" %%V in (`powershell -NoProfile -Command "(Get-Content -Raw -LiteralPath '%~1' | ConvertFrom-Json).%~2"`) do set "%~3=%%V"
goto :eof

rem ---- primary cleanup: kill java/javaw whose command line references gradeboot.jar ----
rem matching the command line also works during the window before the process
rem starts listening on port 8080 (a pure port scan would miss it)
:kill_jar_by_cmdline
set "PID_FILE=%TEMP%\gradeboot_rbac_pids.txt"
set "FOUND_ANY=0"
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gradeboot.jar*' -and ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') } | ForEach-Object { Write-Output $_.ProcessId }" > "%PID_FILE%" 2>nul
for /f "usebackq delims=" %%P in ("%PID_FILE%") do (
    rem NOTE: no round brackets inside this block, cmd would close the block
    echo [smoke-rbac] killing gradeboot.jar pid %%P [cmdline match] ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-rbac] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-rbac] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
del "%PID_FILE%" >nul 2>&1
if "%FOUND_ANY%"=="0" echo [smoke-rbac] no gradeboot.jar java process found by cmdline scan.
goto :eof

rem ---- fallback cleanup: kill whatever is LISTENING on port 8080 ----
:kill_by_port
set "FOUND_ANY=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    echo [smoke-rbac] fallback: killing pid %%P listening on port 8080 ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-rbac] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-rbac] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
if "%FOUND_ANY%"=="0" echo [smoke-rbac] no process listening on port 8080.
goto :eof
