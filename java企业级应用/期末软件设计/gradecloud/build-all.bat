@echo off
setlocal
cd /d "%~dp0"
echo [1/3] Building frontend gradecloud-ui ...
pushd ..\gradecloud-ui
call npm run build
if errorlevel 1 (
    popd
    echo [ERROR] Frontend build failed.
    exit /b 1
)
popd

echo [2/3] Syncing frontend dist to gradecloud-gateway static resources ...
if exist "gradecloud-gateway\src\main\resources\static" rmdir /s /q "gradecloud-gateway\src\main\resources\static"
mkdir "gradecloud-gateway\src\main\resources\static"
xcopy /E /I /Y "..\gradecloud-ui\dist\*" "gradecloud-gateway\src\main\resources\static\" >nul

echo [3/3] Packaging all Maven modules ...
call mvn package -DskipTests
if errorlevel 1 (
    echo [ERROR] Maven package failed.
    exit /b 1
)
echo [OK] Build complete.
endlocal
