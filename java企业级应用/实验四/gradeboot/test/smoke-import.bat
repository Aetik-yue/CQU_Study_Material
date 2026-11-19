@echo off
rem ============================================================
rem  smoke-import.bat - gradeboot score import + async task smoke test (M6)
rem  exit code: 0 = pass, 1 = fail
rem  covers (implement.md M6 + plan 5.1 score API table):
rem    check 1) t001 login -> accessToken
rem    check 2) t001 GET /api/scores/template -> HTTP 200,
rem             Content-Type contains "spreadsheet", file larger than
rem             3000 bytes (XSSF template: guide sheet + entry sheet)
rem    check 3) admin login -> accessToken
rem             NOTE: the import runs as ADMIN on purpose: CL240203
rem             (classId=6) is taught by t002 who has NO login account,
rem             and the import endpoint enforces assertClassReadable
rem             (TEACHER only own classes) - t001 would get 403 by
rem             design. Admin is the only account that may write class 6.
rem    check 4) notification snapshot BEFORE (TASK rows of this fixture)
rem    check 5) admin POST /api/scores/import (multipart: file=fixture
rem             + classId=6) -> code 0 + taskNo extracted
rem    check 6) poll GET /api/tasks/{taskNo} (max 30s) until status
rem             SUCCESS -> assert successCount=5, failedCount=3,
rem             progress=100, total=8 (fixture: 5 draft rows ok,
rem             1 unknown sno 2024999999, 1 out-of-range 2024039502,
rem             1 published row 2024039510 -> real "published, not importable")
rem    check 7) s001 login; GET /api/tasks/{taskNo} -> HTTP 403
rem             (student holds no rbac:task permission, URL-level denied)
rem    check 8) admin POST /api/tasks/{taskNo}/cancel -> "code":400
rem             (state machine boundary: terminal task cannot be cancelled)
rem    check 9) DB verify (mysql): the draft row of sno 2024039522 in
rem             CL240203 now holds ordinary=85.0, total=87.4, grade=B,
rem             status=0 (EXPERIMENT policy 15/15/30/40 on CS203:
rem             85*.15+88*.15+90*.30+86*.40 = 87.35 -> 87.4)
rem    check 10) operator notification +1: poll the TASK notification
rem             count (TaskCompletedListener @Async insert, max 15s)
rem    check 9b) DB verify (mysql): the PUBLISHED row of sno 2024039510
rem             in CL240203 keeps its seed ordinary=88.0 UNCHANGED
rem             (proves the import never rewrites a published row: the
rem             "published, not importable" branch rejects the whole row)
rem    check 11) cancel SUCCESS path: snapshot the 5 draft rows to a
rem             %TEMP% restore script, admin POST scores/import with the
rem             BULK fixture (score-import-bulk.xlsx: 1500 rows) -> taskNo
rem             -> sleep ~2s (ping -n 3) -> POST cancel -> poll until
rem             status=CANCELLED with progress<100 (collaborative cancel
rem             caught the task mid-run, NOT the terminal 400 of check 8)
rem    check 12) operator cancel notification +1: poll the TASK
rem             notification count whose content contains "CANCELLED"
rem             (matched via HEX(content) LIKE the UTF-8 bytes
rem             E5B7B2E58F96E6B688 - a Chinese literal cannot survive
rem             this GBK code page; TaskCompletedListener wrote it)
rem    check 13) partial processing: assert successCount>0 (the 5 valid
rem             draft rows were processed before the cancel landed)
rem    check 14) cross-owner cancel -> 403: admin submits a SMALL task
rem             (sample fixture re-upload) -> s001 (a STUDENT, no
rem             rbac:task, not the owner) POSTs cancel -> HTTP 403 +
rem             code 403 (owner/permission boundary; the outermost guard
rem             rejects s001 before the Service owner check)
rem  pre-cleanup) purge residue from a previous FAILED run: biz_task
rem             SCORE_IMPORT rows + TASK notifications matched on ASCII
rem             sno 2024999999 (sample) and on the "CANCELLED" UTF-8 hex
rem             (a cancelled task's notice carries no ASCII sno)
rem  cleanup) purge the dynamic biz_task rows (task_type='SCORE_IMPORT')
rem             and the TASK notifications of both fixtures (ASCII sno
rem             2024999999 + the "CANCELLED" UTF-8 hex); REPLAY the %TEMP%
rem             restore script to revert the 5 CL240203 draft rows to
rem             their pre-bulk-import values (the sample-imported steady
rem             state asserted by check 9); kill jar
rem  NOTES:
rem    - captcha disabled via -Dgradeboot.login.captcha-enabled=false.
rem    - the 5 draft rows of CL240203 keep their imported components
rem      after the run (that IS the import effect; no other smoke
rem      asserts their seed values - drafts stay drafts, status=0).
rem      The bulk import (check 11-13) rewrites those same 5 rows; the
rem      cleanup replays the pre-bulk snapshot so the steady state holds.
rem    - the bat must stay pure ASCII (cmd GBK(936) parse pitfall):
rem      all assertions use ASCII tokens (status names, numbers,
rem      ASCII sno inside SQL LIKE) - never a Chinese literal. The one
rem      exception is the "CANCELLED" notice, matched by its UTF-8 hex
rem      E5B7B2E58F96E6B688 (ASCII hex digits, no Chinese bytes in bat).
rem ============================================================
setlocal
rem switch cwd from test\ up to the gradeboot project root
cd /d "%~dp0.."

