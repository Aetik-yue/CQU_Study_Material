@echo off
rem ============================================================
rem  smoke-biz.bat - gradeboot business management smoke test (M4)
rem  exit code: 0 = pass, 1 = fail
rem  covers (implement.md M4 acceptance + plan 5.1 biz API table):
rem    check 1) admin login -> accessToken
rem    check 2) POST /api/students sno=2024039599 (no account binding)
rem             -> code 0, student id extracted
rem    check 3) GET /api/students?keyword=2024039599 -> body contains
rem             the sno (page find) and records[0].id matches
rem    check 4) PUT /api/students/{id} rename -> code 0; keyword list
rem             then contains the new name
rem    check 5) DELETE /api/students/{id} -> code 0; keyword list no
rem             longer contains the sno (cleanup verified)
rem    check 6) admin POST /api/classes CL240901 (courseId=1,
rem             teacherId=1 so teacherName must resolve; term uses
rem             2024-2025-2 to keep the smoke-backend seed guard for
rem             term=2024-2025-1 untouched; the class is deleted again
rem             at check 11) -> code 0, class id extracted
rem    check 7) t001 (teacher, bound to seed teacher ZhangWei via
rem             user_id) GET /api/classes:
rem             7a) code 0
rem             7b) data-scope SELF works: EVERY records[].teacherName
rem                 equals the teacher realName from GET /api/auth/me
rem                 (compared via PowerShell, no Chinese literals in
rem                 this ASCII-only script)
rem             7c) the newly created CL240901 is in the list
rem    check 7d) roster write is ADMIN only (plan 5.1 new roster policy):
rem             t001 POST /api/students -> "code":403 (URL-level
rem             PermissionInterceptor rejects, teacher holds only
rem             student:list since the B1 seed rebuild)
rem    check 8) s001 (student) GET /api/selects -> code 0
rem    check 9) select/drop closed loop on CL240901:
rem             9a) POST /api/selects/{classId} -> code 0 (draft
rem                 biz_score row created)
rem             9b) POST the same class again -> "code":409 (duplicate,
rem                 uk_sc guard)
rem             9c) GET /api/selects -> body contains CL240901
rem             9d) DELETE /api/selects/{classId} -> code 0 (drop allowed:
rem                 score row still draft, nothing published)
rem             9e) GET /api/selects -> body must NOT contain CL240901
rem    check 10) single-class GET data scope (no URL rule, enforced in
rem             service): 10a) GET /api/classes/1 with s001 -> code 0
rem             (seed class 1 IS selected by s001); 10b) GET
rem             /api/classes/2 with s001 -> "code":403 (taught by the
rem             other teacher, never selected by s001)
rem    check 11) admin DELETE /api/classes/{classId} -> code 0 (cleanup:
rem             no score rows left after the drop, so delete succeeds)
rem    check 12) M34 regression A1 (teacher selects data scope): t001 GET
rem             /api/classes -> taught class id set (3 ids, classes 1/3/5);
rem             t001 GET /api/selects?page=1&size=100 -> the exact scope
rem             line "taught=3;rows=45;total=45;out=0" (total=45 rows, all
rem             45 records[].classId inside the taught id set - catches the
rem             A1 regression of reusing the teacher archive id as class_id)
rem    check 13) M34 regression A2 (student mine/available subpaths): s001
rem             GET /api/selects/available -> code 0 and body must NOT
rem             contain any already selected CL240101/CL240103/CL240202;
rem             s001 GET /api/selects/mine -> code 0 and body must contain
rem             all three class numbers
rem  NOTES:
rem    - captcha disabled via -Dgradeboot.login.captcha-enabled=false.
rem    - seed purity: the student and the class created here are deleted
rem      again; the s001 select/drop leaves no biz_score rows behind.
rem ============================================================
setlocal
rem switch cwd from test\ up to the gradeboot project root
cd /d "%~dp0.."

rem ---- resolve mysql.exe from MYSQL_HOME, fallback to default portable path ----
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [smoke-biz] ERROR mysql.exe not found: %MYSQL_EXE%
    echo [smoke-biz] ERROR Set MYSQL_HOME or install portable MySQL.
    exit /b 1
)

