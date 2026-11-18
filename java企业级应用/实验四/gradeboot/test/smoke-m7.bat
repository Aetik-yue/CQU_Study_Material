@echo off
rem ============================================================
rem  smoke-m7.bat - gradeboot M7 smoke test
rem  (warning center / notification center SSE / dashboard / profile)
rem  exit code: 0 = pass, 1 = fail
rem  covers (implement.md M7.1-M7.3 + plan 5.1 API table):
rem    check 1-3) logins: t001 / admin / s001 -> accessToken + refreshToken
rem    check 3b) s001 GET /api/auth/sse-token -> 5-min short token, and
rem             THAT token opens GET /api/notifications/stream (HTTP 200)
rem             - proves the M7 short-token landing end to end (the URL
rem             exposure of the SSE channel is narrowed from 2h to 5min)
rem    check 4) warning baseline snapshot (mysql)
rem    check 5) admin creates dynamic class CL240952 (EXPERIMENT course 8,
rem             teacherId=1 t001, term 2024-2025-2, capacity 10 - same
rem             pattern as smoke-score CL240951 so its taught=3 guard in
rem             smoke-biz stays untouched; cleanup purges it again)
rem    check 6) s001 enrolls (POST /api/selects/{id}) -> draft biz_score
rem    check 7) t001 reads the class sheet, extracts scoreId of student 1
rem    check 8) t001 PUT 40/40/40/50 -> total 44.0 (EXPERIMENT 15/15/30/40:
rem             40*.15+40*.15+40*.30+50*.40 = 44) - below the 60 fail line
rem    check 9) SSE without token -> 401 (JwtAuthInterceptor)
rem    check 10) SSE with token, --max-time 3: HTTP 200 +
rem             Content-Type text/event-stream + "event:connected" frame
rem    check 11) SSE data plane: background curl -N --max-time 14 keeps
rem             the stream open, then t001 publishes; assert the captured
rem             stream contains event "notify" AND the payload field
rem             "title" (score-publish push from ScorePublishedListener
rem             and the warning push from WarningEvaluator both land).
rem             NOTE: Chinese payload text cannot be findstr-matched under
rem             this .bat GBK(936) code page, so the assertion is on the
rem             ASCII event name / field name only (honest coverage: the
rem             UTF-8 payload itself was verified manually with the same
rem             curl technique; if curl SSE timing ever proves unstable
rem             the fallback is the mysql notification-count proof below
rem             plus the 401/200 header assertions of checks 9/10)
rem    check 12) poll biz_warning until the COURSE_FAIL row for student 1
rem             exists (WarningEvaluator @Async("warnExecutor"), max 15s)
rem             - proves the event-driven evaluator ran
rem    check 13) t001 GET /api/warnings -> code 0 AND body contains
rem             "studentId":"1" (teacher data scope sees own taught class)
rem    check 14) extract the warning id, t001 PUT handle RESOLVED ->
rem             code 0; mysql asserts status=RESOLVED and handled_at set
rem    check 15) t001 PUT handle on seed warning 3 (GPA_LOW, class_id NULL)
rem             -> "code":403 (teacher may only handle taught-class warnings)
rem    check 16) s001 GET /api/warnings -> "code":403 (no warn:view)
rem    check 17) s001 GET /api/my/warnings -> code 0 (my:score, own rows)
rem    check 18) s001 GET /api/notifications -> code 0 (publish notifications
rem             landed: SCORE from the listener + WARN from the evaluator)
rem    check 19) dashboard cards per role: admin 6 cards
rem             (studentCount/todayAudit/runningTask keys), teacher 4
rem             (taughtClasses/pendingEntry/pendingPublish/publishedClasses),
rem             student 4 (selectedCourses/publishedScores/gpa/
rem             unreadNotifications); student unreadNotifications value
rem             equals the mysql unread count for account 3 (same instant)
rem    check 20) notifications read flow: unread-count snapshot (API+mysql),
rem             PUT /{id}/read -> count drops by exactly 1, PUT read-all
rem             -> count 0
rem    check 21) profile: GET contains realName; PUT phone -> GET verifies;
rem             PUT password with wrong old -> "code":400; correct change
rem             -> code 0; OLD access still works (stateless JWT contract);
rem             OLD refresh -> "code":423 (revokeAllByUser); login with the
rem             NEW password works; then restore Student@123 + seed phone
rem             and re-login (seed purity)
rem  cleanup) purge CL240952 rows + warnings id NOT IN (1,2,3) +
rem             notifications id NOT IN (1,2,3) + best-effort password
rem             restore + s001 phone reset to the seed value, kill jar
rem  NOTES:
rem    - captcha disabled via -Dgradeboot.login.captcha-enabled=false.
rem    - pure ASCII: cmd.exe parses this file under GBK(936), so all
rem      assertions use ASCII field names / ASCII class names only.
rem    - id semantics: ids are JSON strings (global Long-to-String),
rem      counters are raw JSON numbers (NumberRawSerializer); both
rem      directions are asserted via PowerShell type checks.
rem    - percent literals inside this file are doubled (%%).
rem ============================================================
setlocal
rem switch cwd from test\ up to the gradeboot project root
cd /d "%~dp0.."