rem ---- resolve mysql.exe from MYSQL_HOME, fallback to default portable path ----
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [smoke-import] ERROR mysql.exe not found: %MYSQL_EXE%
    echo [smoke-import] ERROR Set MYSQL_HOME or install portable MySQL.
    exit /b 1
)

set "TOOLS_BAT=%~dp0..\..\..\tools\mysql-start.bat"
set "RC=1"

echo [smoke-import] step a) kill any old gradeboot.jar process ...
call :kill_jar_by_cmdline
call :kill_by_port

echo [smoke-import] step b) ensure MySQL is running ...
call "%TOOLS_BAT%"
if errorlevel 1 (
    echo [smoke-import] FAILED. tools\mysql-start.bat returned errorlevel 1.
    goto cleanup
)
set /a TRIES=10
:mysqlwait
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if not errorlevel 1 goto mysqlready
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-import] FAILED. MySQL port 3306 is not listening.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto mysqlwait
:mysqlready

echo [smoke-import] step c) create database gradeboot_db ...
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [smoke-import] FAILED. could not create database gradeboot_db.
    goto cleanup
)

echo [smoke-import] step d) launch gradeboot.jar minimized with captcha disabled ...
set "JVM_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JVM_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JVM_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JVM_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JVM_EXE set "JVM_EXE=java"
start "gradeboot-smoke-import" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -jar target\gradeboot.jar

echo [smoke-import] step e) polling GET /api/ping (max 120s) ...
set "PING_FILE=%TEMP%\gradeboot_import_ping.txt"
set /a TRIES=120
:pingwait
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-import] FAILED. /api/ping did not return code 0 within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait
:pingok
echo [smoke-import] ping OK.

echo [smoke-import] step f) wait until PBKDF2 password backfill finished ...
set "PW_FILE=%TEMP%\gradeboot_import_pw.txt"
set /a TRIES=30
:pwwait
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_user WHERE password='NEED_PBKDF2_INIT'" > "%PW_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-import] FAILED. could not query sys_user placeholder rows.
    goto cleanup
)
set "PW_PENDING=1"
for /f "usebackq delims=" %%C in ("%PW_FILE%") do set "PW_PENDING=%%C"
if "%PW_PENDING%"=="0" goto pwok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-import] FAILED. password backfill not finished within 30s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pwwait
:pwok
echo [smoke-import] password backfill done.

set "RESP=%TEMP%\gradeboot_import_resp.json"

