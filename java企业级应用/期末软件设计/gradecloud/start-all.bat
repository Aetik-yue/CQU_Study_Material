@echo off
setlocal
cd /d "%~dp0"
if not exist "logs" mkdir "logs"

echo [1/6] Ensuring MySQL 8 is started ...
call "..\..\tools\mysql-start.bat"
if errorlevel 1 exit /b 1

echo [2/6] Initializing databases (gradecloud_auth / academic / score) ...
"C:\Users\yanha\.tools\mysql-8.4.11-winx64\bin\mysql.exe" -u root -proot < "..\sql\init-databases.sql"

echo [3/6] Starting gradecloud-registry (:8761) ...
start "gradecloud-registry" /min cmd /c "java -Xmx256m -jar gradecloud-registry\target\gradecloud-registry.jar > logs\registry-console.log 2>&1"
powershell -Command "for($i=0;$i -lt 40;$i++){try{$r=Invoke-WebRequest -UseBasicParsing http://localhost:8761/actuator/health -TimeoutSec 2;if($r.StatusCode -eq 200){exit 0}}catch{};Start-Sleep -Seconds 1};exit 1"
if errorlevel 1 (
    echo [ERROR] gradecloud-registry failed to start.
    exit /b 1
)
echo [OK] gradecloud-registry is UP.

echo [4/6] Starting gradecloud-auth (:8081), gradecloud-academic (:8082), gradecloud-score (:8083) ...
start "gradecloud-auth" /min cmd /c "java -Xmx384m -jar gradecloud-auth\target\gradecloud-auth.jar > logs\auth-console.log 2>&1"
start "gradecloud-academic" /min cmd /c "java -Xmx384m -jar gradecloud-academic\target\gradecloud-academic.jar > logs\academic-console.log 2>&1"
start "gradecloud-score" /min cmd /c "java -Xmx384m -jar gradecloud-score\target\gradecloud-score.jar > logs\score-console.log 2>&1"

echo [5/6] Starting gradecloud-gateway (:8080) ...
start "gradecloud-gateway" /min cmd /c "java -Xmx384m -jar gradecloud-gateway\target\gradecloud-gateway.jar > logs\gateway-console.log 2>&1"

echo [6/6] Waiting for all microservices to register and pass health checks ...
powershell -NoProfile -Command "$urls=@('http://localhost:8080/actuator/health','http://localhost:8081/actuator/health','http://localhost:8082/actuator/health','http://localhost:8083/actuator/health'); for($i=0;$i -lt 60;$i++){ $ok=$true; foreach($u in $urls){ try{ $r=Invoke-WebRequest -UseBasicParsing $u -TimeoutSec 2; if($r.StatusCode -ne 200){$ok=$false} }catch{ $ok=$false } }; if($ok){ Write-Host '[OK] All 5 Spring Cloud services are UP!'; exit 0 }; Start-Sleep -Seconds 2 }; Write-Host '[ERROR] Timeout waiting for services.'; exit 1"
endlocal
