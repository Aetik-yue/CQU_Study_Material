@echo off
rem ============================================================
rem  smoke-auth.bat - gradeboot auth chain smoke test (M2)
rem  exit code: 0 = pass, 1 = fail
rem  covers (implement.md M2 acceptance, plan 5.1/5.2/5.3):
rem    check 1) GET /api/auth/me without token      -> "code":401
rem    check 2) login s001/Student@123              -> accessToken + refreshToken
rem    check 3) GET /api/auth/me with Bearer s001   -> "STUDENT" role in body
rem    check 4) GET /api/students with Bearer s001  -> "code":403
rem             (URL-level rule student:list hits, STUDENT lacks it
rem              - PermissionInterceptor rejects before the controller)
rem    check 5) GET /api/students with Bearer admin -> "code":0 page
rem             (UPDATED in M3/M4: originally asserted catch-all JSON 404
rem              because no students controller existed; M4 added one, so the
rem              admin request now must return a normal page envelope)
rem    check 6) POST /api/auth/refresh rotation + IDEMPOTENT reuse window
rem             (review fix A2 / pitfall 28):
rem             6a) first refresh -> "code":0, new pair extracted
rem             6b) REPLAYING the same old token immediately -> "code":0
rem                 AND the returned refreshToken equals the first new one
rem                 (recent-rotations idempotency window: benign concurrent
rem                 reuse from multiple tabs must NOT kick everyone offline)
rem             6c) /api/auth/me with the first new access token -> 200
rem                 (the replay did NOT revoke the account sessions)
rem             true replay detection still covered by check 7 (post-logout
rem             reuse) and check 9 (reuse after JVM restart, cache empty)
rem    check 7) POST /api/auth/logout with the new refresh token
rem             -> "code":0; reusing that token -> "code":423
rem             (logout does NOT enter the idempotency window)
rem    check 8) s001 wrong password x5, then correct password
rem             -> "code":423 (LoginGuard lock; the lock check runs
rem                BEFORE password matching, so the 6th attempt fails
rem                even with the right password)
rem    check 9) 401 silent renewal automation (review fix D):
rem             restart jar with -Djwt.access-ttl-minutes=1 ->
rem             9a) replay the OLD check-6 refresh token after the restart
rem                 -> "code":423 (recent-rotations cache is empty in the
rem                    new JVM, true replay is still caught - the 60s
rem                    idempotency window is not a security hole)
rem             9b) login s001 (lock state died with the old JVM) -> new pair
rem             9c) /api/auth/me with the fresh access -> 200 (sanity)
rem             9d) wait ~65s (ping -n 66; access TTL is 1 minute)
rem             9e) /api/auth/me with the SAME access -> "code":401 (expired)
rem             9f) POST /api/auth/refresh -> new pair
rem             9g) /api/auth/me with the renewed access -> 200 + STUDENT
rem  NOTES:
rem    - the login lock state lives in JVM memory (Caffeine); killing
rem      the jar resets it automatically, so this does not affect
rem      later demos.
rem    - captcha is disabled via -Dgradeboot.login.captcha-enabled=false
rem      (automation only; the switch exists for this smoke test and
rem      local dev, production must keep it enabled).
rem    - check 9 sleeps ~65s, so the whole script needs a relaxed
rem      timeout budget on the caller side (about 100s extra).
rem ============================================================
setlocal
rem switch cwd from test\ up to the gradeboot project root
cd /d "%~dp0.."

rem ---- resolve mysql.exe from MYSQL_HOME, fallback to default portable path ----
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [smoke-auth] ERROR mysql.exe not found: %MYSQL_EXE%
    echo [smoke-auth] ERROR Set MYSQL_HOME or install portable MySQL.
    exit /b 1
)

set "TOOLS_BAT=%~dp0..\..\..\tools\mysql-start.bat"
set "RC=1"

echo [smoke-auth] step a) kill any old gradeboot.jar process ...
call :kill_jar_by_cmdline
call :kill_by_port