rem ---- pre-cleanup: purge import residue from a previous FAILED run ----
rem (biz_task rows of SCORE_IMPORT; the TASK notification is matched on the
rem  ASCII fixture sno 2024999999 inside the content - Chinese literals
rem  cannot survive this GBK code page and would match 0 rows. The cancel
rem  notice of a CANCELLED task carries the Chinese cancel word (2 chars,
rem  UTF-8 hex E5B7B2E58F96E6B688) with NO ASCII sno in the content, so it
rem  is matched by its UTF-8 hex via HEX() - never as a bat literal.)
echo [smoke-import] step g) mysql pre-cleanup of import residue ...
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_task WHERE task_type='SCORE_IMPORT'"
if errorlevel 1 (
    echo [smoke-import] FAILED. pre-cleanup biz_task purge returned error.
    goto cleanup
)
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM sys_notification WHERE type='TASK' AND content LIKE '%%2024999999%%'"
if errorlevel 1 (
    echo [smoke-import] FAILED. pre-cleanup notification purge returned error.
    goto cleanup
)
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM sys_notification WHERE type='TASK' AND HEX(content) LIKE '%%E5B7B2E58F96E6B688%%'"
if errorlevel 1 (
    echo [smoke-import] FAILED. pre-cleanup cancel-notice purge returned error.
    goto cleanup
)

rem ---- check 1: t001 login ----
echo [smoke-import] check 1) login t001, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"t001\",\"password\":\"Teacher@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" T001_TOKEN
if "%T001_TOKEN%"=="" (
    echo [smoke-import] FAILED. check 1 t001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-import] check 1 OK (t001 token extracted).

rem ---- check 2: template download ----
echo [smoke-import] check 2) t001 GET scores/template, expect 200 + spreadsheet + 3000+ bytes ...
set "TEMPL_FILE=%TEMP%\gradeboot_import_template.xlsx"
set "TEMPL_HDRS=%TEMP%\gradeboot_import_template_hdrs.txt"
set "HTTP_CODE=000"
for /f %%R in ('curl -s -D "%TEMPL_HDRS%" -o "%TEMPL_FILE%" -w "%%{http_code}" -H "Authorization: Bearer %T001_TOKEN%" "http://localhost:8080/api/scores/template"') do set "HTTP_CODE=%%R"
if not "%HTTP_CODE%"=="200" (
    echo [smoke-import] FAILED. check 2a template HTTP %HTTP_CODE% - expected 200.
    goto cleanup
)
findstr /I /C:"spreadsheet" "%TEMPL_HDRS%" >nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 2b template Content-Type missing spreadsheet:
    type "%TEMPL_HDRS%"
    goto cleanup
)
set "TEMPL_SIZE=0"
powershell -NoProfile -Command "(Get-Item -LiteralPath '%TEMPL_FILE%').Length" > "%TEMP%\gradeboot_import_tsize.txt" 2>nul
set /p "TEMPL_SIZE="<"%TEMP%\gradeboot_import_tsize.txt"
if %TEMPL_SIZE% LEQ 3000 (
    echo [smoke-import] FAILED. check 2c template file only %TEMPL_SIZE% bytes - expected more than 3000.
    goto cleanup
)
echo [smoke-import] check 2 OK (HTTP 200, xlsx MIME, %TEMPL_SIZE% bytes).

rem ---- check 3: admin login ----
echo [smoke-import] check 3) login admin, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" ADMIN_TOKEN
if "%ADMIN_TOKEN%"=="" (
    echo [smoke-import] FAILED. check 3 admin login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-import] check 3 OK (admin token extracted).

rem ---- check 4: notification snapshot BEFORE import ----
set "NOTIF_BEFORE=0"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification WHERE type='TASK' AND content LIKE '%%2024999999%%'" > "%TEMP%\gradeboot_import_cnt4.txt" 2>nul
set /p "NOTIF_BEFORE="<"%TEMP%\gradeboot_import_cnt4.txt"
echo [smoke-import] check 4 OK (fixture TASK notifications BEFORE=%NOTIF_BEFORE%).

rem ---- check 5: import submit ----
echo [smoke-import] check 5) admin POST scores/import (fixture + classId=6), expect code 0 + taskNo ...
curl -s -X POST -H "Authorization: Bearer %ADMIN_TOKEN%" -F "file=@test\fixtures\score-import-sample.xlsx" -F "classId=6" http://localhost:8080/api/scores/import > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 5 import submit failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract "%RESP%" "taskNo" TASK_NO
if "%TASK_NO%"=="" (
    echo [smoke-import] FAILED. check 5 could not extract taskNo:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-import] check 5 OK (taskNo=%TASK_NO%, QUEUED returned immediately).