rem ---- resolve mysql.exe from MYSQL_HOME, fallback to default portable path ----
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [smoke-m7] ERROR mysql.exe not found: %MYSQL_EXE%
    echo [smoke-m7] ERROR Set MYSQL_HOME or install portable MySQL.
    exit /b 1
)

set "TOOLS_BAT=%~dp0..\..\..\tools\mysql-start.bat"
set "RC=1"

echo [smoke-m7] step a) kill any old gradeboot.jar process ...
call :kill_jar_by_cmdline
call :kill_by_port

echo [smoke-m7] step b) ensure MySQL is running ...
call "%TOOLS_BAT%"
if errorlevel 1 (
    echo [smoke-m7] FAILED. tools\mysql-start.bat returned errorlevel 1.
    goto cleanup
)
set /a TRIES=10
:mysqlwait
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if not errorlevel 1 goto mysqlready
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-m7] FAILED. MySQL port 3306 is not listening.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto mysqlwait
:mysqlready

echo [smoke-m7] step c) create database gradeboot_db ...
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [smoke-m7] FAILED. could not create database gradeboot_db.
    goto cleanup
)

echo [smoke-m7] step d) launch gradeboot.jar minimized with captcha disabled ...
set "JVM_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JVM_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JVM_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JVM_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JVM_EXE set "JVM_EXE=java"
start "gradeboot-smoke-m7" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -jar target\gradeboot.jar

echo [smoke-m7] step e) polling GET /api/ping (max 120s) ...
set "PING_FILE=%TEMP%\gradeboot_m7_ping.txt"
set /a TRIES=120
:pingwait
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-m7] FAILED. /api/ping did not return code 0 within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait
:pingok
echo [smoke-m7] ping OK.

echo [smoke-m7] step f) wait until PBKDF2 password backfill finished ...
set "PW_FILE=%TEMP%\gradeboot_m7_pw.txt"
set /a TRIES=30
:pwwait
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_user WHERE password='NEED_PBKDF2_INIT'" > "%PW_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. could not query sys_user placeholder rows.
    goto cleanup
)
set "PW_PENDING=1"
for /f "usebackq delims=" %%C in ("%PW_FILE%") do set "PW_PENDING=%%C"
if "%PW_PENDING%"=="0" goto pwok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-m7] FAILED. password backfill not finished within 30s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pwwait
:pwok
echo [smoke-m7] password backfill done.

set "RESP=%TEMP%\gradeboot_m7_resp.json"

rem ---- pre-cleanup: purge CL240952 residue + warning/notification residue ----
rem (an aborted earlier run - or a smoke-score run whose publish fed the new
rem  WarningEvaluator - would leave rows behind; the seed-purity invariants
rem  are: biz_class has the 6 seed rows, biz_warning ids 1-3, sys_notification
rem  ids 1-3. Everything else is smoke residue and gets purged here AND in the
rem  final cleanup.)
echo [smoke-m7] step g) mysql pre-cleanup of smoke residue ...
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_score WHERE class_id=(SELECT id FROM biz_class WHERE class_no='CL240952')"
if errorlevel 1 (
    echo [smoke-m7] FAILED. pre-cleanup score purge returned error.
    goto cleanup
)
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_class WHERE class_no='CL240952'"
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_warning WHERE id NOT IN (1,2,3)"
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM sys_notification WHERE id NOT IN (1,2,3)"
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "UPDATE sys_user SET phone='13800009501' WHERE username='s001'"

rem ---- check 1: t001 login ----
echo [smoke-m7] check 1) login t001, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"t001\",\"password\":\"Teacher@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" T001_TOKEN
if "%T001_TOKEN%"=="" (
    echo [smoke-m7] FAILED. check 1 t001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 1 OK (t001 token extracted).

rem ---- check 2: admin login ----
echo [smoke-m7] check 2) login admin, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" ADMIN_TOKEN
if "%ADMIN_TOKEN%"=="" (
    echo [smoke-m7] FAILED. check 2 admin login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 2 OK (admin token extracted).

rem ---- check 3: s001 login (access + refresh both needed) ----
echo [smoke-m7] check 3) login s001, expect accessToken + refreshToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" S001_TOKEN
call :extract "%RESP%" "refreshToken" S001_REFRESH
if "%S001_TOKEN%"=="" (
    echo [smoke-m7] FAILED. check 3 s001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
if "%S001_REFRESH%"=="" (
    echo [smoke-m7] FAILED. check 3 s001 refreshToken missing:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 3 OK (s001 access + refresh tokens extracted).

rem ---- check 3b: SSE short token (5 min) + that token opens the stream ----
echo [smoke-m7] check 3b) GET auth/sse-token, expect short token + SSE 200 with it ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/auth/sse-token > "%TEMP%\gradeboot_m7_ssetoken.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_ssetoken.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 3b sse-token endpoint failed:
    type "%TEMP%\gradeboot_m7_ssetoken.json"
    echo.
    goto cleanup
)
call :extract "%TEMP%\gradeboot_m7_ssetoken.json" "token" S001_SSE_TOKEN
if "%S001_SSE_TOKEN%"=="" (
    echo [smoke-m7] FAILED. check 3b sse-token response carries no token:
    type "%TEMP%\gradeboot_m7_ssetoken.json"
    echo.
    goto cleanup
)
rem the short token must open the SSE stream: JwtAuthInterceptor verifies the
rem ?access_token= query token exactly like a regular one (same HS256 key,
rem same claims, only exp differs) - a 200 here proves the 5-min token landing
set "SSE_T_HDRS=%TEMP%\gradeboot_m7_sse_token_hdrs.txt"
curl -s -N -D "%SSE_T_HDRS%" --max-time 3 -o nul "http://localhost:8080/api/notifications/stream?access_token=%S001_SSE_TOKEN%" >nul 2>&1
findstr /I /C:"HTTP/1.1 200" "%SSE_T_HDRS%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 3b the short sse-token did not open the stream:
    type "%SSE_T_HDRS%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 3b OK (5-min sse-token issued and established the SSE stream).