echo [smoke-auth] step b) ensure MySQL is running ...
call "%TOOLS_BAT%"
if errorlevel 1 (
    echo [smoke-auth] FAILED. tools\mysql-start.bat returned errorlevel 1.
    goto cleanup
)
set /a TRIES=10
:mysqlwait
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if not errorlevel 1 goto mysqlready
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-auth] FAILED. MySQL port 3306 is not listening.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto mysqlwait
:mysqlready

echo [smoke-auth] step c) create database gradeboot_db ...
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [smoke-auth] FAILED. could not create database gradeboot_db.
    goto cleanup
)

echo [smoke-auth] step d) launch gradeboot.jar minimized with captcha disabled ...
set "JVM_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JVM_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JVM_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JVM_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JVM_EXE set "JVM_EXE=java"
start "gradeboot-smoke-auth" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -jar target\gradeboot.jar

echo [smoke-auth] step e) polling GET /api/ping (max 120s) ...
set "PING_FILE=%TEMP%\gradeboot_auth_ping.txt"
set /a TRIES=120
:pingwait
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-auth] FAILED. /api/ping did not return code 0 within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait
:pingok
echo [smoke-auth] ping OK.

echo [smoke-auth] step f) wait until PBKDF2 password backfill finished ...
rem DbSeedRunner backfills password hashes AFTER Tomcat starts listening,
rem so ping OK does not imply passwords are usable. Poll sys_user for the
rem placeholder mark; proceed only when no NEED_PBKDF2_INIT row remains.
set "PW_FILE=%TEMP%\gradeboot_auth_pw.txt"
set /a TRIES=30
:pwwait
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_user WHERE password='NEED_PBKDF2_INIT'" > "%PW_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. could not query sys_user placeholder rows.
    goto cleanup
)
set "PW_PENDING=1"
for /f "usebackq delims=" %%C in ("%PW_FILE%") do set "PW_PENDING=%%C"
if "%PW_PENDING%"=="0" goto pwok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-auth] FAILED. password backfill not finished within 30s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pwwait
:pwok
echo [smoke-auth] password backfill done.

set "RESP=%TEMP%\gradeboot_auth_resp.json"

rem ---- check 1: /api/auth/me without token -> 401 ----
echo [smoke-auth] check 1) me without token, expect "code":401 ...
curl -s http://localhost:8080/api/auth/me > "%RESP%" 2>nul
findstr /C:"\"code\":401" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 1 expected 401, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 1 OK.

rem ---- check 2: login s001, extract both tokens ----
echo [smoke-auth] check 2) login s001, expect accessToken and refreshToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
findstr /C:"accessToken" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 2 login response missing accessToken:
    type "%RESP%"
    echo.
    goto cleanup
)
findstr /C:"refreshToken" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 2 login response missing refreshToken:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract "%RESP%" "accessToken" S001_ACCESS
call :extract "%RESP%" "refreshToken" S001_REFRESH
if "%S001_ACCESS%"=="" (
    echo [smoke-auth] FAILED. check 2 could not extract accessToken.
    goto cleanup
)
if "%S001_REFRESH%"=="" (
    echo [smoke-auth] FAILED. check 2 could not extract refreshToken.
    goto cleanup
)
echo [smoke-auth] check 2 OK (tokens extracted).

rem ---- check 3: me with Bearer s001 -> STUDENT ----
echo [smoke-auth] check 3) me with s001 token, expect STUDENT ...
curl -s -H "Authorization: Bearer %S001_ACCESS%" http://localhost:8080/api/auth/me > "%RESP%" 2>nul
findstr /C:"STUDENT" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 3 expected STUDENT in body:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 3 OK.

rem ---- check 4: students with s001 -> 403 (URL-level authz) ----
echo [smoke-auth] check 4) students with s001, expect "code":403 ...
curl -s -H "Authorization: Bearer %S001_ACCESS%" http://localhost:8080/api/students > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 4 expected 403, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 4 OK.

rem ---- check 5: students with admin -> code 0 page (M4 controller exists now) ----
rem UPDATED in M3/M4: this check asserted "code":404 (catch-all JSON) when the
rem students path had NO controller yet. M4 added StudentController, so the same
rem admin request must now open the chain and return a normal page envelope.
echo [smoke-auth] check 5) login admin and expect students returns "code":0 ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" ADMIN_ACCESS
if "%ADMIN_ACCESS%"=="" (
    echo [smoke-auth] FAILED. check 5 admin login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %ADMIN_ACCESS%" http://localhost:8080/api/students > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 5 expected code 0 page, got:
    type "%RESP%"
    echo.
    goto cleanup
)
findstr /C:"\"total\"" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 5 page envelope missing total, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 5 OK (chain open, M4 page envelope returned).