set "TOOLS_BAT=%~dp0..\..\..\tools\mysql-start.bat"
set "RC=1"

echo [smoke-biz] step a) kill any old gradeboot.jar process ...
call :kill_jar_by_cmdline
call :kill_by_port

echo [smoke-biz] step b) ensure MySQL is running ...
call "%TOOLS_BAT%"
if errorlevel 1 (
    echo [smoke-biz] FAILED. tools\mysql-start.bat returned errorlevel 1.
    goto cleanup
)
set /a TRIES=10
:mysqlwait
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if not errorlevel 1 goto mysqlready
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-biz] FAILED. MySQL port 3306 is not listening.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto mysqlwait
:mysqlready

echo [smoke-biz] step c) create database gradeboot_db ...
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [smoke-biz] FAILED. could not create database gradeboot_db.
    goto cleanup
)

echo [smoke-biz] step d) launch gradeboot.jar minimized with captcha disabled ...
set "JVM_EXE="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JVM_EXE=%JAVA_HOME%\bin\javaw.exe"
if not defined JVM_EXE if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JVM_EXE=%JAVA_HOME%\bin\java.exe"
if not defined JVM_EXE set "JVM_EXE=java"
start "gradeboot-smoke-biz" /min "%JVM_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dgradeboot.login.captcha-enabled=false -jar target\gradeboot.jar

echo [smoke-biz] step e) polling GET /api/ping (max 120s) ...
set "PING_FILE=%TEMP%\gradeboot_biz_ping.txt"
set /a TRIES=120
:pingwait
curl -s http://localhost:8080/api/ping > "%PING_FILE%" 2>nul
findstr /C:"\"code\":0" "%PING_FILE%" >nul
if not errorlevel 1 goto pingok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-biz] FAILED. /api/ping did not return code 0 within 120s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pingwait
:pingok
echo [smoke-biz] ping OK.

echo [smoke-biz] step f) wait until PBKDF2 password backfill finished ...
set "PW_FILE=%TEMP%\gradeboot_biz_pw.txt"
set /a TRIES=30
:pwwait
"%MYSQL_EXE%" -u root -proot -N -e "SELECT COUNT(*) FROM gradeboot_db.sys_user WHERE password='NEED_PBKDF2_INIT'" > "%PW_FILE%" 2>nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. could not query sys_user placeholder rows.
    goto cleanup
)
set "PW_PENDING=1"
for /f "usebackq delims=" %%C in ("%PW_FILE%") do set "PW_PENDING=%%C"
if "%PW_PENDING%"=="0" goto pwok
set /a TRIES-=1
if %TRIES% LEQ 0 (
    echo [smoke-biz] FAILED. password backfill not finished within 30s.
    goto cleanup
)
ping -n 2 127.0.0.1 >nul
goto pwwait
:pwok
echo [smoke-biz] password backfill done.

set "RESP=%TEMP%\gradeboot_biz_resp.json"

rem ---- check 1: admin login ----
echo [smoke-biz] check 1) login admin, expect accessToken ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" ADMIN_TOKEN
if "%ADMIN_TOKEN%"=="" (
    echo [smoke-biz] FAILED. check 1 admin login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 1 OK (admin token extracted).

rem ---- pre-cleanup: remove residue from a previous FAILED run ----
rem (sno and classNo are unique, leftover rows from an aborted run would
rem  turn check 2 / check 6 into 409 conflicts)
echo [smoke-biz] step g) pre-cleanup residue from a previous failed run ...

rem self-heal first (mysql.exe, direct delete): an aborted run may have left
rem score rows for CL240901 (crash between select and drop) - the API delete
rem of the class would then hit the "class referenced" 409 forever. Purge the
rem biz_score rows of that class via a subquery on biz_class, then the class
rem row itself, so the API pre-cleanup below becomes a no-op.
echo [smoke-biz] step g1) mysql self-heal: purge biz_score/biz_class residue of CL240901 ...
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_score WHERE class_id=(SELECT id FROM biz_class WHERE class_no='CL240901')"
if errorlevel 1 (
    echo [smoke-biz] FAILED. self-heal score purge returned error.
    goto cleanup
)
"%MYSQL_EXE%" -u root -proot gradeboot_db -e "DELETE FROM biz_class WHERE class_no='CL240901'"
if errorlevel 1 (
    echo [smoke-biz] FAILED. self-heal class purge returned error.
    goto cleanup
)