rem ---- check 6: poll task detail until terminal ----
echo [smoke-import] check 6) poll GET api/tasks/%TASK_NO% until SUCCESS (max 30s) ...
set "POLL_FILE=%TEMP%\gradeboot_import_task.json"
set "TASK_LINE="
set /a TRIES=30
:pollwait
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/tasks/%TASK_NO%" > "%POLL_FILE%" 2>nul
powershell -NoProfile -Command "$v=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%POLL_FILE%' | ConvertFrom-Json).data; Write-Output ($v.status + ';' + $v.successCount + ';' + $v.failedCount + ';' + $v.progress + ';' + $v.total)" > "%TEMP%\gradeboot_import_task.txt" 2>nul
set "TASK_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_import_task.txt") do set "TASK_LINE=%%V"
echo %TASK_LINE% | findstr /C:"FAILED" >nul
if not errorlevel 1 (
    echo [smoke-import] FAILED. check 6 task reached FAILED:
    type "%POLL_FILE%"
    echo.
    goto cleanup
)
echo %TASK_LINE% | findstr /C:"SUCCESS;5;3;100;8" >nul
if not errorlevel 1 goto pollok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-import] FAILED. check 6 task did not reach SUCCESS;5;3;100;8 within 30s - last: %TASK_LINE%
    type "%POLL_FILE%"
    echo.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pollwait
:pollok
echo [smoke-import] check 6 OK (status=SUCCESS successCount=5 failedCount=3 progress=100 total=8).

rem ---- check 7: s001 reading another user's task -> 403 ----
echo [smoke-import] check 7) s001 GET api/tasks/%TASK_NO%, expect HTTP 403 ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" S001_TOKEN
if "%S001_TOKEN%"=="" (
    echo [smoke-import] FAILED. check 7 s001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
set "HTTP_CODE=000"
for /f %%R in ('curl -s -o "%RESP%" -w "%%{http_code}" -H "Authorization: Bearer %S001_TOKEN%" "http://localhost:8080/api/tasks/%TASK_NO%"') do set "HTTP_CODE=%%R"
if not "%HTTP_CODE%"=="403" (
    echo [smoke-import] FAILED. check 7 s001 reading the task: HTTP %HTTP_CODE% - expected 403.
    goto cleanup
)
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 7 s001 task read body missing code 403:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-import] check 7 OK (student cannot read another operator's task: HTTP 403 + code 403).

rem ---- check 8: cancel a terminal task -> 400 ----
echo [smoke-import] check 8) admin POST api/tasks/%TASK_NO%/cancel (terminal), expect "code":400 ...
curl -s -X POST -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/tasks/%TASK_NO%/cancel" > "%RESP%" 2>nul
findstr /C:"\"code\":400" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 8 cancel of a terminal task expected code 400, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-import] check 8 OK (state machine boundary: terminal task not cancellable).

rem ---- check 9: DB row verify (mysql direct) ----
rem CL240203 draft row of sno 2024039522: ordinary=85.0 total=87.4 grade=B status=0
rem NOTE: the CONCAT separator is '/' NOT '|' - cmd treats a pipe inside an
rem if-comparison string as a command separator (verified: the batch aborted
rem with "'87.4' is not recognized"), even when double-quoted.
echo [smoke-import] check 9) mysql verify the imported draft row (85.0/87.4/B/0) ...
set "ROW_FILE=%TEMP%\gradeboot_import_row.txt"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT CONCAT(IFNULL(sc.ordinary,'-'),'/',IFNULL(sc.total,'-'),'/',IFNULL(sc.grade,'-'),'/',sc.status) FROM gradeboot_db.biz_score sc JOIN gradeboot_db.biz_student st ON st.id=sc.student_id WHERE st.sno='2024039522' AND sc.class_id=6" > "%ROW_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 9 row query returned error.
    goto cleanup
)
set "ROW_LINE="
for /f "usebackq delims=" %%V in ("%ROW_FILE%") do set "ROW_LINE=%%V"
if not "%ROW_LINE%"=="85.0/87.4/B/0" (
    echo [smoke-import] FAILED. check 9 expected 85.0/87.4/B/0 - got: %ROW_LINE%
    goto cleanup
)
echo [smoke-import] check 9 OK (draft row updated: 85/88/90/86 -^> total 87.4 grade B, still draft).

