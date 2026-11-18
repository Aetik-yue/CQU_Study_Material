@echo off
rem ============================================================
rem  build.bat - package gradeboot into target\gradeboot.jar
rem  usage: double click or run from a command prompt
rem  M8 收口决策：去掉 -DskipTests——单测（55 例，实测约 47 秒）
rem  成为每次构建的一部分，"测试全绿"是 M8 验收口径；
rem  实测远低于 3 分钟阈值，无冒烟前置 build 的耗时风险
rem ============================================================
setlocal
cd /d "%~dp0"

echo [build] running: mvn -q package (unit tests included, M8) ...
call mvn -q package
if errorlevel 1 (
    echo [build] FAILED. See maven output above.
    echo [build] 提示：单测连真实 MySQL（localhost:3306 gradeboot_db），
    echo [build] 请先确认 MySQL 已启动（..\..\tools\mysql-start.bat）。
    endlocal
    exit /b 1
)

if not exist "target\gradeboot.jar" (
    echo [build] FAILED. target\gradeboot.jar not found.
    endlocal
    exit /b 1
)

echo [build] OK. target\gradeboot.jar generated ^(tests green^).
endlocal
exit /b 0
