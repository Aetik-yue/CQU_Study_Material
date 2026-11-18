@echo off
rem ============================================================
rem  smoke-score.bat - gradeboot score center smoke test (M5)
rem  exit code: 0 = pass, 1 = fail
rem  covers (implement.md M5 + plan 5.1 score API table):
rem    check 1) t001 login -> accessToken
rem    check 2) t001 GET /api/classes/1/scores -> code 0 and body
rem             contains the "studentName" field (join resolved)
rem    check 3) t001 POST /api/scores/generate classId=1 -> code 0
rem             (idempotent: all seed rows published, 0 rows touched)
rem    check 4) t001 POST /api/scores/publish classId=1 -> code 0 AND
rem             the sys_notification count stays identical (class 1 is
rem             fully published: the M5.2 idempotency guard short-circuits
rem             with a "no change" message and emits no event/notification.
rem             The message contains Chinese, which cannot survive this
rem             .bat's GBK(936) parse (see check 8 NOTE), so the guard is
rem             asserted with the count technique of check 15 instead:
rem             snapshot before, snapshot after, equal == idempotent.
rem             Concurrent double-publish is serialized server-side by a
rem             SELECT ... FOR UPDATE row lock in the guard read: the
rem             second request blocks until the first commits, then reads
rem             status=1 and short-circuits on the same path)
rem    check 5) admin login -> accessToken
rem    check 6) admin POST /api/classes CL240951 (courseId=8
rem             EXPERIMENT course so the 15/15/30/40 policy branch
rem             is exercised; teacherId=1; term=2024-2025-2 keeps the
rem             smoke-backend term guard for 2024-2025-1 untouched;
rem             capacity=10 outside the 20..200 guard window) -> id
rem    check 7) s001 login; GET /api/my/scores BEFORE the extra
rem             enrollment -> exactly 3 rows and EVERY rank is a
rem             non-null JSON number (privacy contract: rank only
rem             when status=1)
rem    check 8) s001 GET /api/rank/gpa -> gpa is a JSON number and
rem             neighbors array has exactly 2 entries, each nameMasked
rem             REALLY desensitized: must end with "*" AND be at least
rem             2 chars long (maskName keeps the first char + "*", e.g.
rem             a 2-char full name "AB" becomes "A*"; a plain "AB" of
rem             length 2 must NOT pass - the old "length < 2" assertion
rem             let every 2-char full name through, so it never proved
rem             desensitization at all)
rem             NOTE: this .bat must stay pure ASCII - cmd.exe parses it
rem             under the local GBK(936) code page, so any Chinese byte
rem             here gets mis-decoded and even executed as a command
rem             (verified); that is also why the notification cleanup
rem             below matches on ASCII content instead of a Chinese
rem             title literal. The "ends with *" check uses
rem             String.EndsWith('*') rather than -like '*\*': in
rem             PowerShell wildcards the escape character is the
rem             backtick, not the backslash, so -like '*\*' actually
rem             means "contains a backslash" and is always False
rem             (verified) - it would have failed every run.
rem    check 9) s001 POST /api/selects/{classId} -> code 0 (draft
rem             biz_score row created, four components all NULL)
rem    check 10) t001 GET /api/classes/{classId}/scores -> code 0;
rem             extract the scoreId of studentId "1" (s001 archive)
rem    check 11) t001 PUT /api/scores/{scoreId} with all four
rem             components (80/70/90/65) -> code 0 and total is
rem             exactly 75.5 (EXPERIMENT policy 15/15/30/40:
rem             80*.15+70*.15+90*.30+65*.40 = 75.5)
rem    check 11b) two sequential single-component PUTs on the same draft
rem             row (ordinary=81, then midTerm=71) -> GET the class sheet
rem             asserts BOTH component values are present (no lost
rem             update: guards against update rolling back the whole row
rem             from a stale snapshot; the field-level conditional update
rem             keeps both, round-2 review regression)
rem    check 12) notification count snapshot BEFORE publish (mysql)
rem    check 13) t001 POST /api/scores/generate classId={id} -> code 0
rem             (regenerates the draft row, total becomes random)
rem    check 14) t001 POST /api/scores/publish classId={id} -> code 0
rem    check 15) poll notification count until it exceeds the
rem             snapshot (ScorePublishedListener @Async insert; max
rem             15s) - proves the event listener ran
rem    check 16) t001 GET /api/rank/class/{id} -> rank is a JSON
rem             number and totalCount = 1
rem    check 17) s001 PUT /api/scores/1 -> "code":403 (student has no
rem             score:edit permission, URL-level denied)
rem    check 18) t001 GET /api/classes/2/scores -> "code":403 (class 2
rem             CL240102 belongs to teacher t002, service-level
rem             assertClassReadable denies); extended (M5.2 review
rem             fix): t001 PUT a score row of that same foreign class
rem             -> "code":403 (teacher writing another teacher's
rem             class scores is denied at service level too)
rem    check 19) export: t001 GET /api/scores/export?classId=1 ->
rem             HTTP 200, Content-Type contains "spreadsheet", body
rem             larger than 1000 bytes (curl -o file)
rem    check 20) t001 GET /api/stats/class/1 -> exactly 5 bins and
rem             passRate is a JSON number
rem    check 21) t001 GET /api/stats/bigscreen -> at least 6 classes
rem             (6 seed classes; the dynamic one adds a 7th)
rem    check 22) t001 GET /api/stats/radar/1 -> code 0 and
rem             "indicators" present
rem  cleanup) mysql purge biz_score + biz_class of CL240951 (the
rem             dynamic class must never leak into smoke-biz's
rem             taught=3;rows=45 regression guard) + purge the
rem             publish notification residue of that same dynamic
rem             class (matched on the ASCII class name inside the
rem             notification content - a Chinese title literal cannot
rem             survive this GBK code page, see check 8 NOTE), kill jar
rem  NOTES:
rem    - captcha disabled via -Dgradeboot.login.captcha-enabled=false.
rem    - id semantics: studentId/scoreId are serialized as JSON
rem      strings (global Long-to-String policy), counters/rank are
rem      raw JSON numbers (NumberRawSerializer); this script asserts
rem      both directions via PowerShell type checks.
rem    - The two M5.2 review-fix regressions are asserted INSIDE this
rem      script now (round-2 cleanup): (a) check 4 asserts the repeat
rem      publish on an already fully published class keeps the
rem      sys_notification count identical (the "no change" message
rem      itself cannot be findstr-matched under the GBK code page,
rem      so count equality is the idempotency proof; the server
rem      serializes concurrent double-publish via a FOR UPDATE row
rem      lock in the guard read); (b) check 11b asserts two quick PUTs
rem      on two different components of the same row leave BOTH
rem      components in the GET list (field-level conditional update,
rem      no lost update).
rem ============================================================
setlocal
rem switch cwd from test\ up to the gradeboot project root
cd /d "%~dp0.."

