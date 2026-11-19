# -*- coding: utf-8 -*-
"""修复 smoke-import.bat check 11 的取消竞态（M11 回归实测）：
空载机器上 1500 行 BULK 任务 ~4s 跑完，旧的"固定 sleep 2s 后取消"会落在
终态（400 任务已终态）导致用例失败。改为观察式抢占：提交后短轮询任务，
首次观察到任务存活（QUEUED/RUNNING）且 progress<90 时立即发 cancel；
若任务已终态（跑太快没赶上）则重新提交，最多 3 次。
输出保持纯 ASCII + CRLF（附录A 坑 1）。"""
import io
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8', errors='replace')

PATH = r'E:\严浩睿的珍藏学习资料\java企业级应用\实验四\gradeboot\test\smoke-import.bat'

NEW_BLOCK = '''rem ---- check 11: cancel SUCCESS path (bulk 1500-row fixture) ----
rem M11 fix (race): on an idle machine the 1500-row task can finish in ~4s,
rem so the old "sleep 2s then cancel" raced the task to a terminal state and
rem the cancel got rejected. Now: submit, poll in short ticks, fire the
rem cancel as soon as the task is seen ALIVE with progress<90; if the task
rem already finished before we caught it, resubmit (max 3 attempts).
echo [smoke-import] check 11) admin POST scores/import (BULK fixture) then cancel mid-run ...
set /a BULK_ATTEMPT=0
:bulksubmit
set /a BULK_ATTEMPT+=1
if %BULK_ATTEMPT% GTR 3 (
    echo [smoke-import] FAILED. check 11 could not catch the bulk task mid-run after 3 attempts.
    goto cleanup
)
curl -s -X POST -H "Authorization: Bearer %ADMIN_TOKEN%" -F "file=@test\\fixtures\\score-import-bulk.xlsx" -F "classId=6" http://localhost:8080/api/scores/import > "%RESP%" 2>nul
findstr /C:"\\"code\\":0" "%RESP%" >nul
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
powershell -NoProfile -Command "$v=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%BPOLL_FILE%' | ConvertFrom-Json).data; Write-Output ($v.status + ';' + $v.successCount + ';' + $v.progress + ';' + $v.total)" > "%TEMP%\\gradeboot_import_bulk.txt" 2>nul
set "BULK_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\\gradeboot_import_bulk.txt") do set "BULK_LINE=%%V"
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
powershell -NoProfile -Command "$v=(Get-Content -Raw -Encoding UTF8 -LiteralPath '%BPOLL_FILE%' | ConvertFrom-Json).data; Write-Output ($v.status + ';' + $v.successCount + ';' + $v.progress + ';' + $v.total)" > "%TEMP%\\gradeboot_import_bulk.txt" 2>nul
set "BULK_LINE="
for /f "usebackq delims=" %%V in ("%TEMP%\\gradeboot_import_bulk.txt") do set "BULK_LINE=%%V"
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
echo [smoke-import] check 11 OK (collaborative cancel: status=%BST% successCount=%BSC% progress=%BPG%/100 total=%BTOT%).'''

raw = io.open(PATH, 'rb').read().decode('ascii', errors='strict')
lines = raw.split('\r\n')

start = next(i for i, l in enumerate(lines) if l.startswith('rem ---- check 11: cancel SUCCESS path'))
end = next(i for i, l in enumerate(lines) if 'collaborative cancel: status' in l)
end += 1  # 保留 OK 行（NEW_BLOCK 末尾已含），原块到 OK 行结束

out = lines[:start] + NEW_BLOCK.split('\n') + lines[end:]
io.open(PATH, 'wb').write('\r\n'.join(out).encode('ascii'))
print('patched: lines %d..%d replaced, new total %d lines' % (start + 1, end, len(out)))
print('ascii+CRLF ok')