rem ---- check 9b: PUBLISHED row unchanged (mysql direct) ----
rem CL240203 PUBLISHED row of sno 2024039510 (biz_score id 80): the import
rem must NOT rewrite a published row - the "published, not importable"
rem branch rejects the whole row, so ordinary stays at its seed 88.0.
echo [smoke-import] check 9b) mysql verify the published row ordinary stays 88.0 ...
set "PUB_FILE=%TEMP%\gradeboot_import_pub.txt"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT IFNULL(sc.ordinary,'-') FROM gradeboot_db.biz_score sc JOIN gradeboot_db.biz_student st ON st.id=sc.student_id WHERE st.sno='2024039510' AND sc.class_id=6" > "%PUB_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 9b published-row query returned error.
    goto cleanup
)
set "PUB_LINE="
for /f "usebackq delims=" %%V in ("%PUB_FILE%") do set "PUB_LINE=%%V"
if not "%PUB_LINE%"=="88.0" (
    echo [smoke-import] FAILED. check 9b published row ordinary changed - expected 88.0, got: %PUB_LINE%
    goto cleanup
)
echo [smoke-import] check 9b OK (published row 2024039510 untouched: ordinary=88.0, import never rewrites published rows).

rem ---- check 10: operator notification +1 ----
echo [smoke-import] check 10) poll the operator TASK notification (+1, max 15s) ...
set /a TRIES=15
:notifywait
set "NOTIF_AFTER=%NOTIF_BEFORE%"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification WHERE type='TASK' AND content LIKE '%%2024999999%%'" > "%TEMP%\gradeboot_import_cnt10.txt" 2>nul
set /p "NOTIF_AFTER="<"%TEMP%\gradeboot_import_cnt10.txt"
if %NOTIF_AFTER% GTR %NOTIF_BEFORE% goto notifyok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-import] FAILED. check 10 notification count stayed %NOTIF_AFTER% - TaskCompletedListener did not insert.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto notifywait
:notifyok
echo [smoke-import] check 10 OK (fixture TASK notifications %NOTIF_BEFORE% -^> %NOTIF_AFTER%, listener verified).

rem ---- capture pre-bulk draft state -> %TEMP% restore script ----
rem The bulk fixture (check 11) imports the SAME 5 CL240203 draft snos as the
rem sample fixture, rewriting their components. To keep the sample-imported
rem steady state (asserted by check 9) after the run, snapshot the 5 draft
rem rows NOW (before the bulk import) into a restore SQL script and replay it
rem in cleanup. Reason: data.sql is INSERT IGNORE and never re-runs for
rem existing rows (deleting them would NOT let seed recreate them), and the
rem steady state is the sample-imported values (NOT the seed) - so an
rem UPDATE-restore from the captured snapshot is the only idempotent option.
echo [smoke-import] capture pre-bulk draft rows to %TEMP% restore script ...
set "RESTORE_SQL=%TEMP%\gradeboot_import_draft_restore.sql"
"%MYSQL_EXE%" -u root -proot -N gradeboot_db -e "SELECT CONCAT('UPDATE biz_score SET ordinary=',IFNULL(QUOTE(ordinary),'NULL'),',mid_term=',IFNULL(QUOTE(mid_term),'NULL'),',experiment=',IFNULL(QUOTE(experiment),'NULL'),',final_exam=',IFNULL(QUOTE(final_exam),'NULL'),',total=',IFNULL(QUOTE(total),'NULL'),',grade=',IFNULL(QUOTE(grade),'NULL'),' WHERE id=',id,';') FROM biz_score WHERE class_id=6 AND status=0" > "%RESTORE_SQL%" 2>nul
if errorlevel 1 (
    echo [smoke-import] FAILED. could not snapshot the pre-bulk draft rows.
    goto cleanup
)
rem sanity: the restore script must carry exactly 5 UPDATE statements
set "RESTORE_LINES=0"
for /f "usebackq delims=" %%L in ("%RESTORE_SQL%") do set /a RESTORE_LINES+=1
if not "%RESTORE_LINES%"=="5" (
    echo [smoke-import] FAILED. restore script has %RESTORE_LINES% UPDATE lines - expected 5 CL240203 draft rows.
    goto cleanup
)
echo [smoke-import] pre-bulk snapshot OK (5 draft rows captured to restore script).