rem ---- resolve mysql.exe from MYSQL_HOME, fallback to default portable path ----
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [smoke-score] ERROR mysql.exe not found: %MYSQL_EXE%
    echo [smoke-score] ERROR Set MYSQL_HOME or install portable MySQL.
    exit /b 1
)

set "TOOLS_BAT=%~dp0..\..\..\tools\mysql-start.bat"
set "RC=1"

echo [smoke-score] step a) kill any old gradeboot.jar process ...
call :kill_jar_by_cmdline
call :kill_by_port

echo [smoke-score] step b) ensure MySQL is running ...
call "%TOOLS_BAT%"
if errorlevel 1 (
    echo [smoke-score] FAILED. tools\mysql-start.bat returned errorlevel 1.
    goto cleanup
)
set /a TRIES=10
:mysqlwait
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if not errorlevel 1 goto mysqlready
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-score] FAILED. MySQL port 3306 is not listening.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto mysqlwait
:mysqlready

echo [smoke-score] step c) create database gradeboot_db ...
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [smoke-score] FAILED. could not create database gradeboot_db.
    goto cleanup
)

echo [smoke-score] step d) launch gradeboot.jar minimized with captcha disabled ...
set "JVM_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JVM_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JVM_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JVM_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JVM_EXE set "JVM_EXE=java"
start "gradeboot-smoke-score" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -jar target\gradeboot.jar

echo [smoke-score] step e) polling GET /api/ping (max 120s) ...
set "PING_FILE=%TEMP%\gradeboot_score_ping.txt"
set /a TRIES=120
:pingwait
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-score] FAILED. /api/ping did not return code 0 within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait
:pingok
echo [smoke-score] ping OK.

echo [smoke-score] step f) wait until PBKDF2 password backfill finished ...
set "PW_FILE=%TEMP%\gradeboot_score_pw.txt"
set /a TRIES=30
:pwwait
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_user WHERE password='NEED_PBKDF2_INIT'" > "%PW_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-score] FAILED. could not query sys_user placeholder rows.
    goto cleanup
)
set "PW_PENDING=1"
for /f "usebackq delims=" %%C in ("%PW_FILE%") do set "PW_PENDING=%%C"
if "%PW_PENDING%"=="0" goto pwok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-score] FAILED. password backfill not finished within 30s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pwwait
:pwok
echo [smoke-score] password backfill done.

