@echo off
chcp 65001 >nul
cd /d "%~dp0"
if not exist out call build.bat
set "JAVA_OPTS=-Dfile.encoding=UTF-8 -Dsun.java2d.d3d=false -Dsun.java2d.noddraw=true -Xmx512m"
if exist "%~dp0runtime\bin\javaw.exe" (
    start "" "%~dp0runtime\bin\javaw.exe" %JAVA_OPTS% -cp "%~dp0out" com.netchat.ServerMain %*
) else (
    start "" javaw %JAVA_OPTS% -cp "%~dp0out" com.netchat.ServerMain %*
)