rem ---- snapshot the cancel-notice count BEFORE the bulk cancel (check 12) ----
rem Must be taken BEFORE check 11's cancel: the CANCELLED notice is written
rem AFTER_COMMIT + @Async, and check 11's poll loop runs for seconds - by the
rem time check 12 starts, the notice may already be committed. Snapshot here
rem (pre-cleanup already purged prior notices, so this is the clean baseline).
set "CANCEL_BEFORE=0"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification WHERE type='TASK' AND HEX(content) LIKE '%%E5B7B2E58F96E6B688%%'" > "%TEMP%\gradeboot_import_cancelcnt.txt" 2>nul
set /p "CANCEL_BEFORE="<"%TEMP%\gradeboot_import_cancelcnt.txt"
echo [smoke-import] cancel-notice baseline BEFORE bulk = %CANCEL_BEFORE%.

rem ---- check 11: cancel SUCCESS path (bulk 1500-row fixture) ----
rem M11 fix (race): on an idle machine the 1500-row task can finish in ~4s,
rem so the old "sleep 2s then cancel" raced the task to a terminal state and
rem the cancel got rejected. Now: submit, poll in short ticks, fire the
rem cancel as soon as the task is seen ALIVE with progress<90; if the task
rem already finished before we caught it, resubmit (max 3 attempts).
echo [smoke-import] check 11) admin POST scores/import (BULK fixture) then cancel mid-run ...
set /a BULK_ATTEMPT=0
:bulksubmit
set "BPOLL_FILE=%TEMP%\gradeboot_import_bulk.json"
set /a BULK_ATTEMPT+=1
if %BULK_ATTEMPT% GTR 3 (
    echo [smoke-import] FAILED. check 11 could not catch the bulk task mid-run after 3 attempts.
    goto cleanup
)
curl -s -X POST -H "Authorization: Bearer %ADMIN_TOKEN%" -F "file=@test\fixtures\score-import-bulk.xlsx" -F "classId=6" http://localhost:8080/api/scores/import > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 11 bulk import submit failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract "%RESP%" "taskNo" BULK_NO
if "%BULK_NO%"=="" (
    echo [smoke-import] FAILED. check 11 could not extract bulk taskNo:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-import] check 11 attempt %BULK_ATTEMPT% taskNo=%BULK_NO% submitted; watching for a mid-run window ...
set /a OBS=40
:bobs
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/tasks/%BULK_NO%" > "%BPOLL_FILE%" 2>nul
powershell -NoProfile -Command "$v=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%BPOLL_FILE%' | ConvertFrom-Json).data; Write-Output ($v.status + ';' + $v.successCount + ';' + $v.progress + ';' + $v.total)" > "%TEMP%\gradeboot_import_bulk.txt" 2>nul
set "BULK_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_import_bulk.txt") do set "BULK_LINE=%%V"
echo %BULK_LINE% | findstr /C:"SUCCESS;" >nul
if not errorlevel 1 goto bulkmiss
echo %BULK_LINE% | findstr /C:"FAILED;" >nul
if not errorlevel 1 goto bulkmiss
echo %BULK_LINE% | findstr /C:"CANCELLED;" >nul
if not errorlevel 1 goto bulkmiss
rem alive (QUEUED/RUNNING): split the line, cancel only while progress<90
for /f "tokens=1-4 delims=;" %%A in ("%BULK_LINE%") do (
    set "BST=%%A" & set "BPG=%%C"
)
if %BPG% GEQ 90 goto bulkmiss
if not defined BPG goto bulkmiss
curl -s -X POST -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/tasks/%BULK_NO%/cancel" > "%RESP%" 2>nul
echo [smoke-import] check 11 cancel response:
type "%RESP%"
echo.
goto bpollwait
:bulkmiss
echo [smoke-import] check 11 attempt %BULK_ATTEMPT% task already terminal before cancel: %BULK_LINE% - resubmitting ...
ping -n 2 127.0.0.1 >nul
goto bulksubmit
:bpollwait
set "BULK_LINE="
set /a TRIES=30
:bpoll
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/tasks/%BULK_NO%" > "%BPOLL_FILE%" 2>nul
powershell -NoProfile -Command "$v=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%BPOLL_FILE%' | ConvertFrom-Json).data; Write-Output ($v.status + ';' + $v.successCount + ';' + $v.progress + ';' + $v.total)" > "%TEMP%\gradeboot_import_bulk.txt" 2>nul
set "BULK_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_import_bulk.txt") do set "BULK_LINE=%%V"
echo %BULK_LINE% | findstr /C:"CANCELLED;" >nul
if not errorlevel 1 goto bcancelok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-import] FAILED. check 11 bulk task did not reach CANCELLED within 30s - last: %BULK_LINE%
    type "%BPOLL_FILE%"
    echo.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto bpoll