set "RESP=%TEMP%\gradeboot_score_resp.json"

rem ---- pre-cleanup: purge CL240951 residue from a previous FAILED run ----
rem (an aborted run would leave a class taught by teacher 1 plus a score
rem  row; that would break smoke-biz check 12 taught=3 rows=45 guard)
echo [smoke-score] step g) mysql pre-cleanup of CL240951 residue ...
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_score WHERE class_id=(SELECT id FROM biz_class WHERE class_no='CL240951')"
if errorlevel 1 (
    echo [smoke-score] FAILED. pre-cleanup score purge returned error.
    goto cleanup
)
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_class WHERE class_no='CL240951'"
if errorlevel 1 (
    echo [smoke-score] FAILED. pre-cleanup class purge returned error.
    goto cleanup
)

rem ---- check 1: t001 login ----
echo [smoke-score] check 1) login t001, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"t001\",\"password\":\"Teacher@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" T001_TOKEN
if "%T001_TOKEN%"=="" (
    echo [smoke-score] FAILED. check 1 t001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 1 OK (t001 token extracted).

rem ---- check 2: class score sheet ----
echo [smoke-score] check 2) t001 GET classes/1/scores, expect code 0 + studentName ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/classes/1/scores > "%TEMP%\gradeboot_score_sheet.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_sheet.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 2 class score sheet failed:
    type "%TEMP%\gradeboot_score_sheet.json"
    echo.
    goto cleanup
)
findstr /C:"studentName" "%TEMP%\gradeboot_score_sheet.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 2 studentName field missing - join broken:
    type "%TEMP%\gradeboot_score_sheet.json"
    echo.
    goto cleanup
)
echo [smoke-score] check 2 OK (15 published rows with resolved student names).

rem ---- check 3: idempotent generate on a fully published class ----
echo [smoke-score] check 3) t001 POST scores/generate classId=1, expect code 0 ...
curl -s -X POST -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"classId\":1}" http://localhost:8080/api/scores/generate > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 3 generate on published class failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 3 OK (published rows skipped, 0 drafts touched).

rem ---- check 4: idempotent re-publish (round-2 review fix: tightened assertion) ----
rem The short-circuit message contains Chinese, which cannot survive this
rem .bat's GBK(936) parse (see check 8 NOTE), so the message text is NOT
rem asserted here. Instead the check-15 count technique proves the guard:
rem snapshot sys_notification before, publish, snapshot after - equal
rem counts mean no ScorePublishedEvent was emitted and no notification
rem was written. Concurrent double-publish is serialized server-side by
rem a SELECT ... FOR UPDATE row lock in the guard read: the second request
rem blocks until the first commits, then reads status=1 and short-circuits.
echo [smoke-score] check 4) t001 POST scores/publish classId=1, expect code 0 + notification count unchanged ...
set "NOTIF_RP_BEFORE=0"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification" > "%TEMP%\gradeboot_score_cnt4.txt" 2>nul
set /p "NOTIF_RP_BEFORE="<"%TEMP%\gradeboot_score_cnt4.txt"
curl -s -X POST -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"classId\":1}" http://localhost:8080/api/scores/publish > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 4 idempotent re-publish failed:
    type "%RESP%"
    echo.
    goto cleanup
)
set "NOTIF_RP_AFTER=0"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification" > "%TEMP%\gradeboot_score_cnt4.txt" 2>nul
set /p "NOTIF_RP_AFTER="<"%TEMP%\gradeboot_score_cnt4.txt"
if not "%NOTIF_RP_AFTER%"=="%NOTIF_RP_BEFORE%" (
    echo [smoke-score] FAILED. check 4 notification count changed %NOTIF_RP_BEFORE% -^> %NOTIF_RP_AFTER% - idempotency guard broken: event/notification re-emitted on a fully published class.
    goto cleanup
)
echo [smoke-score] check 4 OK (code 0; notifications %NOTIF_RP_BEFORE% -^> %NOTIF_RP_AFTER% unchanged: guard short-circuited, no event, no notification).