rem API-level residue sweep (students by keyword; the class was just purged
rem by mysql so delete_if_exists for CL240901 normally finds nothing)
call :delete_if_exists "2024039599" "http://localhost:8080/api/students"
call :delete_if_exists "CL240901" "http://localhost:8080/api/classes"

rem ---- check 2: create student 2024039599 without account binding ----
echo [smoke-biz] check 2) create student 2024039599, expect code 0 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"sno\":\"2024039599\",\"name\":\"SmokeStudent99\",\"gender\":1,\"major\":\"Computer Science\",\"adminClass\":\"Computer2401\",\"phone\":\"13800009599\",\"status\":1}" http://localhost:8080/api/students > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 2 student create failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.id" STU_ID
if "%STU_ID%"=="" (
    echo [smoke-biz] FAILED. check 2 could not extract student id:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 2 OK (studentId=%STU_ID%).

rem ---- check 3: keyword list finds the new student ----
echo [smoke-biz] check 3) students list keyword=2024039599, expect one hit ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/students?keyword=2024039599" > "%RESP%" 2>nul
findstr /C:"2024039599" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 3 keyword list does not contain the sno:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.records[0].id" LIST_STU_ID
if not "%LIST_STU_ID%"=="%STU_ID%" (
    echo [smoke-biz] FAILED. check 3 record id mismatch: list=%LIST_STU_ID% created=%STU_ID%
    goto cleanup
)
echo [smoke-biz] check 3 OK (found in page, id matches).

rem ---- check 4: rename the student ----
echo [smoke-biz] check 4) PUT rename student, expect code 0 ...
curl -s -X PUT -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"sno\":\"2024039599\",\"name\":\"SmokeStudent99B\",\"gender\":0,\"major\":\"Computer Science\",\"adminClass\":\"Computer2401\",\"phone\":\"13800009599\",\"status\":1}" http://localhost:8080/api/students/%STU_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 4 student update failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/students?keyword=2024039599" > "%RESP%" 2>nul
findstr /C:"SmokeStudent99B" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 4 renamed name not found in list:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 4 OK (rename visible in list).

rem ---- check 5: delete the student ----
echo [smoke-biz] check 5) DELETE student, expect code 0 ...
curl -s -X DELETE -H "Authorization: Bearer %ADMIN_TOKEN%" http://localhost:8080/api/students/%STU_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 5 student delete failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" "http://localhost:8080/api/students?keyword=2024039599" > "%RESP%" 2>nul
findstr /C:"2024039599" "%RESP%" >nul
if not errorlevel 1 (
    echo [smoke-biz] FAILED. check 5 sno still present after delete:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 5 OK (delete verified).

rem ---- check 6: create a class taught by seed teacher 1 ----
echo [smoke-biz] check 6) create class CL240901 teacherId=1, expect code 0 ...
curl -s -H "Authorization: Bearer %ADMIN_TOKEN%" -H "Content-Type: application/json" -d "{\"classNo\":\"CL240901\",\"name\":\"SmokeClass-01\",\"courseId\":1,\"teacherId\":1,\"term\":\"2024-2025-2\",\"capacity\":30,\"status\":1}" http://localhost:8080/api/classes > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 6 class create failed:
    type "%RESP%"
    echo.
    goto cleanup
)
call :extract_path "%RESP%" "data.id" CLASS_ID
if "%CLASS_ID%"=="" (
    echo [smoke-biz] FAILED. check 6 could not extract class id:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 6 OK (classId=%CLASS_ID%).

rem ---- check 7: t001 teacher list shows only own classes with own name ----
echo [smoke-biz] check 7) login t001 and list classes ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"t001\",\"password\":\"Teacher@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" T001_TOKEN
if "%T001_TOKEN%"=="" (
    echo [smoke-biz] FAILED. check 7 t001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/auth/me > "%TEMP%\gradeboot_biz_me.json" 2>nul
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/classes > "%TEMP%\gradeboot_biz_classes.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_biz_classes.json" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 7a classes list failed:
    type "%TEMP%\gradeboot_biz_classes.json"
    echo.
    goto cleanup
)
echo [smoke-biz] check 7a OK (classes list code 0).