rem ---- check 4: warning baseline snapshot ----
echo [smoke-m7] check 4) snapshot biz_warning baseline (mysql) ...
set "WARN_BEFORE=0"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.biz_warning" > "%TEMP%\gradeboot_m7_wbase.txt" 2>nul
set /p "WARN_BEFORE="<"%TEMP%\gradeboot_m7_wbase.txt"
echo [smoke-m7] check 4 OK (warning baseline=%WARN_BEFORE%, seed expects 3).

rem ---- check 5: dynamic class on the EXPERIMENT course taught by t001 ----
echo [smoke-m7] check 5) admin create class CL240952 courseId=8 teacherId=1, expect code 0 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"classNo\":\"CL240952\",\"name\":\"M7SmokeClass\",\"courseId\":8,\"teacherId\":1,\"term\":\"2024-2025-2\",\"capacity\":10,\"status\":1}" http://localhost:8080/api/classes > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 5 class create failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.id" CLASS_ID
if "%CLASS_ID%"=="" (
    echo [smoke-m7] FAILED. check 5 could not extract class id:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 5 OK (classId=%CLASS_ID%).

rem ---- check 6: s001 enrolls into the dynamic class ----
echo [smoke-m7] check 6) s001 POST selects %CLASS_ID%, expect code 0 ...
curl -s -X POST -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects/%CLASS_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 6 select failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 6 OK (draft biz_score row created).

rem ---- check 7: t001 reads the class sheet, extracts scoreId of student 1 ----
echo [smoke-m7] check 7) t001 GET classes/%CLASS_ID%/scores, extract scoreId of studentId 1 ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/classes/%CLASS_ID%/scores > "%TEMP%\gradeboot_m7_sheet.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_sheet.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 7 dynamic class score sheet failed:
    type "%TEMP%\gradeboot_m7_sheet.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$row=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_m7_sheet.json' | ConvertFrom-Json).data | Where-Object { $_.studentId -ceq '1' })[0]; Write-Output $row.scoreId" > "%TEMP%\gradeboot_m7_sid.txt" 2>nul
set "SCORE_ID="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_sid.txt") do set "SCORE_ID=%%V"
if "%SCORE_ID%"=="" (
    echo [smoke-m7] FAILED. check 7 could not extract s001 scoreId:
    type "%TEMP%\gradeboot_m7_sheet.json"
    echo.
    goto cleanup
)
echo [smoke-m7] check 7 OK (scoreId=%SCORE_ID%).

rem ---- check 8: PUT a failing score -> total 44.0 (below the 60 line) ----
echo [smoke-m7] check 8) t001 PUT scores/%SCORE_ID% 40/40/40/50, expect total 44 ...
curl -s -X PUT -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"ordinary\":40,\"midTerm\":40,\"experiment\":40,\"finalExam\":50}" http://localhost:8080/api/scores/%SCORE_ID% > "%TEMP%\gradeboot_m7_put.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_put.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 8 score update failed:
    type "%TEMP%\gradeboot_m7_put.json"
    echo.
    goto cleanup
)
findstr /C:"\"total\":44" "%TEMP%\gradeboot_m7_put.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 8 expected recalculated total 44 with 15/15/30/40 weights:
    type "%TEMP%\gradeboot_m7_put.json"
    echo.
    goto cleanup
)
echo [smoke-m7] check 8 OK (EXPERIMENT policy total 44 below the fail line).

rem ---- check 9: SSE without token -> 401 ----
echo [smoke-m7] check 9) GET notifications/stream without token, expect 401 ...
set "SSE_401_CODE=000"
for /f %%R in ('curl -s -o nul -w "%%{http_code}" "http://localhost:8080/api/notifications/stream"') do set "SSE_401_CODE=%%R"
if not "%SSE_401_CODE%"=="401" (
    echo [smoke-m7] FAILED. check 9 expected HTTP 401 without token, got %SSE_401_CODE%.
    goto cleanup
)
echo [smoke-m7] check 9 OK (anonymous SSE rejected with 401).