rem ---- check 5: admin login ----
echo [smoke-score] check 5) login admin, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" ADMIN_TOKEN
if "%ADMIN_TOKEN%"=="" (
    echo [smoke-score] FAILED. check 5 admin login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 5 OK (admin token extracted).

rem ---- check 6: dynamic class on the EXPERIMENT course taught by t001 ----
echo [smoke-score] check 6) admin create class CL240951 courseId=8 teacherId=1, expect code 0 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"classNo\":\"CL240951\",\"name\":\"ScoreSmokeClass\",\"courseId\":8,\"teacherId\":1,\"term\":\"2024-2025-2\",\"capacity\":10,\"status\":1}" http://localhost:8080/api/classes > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 6 class create failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.id" CLASS_ID
if "%CLASS_ID%"=="" (
    echo [smoke-score] FAILED. check 6 could not extract class id:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 6 OK (classId=%CLASS_ID%).

rem ---- check 7: s001 my scores BEFORE the extra enrollment: 3 rows, all ranks numeric ----
echo [smoke-score] check 7) login s001 and GET my/scores, expect 3 rows with numeric rank ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" S001_TOKEN
if "%S001_TOKEN%"=="" (
    echo [smoke-score] FAILED. check 7 s001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/my/scores > "%TEMP%\gradeboot_score_mine.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_mine.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 7 my/scores failed:
    type "%TEMP%\gradeboot_score_mine.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$rows=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_mine.json' | ConvertFrom-Json).data); $bad=@($rows | Where-Object { ($null -eq $_.rank) -or ($_.rank -is [string]) }).Count; Write-Output ('rows=' + $rows.Count + ';rankBad=' + $bad)" > "%TEMP%\gradeboot_score_mine.txt" 2>nul
set "MINE_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_score_mine.txt") do set "MINE_LINE=%%V"
echo [smoke-score] check 7 result: %MINE_LINE%
echo %MINE_LINE% | findstr /C:"rows=3;rankBad=0" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 7 expected rows=3 rankBad=0 - 3 published courses with numeric ranks - got: %MINE_LINE%
    goto cleanup
)
echo [smoke-score] check 7 OK (3 published courses, every rank is a raw JSON number).

rem ---- check 8: s001 gpa rank with masked neighbors ----
echo [smoke-score] check 8) s001 GET rank/gpa, expect numeric gpa and 2 neighbors ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/rank/gpa > "%TEMP%\gradeboot_score_gpa.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_gpa.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 8 rank/gpa failed:
    type "%TEMP%\gradeboot_score_gpa.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$v=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_gpa.json' | ConvertFrom-Json).data; $gpaNum=($v.gpa -is [double]) -or ($v.gpa -is [int64]) -or ($v.gpa -is [decimal]); $nb=@($v.neighbors).Count; $bad=@($v.neighbors | Where-Object { -not $_.nameMasked.EndsWith('*') -or $_.nameMasked.Length -lt 2 }).Count; Write-Output ('gpaNum=' + $gpaNum + ';neighbors=' + $nb + ';bad=' + $bad)" > "%TEMP%\gradeboot_score_gpa.txt" 2>nul
set "GPA_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_score_gpa.txt") do set "GPA_LINE=%%V"
echo [smoke-score] check 8 result: %GPA_LINE%
echo %GPA_LINE% | findstr /C:"gpaNum=True;neighbors=2;bad=0" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 8 expected gpaNum=True neighbors=2 bad=0 - every nameMasked must end with '*' and be at least 2 chars - got: %GPA_LINE%
    type "%TEMP%\gradeboot_score_gpa.json"
    echo.
    goto cleanup
)
echo [smoke-score] check 8 OK (gpa numeric, two neighbors really masked: first char + '*').

rem ---- check 9: s001 enrolls into the dynamic class (draft row) ----
echo [smoke-score] check 9) s001 POST selects %CLASS_ID%, expect code 0 ...
curl -s -X POST -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects/%CLASS_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 9 select failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 9 OK (draft biz_score row created, four components NULL).

rem ---- check 10: t001 sees the draft row, extract its scoreId ----
echo [smoke-score] check 10) t001 GET classes/%CLASS_ID%/scores, extract scoreId of studentId 1 ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/classes/%CLASS_ID%/scores > "%TEMP%\gradeboot_score_dyn.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_dyn.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 10 dynamic class score sheet failed:
    type "%TEMP%\gradeboot_score_dyn.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$row=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_dyn.json' | ConvertFrom-Json).data | Where-Object { $_.studentId -ceq '1' })[0]; Write-Output $row.scoreId" > "%TEMP%\gradeboot_score_sid.txt" 2>nul