powershell -NoProfile -Command "$me=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_biz_me.json' | ConvertFrom-Json).data.user.realName; $recs=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_biz_classes.json' | ConvertFrom-Json).data.records; $total=@($recs).Count; $bad=@($recs | Where-Object { $_.teacherName -cne $me }).Count; $hit=@($recs | Where-Object { $_.classNo -ceq 'CL240901' }).Count; Write-Output ('total=' + $total + ';mismatch=' + $bad + ';newClass=' + $hit)" > "%TEMP%\gradeboot_biz_scope.txt" 2>nul
set "SCOPE_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_biz_scope.txt") do set "SCOPE_LINE=%%V"
echo [smoke-biz] check 7 result: %SCOPE_LINE%
echo %SCOPE_LINE% | findstr /C:"mismatch=0" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 7b teacherName mismatch against own name - data scope broken:
    type "%TEMP%\gradeboot_biz_classes.json"
    echo.
    goto cleanup
)
echo %SCOPE_LINE% | findstr /C:"newClass=1" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 7c created class CL240901 missing from t001 list:
    type "%TEMP%\gradeboot_biz_classes.json"
    echo.
    goto cleanup
)
echo [smoke-biz] check 7b OK (every teacherName equals the login teacher name).
echo [smoke-biz] check 7c OK (new class visible with resolved teacherName).

rem ---- check 7d: roster write is ADMIN only (teacher holds student:list only) ----
echo [smoke-biz] check 7d) t001 POST /api/students, expect "code":403 ...
curl -s -X POST -H "Authorization: Bearer %T001_TOKEN%" -H "Content-Type: application/json" -d "{\"sno\":\"2024039588\",\"name\":\"TeacherWriteDenied\",\"gender\":1,\"major\":\"Computer Science\",\"adminClass\":\"Computer2401\",\"phone\":\"13800009588\",\"status\":1}" http://localhost:8080/api/students > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 7d t001 student create expected 403 - roster write is ADMIN only - got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 7d OK (teacher cannot write the roster, URL-level denied).

rem ---- check 8: s001 selects page ----
echo [smoke-biz] check 8) login s001 and list own selections ...
curl -s -H "Content-Type: application/json" -d "{\"username\":\"s001\",\"password\":\"Student@123\"}" http://localhost:8080/api/auth/login > "%RESP%" 2>nul
call :extract "%RESP%" "accessToken" S001_TOKEN
if "%S001_TOKEN%"=="" (
    echo [smoke-biz] FAILED. check 8 s001 login failed:
    type "%RESP%"
    echo.
    goto cleanup
)
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 8 selects list failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 8 OK (own selections listed).

rem ---- check 9: select / duplicate / drop closed loop on CL240901 ----
echo [smoke-biz] check 9a) POST selects %CLASS_ID%, expect code 0 ...
curl -s -X POST -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects/%CLASS_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 9a select failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 9a OK (draft score row created).

echo [smoke-biz] check 9b) POST the same class again, expect "code":409 ...
curl -s -X POST -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects/%CLASS_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":409" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 9b duplicate select expected 409, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 9b OK (duplicate rejected).

echo [smoke-biz] check 9c) selects list contains CL240901 ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects > "%RESP%" 2>nul
findstr /C:"CL240901" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 9c selected class not found in own list:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 9c OK.

echo [smoke-biz] check 9d) DELETE selects %CLASS_ID%, expect code 0 ...
curl -s -X DELETE -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects/%CLASS_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 9d drop failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 9d OK.