rem ---- check 6: refresh rotation + idempotent reuse window (review fix A2) ----
echo [smoke-auth] check 6a) refresh rotation, expect new pair ...
curl -s -H "Content-Type: application/json" -d "{\"refreshToken\":\"%S001_REFRESH%\"}" http://localhost:8080/api/auth/refresh > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 6a refresh rotation failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract "%RESP%" "accessToken" S001_ACCESS2
call :extract "%RESP%" "refreshToken" S001_REFRESH2
if "%S001_REFRESH2%"=="" (
    echo [smoke-auth] FAILED. check 6a could not extract the new refreshToken.
    goto cleanup
)
echo [smoke-auth] check 6a OK (rotation returned a new pair).

echo [smoke-auth] check 6b) replay the SAME old token immediately, expect idempotent 0 ...
curl -s -H "Content-Type: application/json" -d "{\"refreshToken\":\"%S001_REFRESH%\"}" http://localhost:8080/api/auth/refresh > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 6b idempotent reuse expected code 0, got:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract "%RESP%" "refreshToken" S001_REFRESH_IDEM
if not "%S001_REFRESH_IDEM%"=="%S001_REFRESH2%" (
    echo [smoke-auth] FAILED. check 6b idempotent reuse must return the SAME new pair.
    goto cleanup
)
echo [smoke-auth] check 6b OK (idempotency window returned the same new pair).

echo [smoke-auth] check 6c) me with the first new access, expect 200 (not revoked) ...
curl -s -H "Authorization: Bearer %S001_ACCESS2%" http://localhost:8080/api/auth/me > "%RESP%" 2>nul
findstr /C:"STUDENT" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 6c expected the replayed request to NOT revoke sessions:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 6c OK (benign reuse did not kick anyone offline).

rem ---- check 7: logout revokes the new token; reuse -> 423 ----
echo [smoke-auth] check 7) logout with new refresh, then reuse it expect 423 ...
curl -s -H "Authorization: Bearer %S001_ACCESS2%" -H "Content-Type: application/json" -d "{\"refreshToken\":\"%S001_REFRESH2%\"}" http://localhost:8080/api/auth/logout > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 7 logout failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Content-Type: application/json" -d "{\"refreshToken\":\"%S001_REFRESH2%\"}" http://localhost:8080/api/auth/refresh > "%RESP%" 2>nul
findstr /C:"\"code\":423" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 7 reuse after logout expected 423, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 7 OK.

rem ---- check 8: 5 wrong passwords, then correct password -> 423 ----
echo [smoke-auth] check 8) s001 wrong password x5 then correct one expect 423 ...
for /l %%I in (1,1,5) do call :login_fail_once
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
findstr /C:"\"code\":423" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 8 lockout expected 423, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 8 OK (locked before password check).

rem ---- check 9: 401 silent renewal automation (review fix D) ----
echo [smoke-auth] check 9) restart jar with 1-minute access TTL ...
call :kill_jar_by_cmdline
call :kill_by_port
start "gradeboot-smoke-auth9" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -Djwt.access-ttl-minutes=1 -jar target\gradeboot.jar
set /a TRIES=120
:pingwait9
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok9
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-auth] FAILED. check 9 jar did not come up within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait9
:pingok9
echo [smoke-auth] check 9 jar is up (access-ttl-minutes=1).

echo [smoke-auth] check 9a) replay old check-6 token after restart, expect 423 ...
curl -s -H "Content-Type: application/json" -d "{\"refreshToken\":\"%S001_REFRESH%\"}" http://localhost:8080/api/auth/refresh > "%RESP%" 2>nul
findstr /C:"\"code\":423" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 9a true replay after restart expected 423, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 9a OK (idempotency window is not a replay hole).