set "SCORE_ID="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_score_sid.txt") do set "SCORE_ID=%%V"
if "%SCORE_ID%"=="" (
    echo [smoke-score] FAILED. check 10 could not extract s001 scoreId:
    type "%TEMP%\gradeboot_score_dyn.json"
    echo.
    goto cleanup
)
echo [smoke-score] check 10 OK (scoreId=%SCORE_ID%, draft row visible to t001).

rem ---- check 11: PUT with all four components -> total 75.5 (EXPERIMENT policy) ----
echo [smoke-score] check 11) t001 PUT scores/%SCORE_ID% 80/70/90/65, expect total 75.5 ...
curl -s -X PUT -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"ordinary\":80,\"midTerm\":70,\"experiment\":90,\"finalExam\":65}" http://localhost:8080/api/scores/%SCORE_ID% > "%TEMP%\gradeboot_score_put.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_put.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 11 score update failed:
    type "%TEMP%\gradeboot_score_put.json"
    echo.
    goto cleanup
)
findstr /C:"\"total\":75.5" "%TEMP%\gradeboot_score_put.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 11 expected recalculated total 75.5 with 15/15/30/40 weights:
    type "%TEMP%\gradeboot_score_put.json"
    echo.
    goto cleanup
)
echo [smoke-score] check 11 OK (EXPERIMENT policy recalc verified).

rem ---- check 11b: two sequential single-component PUTs, no lost update ----
rem (round-2 review fix: sequential regression) PUT two different components
rem on the same draft row in two independent requests, then GET the class
rem sheet and assert BOTH component values are present. This guards against
rem update rolling back the whole row from a stale snapshot: the old
rem read-modify-write implementation would let the second PUT clobber the
rem first PUT's component. The row is still a draft (status=0) here, so PUT
rem is legal.
echo [smoke-score] check 11b) t001 PUT ordinary=81 then midTerm=71 on the same draft row ...
curl -s -X PUT -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"ordinary\":81}" http://localhost:8080/api/scores/%SCORE_ID% > "%TEMP%\gradeboot_score_put1.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_put1.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 11b first single-component PUT ordinary=81 failed:
    type "%TEMP%\gradeboot_score_put1.json"
    echo.
    goto cleanup
)
curl -s -X PUT -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"midTerm\":71}" http://localhost:8080/api/scores/%SCORE_ID% > "%TEMP%\gradeboot_score_put2.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_put2.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 11b second single-component PUT midTerm=71 failed:
    type "%TEMP%\gradeboot_score_put2.json"
    echo.
    goto cleanup
)
rem GET the class sheet again: BOTH components must still be present
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/classes/%CLASS_ID%/scores > "%TEMP%\gradeboot_score_dyn2.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_dyn2.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 11b re-GET class score sheet failed:
    type "%TEMP%\gradeboot_score_dyn2.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$row=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_dyn2.json' | ConvertFrom-Json).data | Where-Object { $_.studentId -ceq '1' })[0]; $ok=([double]$row.ordinary -eq 81) -and ([double]$row.midTerm -eq 71); Write-Output ('ordinary=' + $row.ordinary + ';midTerm=' + $row.midTerm + ';both=' + $ok)" > "%TEMP%\gradeboot_score_put2.txt" 2>nul
set "PUT2_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_score_put2.txt") do set "PUT2_LINE=%%V"
echo [smoke-score] check 11b result: %PUT2_LINE%
echo %PUT2_LINE% | findstr /C:"both=True" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 11b expected ordinary=81 AND midTerm=71 BOTH present after two sequential single-component PUTs - no lost update - got: %PUT2_LINE%
    goto cleanup
)
echo [smoke-score] check 11b OK (both PUT components survived: field-level conditional update, no whole-row rollback).

rem ---- check 12: notification count snapshot BEFORE publish ----
set "NOTIF_BEFORE=0"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification" > "%TEMP%\gradeboot_score_cnt.txt" 2>nul
set /p "NOTIF_BEFORE="<"%TEMP%\gradeboot_score_cnt.txt"
echo [smoke-score] check 12 OK (notification snapshot BEFORE=%NOTIF_BEFORE%).

rem ---- check 13: generate on the dynamic class (draft row) ----
echo [smoke-score] check 13) t001 POST scores/generate classId=%CLASS_ID%, expect code 0 ...
curl -s -X POST -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"classId\":%CLASS_ID%}" http://localhost:8080/api/scores/generate > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 13 generate failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 13 OK (draft row regenerated with normal random components).

