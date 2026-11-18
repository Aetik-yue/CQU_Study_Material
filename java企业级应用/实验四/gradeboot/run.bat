@echo off
rem ============================================================
rem  run.bat - create database gradeboot_db and run the jar
rem  in the foreground (Ctrl+C to stop).
rem  usage: build.bat must run first to produce gradeboot.jar
rem ============================================================
setlocal
cd /d "%~dp0"

rem ---- step 1: MySQL must be listening on port 3306 ----
netstat -ano | findstr /C:":3306" | findstr /C:"LISTENING" >nul
if errorlevel 1 (
    echo [run] MySQL port 3306 is NOT listening.
    echo [run] Please start MySQL first: ..\..\tools\mysql-start.bat
    endlocal
    exit /b 1
)

rem ---- step 2: create database gradeboot_db (idempotent) ----
rem resolve mysql.exe from MYSQL_HOME, fallback to default portable path
rem (avoid hard-coded absolute path: it breaks on any other machine)
if "%MYSQL_HOME%"=="" set "MYSQL_HOME=C:\Users\yanha\.tools\mysql-8.4.11-winx64"
set "MYSQL_EXE=%MYSQL_HOME%\bin\mysql.exe"
if not exist "%MYSQL_EXE%" (
    echo [ERROR] mysql.exe not found: %MYSQL_EXE%
    echo [ERROR] Set MYSQL_HOME or install portable MySQL.
    endlocal
    exit /b 1
)
"%MYSQL_EXE%" -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
if errorlevel 1 (
    echo [run] FAILED. mysql client could not create database gradeboot_db.
    endlocal
    exit /b 1
)

rem ---- step 3: run jar in foreground with UTF-8 console ----
rem NOTE: production deployment add --spring.profiles.active=prod
rem       (application-prod.yml: swagger/api-docs OFF, CORS OFF,
rem        log level info; demo runs use the default profile).
chcp 65001 >nul
set "JAVA_EXE=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
echo [run] starting gradeboot.jar with "%JAVA_EXE%" (press Ctrl+C to stop) ...
"%JAVA_EXE%" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -jar target\gradeboot.jar
endlocal