rem ---- check 10: SSE with token -> 200 + event-stream + connected frame ----
echo [smoke-m7] check 10) SSE with token, --max-time 3, expect 200 + text/event-stream + connected ...
set "SSE_FILE=%TEMP%\gradeboot_m7_sse_basic.txt"
set "SSE_HDRS=%TEMP%\gradeboot_m7_sse_basic_hdrs.txt"
del "%SSE_FILE%" >nul 2>&1
curl -s -N -D "%SSE_HDRS%" --max-time 3 -o "%SSE_FILE%" "http://localhost:8080/api/notifications/stream?access_token=%S001_TOKEN%" >nul 2>&1
findstr /I /C:"HTTP/1.1 200" "%SSE_HDRS%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 10a SSE did not return HTTP 200:
    type "%SSE_HDRS%"
    echo.
    goto cleanup
)
findstr /I /C:"text/event-stream" "%SSE_HDRS%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 10b SSE Content-Type is not text/event-stream:
    type "%SSE_HDRS%"
    echo.
    goto cleanup
)
findstr /C:"event:connected" "%SSE_FILE%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 10c SSE connected frame missing:
    type "%SSE_FILE%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 10 OK (200 + event-stream + connected frame).

rem ---- check 11: SSE data plane - background listener + publish ----
echo [smoke-m7] check 11) SSE data plane: open background stream, then publish ...
set "SSE_PUSH_FILE=%TEMP%\gradeboot_m7_sse_push.txt"
del "%SSE_PUSH_FILE%" >nul 2>&1
start "gradeboot-m7-sse" /min curl -N -s --max-time 14 -o "%SSE_PUSH_FILE%" "http://localhost:8080/api/notifications/stream?access_token=%S001_TOKEN%"
rem give the stream a moment to register before publishing
ping -n 3 127.0.0.1 >nul
echo [smoke-m7] check 11) t001 POST scores/publish classId=%CLASS_ID% ...
curl -s -X POST -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"classId\":%CLASS_ID%}" http://localhost:8080/api/scores/publish > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 11 publish failed:
    type "%RESP%"
    echo.
    goto cleanup
)
rem wait for the background curl to finish (max-time 14 + margin)
ping -n 17 127.0.0.1 >nul
findstr /C:"event:notify" "%SSE_PUSH_FILE%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 11 SSE stream did not receive a notify event:
    type "%SSE_PUSH_FILE%"
    echo.
    goto cleanup
)
findstr /C:"title" "%SSE_PUSH_FILE%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 11 SSE notify payload missing the title field:
    type "%SSE_PUSH_FILE%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 11 OK (SSE data plane: notify event with title payload received live).

rem ---- check 12: poll biz_warning for the evaluator-created COURSE_FAIL ----
echo [smoke-m7] check 12) poll biz_warning for student 1 COURSE_FAIL (max 15s) ...
set /a TRIES=15
:warnwait
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.biz_warning WHERE student_id=1 AND warning_type='COURSE_FAIL'" > "%TEMP%\gradeboot_m7_wcnt.txt" 2>nul
set "WARN_STUDENT1=0"
set /p "WARN_STUDENT1="<"%TEMP%\gradeboot_m7_wcnt.txt"
if not "%WARN_STUDENT1%"=="0" goto warnok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-m7] FAILED. check 12 no COURSE_FAIL warning for student 1 - WarningEvaluator did not run.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto warnwait
:warnok
echo [smoke-m7] check 12 OK (WarningEvaluator created the COURSE_FAIL snapshot asynchronously).

rem ---- check 13: t001 warning list contains student 1 (taught-class scope) ----
echo [smoke-m7] check 13) t001 GET warnings, expect code 0 + studentId 1 ...
rem NOTE: the whole URL is quoted - an unquoted & in the query string would be
rem parsed by cmd as a command separator and split this line in two (verified)
curl -s -H "Authorization: Bearer %T001_TOKEN%" "http://localhost:8080/api/warnings?page=1&size=20" > "%TEMP%\gradeboot_m7_warn.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_warn.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 13 warning list failed:
    type "%TEMP%\gradeboot_m7_warn.json"
    echo.
    goto cleanup
)
findstr /C:"\"studentId\":\"1\"" "%TEMP%\gradeboot_m7_warn.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 13 warning list does not contain studentId 1:
    type "%TEMP%\gradeboot_m7_warn.json"
    echo.
    goto cleanup
)
findstr /C:"COURSE_FAIL" "%TEMP%\gradeboot_m7_warn.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 13 warning list missing the COURSE_FAIL type:
    type "%TEMP%\gradeboot_m7_warn.json"
    echo.
    goto cleanup
)
echo [smoke-m7] check 13 OK (teacher sees the failing student in own taught class).

rem ---- extract the warning id of student 1 (for the handle check) ----
powershell -NoProfile -Command "$rows=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_m7_warn.json' | ConvertFrom-Json).data.records | Where-Object { $_.studentId -ceq '1' -and $_.warningType -ceq 'COURSE_FAIL' }); Write-Output $rows[0].id" > "%TEMP%\gradeboot_m7_wid.txt" 2>nul
set "WARN_ID="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_wid.txt") do set "WARN_ID=%%V"
if "%WARN_ID%"=="" (
    echo [smoke-m7] FAILED. could not extract the warning id of student 1.
    goto cleanup
)