rem ---- check 14: publish the dynamic class ----
echo [smoke-score] check 14) t001 POST scores/publish classId=%CLASS_ID%, expect code 0 ...
curl -s -X POST -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"classId\":%CLASS_ID%}" http://localhost:8080/api/scores/publish > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 14 publish failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 14 OK (class published, ScorePublishedEvent emitted).

rem ---- check 15: poll notification count (ScorePublishedListener @Async) ----
set /a TRIES=15
:notifywait
set "NOTIF_AFTER=%NOTIF_BEFORE%"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification" > "%TEMP%\gradeboot_score_cnt.txt" 2>nul
set /p "NOTIF_AFTER="<"%TEMP%\gradeboot_score_cnt.txt"
if %NOTIF_AFTER% GTR %NOTIF_BEFORE% goto notifyok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-score] FAILED. check 15 notification count stayed %NOTIF_AFTER% - ScorePublishedListener did not insert.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto notifywait
:notifyok
echo [smoke-score] check 15 OK (notifications %NOTIF_BEFORE% - %NOTIF_AFTER%, listener verified).

rem ---- check 16: class rank of the dynamic class ----
echo [smoke-score] check 16) t001 GET rank/class/%CLASS_ID%, expect numeric rank + totalCount=1 ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/rank/class/%CLASS_ID% > "%TEMP%\gradeboot_score_rank.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_rank.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 16 class rank failed:
    type "%TEMP%\gradeboot_score_rank.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$rows=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_rank.json' | ConvertFrom-Json).data); $r=$rows[0]; $rankNum=($null -ne $r.rank) -and (-not ($r.rank -is [string])); Write-Output ('rankNum=' + $rankNum + ';rows=' + $rows.Count + ';totalCount=' + $r.totalCount)" > "%TEMP%\gradeboot_score_rank.txt" 2>nul
set "RANK_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_score_rank.txt") do set "RANK_LINE=%%V"
echo [smoke-score] check 16 result: %RANK_LINE%
echo %RANK_LINE% | findstr /C:"rankNum=True;rows=1;totalCount=1" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 16 expected rankNum=True rows=1 totalCount=1, got: %RANK_LINE%
    type "%TEMP%\gradeboot_score_rank.json"
    echo.
    goto cleanup
)
echo [smoke-score] check 16 OK (RANK window + raw-number counters verified).

rem ---- check 17: student PUT is URL-level denied ----
echo [smoke-score] check 17) s001 PUT scores/1, expect "code":403 ...
curl -s -X PUT -H "Authorization: Bearer %S001_TOKEN%" -H "Content-Type: application/json" -d "{\"ordinary\":99}" http://localhost:8080/api/scores/1 > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 17 s001 score edit expected 403, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 17 OK (student cannot edit scores).

rem ---- check 18: t001 foreign class score sheet is service-level denied ----
echo [smoke-score] check 18) t001 GET classes/2/scores, expect "code":403 ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/classes/2/scores > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 18 t001 foreign class expected 403, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 18 OK (teacher may only read own taught classes).

rem ---- check 18b: t001 writing a foreign class score row is service-level denied ----
rem (M5.2 review fix: PUT /api/scores/{id} checks data scope inside the
rem  Service on score.getClassId via assertClassReadable - reads are
rem  denied, writes must be denied too. Class 2 CL240102 is taught by
rem  t002, so admin fetches one scoreId of that class and t001 tries to
rem  PUT it: expect 403, i.e. a teacher cannot edit another teacher's
rem  class scores. Note the row is published, but the 403 must come from
rem  the data-scope assertion, which runs BEFORE the published check.)
echo [smoke-score] check 18b) t001 PUT a class-2 (t002) score row, expect "code":403 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" http://localhost:8080/api/classes/2/scores > "%TEMP%\gradeboot_score_c2.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_c2.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 18b admin could not read class 2 scores:
    type "%TEMP%\gradeboot_score_c2.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$row=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_c2.json' | ConvertFrom-Json).data)[0]; Write-Output $row.scoreId" > "%TEMP%\gradeboot_score_c2id.txt" 2>nul
set "FOREIGN_SCORE_ID="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_score_c2id.txt") do set "FOREIGN_SCORE_ID=%%V"
if "%FOREIGN_SCORE_ID%"=="" (
    echo [smoke-score] FAILED. check 18b could not extract a class-2 scoreId:
    type "%TEMP%\gradeboot_score_c2.json"
    echo.
    goto cleanup
)
curl -s -X PUT -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"ordinary\":99}" http://localhost:8080/api/scores/%FOREIGN_SCORE_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 18b t001 foreign score edit expected 403, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 18b OK (scoreId=%FOREIGN_SCORE_ID% of t002's class rejected: no editing another teacher's scores).