echo [smoke-biz] check 9e) selects list must not contain CL240901 any more ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects > "%RESP%" 2>nul
findstr /C:"CL240901" "%RESP%" >nul
if not errorlevel 1 (
    echo [smoke-biz] FAILED. check 9e class still in own selections after drop:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 9e OK (drop verified).

rem ---- check 10: single-class GET data scope (service-enforced) ----
echo [smoke-biz] check 10a) s001 GET classes/1 (selected seed class), expect code 0 ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/classes/1 > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 10a own selected class detail expected code 0, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 10a OK.

echo [smoke-biz] check 10b) s001 GET classes/2 (other teacher, never selected), expect 403 ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/classes/2 > "%RESP%" 2>nul
findstr /C:"\"code\":403" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 10b foreign class detail expected 403, got:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 10b OK (student may only read own selected classes).

rem ---- check 11: cleanup the created class ----
echo [smoke-biz] check 11) admin DELETE class %CLASS_ID%, expect code 0 ...
curl -s -X DELETE -H "Authorization: Bearer %ADMIN_TOKEN%" http://localhost:8080/api/classes/%CLASS_ID% > "%RESP%" 2>nul
findstr /C:"\"code\":0" "%RESP%" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 11 class delete failed:
    type "%RESP%"
    echo.
    goto cleanup
)
echo [smoke-biz] check 11 OK (seed purity restored).

rem ---- check 12 (M34 regression A1): teacher selects data scope ----
echo [smoke-biz] check 12) t001 selects scope vs taught class id set ...
curl -s -H "Authorization: Bearer %T001_TOKEN%" http://localhost:8080/api/classes > "%TEMP%\gradeboot_biz_tclasses.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_biz_tclasses.json" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 12a t001 classes list failed:
    type "%TEMP%\gradeboot_biz_tclasses.json"
    echo.
    goto cleanup
)
echo [smoke-biz] check 12a OK (t001 classes list code 0).
curl -s -H "Authorization: Bearer %T001_TOKEN%" "http://localhost:8080/api/selects?page=1&size=100" > "%TEMP%\gradeboot_biz_tsel.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_biz_tsel.json" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 12b t001 selects list failed:
    type "%TEMP%\gradeboot_biz_tsel.json"
    echo.
    goto cleanup
)
echo [smoke-biz] check 12b OK (t001 selects list code 0).
rem PowerShell verdict line: taught=<count of taught classes>;rows=<records>;
rem total=<page total>;out=<records whose classId is NOT in the taught set>
powershell -NoProfile -Command "$ids=@((Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_biz_tclasses.json' | ConvertFrom-Json).data.records | ForEach-Object { $_.id }); $sel=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%TEMP%\gradeboot_biz_tsel.json' | ConvertFrom-Json).data; $rows=@($sel.records | ForEach-Object { $_.classId }); $out=@($rows | Where-Object { $ids -notcontains $_ }).Count; Write-Output ('taught=' + $ids.Count + ';rows=' + $rows.Count + ';total=' + $sel.total + ';out=' + $out)" > "%TEMP%\gradeboot_biz_a1.txt" 2>nul
set "A1_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\gradeboot_biz_a1.txt") do set "A1_LINE=%%V"
echo [smoke-biz] check 12 result: %A1_LINE%
rem exact full-line match (no substring false positives on the counters)
echo %A1_LINE% | findstr /C:"taught=3;rows=45;total=45;out=0" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 12c expected taught=3 rows=45 total=45 out=0, got: %A1_LINE%
    echo [smoke-biz] FAILED. check 12c teacher selects scope regression A1:
    type "%TEMP%\gradeboot_biz_tsel.json"
    echo.
    goto cleanup
)
echo [smoke-biz] check 12 OK (all 45 select rows sit inside the 3 taught classes).

rem ---- check 13 (M34 regression A2): student mine/available subpaths ----
echo [smoke-biz] check 13a) s001 available must exclude already selected classes ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects/available > "%TEMP%\gradeboot_biz_avail.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_biz_avail.json" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 13a available list failed:
    type "%TEMP%\gradeboot_biz_avail.json"
    echo.
    goto cleanup
)
rem s001 already selected classes 1/3/5 (CL240101/CL240103/CL240202):
rem none of these class numbers may appear in the available list
call :assert_absent "%TEMP%\gradeboot_biz_avail.json" "CL240101" "13a"
call :assert_absent "%TEMP%\gradeboot_biz_avail.json" "CL240103" "13a"
call :assert_absent "%TEMP%\gradeboot_biz_avail.json" "CL240202" "13a"
echo [smoke-biz] check 13a OK (available excludes all 3 selected classes).