:bcancelok
for /f "tokens=1-4 delims=;" %%A in ("%BULK_LINE%") do (
    set "BST=%%A" & set "BSC=%%B" & set "BPG=%%C" & set "BTOT=%%D"
)
if %BPG% GEQ 100 (
    echo [smoke-import] FAILED. check 11 CANCELLED but progress=%BPG% - expected <100 - line: %BULK_LINE%
    goto cleanup
)
echo [smoke-import] check 11 OK (collaborative cancel: status=%BST% successCount=%BSC% progress=%BPG%/100 total=%BTOT%).

rem ---- check 12: operator cancel notification +1 ----
rem A CANCELLED task's notice content is the Chinese cancel word (2 chars,
rem UTF-8 hex E5B7B2E58F96E6B688) with no ASCII sno, matched by its hex
rem (GBK-safe: hex digits only).
rem CANCEL_BEFORE was snapshotted before check 11 (see above); poll for +1.
echo [smoke-import] check 12) poll the operator cancel TASK notification (+1, max 15s) ...
set /a TRIES=15
:cancelwait
set "CANCEL_AFTER=%CANCEL_BEFORE%"
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_notification WHERE type='TASK' AND HEX(content) LIKE '%%E5B7B2E58F96E6B688%%'" > "%TEMP%\gradeboot_import_cancelcnt.txt" 2>nul
set /p "CANCEL_AFTER="<"%TEMP%\gradeboot_import_cancelcnt.txt"
if %CANCEL_AFTER% GTR %CANCEL_BEFORE% goto cancelok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-import] FAILED. check 12 cancel-notice count stayed %CANCEL_AFTER% - TaskCompletedListener did not insert the cancel notice.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto cancelwait
:cancelok
echo [smoke-import] check 12 OK (operator cancel TASK notification %CANCEL_BEFORE% -^> %CANCEL_AFTER%, listener verified).

rem ---- check 13: partial processing (successCount>0) ----
if %BSC% LEQ 0 (
    echo [smoke-import] FAILED. check 13 successCount=%BSC% - expected a positive count: the 5 valid draft rows processed before cancel - line: %BULK_LINE%
    goto cleanup
)
echo [smoke-import] check 13 OK (partial processing: successCount=%BSC% before cancel, progress frozen at %BPG%%).