rem ---- check 14: handle RESOLVED + mysql asserts status/handled_at ----
echo [smoke-m7] check 14) t001 PUT warnings/%WARN_ID%/handle RESOLVED ...
curl -s -X PUT -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"status\":\"RESOLVED\"}" http://localhost:8080/api/warnings/%WARN_ID%/handle > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 14 handle failed:
    type "%RESP%"
    echo.
    goto cleanup
)
rem NOTE: the state separator is ';' not '|' - a pipe inside the expanded
rem variable value would be parsed as a command separator by echo (pit 24
rem family: cmd re-parses expanded text unquoted)
"%MYSQL_EXE%" -u root -proot -N -e "SELECT CONCAT(IFNULL(status,'NULL'),';',IF(handled_at IS NULL,'NO','YES')) FROM gradeboot_db.biz_warning WHERE id=%WARN_ID%" > "%TEMP%\gradeboot_m7_hstate.txt" 2>nul
set "HSTATE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_hstate.txt") do set "HSTATE=%%V"
echo [smoke-m7] check 14 result: %HSTATE% (expect RESOLVED;YES)
echo %HSTATE% | findstr /C:"RESOLVED;YES" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 14 expected RESOLVED|YES after handle, got: %HSTATE%
    goto cleanup
)
echo [smoke-m7] check 14 OK (status=RESOLVED, handled_at recorded).

rem ---- check 15: teacher handling a GPA_LOW (class_id NULL) -> 403 ----
echo [smoke-m7] check 15) t001 PUT warnings/3/handle (GPA_LOW seed), expect code 403 ...
curl -s -X PUT -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"status\":\"READ\"}" http://localhost:8080/api/warnings/3/handle > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 15 t001 handling a non-taught warning expected 403, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 15 OK (teacher cannot handle warnings outside taught classes).

rem ---- check 16: student warning list -> 403 (no warn:view) ----
echo [smoke-m7] check 16) s001 GET warnings, expect code 403 ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/warnings > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 16 s001 warning list expected 403, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 16 OK (student has no warn:view permission).

rem ---- check 17: student own warnings -> 200 + own row present ----
echo [smoke-m7] check 17) s001 GET my/warnings, expect code 0 + studentId 1 ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/my/warnings > "%TEMP%\gradeboot_m7_mywarn.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_mywarn.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 17 my/warnings failed:
    type "%TEMP%\gradeboot_m7_mywarn.json"
    echo.
    goto cleanup
)
findstr /C:"\"studentId\":\"1\"" "%TEMP%\gradeboot_m7_mywarn.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 17 my/warnings does not contain the own row:
    type "%TEMP%\gradeboot_m7_mywarn.json"
    echo.
    goto cleanup
)
findstr /C:"RESOLVED" "%TEMP%\gradeboot_m7_mywarn.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 17 my/warnings missing the RESOLVED status flow:
    type "%TEMP%\gradeboot_m7_mywarn.json"
    echo.
    goto cleanup
)
echo [smoke-m7] check 17 OK (student sees own warnings incl. the RESOLVED one).

rem ---- check 18: s001 notification list -> 200 (SCORE + WARN landed) ----
echo [smoke-m7] check 18) s001 GET notifications, expect code 0 + both new rows ...
rem NOTE: quoted URL - see the check 13 note about & in query strings
curl -s -H "Authorization: Bearer %S001_TOKEN%" "http://localhost:8080/api/notifications?page=1&size=20" > "%TEMP%\gradeboot_m7_notif.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_notif.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 18 notification list failed:
    type "%TEMP%\gradeboot_m7_notif.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$n=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_m7_notif.json' | ConvertFrom-Json).data; $sc=@($n.records | Where-Object { $_.type -ceq 'SCORE' }).Count; $wn=@($n.records | Where-Object { $_.type -ceq 'WARN' }).Count; $ok=([int]$n.total -ge 4) -and ($sc -ge 1) -and ($wn -ge 1); Write-Output ('total=' + $n.total + ';score=' + $sc + ';warn=' + $wn + ';ok=' + $ok)" > "%TEMP%\gradeboot_m7_notif.txt" 2>nul
set "NOTIF_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_notif.txt") do set "NOTIF_LINE=%%V"
echo [smoke-m7] check 18 result: %NOTIF_LINE%
echo %NOTIF_LINE% | findstr /C:"ok=True" >nul
if errorlevel 1 (
    rem NOTE: no parentheses inside this if-block echo - an unescaped close
rem bracket would end the block early and cmd would choke on the rest
echo [smoke-m7] FAILED. check 18 expected total at least 4 - 2 seed + SCORE + WARN rows - got: %NOTIF_LINE%
    goto cleanup
)
echo [smoke-m7] check 18 OK (publish wrote both SCORE and WARN notifications).