echo [smoke-auth] check 9b) login s001 for the renewal test ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" NINE_ACCESS
call :extract "%RESP%" "refreshToken" NINE_REFRESH
if "%NINE_ACCESS%"=="" (
    echo [smoke-auth] FAILED. check 9b s001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %NINE_ACCESS%" http://localhost:8080/api/auth/me > "%RESP%" 2>nul
findstr /C:"STUDENT" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 9c sanity me expected 200 + STUDENT:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 9b/9c OK (fresh access works).

echo [smoke-auth] check 9d) waiting ~65s for the 1-minute access token to expire ...
ping -n 66 127.0.0.1 >nul

echo [smoke-auth] check 9e) me with the expired access, expect "code":401 ...
curl -s -H "Authorization: Bearer %NINE_ACCESS%" http://localhost:8080/api/auth/me > "%RESP%" 2>nul
findstr /C:"\"code\":401" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 9e expired access expected 401, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 9e OK (expired access rejected).

echo [smoke-auth] check 9f) POST refresh to renew the pair ...
curl -s -H "Content-Type: application/json" -d "{\"refreshToken\":\"%NINE_REFRESH%\"}" http://localhost:8080/api/auth/refresh > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 9f refresh expected code 0, got:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract "%RESP%" "accessToken" NINE_ACCESS2
if "%NINE_ACCESS2%"=="" (
    echo [smoke-auth] FAILED. check 9f could not extract the renewed accessToken.
    goto cleanup
)
echo [smoke-auth] check 9f OK.

echo [smoke-auth] check 9g) me with the renewed access, expect 200 + STUDENT ...
curl -s -H "Authorization: Bearer %NINE_ACCESS2%" http://localhost:8080/api/auth/me > "%RESP%" 2>nul
findstr /C:"STUDENT" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-auth] FAILED. check 9g renewed access expected 200 + STUDENT, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-auth] check 9g OK (silent renewal automation works).

set "RC=0"

:cleanup
echo [smoke-auth] cleanup: kill gradeboot.jar process (cmdline primary + port fallback) ...
call :kill_jar_by_cmdline
call :kill_by_port
if "%RC%"=="0" (
    echo [smoke-auth] PASSED.
) else (
    echo [smoke-auth] FAILED.
)
endlocal & exit /b %RC%

rem ---- helper: one wrong-password login attempt (fail counting) ----
:login_fail_once
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"WrongPass_9x\"}" http://localhost:8080/api/auth/login >nul 2>&1
goto :eof

rem ---- helper: extract data property from a Result JSON file ----
rem %1 = json file path, %2 = property name, %3 = output variable name
rem uses PowerShell ConvertFrom-Json (JWT values contain only dots, safe)
:extract
set "%~3="
for /f "usebackq delims=" %%V in (`powershell -NoProfile -Command "(Get-Content -Raw -LiteralPath '%~1' | ConvertFrom-Json).data.%~2"`) do set "%~3=%%V"
goto :eof

rem ---- primary cleanup: kill java/javaw whose command line references gradeboot.jar ----
rem matching the command line also works during the window before the process
rem starts listening on port 8080 (a pure port scan would miss it)
:kill_jar_by_cmdline
set "PID_FILE=%TEMP%\gradeboot_auth_pids.txt"
set "FOUND_ANY=0"
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gradeboot.jar*' -and ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') } | ForEach-Object { Write-Output $_.ProcessId }" > "%PID_FILE%" 2>nul
for /f "usebackq delims=" %%P in ("%PID_FILE%") do (
    rem NOTE: no round brackets inside this block, cmd would close the block
    echo [smoke-auth] killing gradeboot.jar pid %%P [cmdline match] ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-auth] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-auth] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
del "%PID_FILE%" >nul 2>&1
if "%FOUND_ANY%"=="0" echo [smoke-auth] no gradeboot.jar java process found by cmdline scan.
goto :eof

rem ---- fallback cleanup: kill whatever is LISTENING on port 8080 ----
:kill_by_port
set "FOUND_ANY=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    echo [smoke-auth] fallback: killing pid %%P listening on port 8080 ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-auth] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-auth] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
if "%FOUND_ANY%"=="0" echo [smoke-auth] no process listening on port 8080.
goto :eof