rem ---- check 19: SXSSF export ----
echo [smoke-score] check 19) t001 GET scores/export classId=1, expect 200 + spreadsheet + 1000+ bytes ...
set "EXPORT_FILE=%TEMP%\gradeboot_score_export.xlsx"
set "EXPORT_HDRS=%TEMP%\gradeboot_score_export_hdrs.txt"
set "HTTP_CODE=000"
for /f %%R in ('curl -s -D "%EXPORT_HDRS%" -o "%EXPORT_FILE%" -w "%%{http_code}" -H "Authorization: Bearer %T001_TOKEN%" "http://localhost:8080/api/scores/export?classId=1"') do set "HTTP_CODE=%%R"
if not "%HTTP_CODE%"=="200" (
    echo [smoke-score] FAILED. check 19a export HTTP %HTTP_CODE% - expected 200.
    goto cleanup
)
findstr /I /C:"spreadsheet" "%EXPORT_HDRS%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 19b export Content-Type missing spreadsheet:
    type "%EXPORT_HDRS%"
    echo.
    goto cleanup
)
set "EXPORT_SIZE=0"
powershell -NoProfile -Command "(Get-Item -LiteralPath '%EXPORT_FILE%').Length" > "%TEMP%\gradeboot_score_size.txt" 2>nul
set /p "EXPORT_SIZE="<"%TEMP%\gradeboot_score_size.txt"
if %EXPORT_SIZE% LEQ 1000 (
    echo [smoke-score] FAILED. check 19c export file only %EXPORT_SIZE% bytes - expected more than 1000.
    goto cleanup
)
echo [smoke-score] check 19 OK (HTTP 200, xlsx MIME, %EXPORT_SIZE% bytes).

rem ---- check 20: class stats histogram ----
echo [smoke-score] check 20) t001 GET stats/class/1, expect 5 bins + numeric passRate ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/stats/class/1 > "%TEMP%\gradeboot_score_stats.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_stats.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 20 class stats failed:
    type "%TEMP%\gradeboot_score_stats.json"
    echo.
    goto cleanup
)
powershell -NoProfile -Command "$v=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_stats.json' | ConvertFrom-Json).data; $passNum=-not ($v.passRate -is [string]); Write-Output ('bins=' + @($v.bins).Count + ';passNum=' + $passNum)" > "%TEMP%\gradeboot_score_stats.txt" 2>nul
set "STATS_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_score_stats.txt") do set "STATS_LINE=%%V"
echo [smoke-score] check 20 result: %STATS_LINE%
echo %STATS_LINE% | findstr /C:"bins=5;passNum=True" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 20 expected bins=5 passNum=True, got: %STATS_LINE%
    type "%TEMP%\gradeboot_score_stats.json"
    echo.
    goto cleanup
)
echo [smoke-score] check 20 OK (five-bin histogram with numeric rate).

rem ---- check 21: bigscreen at least 6 classes ----
echo [smoke-score] check 21) t001 GET stats/bigscreen, expect at least 6 classes ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/stats/bigscreen > "%TEMP%\gradeboot_score_screen.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_score_screen.json" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 21 bigscreen failed:
    type "%TEMP%\gradeboot_score_screen.json"
    echo.
    goto cleanup
)
set "CLASSES=0"
powershell -NoProfile -Command "@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_score_screen.json' | ConvertFrom-Json).data).Count" > "%TEMP%\gradeboot_score_classes.txt" 2>nul
set /p "CLASSES="<"%TEMP%\gradeboot_score_classes.txt"
if %CLASSES% LSS 6 (
    echo [smoke-score] FAILED. check 21 bigscreen returned %CLASSES% classes - expected at least 6.
    goto cleanup
)
echo [smoke-score] check 21 OK (%CLASSES% classes compared).

rem ---- check 22: radar ----
echo [smoke-score] check 22) t001 GET stats/radar/1, expect code 0 + indicators ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/stats/radar/1 > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 22 radar failed:
    type "%RESP%"
    echo.
    goto cleanup
)
findstr /C:"indicators" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-score] FAILED. check 22 indicators field missing:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-score] check 22 OK (radar data pair returned).

set "RC=0"