rem ---- check 19: dashboard cards per role ----
echo [smoke-m7] check 19) dashboard stats for admin/teacher/student ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" http://localhost:8080/api/dashboard/stats > "%TEMP%\gradeboot_m7_dash_a.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_dash_a.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19a admin dashboard failed:
    type "%TEMP%\gradeboot_m7_dash_a.json"
    echo.
    goto cleanup
)
findstr /C:"\"key\":\"studentCount\"" "%TEMP%\gradeboot_m7_dash_a.json" >nul
if errorlevel 1 goto dashAkey
findstr /C:"\"key\":\"todayAudit\"" "%TEMP%\gradeboot_m7_dash_a.json" >nul
if errorlevel 1 goto dashAkey
findstr /C:"\"key\":\"runningTask\"" "%TEMP%\gradeboot_m7_dash_a.json" >nul
if errorlevel 1 goto dashAkey
goto dashAok
:dashAkey
echo [smoke-m7] FAILED. check 19a admin dashboard missing studentCount/todayAudit/runningTask keys:
type "%TEMP%\gradeboot_m7_dash_a.json"
echo.
goto cleanup
:dashAok
powershell -NoProfile -Command "$d=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_m7_dash_a.json' | ConvertFrom-Json).data; Write-Output ('role=' + $d.role + ';cards=' + @($d.cards).Count + ';trend=' + @($d.trend7d).Count + ';trendNum=' + (-not (@($d.trend7d)[0].count -is [string])))" > "%TEMP%\gradeboot_m7_dash_a.txt" 2>nul
set "DASH_A="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_dash_a.txt") do set "DASH_A=%%V"
echo [smoke-m7] check 19a result: %DASH_A%
echo %DASH_A% | findstr /C:"role=ADMIN;cards=6;trend=7;trendNum=True" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19a expected role=ADMIN cards=6 trend=7 trendNum=True, got: %DASH_A%
    goto cleanup
)
echo [smoke-m7] check 19a OK (admin: 6 cards, 7 trend points, raw-number counts).

curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/dashboard/stats > "%TEMP%\gradeboot_m7_dash_t.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_dash_t.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19b teacher dashboard failed:
    type "%TEMP%\gradeboot_m7_dash_t.json"
    echo.
    goto cleanup
)
findstr /C:"\"key\":\"taughtClasses\"" "%TEMP%\gradeboot_m7_dash_t.json" >nul
if errorlevel 1 goto dashTkey
findstr /C:"\"key\":\"pendingEntry\"" "%TEMP%\gradeboot_m7_dash_t.json" >nul
if errorlevel 1 goto dashTkey
findstr /C:"\"key\":\"pendingPublish\"" "%TEMP%\gradeboot_m7_dash_t.json" >nul
if errorlevel 1 goto dashTkey
findstr /C:"\"key\":\"publishedClasses\"" "%TEMP%\gradeboot_m7_dash_t.json" >nul
if errorlevel 1 goto dashTkey
goto dashTok
:dashTkey
echo [smoke-m7] FAILED. check 19b teacher dashboard missing progress keys:
type "%TEMP%\gradeboot_m7_dash_t.json"
echo.
goto cleanup
:dashTok
powershell -NoProfile -Command "$d=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_m7_dash_t.json' | ConvertFrom-Json).data; Write-Output ('role=' + $d.role + ';cards=' + @($d.cards).Count)" > "%TEMP%\gradeboot_m7_dash_t.txt" 2>nul
set "DASH_T="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_dash_t.txt") do set "DASH_T=%%V"
echo [smoke-m7] check 19b result: %DASH_T%
echo %DASH_T% | findstr /C:"role=TEACHER;cards=4" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19b expected role=TEACHER cards=4, got: %DASH_T%
    goto cleanup
)
echo [smoke-m7] check 19b OK (teacher: 4 progress cards).

curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/dashboard/stats > "%TEMP%\gradeboot_m7_dash_s.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_dash_s.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19c student dashboard failed:
    type "%TEMP%\gradeboot_m7_dash_s.json"
    echo.
    goto cleanup
)
findstr /C:"\"key\":\"unreadNotifications\"" "%TEMP%\gradeboot_m7_dash_s.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19c student dashboard missing unreadNotifications:
    type "%TEMP%\gradeboot_m7_dash_s.json"
    echo.
    goto cleanup
)
findstr /C:"\"key\":\"gpa\"" "%TEMP%\gradeboot_m7_dash_s.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19c student dashboard missing gpa:
    type "%TEMP%\gradeboot_m7_dash_s.json"
    echo.
    goto cleanup
)
rem the student unread card must equal the mysql unread count (same instant)
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification WHERE user_id=3 AND is_read=0" > "%TEMP%\gradeboot_m7_unread.txt" 2>nul
set "UNREAD_DB=0"
set /p "UNREAD_DB="<"%TEMP%\gradeboot_m7_unread.txt"
powershell -NoProfile -Command "$d=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_m7_dash_s.json' | ConvertFrom-Json).data; $c=@($d.cards | Where-Object { $_.key -ceq 'unreadNotifications' })[0]; Write-Output ('role=' + $d.role + ';cards=' + @($d.cards).Count + ';unread=' + $c.value)" > "%TEMP%\gradeboot_m7_dash_s.txt" 2>nul
set "DASH_S="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_dash_s.txt") do set "DASH_S=%%V"
echo [smoke-m7] check 19c result: %DASH_S% (mysql unread=%UNREAD_DB%)
echo %DASH_S% | findstr /C:"role=STUDENT;cards=4" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19c expected role=STUDENT cards=4, got: %DASH_S%
    goto cleanup
)
echo %DASH_S% | findstr /C:";unread=%UNREAD_DB%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 19c student unread card %DASH_S% does not match the mysql count %UNREAD_DB%.
    goto cleanup
)
echo [smoke-m7] check 19c OK (student: 4 cards, unread card equals the DB count).