echo [smoke-biz] check 13b) s001 mine must contain all selected classes ...
curl -s -H "Authorization: Bearer %S001_TOKEN%" http://localhost:8080/api/selects/mine > "%TEMP%\gradeboot_biz_mine.json" 2>nul
findstr /C:"\"code\":0" "%TEMP%\gradeboot_biz_mine.json" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check 13b mine list failed:
    type "%TEMP%\gradeboot_biz_mine.json"
    echo.
    goto cleanup
)
call :assert_present "%TEMP%\gradeboot_biz_mine.json" "CL240101" "13b"
call :assert_present "%TEMP%\gradeboot_biz_mine.json" "CL240103" "13b"
call :assert_present "%TEMP%\gradeboot_biz_mine.json" "CL240202" "13b"
echo [smoke-biz] check 13b OK (mine contains all 3 selected classes).

set "RC=0"

:cleanup
echo [smoke-biz] cleanup: kill gradeboot.jar process (cmdline primary + port fallback) ...
call :kill_jar_by_cmdline
call :kill_by_port
if "%RC%"=="0" (
    echo [smoke-biz] PASSED.
) else (
    echo [smoke-biz] FAILED.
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
echo [smoke-biz] pre-cleanup deleting residue %~1 (id %RESIDUE_ID%) ...
curl -s -X DELETE -H "Authorization: Bearer %ADMIN_TOKEN%" "%~2/%RESIDUE_ID%" >nul 2>&1
goto :eof

rem ---- helper: assert a marker string is ABSENT from a json file ----
rem %1 = json file path, %2 = exact marker (findstr /C: literal match),
rem %3 = check label for the failure message
:assert_absent
findstr /C:"%~2" "%~1" >nul
if not errorlevel 1 (
    echo [smoke-biz] FAILED. check %~3 marker %~2 unexpectedly found in %~1:
    type "%~1"
    echo.
    goto cleanup
)
goto :eof

rem ---- helper: assert a marker string is PRESENT in a json file ----
rem %1 = json file path, %2 = exact marker (findstr /C: literal match),
rem %3 = check label for the failure message
:assert_present
findstr /C:"%~2" "%~1" >nul
if errorlevel 1 (
    echo [smoke-biz] FAILED. check %~3 marker %~2 missing from %~1:
    type "%~1"
    echo.
    goto cleanup
)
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
set "PID_FILE=%TEMP%\gradeboot_biz_pids.txt"
set "FOUND_ANY=0"
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gradeboot.jar*' -and ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') } | ForEach-Object { Write-Output $_.ProcessId }" > "%PID_FILE%" 2>nul
for /f "usebackq delims=" %%P in ("%PID_FILE%") do (
    rem NOTE: no round brackets inside this block, cmd would close the block
    echo [smoke-biz] killing gradeboot.jar pid %%P [cmdline match] ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-biz] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-biz] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
del "%PID_FILE%" >nul 2>&1
if "%FOUND_ANY%"=="0" echo [smoke-biz] no gradeboot.jar java process found by cmdline scan.
goto :eof

rem ---- fallback cleanup: kill whatever is LISTENING on port 8080 ----
:kill_by_port
set "FOUND_ANY=0"
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /C:":8080" ^| findstr /C:"LISTENING"') do (
    echo [smoke-biz] fallback: killing pid %%P listening on port 8080 ...
    taskkill /F /PID %%P >nul 2>&1
    if errorlevel 1 (
        echo [smoke-biz] NOT-KILLED pid %%P.
    ) else (
        echo [smoke-biz] KILLED pid %%P.
        set "FOUND_ANY=1"
    )
)
if "%FOUND_ANY%"=="0" echo [smoke-biz] no process listening on port 8080.
goto :eof