rem ---- check 14: cross-owner cancel -> 403 ----
rem admin submits a SMALL task (sample re-upload), then s001 (STUDENT, no
rem rbac:task, not the owner) tries to cancel it -> 403 (the outermost
rem permission guard rejects s001 before the Service owner/dataScope check).
echo [smoke-import] check 14) admin submits a small task, s001 cancels it, expect 403 ...
curl -s -X POST -H "Authorization: Bearer %ADMIN_TOKEN%" -F "file=@test\fixtures\score-import-sample.xlsx" -F "classId=6" http://localhost:8080/api/scores/import > "%RESP%" 2>nul
call :extract "%RESP%" "taskNo" SMALL_NO
if "%SMALL_NO%"=="" (
    echo [smoke-import] FAILED. check 14 small task submit failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" S001B_TOKEN
if "%S001B_TOKEN%"=="" (
    echo [smoke-import] FAILED. check 14 s001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
set "HTTP_CODE=000"
for /f %%R in ('curl -s -o "%RESP%" -w "%%{http_code}" -X POST -H "Authorization: Bearer %S001B_TOKEN%" "http://localhost:8080/api/tasks/%SMALL_NO%/cancel"') do set "HTTP_CODE=%%R"
if not "%HTTP_CODE%"=="403" (
    echo [smoke-import] FAILED. check 14 s001 cancel of another owner's task: HTTP %HTTP_CODE% - expected 403.
    goto cleanup
)
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-import] FAILED. check 14 s001 cancel body missing code 403:
    type "%RESP%"
    goto cleanup
)
echo [smoke-import] check 14 OK (cross-owner cancel denied: s001 cannot cancel admin's task: HTTP 403 + code 403).

set "RC=0"

:cleanup
echo [smoke-import] cleanup: purge dynamic import rows (seed purity) ...
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_task WHERE task_type='SCORE_IMPORT'" >nul 2>&1
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM sys_notification WHERE type='TASK' AND content LIKE '%%2024999999%%'" >nul 2>&1
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM sys_notification WHERE type='TASK' AND HEX(content) LIKE '%%E5B7B2E58F96E6B688%%'" >nul 2>&1
rem restore the 5 CL240203 draft rows to their pre-bulk-import values (replay
rem the restore script captured before check 11) so the sample-imported steady
rem state (check 9) survives the bulk import's rewrites; guarded by if-exist so
rem an early failure (before the capture) does not break cleanup
if exist "%RESTORE_SQL%" (
    "%MYSQL_EXE%" -u root -proot gradeboot_db < "%RESTORE_SQL%" >nul 2>&1
    echo [smoke-import] cleanup: replayed restore script to revert the 5 draft rows.
)
echo [smoke-import] cleanup: kill gradeboot.jar process (cmdline primary + port fallback) ...
call :kill_jar_by_cmdline
call :kill_by_port
if "%RC%"=="0" (
    echo [smoke-import] PASSED.
) else (
    echo [smoke-import] FAILED.
)
endlocal & exit /b %RC%

rem ---- helper: extract data property from a Result JSON file ----
rem %1 = json file path, %2 = property name, %3 = output variable name
rem uses PowerShell ConvertFrom-Json; -Encoding UTF8 is REQUIRED: responses
rem carry Chinese fields whose UTF-8 bytes would be misread as ANSI and
rem swallow the closing quote, breaking the JSON parse.
rem IMPLEMENTATION NOTE: extracted value goes through an intermediate file +
rem set /p instead of a "for /f ... do set" - on this machine the for /f
rem backquote + do set combination silently produced zero iterations
rem (verified while authoring), while do echo iterated fine; set /p from a
rem temp file is deterministic, so the helpers use it.
:extract
set "%~3="
powershell -NoProfile -Command "(Get-Content -Raw -Encoding UTF8 -LiteralPath '%~1' | ConvertFrom-Json).data.%~2" > "%TEMP%\gradeboot_import_val.txt" 2>nul
set /p "%~3="<"%TEMP%\gradeboot_import_val.txt"
goto :eof

rem ---- primary cleanup: kill java/javaw whose command line references gradeboot.jar ----
rem matching the command line also works during the window before the process
rem starts listening on port 8080 (a pure port scan would miss it)
:kill_jar_by_cmdline
set "PID_FILE=%TEMP%\gradeboot_import_pids.txt"
set "FOUND_ANY=0"
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gradeboot.jar*' -and ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') } | ForEach-Object { Write-Output $_.ProcessId }" > "%PID_FILE%" 2>nul
for /f "usebackq delims=" %%P in ("%PID_FILE%") do (
    rem NOTE: no round brackets inside this block, cmd would close the block
    echo [smoke-import] killing gradeboot.jar pid %%P [cmdline match] ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-import] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-import] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
del "%PID_FILE%" >nul 2>&1
if "%FOUND_ANY%"=="0" echo [smoke-import] no gradeboot.jar java process found by cmdline scan.
goto :eof

rem ---- fallback cleanup: kill whatever is LISTENING on port 8080 ----
:kill_by_port
set "FOUND_ANY=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    echo [smoke-import] fallback: killing pid %%P listening on port 8080 ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-import] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-import] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
if "%FOUND_ANY%"=="0" echo [smoke-import] no process listening on port 8080.
goto :eof