rem ---- check 20: notification read flow ----
rem NOTE: unread-count data is a SCALAR (Result<Integer>), so the extractor
rem must read .data directly - :extract would build .data.data (property of a
rem number) and silently yield nothing (verified while authoring)
echo [smoke-m7] check 20) unread-count snapshot, single read, read-all ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/notifications/unread-count > "%TEMP%\gradeboot_m7_uc1.json" 2>nul
call :extract_path "%TEMP%\gradeboot_m7_uc1.json" "data" UNREAD_API1
if "%UNREAD_API1%"=="" (
    echo [smoke-m7] FAILED. check 20 unread-count before read failed:
    type "%TEMP%\gradeboot_m7_uc1.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$n=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_m7_notif.json' | ConvertFrom-Json).data; $u=@($n.records | Where-Object { -not $_.isRead }); Write-Output $u[0].id" > "%TEMP%\gradeboot_m7_nid.txt" 2>nul
set "NOTIF_ID="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_m7_nid.txt") do set "NOTIF_ID=%%V"
if "%NOTIF_ID%"=="" (
    echo [smoke-m7] FAILED. check 20 could not extract an unread notification id.
    goto cleanup
)
echo [smoke-m7] check 20) unread before=%UNREAD_API1%, marking notification %NOTIF_ID% read ...
curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/notifications/%NOTIF_ID%/read > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 20 single read failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/notifications/unread-count > "%TEMP%\gradeboot_m7_uc2.json" 2>nul
call :extract_path "%TEMP%\gradeboot_m7_uc2.json" "data" UNREAD_API2
if "%UNREAD_API2%"=="" (
    echo [smoke-m7] FAILED. check 20 unread-count after single read failed:
    type "%TEMP%\gradeboot_m7_uc2.json"
    echo.
    goto cleanup
)
set /a UNREAD_EXPECT2=%UNREAD_API1%-1
if not "%UNREAD_API2%"=="%UNREAD_EXPECT2%" (
    echo [smoke-m7] FAILED. check 20 expected unread %UNREAD_EXPECT2% after one read, got %UNREAD_API2%.
    goto cleanup
)
echo [smoke-m7] check 20) single read OK (%UNREAD_API1% down to %UNREAD_API2%), read-all ...
curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/notifications/read-all > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 20 read-all failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/notifications/unread-count > "%TEMP%\gradeboot_m7_uc3.json" 2>nul
call :extract_path "%TEMP%\gradeboot_m7_uc3.json" "data" UNREAD_API3
if not "%UNREAD_API3%"=="0" (
    echo [smoke-m7] FAILED. check 20 expected unread 0 after read-all, got %UNREAD_API3%.
    goto cleanup
)
echo [smoke-m7] check 20 OK (single read drops by 1, read-all zeroes the badge).

rem ---- check 21: profile ----
echo [smoke-m7] check 21) profile get/update/password-change session flow ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/profile > "%TEMP%\gradeboot_m7_prof.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_prof.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21a profile get failed:
    type "%TEMP%\gradeboot_m7_prof.json"
    echo.
    goto cleanup
)
findstr /C:"realName" "%TEMP%\gradeboot_m7_prof.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21a profile missing realName:
    type "%TEMP%\gradeboot_m7_prof.json"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21a OK (profile get contains realName).

curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN%" -H "Content-Type: application/json" -d "{\"phone\":\"13900001234\"}" http://localhost:8080/api/profile > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21b profile update failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/profile > "%TEMP%\gradeboot_m7_prof2.json" 2>nul
findstr /C:"13900001234" "%TEMP%\gradeboot_m7_prof2.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21b phone update not visible on re-get:
    type "%TEMP%\gradeboot_m7_prof2.json"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21b OK (phone updated and verified on re-get).

curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN%" -H "Content-Type: application/json" -d "{\"oldPassword\":\"WRONG-OLD-PWD\",\"newPassword\":\"Whatever123\"}" http://localhost:8080/api/profile/password > "%RESP%" 2>nul
findstr /C:"\"code\":400" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21c wrong old password expected 400, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21c OK (wrong old password rejected with 400).

curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN%" -H "Content-Type: application/json" -d "{\"oldPassword\":\"Student@123\",\"newPassword\":\"SmokeM7Pass1\"}" http://localhost:8080/api/profile/password > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21d password change failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21d OK (password changed to the temporary smoke value).

rem old access token must still work (stateless JWT contract)
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/profile > "%TEMP%\gradeboot_m7_prof3.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_m7_prof3.json" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21e old access token should still work after password change:
    type "%TEMP%\gradeboot_m7_prof3.json"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21e OK (old access token still valid - stateless JWT contract).

rem old refresh token must be rejected with 423 (revokeAllByUser)
curl -s -X POST -H "Content-Type: application/json" -d "{\"refreshToken\":\"%S001_REFRESH%\"}" http://localhost:8080/api/auth/refresh > "%RESP%" 2>nul
findstr /C:"\"code\":423" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21f old refresh token expected 423 after password change, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21f OK (old refresh revoked, HTTP 423).

rem the new password must work, then restore the seed password + phone
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"SmokeM7Pass1\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" S001_TOKEN2
if "%S001_TOKEN2%"=="" (
    echo [smoke-m7] FAILED. check 21g login with the new password failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21g OK (login with the new password works).
curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN2%" -H "Content-Type: application/json" -d "{\"oldPassword\":\"SmokeM7Pass1\",\"newPassword\":\"Student@123\"}" http://localhost:8080/api/profile/password > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21h password restore failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN2%" -H "Content-Type: application/json" -d "{\"phone\":\"13800009501\"}" http://localhost:8080/api/profile > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-m7] FAILED. check 21h phone restore failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" S001_TOKEN3
if "%S001_TOKEN3%"=="" (
    echo [smoke-m7] FAILED. check 21i re-login with the restored seed password failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-m7] check 21i OK (seed password restored and re-login verified).

set "RC=0"

:cleanup
echo [smoke-m7] cleanup: mysql purge CL240952 + warning/notification residue ...
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_score WHERE class_id=(SELECT id FROM biz_class WHERE class_no='CL240952')" >nul 2>&1
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_class WHERE class_no='CL240952'" >nul 2>&1
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_warning WHERE id NOT IN (1,2,3)" >nul 2>&1
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM sys_notification WHERE id NOT IN (1,2,3)" >nul 2>&1
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "UPDATE sys_user SET phone='13800009501' WHERE username='s001'" >nul 2>&1
rem best-effort password restore: if the run aborted after the temporary
rem password change, log in with it and restore the seed password
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"SmokeM7Pass1\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" RESCUE_TOKEN
if not "%RESCUE_TOKEN%"=="" (
    echo [smoke-m7] cleanup: temporary password still active, restoring the seed password ...
    curl -s -X PUT -H "Authorization: Bearer %RESCUE_TOKEN%" -H "Content-Type: application/json" -d "{\"oldPassword\":\"SmokeM7Pass1\",\"newPassword\":\"Student@123\"}" http://localhost:8080/api/profile/password >nul 2>&1
)
echo [smoke-m7] cleanup: kill gradeboot.jar process (cmdline primary + port fallback) ...
call :kill_jar_by_cmdline
call :kill_by_port
if "%RC%"=="0" (
    echo [smoke-m7] PASSED.
) else (
    echo [smoke-m7] FAILED.
)
endlocal & exit /b %RC%

rem ---- helper: extract data property from a Result JSON file ----
rem %1 = json file path, %2 = property name, %3 = output variable name
rem uses PowerShell ConvertFrom-Json; -Encoding UTF8 is REQUIRED here:
rem login/class responses carry Chinese fields whose UTF-8 bytes would be
rem misread as ANSI and swallow the closing quote, breaking the JSON parse.
:extract
set "%~3="
powershell -NoProfile -Command "(Get-Content -Raw -Encoding UTF8 -LiteralPath '%~1' | ConvertFrom-Json).data.%~2" > "%TEMP%\gradeboot_m7_val.txt" 2>nul
set /p "%~3="<"%TEMP%\gradeboot_m7_val.txt"
goto :eof

rem ---- helper: extract a nested property path from a Result JSON file ----
rem %1 = json file path, %2 = PS property path after the Result root
rem %3 = output variable name
:extract_path
set "%~3="
powershell -NoProfile -Command "(Get-Content -Raw -Encoding UTF8 -LiteralPath '%~1' | ConvertFrom-Json).%~2" > "%TEMP%\gradeboot_m7_val.txt" 2>nul
set /p "%~3="<"%TEMP%\gradeboot_m7_val.txt"
goto :eof

rem ---- primary cleanup: kill java/javaw whose command line references gradeboot.jar ----
rem matching the command line also works during the window before the process
rem starts listening on port 8080 (a pure port scan would miss it)
:kill_jar_by_cmdline
set "PID_FILE=%TEMP%\gradeboot_m7_pids.txt"
set "FOUND_ANY=0"
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gradeboot.jar*' -and ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') } | ForEach-Object { Write-Output $_.ProcessId }" > "%PID_FILE%" 2>nul
for /f "usebackq delims=" %%P in ("%PID_FILE%") do (
    rem NOTE: no round brackets inside this block, cmd would close the block
    echo [smoke-m7] killing gradeboot.jar pid %%P [cmdline match] ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-m7] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-m7] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
del "%PID_FILE%" >nul 2>&1
if "%FOUND_ANY%"=="0" echo [smoke-m7] no gradeboot.jar java process found by cmdline scan.
goto :eof

rem ---- fallback cleanup: kill whatever is LISTENING on port 8080 ----
:kill_by_port
set "FOUND_ANY=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    echo [smoke-m7] fallback: killing pid %%P listening on port 8080 ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-m7] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-m7] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
if "%FOUND_ANY%"=="0" echo [smoke-m7] no process listening on port 8080.
goto :eof