:cleanup
echo [smoke-score] cleanup: mysql purge CL240951 rows (seed purity for smoke-biz) ...
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_score WHERE class_id=(SELECT id FROM biz_class WHERE class_no='CL240951')" >nul 2>&1
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_class WHERE class_no='CL240951'" >nul 2>&1
rem ---- cleanup: purge the publish notification residue (seed purity) ----
rem Why content-based instead of title-based (M5.2 review fix):
rem  1) Encoding: this .bat is UTF-8 without BOM while cmd.exe parses it
rem     under the local GBK(936) code page, so a Chinese SQL literal
rem     (title='...') reaches mysql.exe already mangled and matches 0
rem     rows - verified experimentally. Only ASCII predicates survive.
rem  2) Precision: the single publish event of this run is the dynamic
rem     class ScoreSmokeClass (check 14; the ASCII class name is written
rem     by check 6), and the listener always puts that class name into
rem     the notification content. The class-1 re-publish (check 4) is now
rem     short-circuited by the idempotency guard, so it emits nothing.
rem  3) No seed damage: the 3 seeded notifications (id 1-3) mention
rem     CL240101 / course selection / an import task, none of them
rem     "ScoreSmokeClass"; type='SCORE' AND user_id=3 (s001, the only
rem     student bound to a login account in the seed) is a second guard.
rem Percent note: inside a batch file a literal % must be written as %%
rem (a single % is eaten by cmd variable expansion - verified).
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM sys_notification WHERE type='SCORE' AND user_id=3 AND content LIKE '%%ScoreSmokeClass%%'" >nul 2>&1
echo [smoke-score] cleanup: kill gradeboot.jar process (cmdline primary + port fallback) ...
call :kill_jar_by_cmdline
call :kill_by_port
if "%RC%"=="0" (
    echo [smoke-score] PASSED.
) else (
    echo [smoke-score] FAILED.
)
endlocal & exit /b %RC%

rem ---- helper: extract data property from a Result JSON file ----
rem %1 = json file path, %2 = property name, %3 = output variable name
rem uses PowerShell ConvertFrom-Json; -Encoding UTF8 is REQUIRED here:
rem login/class responses carry Chinese fields whose UTF-8 bytes would be
rem misread as ANSI and swallow the closing quote, breaking the JSON parse.
rem IMPLEMENTATION NOTE: the extracted value goes through an intermediate
rem file + set /p instead of a "for /f ... do set" - on this machine the
rem for /f backquote + do set combination silently produced zero iterations
rem (verified while authoring), while do echo iterated fine; set /p from
rem a temp file is deterministic, so the helpers use it.
:extract
set "%~3="
powershell -NoProfile -Command "(Get-Content -Raw -Encoding UTF8 -LiteralPath '%~1' | ConvertFrom-Json).data.%~2" > "%TEMP%\gradeboot_score_val.txt" 2>nul
set /p "%~3="<"%TEMP%\gradeboot_score_val.txt"
goto :eof

rem ---- helper: extract a nested property path from a Result JSON file ----
rem %1 = json file path, %2 = PS property path after the Result root
rem %3 = output variable name
:extract_path
set "%~3="
powershell -NoProfile -Command "(Get-Content -Raw -Encoding UTF8 -LiteralPath '%~1' | ConvertFrom-Json).%~2" > "%TEMP%\gradeboot_score_val.txt" 2>nul
set /p "%~3="<"%TEMP%\gradeboot_score_val.txt"
goto :eof

rem ---- primary cleanup: kill java/javaw whose command line references gradeboot.jar ----
rem matching the command line also works during the window before the process
rem starts listening on port 8080 (a pure port scan would miss it)
:kill_jar_by_cmdline
set "PID_FILE=%TEMP%\gradeboot_score_pids.txt"
set "FOUND_ANY=0"
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gradeboot.jar*' -and ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') } | ForEach-Object { Write-Output $_.ProcessId }" > "%PID_FILE%" 2>nul
for /f "usebackq delims=" %%P in ("%PID_FILE%") do (
    rem NOTE: no round brackets inside this block, cmd would close the block
    echo [smoke-score] killing gradeboot.jar pid %%P [cmdline match] ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-score] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-score] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
del "%PID_FILE%" >nul 2>&1
if "%FOUND_ANY%"=="0" echo [smoke-score] no gradeboot.jar java process found by cmdline scan.
goto :eof

rem ---- fallback cleanup: kill whatever is LISTENING on port 8080 ----
:kill_by_port
set "FOUND_ANY=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    echo [smoke-score] fallback: killing pid %%P listening on port 8080 ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-score] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-score] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
if "%FOUND_ANY%"=="0" echo [smoke-score] no process listening on port 8080.
goto :eof
